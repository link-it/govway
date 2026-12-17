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
package org.openspcoop2.utils.security.aws.test;

import java.io.Closeable;
import java.io.IOException;
import java.security.KeyPair;
import java.util.Arrays;
import java.util.List;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.KeyStore;
import org.openspcoop2.utils.certificate.KeyUtils;
import org.openspcoop2.utils.resources.FileSystemUtilities;
import org.openspcoop2.utils.security.aws.AWSCredentials;

/**
 * Simulatore AWS KMS per le testsuite di GovWay (karate dei profili trasparente e ModI): GovWay usa i keystore HSM
 * 'awskms-*' (provider GovWayAWSKMS, vedi protocolli/trasparente/testsuite/karate/awskms) che chiamano KMS su
 * http://127.0.0.1:{@value #PORT}/kms/.
 * <p>
 * Le chiavi KMS sono le coppie di chiavi di test presenti nella cartella dei keystore della testsuite
 * (/etc/govway/keys): i certificati RSA sono già fidati in erogatore.jks, quello della chiave EC è nella cartella
 * di installazione dei keystore AWS KMS. In KMS una chiave ha un solo uso: le chiavi di decifratura
 * (keystore 'awskms-decrypt') sono chiavi KMS distinte create con le stesse coppie di chiavi.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSKmsTestsuiteMock implements Closeable {

	/** Porta del simulatore, indicata nelle configurazioni del provider (awskms/etc/awskms-*.properties). */
	public static final int PORT = 8098;

	/** Credenziali di esempio della documentazione AWS, presenti nelle configurazioni del provider. */
	private static final String AK = "AKIDEXAMPLE";
	private static final String SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";

	public static final String KEY_CLIENT1 = "alias/govway-test-client1";
	public static final String KEY_CLIENT2 = "alias/govway-test-client2";
	public static final String KEY_EROGATORE = "alias/govway-test-erogatore";
	public static final String KEY_SOGGETTO2 = "alias/govway-test-soggetto2";
	public static final String KEY_ES256 = "alias/govway-test-es256";
	/** Chiave del certificato ExampleClient1 (ExampleCA), fidato dalla validazione PDND della testsuite ModI; presente se esiste il keystore xca. */
	public static final String KEY_EXAMPLE_CLIENT1 = "alias/govway-test-exampleclient1";
	private static final String EXAMPLE_CLIENT1_KEYSTORE = "/xca/ExampleClient1.p12";
	private static final String EXAMPLE_CLIENT1_PS = "123456";
	private static final String SUFFIX_DECRYPT = "-decrypt";
	public static final String KEY_CLIENT2_DECRYPT = KEY_CLIENT2 + SUFFIX_DECRYPT;
	public static final String KEY_EROGATORE_DECRYPT = KEY_EROGATORE + SUFFIX_DECRYPT;
	public static final String KEY_SOGGETTO2_DECRYPT = KEY_SOGGETTO2 + SUFFIX_DECRYPT;

	public static final String OP_SIGN = "Sign";
	public static final String OP_DECRYPT = "Decrypt";
	public static final String OP_GET_PUBLIC_KEY = "GetPublicKey";

	private static final String KEY_SPEC_RSA = "RSA_2048";
	private static final String KEY_SPEC_EC = "ECC_NIST_P256";
	private static final String SIGNATURE_OK = "ok";
	/** Password delle chiavi private nei keystore di test (protocolli/trasparente/testsuite/karate/https/base/jks). */
	private static final String KEY_PS = "openspcoop";
	private static final String STORE_PS = "openspcoopjks";
	private static final String JKS = "jks";

	private final AWSMockServer server;
	private int richiesteRegistrate;

	/**
	 * @param keysDir cartella dei keystore di test (es. /etc/govway/keys)
	 */
	public AWSKmsTestsuiteMock(String keysDir) throws UtilsException, IOException {
		KeyPair client1 = keyPair(keysDir + "/client1_trasparente.jks", STORE_PS, "client");
		KeyPair client2 = keyPair(keysDir + "/client2_trasparente.jks", STORE_PS, "client2");
		KeyPair erogatore = keyPair(keysDir + "/erogatore.jks", KEY_PS, "erogatore");
		KeyPair soggetto2 = keyPair(keysDir + "/soggetto2.jks", STORE_PS, "soggetto2");
		KeyUtils ec = KeyUtils.getInstance(KeyUtils.ALGO_EC);
		KeyPair es256 = new KeyPair(ec.getPublicKey(FileSystemUtilities.readBytesFromFile(keysDir + "/keyPair-test-es256_public.pem")),
				ec.getPrivateKey(FileSystemUtilities.readBytesFromFile(keysDir + "/keyPair-test-es256_pkcs8_private.pem")));

		this.server = new AWSMockServer(PORT);
		this.server.setKmsCallerCredentials(new AWSCredentials(AK, SK));
		AWSMockKmsAsymmetricKeys keys = this.server.getKmsAsymmetricKeys();
		keys.add(KEY_CLIENT1, client1, KEY_SPEC_RSA, AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
		keys.add(KEY_CLIENT2, client2, KEY_SPEC_RSA, AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
		keys.add(KEY_EROGATORE, erogatore, KEY_SPEC_RSA, AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
		keys.add(KEY_SOGGETTO2, soggetto2, KEY_SPEC_RSA, AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
		keys.add(KEY_ES256, es256, KEY_SPEC_EC, AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
		keys.add(KEY_CLIENT2_DECRYPT, client2, KEY_SPEC_RSA, AWSMockKmsAsymmetricKeys.USAGE_ENCRYPT_DECRYPT);
		keys.add(KEY_EROGATORE_DECRYPT, erogatore, KEY_SPEC_RSA, AWSMockKmsAsymmetricKeys.USAGE_ENCRYPT_DECRYPT);
		keys.add(KEY_SOGGETTO2_DECRYPT, soggetto2, KEY_SPEC_RSA, AWSMockKmsAsymmetricKeys.USAGE_ENCRYPT_DECRYPT);
		// keystore della CA di esempio, installato dalla testsuite ModI: assente negli ambienti che non la eseguono
		if (new java.io.File(keysDir + EXAMPLE_CLIENT1_KEYSTORE).isFile()) {
			KeyStore ks = new KeyStore(keysDir + EXAMPLE_CLIENT1_KEYSTORE, "pkcs12", EXAMPLE_CLIENT1_PS);
			KeyPair exampleClient1 = new KeyPair(ks.getCertificate("exampleclient1").getPublicKey(), ks.getPrivateKey("exampleclient1", EXAMPLE_CLIENT1_PS));
			keys.add(KEY_EXAMPLE_CLIENT1, exampleClient1, KEY_SPEC_RSA, AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
		}
	}

	private static KeyPair keyPair(String file, String storePassword, String alias) throws UtilsException {
		KeyStore ks = new KeyStore(file, JKS, storePassword);
		return new KeyPair(ks.getCertificate(alias).getPublicKey(), ks.getPrivateKey(alias, KEY_PS));
	}

	@Override
	public void close() {
		this.server.close();
	}

	/** Disabilita (true) o riabilita (false) la chiave KMS indicata: le operazioni falliscono con 'DisabledException'. */
	public void setDisabled(String keyId, boolean disabled) {
		this.server.getKmsAsymmetricKeys().setDisabled(keyId, disabled);
	}

	/** Segna le richieste ricevute finora: {@link #verificaChiamate(String...)} considera solo quelle successive. */
	public void reset() {
		this.richiesteRegistrate = this.server.getKmsRequests();
	}

	/**
	 * Verifica che dall'ultimo {@link #reset()} GovWay abbia chiamato KMS, con richieste firmate SigV4 correttamente,
	 * e che l'ultima operazione sia tra quelle attese (es. Sign o Decrypt).
	 * @throws AssertionError se la verifica non è soddisfatta
	 */
	public void verificaChiamate(String... operazioniAttese) {
		int richieste = this.server.getKmsRequests() - this.richiesteRegistrate;
		if (richieste <= 0) {
			throw new AssertionError("Nessuna chiamata a KMS ricevuta dal simulatore");
		}
		String check = this.server.getLastKmsSignatureCheck();
		if (!SIGNATURE_OK.equals(check)) {
			throw new AssertionError("Verifica della firma SigV4 delle richieste KMS fallita: " + check);
		}
		List<String> attese = Arrays.asList(operazioniAttese);
		String ultima = this.server.getLastKmsOperation();
		if (!attese.contains(ultima)) {
			throw new AssertionError("Ultima operazione KMS '" + ultima + "', attesa una tra " + attese);
		}
	}

}
