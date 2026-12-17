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
package org.openspcoop2.utils.security.aws.kms;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.Key;
import java.security.KeyStoreException;
import java.security.KeyStoreSpi;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.date.DateUtils;

/**
 * Keystore di sola lettura con le chiavi AWS KMS indicate nella configurazione del provider: per ogni alias un
 * riferimento alla chiave privata (che resta in KMS) e il certificato, se configurato.
 * <p>
 * La chiave pubblica di ogni chiave viene letta da KMS (una volta per istanza del provider) e confrontata con quella
 * del certificato: con '{@value AWSKmsCostanti#PROPERTY_KEYS_LOAD}=lazy' (default) al primo utilizzo della chiave, e
 * una chiave non disponibile fa fallire solo i propri utilizzi; con 'eager' al caricamento del keystore, che fallisce
 * se una chiave non è disponibile. Gli alias e i certificati configurati sono disponibili senza chiamare KMS.
 * La password delle chiavi è ignorata: l'accesso è regolato dai permessi IAM delle credenziali AWS.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsKeyStoreSpi extends KeyStoreSpi {

	private static final String READ_ONLY = AWSKmsCostanti.PROVIDER_NAME + ": the keystore is read-only (keys are managed in AWS KMS)";

	private final AWSKmsProvider provider;
	/** Chiavi configurate (alias, keyId, certificati). */
	private Map<String, AWSKmsConfig.KeyEntry> configured = Map.of();
	/** Chiavi già lette da KMS e verificate. */
	private final Map<String, AWSKmsPrivateKey> keys = new ConcurrentHashMap<>();
	/** Istante del caricamento (data di creazione delle voci). */
	private long loadTime;

	public AWSKmsKeyStoreSpi(AWSKmsProvider provider) {
		this.provider = provider;
	}

	@Override
	public void engineLoad(InputStream stream, char[] password) throws IOException {
		if (!this.provider.isConfigured()) {
			throw new IOException(AWSKmsCostanti.PROVIDER_NAME + ": provider not configured (use Provider.configure or 'hsm.<id>.provider.configFile')");
		}
		this.keys.clear();
		this.configured = this.provider.getConfig().getKeys();
		if (this.provider.getConfig().getKeysLoad() == AWSKmsConfig.KeysLoad.EAGER) {
			for (AWSKmsConfig.KeyEntry ke : this.configured.values()) {
				try {
					resolve(ke);
				} catch (UtilsException e) {
					throw new IOException(e.getMessage(), e);
				}
			}
		}
		this.loadTime = DateManager.getTimeMillis();
	}

	/** Legge da KMS la chiave pubblica, verifica il certificato e restituisce il riferimento alla chiave privata. */
	private AWSKmsPrivateKey resolve(AWSKmsConfig.KeyEntry ke) throws UtilsException {
		AWSKmsPrivateKey key = this.keys.get(ke.alias());
		if (key != null) {
			return key;
		}
		String prefix = AWSKmsCostanti.PROVIDER_NAME + ": key '" + ke.alias() + "': ";
		AWSKmsKeyInfo info;
		try {
			info = this.provider.getKeyInfo(ke.keyId());
		} catch (UtilsException e) {
			throw new UtilsException(prefix + e.getMessage(), e);
		}
		List<X509Certificate> chain = ke.chain();
		if (!chain.isEmpty() && ke.verifyCertificate() && !Arrays.equals(chain.get(0).getPublicKey().getEncoded(), info.publicKey().getEncoded())) {
			throw new UtilsException(prefix + "the certificate (" + chain.get(0).getSubjectX500Principal() + ") does not contain the public key of " + info.describe());
		}
		key = AWSKmsPrivateKey.of(this.provider.getClient(), info);
		this.keys.put(ke.alias(), key);
		return key;
	}

	@Override
	public Key engineGetKey(String alias, char[] password) throws UnrecoverableKeyException {
		AWSKmsConfig.KeyEntry ke = this.configured.get(alias);
		if (ke == null) {
			return null;
		}
		try {
			return resolve(ke);
		} catch (UtilsException e) {
			// KeyStoreSpi non consente IOException: il messaggio riporta l'errore KMS (tipo e requestId)
			UnrecoverableKeyException uke = new UnrecoverableKeyException(e.getMessage());
			uke.initCause(e);
			throw uke;
		}
	}

	@Override
	public Certificate[] engineGetCertificateChain(String alias) {
		AWSKmsConfig.KeyEntry ke = this.configured.get(alias);
		return ke == null || ke.chain().isEmpty() ? null : ke.chain().toArray(new X509Certificate[0]);
	}

	@Override
	public Certificate engineGetCertificate(String alias) {
		AWSKmsConfig.KeyEntry ke = this.configured.get(alias);
		return ke == null || ke.chain().isEmpty() ? null : ke.chain().get(0);
	}

	@Override
	public java.util.Date engineGetCreationDate(String alias) {
		if (!this.configured.containsKey(alias)) {
			return null;
		}
		// l'API di KeyStoreSpi richiede java.util.Date
		return DateUtils.convertToDateViaInstant(LocalDateTime.ofInstant(Instant.ofEpochMilli(this.loadTime), ZoneOffset.UTC), ZoneOffset.UTC);
	}

	@Override
	public String engineGetCertificateAlias(Certificate cert) {
		for (AWSKmsConfig.KeyEntry ke : this.configured.values()) {
			if (!ke.chain().isEmpty() && ke.chain().get(0).equals(cert)) {
				return ke.alias();
			}
		}
		return null;
	}

	@Override
	public Enumeration<String> engineAliases() {
		return Collections.enumeration(this.configured.keySet());
	}

	@Override
	public boolean engineContainsAlias(String alias) {
		return this.configured.containsKey(alias);
	}

	@Override
	public int engineSize() {
		return this.configured.size();
	}

	@Override
	public boolean engineIsKeyEntry(String alias) {
		return this.configured.containsKey(alias);
	}

	@Override
	public boolean engineIsCertificateEntry(String alias) {
		return false;
	}

	@Override
	public void engineSetKeyEntry(String alias, Key key, char[] password, Certificate[] chain) throws KeyStoreException {
		throw new KeyStoreException(READ_ONLY);
	}

	@Override
	public void engineSetKeyEntry(String alias, byte[] key, Certificate[] chain) throws KeyStoreException {
		throw new KeyStoreException(READ_ONLY);
	}

	@Override
	public void engineSetCertificateEntry(String alias, Certificate cert) throws KeyStoreException {
		throw new KeyStoreException(READ_ONLY);
	}

	@Override
	public void engineDeleteEntry(String alias) throws KeyStoreException {
		throw new KeyStoreException(READ_ONLY);
	}

	@Override
	public void engineStore(OutputStream stream, char[] password) throws IOException {
		throw new IOException(READ_ONLY);
	}

}
