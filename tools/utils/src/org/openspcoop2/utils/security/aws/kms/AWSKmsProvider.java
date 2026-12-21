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

import java.security.InvalidParameterException;
import java.security.Provider;
import java.security.Security;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.openspcoop2.utils.Semaphore;
import org.openspcoop2.utils.SemaphoreLock;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Provider JCA per le chiavi asimmetriche di AWS KMS: la chiave privata resta in KMS e le operazioni (firma,
 * decifratura RSA-OAEP, accordo ECDH) sono eseguite da KMS.
 * <p>
 * Servizi:
 * </p>
 * <ul>
 * <li>KeyStore {@value AWSKmsCostanti#KEYSTORE_TYPE}: chiavi e certificati indicati nella configurazione (istanze
 * ottenute con {@link #configure(String)}, come per SunPKCS11; vedi {@link AWSKmsConfig});</li>
 * <li>Signature: SHA256/384/512withRSA, RSASSA-PSS, SHA256/384/512withRSAandMGF1, SHA256/384/512withECDSA (DER) e
 * SHA256/384/512withECDSAinP1363Format (R||S, usata da santuario per la firma XML);</li>
 * <li>Cipher (solo decifratura e unwrap): RSA/ECB/OAEPWithSHA-1AndMGF1Padding, RSA/ECB/OAEPWithSHA-256AndMGF1Padding,
 * RSA/ECB/OAEPPadding;</li>
 * <li>KeyAgreement: ECDH.</li>
 * </ul>
 * <p>
 * Firma, cifrario e accordo accettano solo le chiavi del provider ({@link AWSKmsPrivateKey}): la selezione
 * ritardata del provider JCA li sceglie per queste chiavi, anche quando il chiamante non indica alcun provider (JSSE,
 * WSS4J, santuario, CXF), e li ignora per tutte le altre. Il provider va registrato una volta ({@link #register()}),
 * in fondo alla lista, così che non interferisca con gli altri.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsProvider extends Provider {

	private static final long serialVersionUID = 1L;

	private static final String SIGNATURE = "Signature";
	private static final String CIPHER = "Cipher";
	private static final String SHA_1 = "SHA-1";
	private static final String SHA_256 = "SHA-256";
	private static final String SHA_384 = "SHA-384";
	private static final String SHA_512 = "SHA-512";

	// default slf4j (e non LoggerWrapperFactory, che richiede log4j-core): il provider va usato anche fuori da GovWay
	// (es. key provider di Keycloak); GovWay imposta il proprio logger con setLogger
	private static final AtomicReference<Logger> LOGGER = new AtomicReference<>(LoggerFactory.getLogger(AWSKmsProvider.class));
	private static final Semaphore REGISTER_SEMAPHORE = new Semaphore("AWSKmsProvider.register");

	private final transient AWSKmsConfig config;
	private transient AWSKmsClient client;
	private final transient Map<String, AWSKmsKeyInfo> keyInfos = new ConcurrentHashMap<>();

	/** Provider non configurato: firma, cifrario e accordo per le chiavi KMS; keystore solo dopo {@link #configure(String)}. */
	public AWSKmsProvider() {
		this(AWSKmsCostanti.PROVIDER_NAME, null);
	}

	private AWSKmsProvider(String name, AWSKmsConfig config) {
		super(name, AWSKmsCostanti.PROVIDER_VERSION, AWSKmsCostanti.PROVIDER_INFO);
		this.config = config;
		registerServices();
	}

	/** Logger per i nuovi tentativi e gli errori verso KMS (es. il logger 'core' del gateway). */
	public static void setLogger(Logger log) {
		if (log != null) {
			LOGGER.set(log);
		}
	}
	static Logger getLogger() {
		return LOGGER.get();
	}

	/**
	 * Registra il provider di base (non configurato) in fondo alla lista, se non già presente, e lo restituisce.
	 * Va fatto prima di aprire i keystore 'hsm' che lo usano.
	 */
	public static Provider register() {
		SemaphoreLock lock = REGISTER_SEMAPHORE.acquireThrowRuntime("register");
		try {
			Provider p = Security.getProvider(AWSKmsCostanti.PROVIDER_NAME);
			if (p == null) {
				p = new AWSKmsProvider();
				Security.addProvider(p);
			}
			return p;
		} finally {
			REGISTER_SEMAPHORE.release(lock, "register");
		}
	}

	/**
	 * Nuova istanza configurata (file, o testo che inizia con '--'); il nome è '{@value AWSKmsCostanti#PROVIDER_NAME}-'
	 * seguito dal nome della configurazione.
	 */
	@Override
	public Provider configure(String configArg) {
		if (this.config != null) {
			throw new IllegalStateException(getName() + ": already configured");
		}
		try {
			AWSKmsConfig c = AWSKmsConfig.parse(configArg);
			return new AWSKmsProvider(AWSKmsCostanti.PROVIDER_NAME + "-" + (c.getName() == null ? "default" : c.getName()), c);
		} catch (UtilsException e) {
			InvalidParameterException ipe = new InvalidParameterException(e.getMessage());
			ipe.initCause(e);
			throw ipe;
		}
	}

	@Override
	public boolean isConfigured() {
		return this.config != null;
	}

	public AWSKmsConfig getConfig() {
		return this.config;
	}

	/** Client KMS della configurazione (creato alla prima richiesta). */
	public synchronized AWSKmsClient getClient() throws UtilsException {
		if (this.config == null) {
			throw new UtilsException(getName() + ": provider not configured");
		}
		if (this.client == null) {
			Logger log = getLogger();
			this.client = new AWSKmsClient(this.config.getEndpoints(),
					AWSCredentialsProviderFactory.getProvider(this.config.getCredentials(), this.config.getRegion(), null, log), this.config.getOptions(), log);
		}
		return this.client;
	}

	/** Chiave pubblica e metadati della chiave (letti da KMS una volta per istanza del provider). */
	public AWSKmsKeyInfo getKeyInfo(String keyId) throws UtilsException {
		AWSKmsKeyInfo info = this.keyInfos.get(keyId);
		if (info == null) {
			info = getClient().getPublicKey(keyId);
			this.keyInfos.put(keyId, info);
		}
		return info;
	}

	/** Dimentica le chiavi pubbliche lette (ad esempio dopo la sostituzione della chiave a cui punta un alias KMS). */
	public void resetKeyInfos() {
		this.keyInfos.clear();
	}

	/*
	 * Provider estende Hashtable (uguaglianza per contenuto): ogni istanza ha però configurazione, client e cache propri,
	 * quindi due istanze sono uguali solo se coincidono.
	 */
	@Override
	public synchronized boolean equals(Object o) {
		return this == o;
	}

	@Override
	public synchronized int hashCode() {
		return System.identityHashCode(this);
	}

	/* === Servizi === */

	private void registerServices() {
		add("KeyStore", AWSKmsCostanti.KEYSTORE_TYPE, List.of(), () -> new AWSKmsKeyStoreSpi(this), null);

		signature("SHA256withRSA", List.of("1.2.840.113549.1.1.11", "OID.1.2.840.113549.1.1.11"), AWSKmsSignatureSpi.Scheme.RSA_PKCS1, SHA_256);
		signature("SHA384withRSA", List.of("1.2.840.113549.1.1.12", "OID.1.2.840.113549.1.1.12"), AWSKmsSignatureSpi.Scheme.RSA_PKCS1, SHA_384);
		signature("SHA512withRSA", List.of("1.2.840.113549.1.1.13", "OID.1.2.840.113549.1.1.13"), AWSKmsSignatureSpi.Scheme.RSA_PKCS1, SHA_512);
		signature("RSASSA-PSS", List.of("1.2.840.113549.1.1.10", "OID.1.2.840.113549.1.1.10", "PSS"), AWSKmsSignatureSpi.Scheme.RSA_PSS, null);
		signature("SHA256withRSAandMGF1", List.of("SHA256withRSA/PSS"), AWSKmsSignatureSpi.Scheme.RSA_PSS, SHA_256);
		signature("SHA384withRSAandMGF1", List.of("SHA384withRSA/PSS"), AWSKmsSignatureSpi.Scheme.RSA_PSS, SHA_384);
		signature("SHA512withRSAandMGF1", List.of("SHA512withRSA/PSS"), AWSKmsSignatureSpi.Scheme.RSA_PSS, SHA_512);
		signature("SHA256withECDSA", List.of("1.2.840.10045.4.3.2", "OID.1.2.840.10045.4.3.2"), AWSKmsSignatureSpi.Scheme.ECDSA, SHA_256);
		signature("SHA384withECDSA", List.of("1.2.840.10045.4.3.3", "OID.1.2.840.10045.4.3.3"), AWSKmsSignatureSpi.Scheme.ECDSA, SHA_384);
		signature("SHA512withECDSA", List.of("1.2.840.10045.4.3.4", "OID.1.2.840.10045.4.3.4"), AWSKmsSignatureSpi.Scheme.ECDSA, SHA_512);
		signature("SHA256withECDSAinP1363Format", List.of(), AWSKmsSignatureSpi.Scheme.ECDSA_P1363, SHA_256);
		signature("SHA384withECDSAinP1363Format", List.of(), AWSKmsSignatureSpi.Scheme.ECDSA_P1363, SHA_384);
		signature("SHA512withECDSAinP1363Format", List.of(), AWSKmsSignatureSpi.Scheme.ECDSA_P1363, SHA_512);

		add(CIPHER, "RSA/ECB/OAEPWithSHA-1AndMGF1Padding", List.of("RSA/ECB/OAEPWithSHA1AndMGF1Padding"), () -> new AWSKmsCipherSpi(SHA_1),
				AWSKmsRSAPrivateKey.class);
		add(CIPHER, "RSA/ECB/OAEPWithSHA-256AndMGF1Padding", List.of("RSA/ECB/OAEPWithSHA256AndMGF1Padding"), () -> new AWSKmsCipherSpi(SHA_256),
				AWSKmsRSAPrivateKey.class);
		add(CIPHER, "RSA/ECB/OAEPPadding", List.of(), () -> new AWSKmsCipherSpi(null), AWSKmsRSAPrivateKey.class);

		add("KeyAgreement", "ECDH", List.of(), AWSKmsKeyAgreementSpi::new, AWSKmsECPrivateKey.class);
	}

	private void signature(String algorithm, List<String> aliases, AWSKmsSignatureSpi.Scheme scheme, String digest) {
		boolean ec = scheme == AWSKmsSignatureSpi.Scheme.ECDSA || scheme == AWSKmsSignatureSpi.Scheme.ECDSA_P1363;
		Class<?> keyClass = ec ? AWSKmsECPrivateKey.class : AWSKmsRSAPrivateKey.class;
		add(SIGNATURE, algorithm, aliases, () -> new AWSKmsSignatureSpi(scheme, digest), keyClass);
	}

	private void add(String type, String algorithm, List<String> aliases, Supplier<Object> factory, Class<?> keyClass) {
		Map<String, String> attributes = keyClass == null ? null : Map.of("SupportedKeyClasses", keyClass.getName());
		putService(new KmsService(this, type, algorithm, aliases, attributes, factory, keyClass));
	}

	/** Servizio che crea direttamente lo SPI e accetta solo le chiavi del provider. */
	private static final class KmsService extends Provider.Service {

		private final Supplier<Object> factory;
		private final Class<?> keyClass;

		KmsService(Provider provider, String type, String algorithm, List<String> aliases, Map<String, String> attributes, Supplier<Object> factory,
				Class<?> keyClass) {
			super(provider, type, algorithm, factory.get().getClass().getName(), aliases, attributes);
			this.factory = factory;
			this.keyClass = keyClass;
		}

		@Override
		public Object newInstance(Object constructorParameter) {
			return this.factory.get();
		}

		@Override
		public boolean supportsParameter(Object parameter) {
			return this.keyClass == null || this.keyClass.isInstance(parameter);
		}

	}

}
