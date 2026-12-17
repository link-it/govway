/*
 * GovWay - A customizable API Gateway
 * https://govway.org
 *
 * Copyright (c) 2005-2026 Link.it srl (https://link.it).
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License version 3, as published by
 * the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package org.openspcoop2.utils.certificate.byok;

import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.random.RandomUtilities;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.openspcoop2.utils.security.aws.kms.AWSKmsClient;
import org.openspcoop2.utils.security.aws.kms.AWSKmsCostanti;
import org.slf4j.Logger;

/**
 * Cifratura e decifratura con una chiave simmetrica di AWS KMS nel formato {@link BYOKAwsKmsContent}.
 * <ul>
 * <li>direct: kms:Encrypt del contenuto (al massimo {@value AWSKmsCostanti#MAX_ENCRYPT_PLAINTEXT_BYTES} byte);</li>
 * <li>envelope: kms:GenerateDataKey (AES-256) e cifratura locale AES-256-GCM con l'intestazione come dato autenticato;
 * nel contenuto resta solo la data key cifrata da KMS.</li>
 * </ul>
 * In decifratura la modalità e l'encryption context si leggono dal contenuto; il context atteso della configurazione,
 * se presente, deve esservi contenuto.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class BYOKAwsKmsEngine {

	private static final String AES = "AES";
	private static final String AES_GCM = "AES/GCM/NoPadding";
	private static final int GCM_TAG_BITS = 128;
	private static final int GCM_IV_BYTES = 12;

	private BYOKAwsKmsEngine() {}

	/** Client KMS della configurazione (il provider delle credenziali è condiviso tra le istanze con la stessa configurazione). */
	public static AWSKmsClient newClient(BYOKAwsKmsConfig.Resolved config, Logger log) throws UtilsException {
		String region = config.endpoints().get(0).region();
		return new AWSKmsClient(config.endpoints(), AWSCredentialsProviderFactory.getProvider(config.credentials(), region, null, log), config.options(), log);
	}

	/**
	 * Esegue l'operazione dell'istanza ('aws-kms'): cifratura se il KMS è in modalità wrap, altrimenti decifratura.
	 * @param extraContext encryption context aggiuntivo per la cifratura (facoltativo)
	 */
	public static byte[] process(BYOKInstance instance, Map<String, String> extraContext, Logger log) throws UtilsException {
		BYOKAwsKmsConfig.Resolved config = instance.getAwsKmsConfigResolved();
		if (config == null) {
			throw new UtilsException("BYOK instance is not in '" + BYOKCostanti.PROPERTY_ENCRYPTION_MODE_AWS_KMS + "' mode");
		}
		byte[] data = instance.getLocalKey();
		if (data == null) {
			throw new UtilsException("Content undefined");
		}
		AWSKmsClient client = newClient(config, log);
		return BYOKMode.WRAP.equals(instance.getConfig().getMode()) ? wrap(config, client, data, extraContext) : unwrap(config, client, data);
	}

	/**
	 * Cifra il contenuto.
	 * @param extraContext encryption context aggiunto a quello della configurazione (es. 'govway_vault -context'); una
	 *                     chiave presente in entrambi con valori diversi è un errore
	 */
	public static byte[] wrap(BYOKAwsKmsConfig.Resolved config, AWSKmsClient client, byte[] plaintext, Map<String, String> extraContext) throws UtilsException {
		if (config.keyId() == null) {
			throw new UtilsException("AWS KMS key undefined ('" + BYOKCostanti.PROPERTY_AWS_KMS_KEY_ID + "')");
		}
		Map<String, String> context = mergeContext(config.context(), extraContext);
		BYOKAwsKmsContent content;
		if (isDirect(config.wrapMode(), plaintext.length)) {
			content = BYOKAwsKmsContent.direct(config.keyId(), context, client.encrypt(config.keyId(), plaintext, context));
		} else {
			content = envelope(config.keyId(), context, client, plaintext);
		}
		return content.toBytes();
	}

	/** Modalità direct o envelope; con 'direct' un contenuto oltre il limite di kms:Encrypt è un errore (prima di chiamare KMS). */
	static boolean isDirect(BYOKAwsKmsConfig.WrapMode wrapMode, int length) throws UtilsException {
		boolean fits = length <= AWSKmsCostanti.MAX_ENCRYPT_PLAINTEXT_BYTES;
		return switch (wrapMode) {
		case ENVELOPE -> false;
		case AUTO -> fits;
		case DIRECT -> {
			if (!fits) {
				throw new UtilsException("Content of " + length + " bytes exceeds the " + AWSKmsCostanti.MAX_ENCRYPT_PLAINTEXT_BYTES
						+ " bytes accepted by kms:Encrypt ('" + BYOKCostanti.PROPERTY_AWS_KMS_WRAP_MODE + "=" + BYOKCostanti.AWS_KMS_WRAP_MODE_DIRECT
						+ "'): use '" + BYOKCostanti.AWS_KMS_WRAP_MODE_AUTO + "' or '" + BYOKCostanti.AWS_KMS_WRAP_MODE_ENVELOPE + "'");
			}
			yield true;
		}
		};
	}

	private static BYOKAwsKmsContent envelope(String keyId, Map<String, String> context, AWSKmsClient client, byte[] plaintext) throws UtilsException {
		AWSKmsClient.DataKey dataKey = client.generateDataKey(keyId, context);
		try {
			byte[] iv = new byte[GCM_IV_BYTES];
			RandomUtilities.getSecureRandom().nextBytes(iv);
			byte[] aad = BYOKAwsKmsContent.envelope(keyId, context, dataKey.getCiphertextBlob(), iv, new byte[0]).getAad();
			byte[] ciphertext = aesGcm(Cipher.ENCRYPT_MODE, dataKey.getPlaintext(), iv, aad, plaintext);
			return BYOKAwsKmsContent.envelope(keyId, context, dataKey.getCiphertextBlob(), iv, ciphertext);
		} finally {
			dataKey.clear();
		}
	}

	/** Decifra un contenuto 'govway-kms'. */
	public static byte[] unwrap(BYOKAwsKmsConfig.Resolved config, AWSKmsClient client, byte[] data) throws UtilsException {
		BYOKAwsKmsContent content = BYOKAwsKmsContent.parse(data);
		checkExpectedContext(config.expectedContext(), content.getEncryptionContext());
		if (!content.isEnvelope()) {
			return client.decryptData(config.keyId(), content.getCiphertext(), content.getEncryptionContext());
		}
		byte[] dataKey = client.decryptData(config.keyId(), content.getEncryptedDataKey(), content.getEncryptionContext());
		try {
			return aesGcm(Cipher.DECRYPT_MODE, dataKey, content.getIv(), content.getAad(), content.getCiphertext());
		} finally {
			Arrays.fill(dataKey, (byte) 0);
		}
	}

	private static Map<String, String> mergeContext(Map<String, String> configured, Map<String, String> extra) throws UtilsException {
		Map<String, String> m = new TreeMap<>(configured);
		if (extra != null) {
			for (Map.Entry<String, String> e : extra.entrySet()) {
				String previous = m.put(e.getKey(), e.getValue());
				if (previous != null && !previous.equals(e.getValue())) {
					throw new UtilsException("Encryption context key '" + e.getKey() + "' defined with different values ('" + previous + "', '" + e.getValue() + "')");
				}
			}
		}
		return m;
	}

	static void checkExpectedContext(Map<String, String> expected, Map<String, String> actual) throws UtilsException {
		for (Map.Entry<String, String> e : expected.entrySet()) {
			if (!e.getValue().equals(actual.get(e.getKey()))) {
				throw new UtilsException("Encryption context of the encrypted content " + actual + " does not contain the expected '" + e.getKey() + "=" + e.getValue()
						+ "' ('" + BYOKCostanti.PROPERTY_PREFIX_AWS_EXPECTED_CONTEXT + e.getKey() + "')");
			}
		}
	}

	private static byte[] aesGcm(int mode, byte[] key, byte[] iv, byte[] aad, byte[] input) throws UtilsException {
		try {
			Cipher c = Cipher.getInstance(AES_GCM);
			c.init(mode, new SecretKeySpec(key, AES), new GCMParameterSpec(GCM_TAG_BITS, iv));
			c.updateAAD(aad);
			return c.doFinal(input);
		} catch (AEADBadTagException e) {
			throw new UtilsException("Integrity check of the encrypted content failed (content or header altered)", e);
		} catch (GeneralSecurityException e) {
			throw new UtilsException("AES-GCM " + (mode == Cipher.ENCRYPT_MODE ? "encryption" : "decryption") + " failed: " + e.getMessage(), e);
		}
	}

}
