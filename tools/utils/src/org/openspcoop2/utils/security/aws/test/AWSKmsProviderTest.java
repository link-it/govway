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

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.Security;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.Arrays;
import java.util.Properties;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.SecretKey;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509KeyManager;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.SignatureMethod;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.date.DateUtils;
import org.openspcoop2.utils.xml.XMLUtils;
import org.openspcoop2.utils.security.JOSESerialization;
import org.openspcoop2.utils.security.JWEOptions;
import org.openspcoop2.utils.security.JWSOptions;
import org.openspcoop2.utils.security.JWTOptions;
import org.openspcoop2.utils.security.JsonDecrypt;
import org.openspcoop2.utils.security.JsonEncrypt;
import org.openspcoop2.utils.security.JsonSignature;
import org.openspcoop2.utils.security.JsonVerifySignature;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.openspcoop2.utils.security.aws.kms.AWSKmsCostanti;
import org.openspcoop2.utils.security.aws.kms.AWSKmsECPrivateKey;
import org.openspcoop2.utils.security.aws.kms.AWSKmsProvider;
import org.openspcoop2.utils.security.aws.kms.AWSKmsRSAPrivateKey;
import org.openspcoop2.utils.certificate.CertificateUtils;
import org.openspcoop2.utils.certificate.hsm.HSMCostanti;
import org.openspcoop2.utils.certificate.hsm.HSMKeystore;
import org.openspcoop2.utils.random.RandomUtilities;

/**
 * Test del provider JCA per AWS KMS ({@link AWSKmsProvider}) con il simulatore {@link AWSMockServer}: keystore,
 * firma, decifratura RSA-OAEP, accordo ECDH, JOSE con le classi di GovWay (CXF) e TLS con autenticazione del client.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSKmsProviderTest {

	private static final String AK = "AKIDKMSPROVIDERTEST01";
	private static final String SK = "kmsProviderTestSecretAccessKeyExample0123";
	private static final String PIN = "-";

	static final String ALIAS_SIGN_RSA = "sign-rsa";
	static final String ALIAS_SIGN_ECC = "sign-ecc";
	static final String ALIAS_DECRYPT_RSA = "decrypt-rsa";
	static final String ALIAS_AGREE_ECC = "agree-ecc";

	private static final String RSASSA_PSS = "RSASSA-PSS";
	private static final String SHA256_WITH_RSA = "SHA256withRSA";
	private static final String SHA256_WITH_ECDSA = "SHA256withECDSA";
	private static final String SHA_256 = "SHA-256";
	private static final String MGF1 = "MGF1";
	private static final String OAEP_SHA256 = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";
	private static final String SERVER = "server";
	private static final String PEM = ".pem";
	private static final String KEY_AGREE_ECC = "alias/govway-test-agree-ecc";
	private static final String KEY_SIGN_ECC = "alias/govway-test-sign-ecc";
	private static final String DISABLED = "DisabledException";
	private static final String OTHER_PEM = "other.pem";
	private static final String HSM_ID = "awskms";
	private static final String NO_CERT = "nocert";
	private static final String JSON_PAYLOAD = "{\"iss\":\"govway\",\"test\":\"kms\"}";

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("AWSKmsProviderTest", "provider JCA per le chiavi asimmetriche di AWS KMS");
		r.run("testKeyStore", "keystore awskms: alias, chiavi non esportabili, certificati verificati con GetPublicKey", AWSKmsProviderTest::testKeyStore);
		r.run("testSignature", "firma RSA PKCS#1, PSS ed ECDSA con selezione ritardata del provider; verifica locale", AWSKmsProviderTest::testSignature);
		r.run("testDecrypt", "decifratura e unwrap RSA-OAEP SHA-1 e SHA-256", AWSKmsProviderTest::testDecrypt);
		r.run("testKeyAgreement", "accordo ECDH con DeriveSharedSecret", AWSKmsProviderTest::testKeyAgreement);
		r.run("testJose", "JWS RS256, PS256, ES256 e JWE RSA-OAEP, RSA-OAEP-256, ECDH-ES, ECDH-ES+A128KW/A192KW/A256KW con le classi JOSE di GovWay", AWSKmsProviderTest::testJose);
		r.run("testXml", "firma XML (XmlSignature di GovWay, santuario) RSA-SHA256, RSA-PSS ed ECDSA-SHA256", AWSKmsProviderTest::testXml);
		r.run("testTls", "TLS 1.2 e 1.3 con autenticazione del client tramite chiavi RSA ed EC in KMS", AWSKmsProviderTest::testTls);
		r.run("testErrors", "uso della chiave, algoritmi non ammessi, certificato errato, nuovo tentativo", AWSKmsProviderTest::testErrors);
		r.run("testKeysLoadLazy", "aws.kms.keys.load=lazy (default): GetPublicKey al primo utilizzo, chiave guasta che non blocca le altre", AWSKmsProviderTest::testKeysLoadLazy);
		r.run("testKeysLoadEager", "aws.kms.keys.load=eager: chiavi lette al caricamento, che fallisce se una chiave non è disponibile", AWSKmsProviderTest::testKeysLoadEager);
		r.run("testCertificateOptions", "certificato assente e verifyCertificate=false", AWSKmsProviderTest::testCertificateOptions);
		r.run("testHsm", "voce 'hsm.properties' con provider.class (registrazione in fondo), flag truststore/chiavi segrete, istanza unica o per keystore", AWSKmsProviderTest::testHsm);
		r.run("testInlineConfig", "configurazione in linea ('--'): a capo reali o '\\n', path assoluti e relativi alla directory corrente, voce 'provider.config'", AWSKmsProviderTest::testInlineConfig);
		r.run("testCertificateChain", "certificato della chiave seguito dalla catena (intermedia e radice) nel file PEM", AWSKmsProviderTest::testCertificateChain);
		r.run("testKeyIdForms", "key.<alias>.keyId come alias, identificativo o ARN della chiave KMS", AWSKmsProviderTest::testKeyIdForms);
		r.run("testKeyAgreementCurves", "accordo ECDH e JWE ECDH-ES con chiavi KMS su P-384 e P-521", AWSKmsProviderTest::testKeyAgreementCurves);
		r.run("testFailover", "keystore con due regioni: failover su 5xx, nessun failover su 4xx", AWSKmsProviderTest::testFailover);
		r.run("testCredentialsSources", "keystore con credenziali instanceProfile e assumeRole; due keystore con credenziali diverse in contemporanea", AWSKmsProviderTest::testCredentialsSources);
		r.run("testErrorDetail", "messaggio d'errore con operazione, chiave, codice HTTP, tipo d'errore e requestId", AWSKmsProviderTest::testErrorDetail);
		r.run("testLimitations", "limiti dichiarati: RSA PKCS#1 v1.5 (RSA1_5) e URI XML legacy sha256-rsa-MGF1 non utilizzabili", AWSKmsProviderTest::testLimitations);
		r.run("testSignatureAlgorithms", "tutte le firme registrate: RSA PKCS#1 e PSS SHA-256/384/512, ECDSA DER e R||S su P-256, P-384, P-521", AWSKmsProviderTest::testSignatureAlgorithms);
		r.end();
	}

	/* === Ambiente: simulatore, chiavi, certificati e configurazione === */

	/** Simulatore con le quattro chiavi di prova, i loro certificati e la configurazione del provider. */
	static final class Env implements AutoCloseable {
		final AWSMockServer mock;
		final File dir;
		final KeyPair signRsa;
		final KeyPair signEcc;
		final KeyPair decryptRsa;
		final KeyPair agreeEcc;
		final X509Certificate signRsaCert;
		final X509Certificate signEccCert;

		Env() throws Exception {
			this.mock = new AWSMockServer();
			this.mock.setKmsCallerCredentials(new AWSCredentials(AK, SK));
			this.dir = Files.createTempDirectory("govway-kms-provider-").toFile();
			this.signRsa = rsa();
			this.signEcc = ec();
			this.decryptRsa = rsa();
			this.agreeEcc = ec();
			AWSMockKmsAsymmetricKeys keys = this.mock.getKmsAsymmetricKeys();
			keys.add("alias/govway-test-sign-rsa", this.signRsa, "RSA_2048", AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
			keys.add(KEY_SIGN_ECC, this.signEcc, "ECC_NIST_P256", AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
			keys.add("alias/govway-test-decrypt-rsa", this.decryptRsa, "RSA_2048", AWSMockKmsAsymmetricKeys.USAGE_ENCRYPT_DECRYPT);
			keys.add(KEY_AGREE_ECC, this.agreeEcc, "ECC_NIST_P256", AWSMockKmsAsymmetricKeys.USAGE_KEY_AGREEMENT);
			this.signRsaCert = selfSigned(this.signRsa, "kms-sign-rsa", SHA256_WITH_RSA);
			this.signEccCert = selfSigned(this.signEcc, "kms-sign-ecc", SHA256_WITH_ECDSA);
			writePem(new File(this.dir, ALIAS_SIGN_RSA + PEM), this.signRsaCert);
			writePem(new File(this.dir, ALIAS_SIGN_ECC + PEM), this.signEccCert);
			writePem(new File(this.dir, ALIAS_DECRYPT_RSA + PEM), selfSigned(this.decryptRsa, "kms-decrypt-rsa", SHA256_WITH_RSA));
			writePem(new File(this.dir, ALIAS_AGREE_ECC + PEM), selfSigned(this.agreeEcc, "kms-agree-ecc", SHA256_WITH_ECDSA));
			// certificato di un'altra chiave: per il caso negativo
			writePem(new File(this.dir, OTHER_PEM), selfSigned(rsa(), "other", SHA256_WITH_RSA));
		}

		/** Testo della configurazione del provider (certificati relativi alla directory del file). */
		String config(String name, String signRsaCertificate) {
			return "name=" + name + "\n" +
					"aws.region=" + AWSMockServer.STS_REGION + "\n" +
					"aws.kms.endpoint=" + this.mock.getUrl() + AWSMockServer.KMS_PATH + "\n" +
					"aws.kms.retry.waitMs=10\n" +
					"aws.credentials.source=static\n" +
					"aws.credentials.accessKeyId=" + AK + "\n" +
					"aws.credentials.secretAccessKey=" + SK + "\n" +
					key(ALIAS_SIGN_RSA, "alias/govway-test-sign-rsa", signRsaCertificate) +
					key(ALIAS_SIGN_ECC, KEY_SIGN_ECC, ALIAS_SIGN_ECC + PEM) +
					key(ALIAS_DECRYPT_RSA, "alias/govway-test-decrypt-rsa", ALIAS_DECRYPT_RSA + PEM) +
					key(ALIAS_AGREE_ECC, KEY_AGREE_ECC, ALIAS_AGREE_ECC + PEM);
		}

		private static String key(String alias, String keyId, String certificate) {
			return "key." + alias + ".keyId=" + keyId + "\nkey." + alias + ".certificate=" + certificate + "\n";
		}

		/** Keystore aperto come fa il supporto HSM di GovWay: provider configurato da file, poi load(null, pin). */
		KeyStore keystore(String name, String signRsaCertificate) throws Exception {
			return keystore(name, signRsaCertificate, "");
		}

		/** File di configurazione del provider con proprietà aggiuntive (es. 'aws.kms.keys.load'). */
		File configFile(String name, String signRsaCertificate, String extra) throws java.io.IOException {
			File f = new File(this.dir, name + ".properties");
			Files.writeString(f.toPath(), config(name, signRsaCertificate) + extra, StandardCharsets.UTF_8);
			return f;
		}

		KeyStore keystore(String name, String signRsaCertificate, String extra) throws Exception {
			File f = configFile(name, signRsaCertificate, extra);
			Provider configured = Security.getProvider(AWSKmsCostanti.PROVIDER_NAME).configure(f.getAbsolutePath());
			KeyStore ks = KeyStore.getInstance(AWSKmsCostanti.KEYSTORE_TYPE, configured);
			ks.load(null, PIN.toCharArray());
			return ks;
		}

		KeyStore keystore() throws Exception {
			return keystore("test", ALIAS_SIGN_RSA + PEM);
		}

		@Override
		public void close() throws java.io.IOException {
			this.mock.close();
			File[] files = this.dir.listFiles();
			if (files != null) {
				for (File f : files) {
					Files.deleteIfExists(f.toPath());
				}
			}
			Files.deleteIfExists(this.dir.toPath());
			AWSCredentialsProviderFactory.reset();
		}
	}

	static Env env() throws Exception {
		AWSKmsProvider.register();
		return new Env();
	}

	/* === Test === */

	public static void testKeyStore() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			AWSSignatureV4Test.assertEquals("alias", 4, ks.size());
			PrivateKey k = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, PIN.toCharArray());
			AWSSignatureV4Test.assertTrue("chiave RSA KMS: " + k, k instanceof AWSKmsRSAPrivateKey);
			AWSSignatureV4Test.assertEquals("materiale non esportabile", null, k.getEncoded());
			AWSSignatureV4Test.assertEquals("algoritmo", "RSA", k.getAlgorithm());
			AWSSignatureV4Test.assertEquals("password ignorata", k, ks.getKey(ALIAS_SIGN_RSA, "altra".toCharArray()));
			AWSSignatureV4Test.assertTrue("chiave EC KMS", ks.getKey(ALIAS_SIGN_ECC, null) instanceof AWSKmsECPrivateKey);
			AWSSignatureV4Test.assertEquals("certificato", env.signRsaCert, ks.getCertificate(ALIAS_SIGN_RSA));
			AWSSignatureV4Test.assertEquals("alias del certificato", ALIAS_SIGN_RSA, ks.getCertificateAlias(env.signRsaCert));
			AWSSignatureV4Test.assertTrue("chiave di accordo", ks.isKeyEntry(ALIAS_AGREE_ECC));
			AWSKmsECPrivateKey ecc = (AWSKmsECPrivateKey) ks.getKey(ALIAS_SIGN_ECC, null);
			expect("valore privato non disponibile", UnsupportedOperationException.class, "cannot be exported", ecc::getS);
			expect("keystore di sola lettura", java.security.KeyStoreException.class, "read-only", () -> ks.setCertificateEntry("x", env.signRsaCert));
			// GetPublicKey una sola volta per chiave e istanza del provider, anche ricaricando il keystore
			int before = env.mock.getKmsRequests();
			ks.load(null, PIN.toCharArray());
			AWSSignatureV4Test.assertEquals("chiavi pubbliche in cache", before, env.mock.getKmsRequests());
			// keystore GovWay (wrapper utils) come per gli HSM
			org.openspcoop2.utils.certificate.KeyStore wrapper = new org.openspcoop2.utils.certificate.KeyStore(ks, true);
			AWSSignatureV4Test.assertTrue("wrapper GovWay", wrapper.getPrivateKey(ALIAS_SIGN_RSA, PIN) instanceof AWSKmsRSAPrivateKey);
			AWSSignatureV4Test.assertTrue("chiave pubblica dal certificato", Arrays.equals(env.signRsa.getPublic().getEncoded(),
					wrapper.getPublicKey(ALIAS_SIGN_RSA).getEncoded()));
		}
	}

	public static void testSignature() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			PrivateKey rsa = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
			PrivateKey ecc = (PrivateKey) ks.getKey(ALIAS_SIGN_ECC, null);
			byte[] data = "dati da firmare".getBytes(StandardCharsets.UTF_8);
			PSSParameterSpec pss = new PSSParameterSpec(SHA_256, MGF1, MGF1ParameterSpec.SHA256, 32, 1);

			verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, rsa, data));
			verify("SHA512withRSA", null, env.signRsa.getPublic(), data, sign("SHA512withRSA", null, rsa, data));
			verify(RSASSA_PSS, pss, env.signRsa.getPublic(), data, sign(RSASSA_PSS, pss, rsa, data));
			// i parametri PSS vanno impostati dopo initSign (come fanno CXF, JSSE e santuario JSR-105): impostati prima,
			// la selezione ritardata JCA sceglie il provider senza conoscere la chiave
			verify(RSASSA_PSS, pss, env.signRsa.getPublic(), data, sign("SHA256withRSAandMGF1", null, rsa, data));
			verify(SHA256_WITH_ECDSA, null, env.signEcc.getPublic(), data, sign(SHA256_WITH_ECDSA, null, ecc, data));
			// formato R||S (P1363) usato da santuario per la firma XML
			byte[] p1363 = sign("SHA256withECDSAinP1363Format", null, ecc, data);
			AWSSignatureV4Test.assertEquals("lunghezza R||S P-256", 64, p1363.length);
			verify("SHA256withECDSAinP1363Format", null, env.signEcc.getPublic(), data, p1363);
			AWSSignatureV4Test.assertEquals("ultima operazione", AWSKmsCostanti.OPERATION_SIGN, env.mock.getLastKmsOperation());

			// le chiavi software continuano a usare i provider del JDK
			Signature s = Signature.getInstance(SHA256_WITH_RSA);
			s.initSign(env.signRsa.getPrivate());
			AWSSignatureV4Test.assertTrue("provider delle chiavi software: " + s.getProvider().getName(),
					!s.getProvider().getName().startsWith(AWSKmsCostanti.PROVIDER_NAME));
		}
	}

	public static void testDecrypt() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			PrivateKey k = (PrivateKey) ks.getKey(ALIAS_DECRYPT_RSA, null);
			byte[] secret = "segreto da cifrare".getBytes(StandardCharsets.UTF_8);
			for (String hash : new String[] { "SHA-1", SHA_256 }) {
				OAEPParameterSpec oaep = new OAEPParameterSpec(hash, MGF1, new MGF1ParameterSpec(hash), PSource.PSpecified.DEFAULT);
				Cipher enc = Cipher.getInstance("RSA/ECB/OAEPPadding");
				enc.init(Cipher.ENCRYPT_MODE, env.decryptRsa.getPublic(), oaep);
				byte[] ciphertext = enc.doFinal(secret);
				// trasformazione con l'hash (JOSE RSA-OAEP / RSA-OAEP-256) e generica con parametri (santuario)
				String transformation = "SHA-1".equals(hash) ? "RSA/ECB/OAEPWithSHA-1AndMGF1Padding" : OAEP_SHA256;
				Cipher dec = Cipher.getInstance(transformation);
				dec.init(Cipher.DECRYPT_MODE, k);
				AWSSignatureV4Test.assertTrue("decifratura " + transformation, Arrays.equals(secret, dec.doFinal(ciphertext)));
				Cipher dec2 = Cipher.getInstance("RSA/ECB/OAEPPadding");
				dec2.init(Cipher.DECRYPT_MODE, k, oaep);
				AWSSignatureV4Test.assertTrue("decifratura OAEPPadding " + hash, Arrays.equals(secret, dec2.doFinal(ciphertext)));
			}
			// unwrap di una chiave AES (XML Encryption, WS-Security)
			byte[] aesKey = new byte[32];
			RandomUtilities.getSecureRandom().nextBytes(aesKey);
			SecretKey aes = new SecretKeySpec(aesKey, "AES");
			Cipher wrap = Cipher.getInstance(OAEP_SHA256);
			wrap.init(Cipher.WRAP_MODE, env.decryptRsa.getPublic(),
					new OAEPParameterSpec(SHA_256, MGF1, MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
			byte[] wrapped = wrap.wrap(aes);
			Cipher unwrap = Cipher.getInstance(OAEP_SHA256);
			unwrap.init(Cipher.UNWRAP_MODE, k);
			AWSSignatureV4Test.assertTrue("unwrap AES", Arrays.equals(aes.getEncoded(), unwrap.unwrap(wrapped, "AES", Cipher.SECRET_KEY).getEncoded()));
			// testo cifrato non valido
			Cipher bad = Cipher.getInstance(OAEP_SHA256);
			bad.init(Cipher.DECRYPT_MODE, k);
			expect("testo cifrato non valido", BadPaddingException.class, "InvalidCiphertextException", () -> bad.doFinal(new byte[256]));
		}
	}

	public static void testKeyAgreement() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			KeyPair peer = ec();
			KeyAgreement kms = KeyAgreement.getInstance("ECDH");
			kms.init(ks.getKey(ALIAS_AGREE_ECC, null));
			kms.doPhase(peer.getPublic(), true);
			byte[] z = kms.generateSecret();
			KeyAgreement local = KeyAgreement.getInstance("ECDH");
			local.init(peer.getPrivate());
			local.doPhase(env.agreeEcc.getPublic(), true);
			AWSSignatureV4Test.assertTrue("stesso segreto condiviso", Arrays.equals(local.generateSecret(), z));
			AWSSignatureV4Test.assertEquals("operazione", AWSKmsCostanti.OPERATION_DERIVE_SHARED_SECRET, env.mock.getLastKmsOperation());
		}
	}

	public static void testJose() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			jws(ks, ALIAS_SIGN_RSA, "RS256");
			jws(ks, ALIAS_SIGN_RSA, "PS256");
			jws(ks, ALIAS_SIGN_ECC, "ES256");
			jwe(ks, ALIAS_DECRYPT_RSA, "RSA-OAEP");
			jwe(ks, ALIAS_DECRYPT_RSA, "RSA-OAEP-256");
			jwe(ks, ALIAS_AGREE_ECC, "ECDH-ES");
			jwe(ks, ALIAS_AGREE_ECC, "ECDH-ES+A128KW");
			jwe(ks, ALIAS_AGREE_ECC, "ECDH-ES+A192KW");
			jwe(ks, ALIAS_AGREE_ECC, "ECDH-ES+A256KW");
		}
	}

	private static void jws(KeyStore ks, String alias, String algorithm) throws Exception {
		String jws = new JsonSignature(ks, false, alias, PIN, algorithm, new JWSOptions(JOSESerialization.COMPACT)).sign(JSON_PAYLOAD);
		JsonVerifySignature v = new JsonVerifySignature(ks, alias, algorithm, new JWTOptions(JOSESerialization.COMPACT));
		AWSSignatureV4Test.assertTrue("JWS " + algorithm + " verificato", v.verify(jws));
		AWSSignatureV4Test.assertEquals("JWS " + algorithm + " payload", JSON_PAYLOAD, v.getDecodedPayload());
	}

	private static void jwe(KeyStore ks, String alias, String keyAlgorithm) throws Exception {
		String jwe = new JsonEncrypt(ks, alias, keyAlgorithm, "A256GCM", new JWEOptions(JOSESerialization.COMPACT)).encrypt(JSON_PAYLOAD);
		JsonDecrypt d = new JsonDecrypt(ks, alias, PIN, keyAlgorithm, "A256GCM", new JWTOptions(JOSESerialization.COMPACT));
		d.decrypt(jwe);
		AWSSignatureV4Test.assertEquals("JWE " + keyAlgorithm + " payload", JSON_PAYLOAD, d.getDecodedPayload());
	}

	public static void testXml() throws Exception {
		// come all'avvio di GovWay (OpenSPCoop2Startup): santuario come implementazione XMLDSig in posizione 2
		if (Security.getProvider("ApacheXMLDSig") == null) {
			Security.insertProviderAt(new org.apache.jcp.xml.dsig.internal.dom.XMLDSigRI(), 2);
		}
		try (Env env = env()) {
			org.openspcoop2.utils.certificate.KeyStore wrapper = new org.openspcoop2.utils.certificate.KeyStore(env.keystore(), true);
			xml(wrapper, ALIAS_SIGN_RSA, env.signRsa.getPublic(), SignatureMethod.RSA_SHA256);
			// RSA-PSS con l'URI di XML Signature 1.1 (parametri dopo initSign); l'URI legacy sha256-rsa-MGF1 li imposta prima
			xml(wrapper, ALIAS_SIGN_RSA, env.signRsa.getPublic(), SignatureMethod.RSA_PSS);
			// santuario usa SHA256withECDSAinP1363Format
			xml(wrapper, ALIAS_SIGN_ECC, env.signEcc.getPublic(), SignatureMethod.ECDSA_SHA256);
		}
	}

	private static void xml(org.openspcoop2.utils.certificate.KeyStore wrapper, String alias, PublicKey publicKey, String method) throws Exception {
		org.w3c.dom.Document doc = XMLUtils.getInstance().newDocument();
		org.w3c.dom.Element root = doc.createElementNS("urn:govway:test", "t:messaggio");
		root.setTextContent("contenuto firmato da KMS");
		doc.appendChild(root);
		org.openspcoop2.utils.security.XmlSignature xs = new org.openspcoop2.utils.security.XmlSignature(wrapper, alias, PIN);
		xs.addX509KeyInfo();
		xs.sign(doc, method, DigestMethod.SHA256, CanonicalizationMethod.EXCLUSIVE);
		org.w3c.dom.Element sig = (org.w3c.dom.Element) doc.getElementsByTagNameNS(XMLSignature.XMLNS, "Signature").item(0);
		javax.xml.crypto.dsig.dom.DOMValidateContext ctx = new javax.xml.crypto.dsig.dom.DOMValidateContext(publicKey, sig);
		AWSSignatureV4Test.assertTrue("firma XML " + method + " verificata",
				XMLSignatureFactory.getInstance("DOM").unmarshalXMLSignature(ctx).validate(ctx));
	}

	public static void testTls() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			for (String protocol : new String[] { "TLSv1.2", "TLSv1.3" }) {
				tls(env, ks, ALIAS_SIGN_RSA, protocol);
				tls(env, ks, ALIAS_SIGN_ECC, protocol);
			}
		}
	}

	private static void tls(Env env, KeyStore kmsKeystore, String alias, String protocol) throws Exception {
		// server con chiave software che richiede il certificato del client e si fida dei certificati KMS
		KeyPair serverKey = rsa();
		KeyStore serverKs = KeyStore.getInstance("PKCS12");
		serverKs.load(null, null);
		serverKs.setKeyEntry(SERVER, serverKey.getPrivate(), PIN.toCharArray(), new X509Certificate[] { selfSigned(serverKey, "localhost", SHA256_WITH_RSA) });
		KeyStore trust = KeyStore.getInstance("PKCS12");
		trust.load(null, null);
		trust.setCertificateEntry("rsa", env.signRsaCert);
		trust.setCertificateEntry("ecc", env.signEccCert);
		trust.setCertificateEntry(SERVER, serverKs.getCertificate(SERVER));
		KeyManagerFactory skmf = KeyManagerFactory.getInstance("SunX509");
		skmf.init(serverKs, PIN.toCharArray());
		TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
		tmf.init(trust);
		SSLContext serverCtx = SSLContext.getInstance(protocol);
		serverCtx.init(skmf.getKeyManagers(), tmf.getTrustManagers(), null);

		// client: keystore KMS con KeyManagerFactory 'SunX509' (come HttpUtilities) e alias forzato (come GovWay)
		KeyManagerFactory ckmf = KeyManagerFactory.getInstance("SunX509");
		ckmf.init(kmsKeystore, PIN.toCharArray());
		SSLContext clientCtx = SSLContext.getInstance(protocol);
		clientCtx.init(new javax.net.ssl.KeyManager[] { new ForcedAliasKeyManager((X509KeyManager) ckmf.getKeyManagers()[0], alias) },
				tmf.getTrustManagers(), null);

		int before = env.mock.getKmsRequests();
		ExecutorService ex = Executors.newSingleThreadExecutor();
		try (SSLServerSocket server = (SSLServerSocket) serverCtx.getServerSocketFactory().createServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			server.setNeedClientAuth(true);
			server.setEnabledProtocols(new String[] { protocol });
			Future<String> peer = ex.submit(() -> echoServer(server));
			AWSSignatureV4Test.assertEquals(protocol + " " + alias + ": eco", 42, echoClient(clientCtx, protocol, server.getLocalPort()));
			String principal = peer.get(30, TimeUnit.SECONDS);
			AWSSignatureV4Test.assertTrue(protocol + " " + alias + ": client autenticato (" + principal + ")", principal.contains("kms-" + alias));
		} finally {
			ex.shutdownNow();
		}
		AWSSignatureV4Test.assertTrue(protocol + " " + alias + ": firma eseguita da KMS", env.mock.getKmsRequests() > before);
		AWSSignatureV4Test.assertEquals(protocol + " " + alias + ": operazione", AWSKmsCostanti.OPERATION_SIGN, env.mock.getLastKmsOperation());
	}

	/** Accetta una connessione, rimanda il byte ricevuto e restituisce il soggetto del certificato del client. */
	private static String echoServer(SSLServerSocket server) throws java.io.IOException {
		try (SSLSocket s = (SSLSocket) server.accept()) {
			InputStream in = s.getInputStream();
			int b = in.read();
			OutputStream out = s.getOutputStream();
			out.write(b);
			out.flush();
			return s.getSession().getPeerPrincipal().getName();
		}
	}

	private static int echoClient(SSLContext ctx, String protocol, int port) throws java.io.IOException {
		try (SSLSocket client = (SSLSocket) ctx.getSocketFactory().createSocket(InetAddress.getLoopbackAddress(), port)) {
			client.setEnabledProtocols(new String[] { protocol });
			client.getOutputStream().write(42);
			client.getOutputStream().flush();
			return client.getInputStream().read();
		}
	}

	public static void testErrors() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			byte[] data = "x".getBytes(StandardCharsets.UTF_8);
			PrivateKey rsa = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
			PrivateKey ecc = (PrivateKey) ks.getKey(ALIAS_SIGN_ECC, null);
			PrivateKey decrypt = (PrivateKey) ks.getKey(ALIAS_DECRYPT_RSA, null);
			// la chiave di decifratura non firma: nessun provider la accetta, il messaggio è quello del provider KMS
			expect("uso della chiave", java.security.InvalidKeyException.class, "SIGN_VERIFY required",
					() -> Signature.getInstance(SHA256_WITH_RSA).initSign(decrypt));
			// P-256 ammette solo ECDSA_SHA_256
			expect("algoritmo non ammesso", java.security.SignatureException.class, "ECDSA_SHA_384 not allowed", () -> sign("SHA384withECDSA", null, ecc, data));
			// parametri PSS non supportati da KMS
			PSSParameterSpec salt20 = new PSSParameterSpec(SHA_256, MGF1, MGF1ParameterSpec.SHA256, 20, 1);
			expect("salt PSS", java.security.InvalidAlgorithmParameterException.class, "salt length 32", () -> sign(RSASSA_PSS, salt20, rsa, data));
			// certificato di un'altra chiave (caricamento lazy: errore al primo utilizzo della chiave)
			KeyStore wrong = env.keystore("wrongcert", OTHER_PEM);
			expect("certificato errato", java.security.UnrecoverableKeyException.class, "does not contain the public key", () -> wrong.getKey(ALIAS_SIGN_RSA, null));
			// errore transitorio: un nuovo tentativo con una nuova firma
			env.mock.failNextKms(1, 500, "KMSInternalException", "simulated");
			verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, rsa, data));
			AWSSignatureV4Test.assertEquals("errore iniettato restituito", 0, env.mock.getKmsInjectedFailuresRemaining());
			// errore permanente: nessun nuovo tentativo, dettaglio AWS nel messaggio
			env.mock.failNextKms(2, 400, DISABLED, "key is disabled");
			expect("errore permanente", java.security.SignatureException.class, "DisabledException: key is disabled", () -> sign(SHA256_WITH_RSA, null, rsa, data));
			AWSSignatureV4Test.assertEquals("nessun nuovo tentativo", 1, env.mock.getKmsInjectedFailuresRemaining());
		}
	}

	/** Caricamento lazy (default): alias e certificati senza KMS, chiave pubblica letta una volta al primo getKey. */
	public static void testKeysLoadLazy() throws Exception {
		try (Env env = env()) {
			int before = env.mock.getKmsRequests();
			KeyStore ks = env.keystore("lazy", ALIAS_SIGN_RSA + PEM);
			AWSSignatureV4Test.assertEquals("load senza chiamate a KMS", before, env.mock.getKmsRequests());
			AWSSignatureV4Test.assertEquals("alias configurati", 4, ks.size());
			AWSSignatureV4Test.assertTrue("certificato senza chiamate a KMS", ks.getCertificate(ALIAS_SIGN_RSA) != null && env.mock.getKmsRequests() == before);
			PrivateKey rsa = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
			AWSSignatureV4Test.assertEquals("una GetPublicKey al primo getKey", before + 1, env.mock.getKmsRequests());
			AWSSignatureV4Test.assertEquals("operazione", AWSKmsCostanti.OPERATION_GET_PUBLIC_KEY, env.mock.getLastKmsOperation());
			ks.getKey(ALIAS_SIGN_RSA, null);
			AWSSignatureV4Test.assertEquals("chiave in cache", before + 1, env.mock.getKmsRequests());
			byte[] data = "lazy".getBytes(StandardCharsets.UTF_8);
			verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, rsa, data));
			// una chiave disabilitata non blocca le altre: errore solo al suo utilizzo (nuova istanza del provider: cache vuota)
			env.mock.getKmsAsymmetricKeys().setDisabled(KEY_SIGN_ECC, true);
			KeyStore ks2 = env.keystore("lazy2", ALIAS_SIGN_RSA + PEM);
			expect("chiave disabilitata", java.security.UnrecoverableKeyException.class, DISABLED, () -> ks2.getKey(ALIAS_SIGN_ECC, null));
			AWSSignatureV4Test.assertTrue("altre chiavi utilizzabili", ks2.getKey(ALIAS_SIGN_RSA, null) != null && ks2.getKey(ALIAS_DECRYPT_RSA, null) != null);
			AWSSignatureV4Test.assertTrue("alias sconosciuto", ks2.getKey("unknown", null) == null);
		}
	}

	/** Caricamento eager: tutte le chiavi lette in load(); una chiave non disponibile fa fallire il caricamento. */
	public static void testKeysLoadEager() throws Exception {
		try (Env env = env()) {
			int before = env.mock.getKmsRequests();
			KeyStore ks = env.keystore("eager", ALIAS_SIGN_RSA + PEM, "aws.kms.keys.load=eager\n");
			AWSSignatureV4Test.assertEquals("una GetPublicKey per chiave al caricamento", before + 4, env.mock.getKmsRequests());
			ks.getKey(ALIAS_SIGN_ECC, null);
			AWSSignatureV4Test.assertEquals("nessuna chiamata a getKey", before + 4, env.mock.getKmsRequests());
			expect("certificato errato al caricamento", java.io.IOException.class, "does not contain the public key",
					() -> env.keystore("eagerwrong", OTHER_PEM, "aws.kms.keys.load=EAGER\n"));
			env.mock.getKmsAsymmetricKeys().setDisabled(KEY_AGREE_ECC, true);
			expect("chiave disabilitata al caricamento", java.io.IOException.class, DISABLED,
					() -> env.keystore("eagerdisabled", ALIAS_SIGN_RSA + PEM, "aws.kms.keys.load=eager\n"));
			expect("valore non valido", java.security.InvalidParameterException.class, "'lazy' or 'eager' expected",
					() -> env.keystore("badload", ALIAS_SIGN_RSA + PEM, "aws.kms.keys.load=sometimes\n"));
		}
	}

	/** Senza certificato la chiave è utilizzabile ma il certificato è null; verifyCertificate=false accetta un certificato diverso. */
	public static void testCertificateOptions() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore(NO_CERT, ALIAS_SIGN_RSA + PEM, "key.nocert.keyId=alias/govway-test-sign-rsa\n");
			AWSSignatureV4Test.assertTrue("nessun certificato", ks.getCertificate(NO_CERT) == null && ks.getCertificateChain(NO_CERT) == null);
			PrivateKey k = (PrivateKey) ks.getKey(NO_CERT, null);
			byte[] data = NO_CERT.getBytes(StandardCharsets.UTF_8);
			verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, k, data));
			KeyStore noverify = env.keystore("noverify", OTHER_PEM, "key." + ALIAS_SIGN_RSA + ".verifyCertificate=false\n");
			AWSSignatureV4Test.assertTrue("certificato diverso accettato", noverify.getKey(ALIAS_SIGN_RSA, null) != null);
			expect("verifyCertificate non booleano", java.security.InvalidParameterException.class, "true or false expected",
					() -> env.keystore("badverify", ALIAS_SIGN_RSA + PEM, "key." + ALIAS_SIGN_RSA + ".verifyCertificate=forse\n"));
		}
	}

	/** Voce HSM come la configura GovWay in 'hsm.properties'. */
	static final class TestHSMKeystore extends HSMKeystore {
		private static final long serialVersionUID = 1L;
		TestHSMKeystore(String id, Properties p) throws UtilsException {
			super(id, p, LoggerWrapperFactory.getLogger(AWSKmsProviderTest.class), true);
		}
	}

	private static Properties hsm(File configFile, String providerClass) {
		Properties p = new Properties();
		p.setProperty(HSMCostanti.PROPERTY_SUFFIX_PROVIDER, AWSKmsCostanti.PROVIDER_NAME);
		if (providerClass != null) {
			p.setProperty(HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CLASS, providerClass);
		}
		p.setProperty(HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CONFIG_FILE, configFile.getAbsolutePath());
		p.setProperty(HSMCostanti.PROPERTY_SUFFIX_PIN, PIN);
		p.setProperty(HSMCostanti.PROPERTY_SUFFIX_KEYSTORE_TYPE, AWSKmsCostanti.KEYSTORE_TYPE);
		p.setProperty(HSMCostanti.PROPERTY_SUFFIX_KEYSTORE_TYPE_LABEL, "AWS KMS");
		return p;
	}

	public static void testHsm() throws Exception {
		try (Env env = env()) {
			File cfg = env.configFile("hsm", ALIAS_SIGN_RSA + PEM, "");
			org.slf4j.Logger log = LoggerWrapperFactory.getLogger(AWSKmsProviderTest.class);
			// provider non registrato e senza provider.class: errore esplicito
			Security.removeProvider(AWSKmsCostanti.PROVIDER_NAME);
			TestHSMKeystore noClass = new TestHSMKeystore(HSM_ID, hsm(cfg, null));
			expect("provider non registrato", UtilsException.class, "not registered", () -> noClass.init(log, true));
			// classi errate
			expect("classe inesistente", UtilsException.class, "cannot be instantiated", () -> new TestHSMKeystore(HSM_ID, hsm(cfg, "org.example.Missing")).init(log, true));
			expect("classe non provider", UtilsException.class, "is not a java.security.Provider", () -> new TestHSMKeystore(HSM_ID, hsm(cfg, String.class.getName())).init(log, true));
			Properties otherName = hsm(cfg, AWSKmsProvider.class.getName());
			otherName.setProperty(HSMCostanti.PROPERTY_SUFFIX_PROVIDER, "AltroNome");
			expect("nome diverso", UtilsException.class, "expected 'AltroNome'", () -> new TestHSMKeystore(HSM_ID, otherName).init(log, true));
			// provider.class: registrato in fondo alla lista
			TestHSMKeystore hsm = new TestHSMKeystore(HSM_ID, hsm(cfg, AWSKmsProvider.class.getName()));
			hsm.init(log, true);
			Provider[] providers = Security.getProviders();
			AWSSignatureV4Test.assertEquals("registrato in fondo", AWSKmsCostanti.PROVIDER_NAME, providers[providers.length - 1].getName());
			Provider registered = Security.getProvider(AWSKmsCostanti.PROVIDER_NAME);
			// già registrato: nessuna nuova istanza
			new TestHSMKeystore("awskms2", hsm(cfg, AWSKmsProvider.class.getName())).init(log, true);
			AWSSignatureV4Test.assertTrue("stessa istanza registrata", registered == Security.getProvider(AWSKmsCostanti.PROVIDER_NAME));
			AWSSignatureV4Test.assertTrue("non utilizzabile come truststore né per chiavi segrete (default)", !hsm.isUsableAsTrustStore() && !hsm.isUsableAsSecretKeyStore());
			// istanza unica: keystore aperto come in GovWay e firma con selezione ritardata
			signWithHsm(env, hsm);
			int requests = env.mock.getKmsRequests();
			signWithHsm(env, hsm);
			AWSSignatureV4Test.assertEquals("istanza unica: chiave pubblica in cache, solo la Sign", requests + 1, env.mock.getKmsRequests());
			// istanza per keystore: ogni apertura configura un nuovo provider (cache vuota)
			TestHSMKeystore perKeystore = new TestHSMKeystore("awskms3", hsm(cfg, AWSKmsProvider.class.getName()));
			perKeystore.init(log, false);
			signWithHsm(env, perKeystore);
			requests = env.mock.getKmsRequests();
			signWithHsm(env, perKeystore);
			AWSSignatureV4Test.assertEquals("istanza per keystore: GetPublicKey e Sign", requests + 2, env.mock.getKmsRequests());
			// flag configurabili
			Properties flags = hsm(cfg, AWSKmsProvider.class.getName());
			flags.setProperty(HSMCostanti.PROPERTY_SUFFIX_USABLE_AS_TRUST_STORE, "true");
			flags.setProperty(HSMCostanti.PROPERTY_SUFFIX_USABLE_AS_SECRET_KEY_STORE, "true");
			TestHSMKeystore withFlags = new TestHSMKeystore("awskms4", flags);
			AWSSignatureV4Test.assertTrue("flag letti", withFlags.isUsableAsTrustStore() && withFlags.isUsableAsSecretKeyStore());
		}
	}

	private static void signWithHsm(Env env, HSMKeystore hsm) throws Exception {
		KeyStore ks = hsm.getInstance().getKeystore();
		PrivateKey k = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
		byte[] data = "hsm".getBytes(StandardCharsets.UTF_8);
		verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, k, data));
	}

	/* === Configurazione in linea === */

	/** Configurazione con il solo alias 'sign-rsa' e il certificato indicato (assoluto o relativo alla directory corrente). */
	private static String inlineConfig(Env env, String name, String certificate) {
		return "name=" + name + "\n" +
				"aws.region=" + AWSMockServer.STS_REGION + "\n" +
				"aws.kms.endpoint=" + env.mock.getUrl() + AWSMockServer.KMS_PATH + "\n" +
				"aws.credentials.source=static\n" +
				"aws.credentials.accessKeyId=" + AK + "\n" +
				"aws.credentials.secretAccessKey=" + SK + "\n" +
				"key." + ALIAS_SIGN_RSA + ".keyId=alias/govway-test-sign-rsa\n" +
				"key." + ALIAS_SIGN_RSA + ".certificate=" + certificate + "\n";
	}

	private static void signWithKeystore(Env env, Provider configured, String expectedName) throws Exception {
		AWSSignatureV4Test.assertEquals("nome dell'istanza", expectedName, configured.getName());
		KeyStore ks = KeyStore.getInstance(AWSKmsCostanti.KEYSTORE_TYPE, configured);
		ks.load(null, PIN.toCharArray());
		AWSSignatureV4Test.assertTrue("certificato letto", env.signRsaCert.equals(ks.getCertificate(ALIAS_SIGN_RSA)));
		PrivateKey k = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
		byte[] data = "configurazione in linea".getBytes(StandardCharsets.UTF_8);
		verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, k, data));
	}

	public static void testInlineConfig() throws Exception {
		try (Env env = env()) {
			Provider base = Security.getProvider(AWSKmsCostanti.PROVIDER_NAME);
			File pem = new File(env.dir, ALIAS_SIGN_RSA + PEM);
			// a capo reali (valore letto da un file properties) e path assoluto
			signWithKeystore(env, base.configure("--" + inlineConfig(env, "inline", pem.getAbsolutePath())), AWSKmsCostanti.PROVIDER_NAME + "-inline");
			// sequenze '\n' letterali (es. valore impostato da codice) e path relativo, risolto rispetto alla directory corrente
			String relative = new File("").getAbsoluteFile().toPath().relativize(pem.getAbsoluteFile().toPath()).toString();
			AWSSignatureV4Test.assertTrue("path relativo: " + relative, !new File(relative).isAbsolute());
			signWithKeystore(env, base.configure("--" + inlineConfig(env, "inline2", relative).replace("\n", "\\n")), AWSKmsCostanti.PROVIDER_NAME + "-inline2");
			// errori
			expect("configurazione in linea senza regione", java.security.InvalidParameterException.class, "'aws.region' undefined",
					() -> base.configure("--name=x\naws.credentials.source=static"));
			expect("configurazione in linea vuota", java.security.InvalidParameterException.class, "configuration undefined",
					() -> base.configure(" "));
			expect("certificato relativo inesistente", java.security.InvalidParameterException.class, "certificate file",
					() -> base.configure("--" + inlineConfig(env, "inline3", "inesistente" + PEM)));

			// voce 'hsm.properties' con 'provider.config': il valore è letto da un file properties (le sequenze '\n' diventano a capo)
			Properties p = hsm(new File(env.dir, "nonusato.properties"), AWSKmsProvider.class.getName());
			p.remove(HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CONFIG_FILE);
			Properties loaded = new Properties();
			loaded.load(new java.io.StringReader(HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CONFIG + "=--" +
					inlineConfig(env, "hsminline", pem.getAbsolutePath()).replace("\n", "\\n")));
			p.setProperty(HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CONFIG, loaded.getProperty(HSMCostanti.PROPERTY_SUFFIX_PROVIDER_CONFIG));
			TestHSMKeystore hsm = new TestHSMKeystore("awskmsinline", p);
			hsm.init(LoggerWrapperFactory.getLogger(AWSKmsProviderTest.class), false);
			signWithHsm(env, hsm);
		}
	}

	/* === Catena di certificati === */

	public static void testCertificateChain() throws Exception {
		try (Env env = env()) {
			KeyPair root = rsa();
			KeyPair intermediate = rsa();
			X509Certificate rootCert = selfSigned(root, "kms-root-ca", SHA256_WITH_RSA);
			X509Certificate intermediateCert = issued(intermediate.getPublic(), "kms-intermediate-ca", root.getPrivate(), rootCert);
			X509Certificate leaf = issued(env.signRsa.getPublic(), "kms-sign-rsa-leaf", intermediate.getPrivate(), intermediateCert);
			Files.writeString(new File(env.dir, "chain.pem").toPath(),
					CertificateUtils.toPEM(leaf) + CertificateUtils.toPEM(intermediateCert) + CertificateUtils.toPEM(rootCert), StandardCharsets.US_ASCII);

			KeyStore ks = env.keystore("chain", "chain.pem");
			java.security.cert.Certificate[] chain = ks.getCertificateChain(ALIAS_SIGN_RSA);
			AWSSignatureV4Test.assertEquals("lunghezza della catena", 3, chain.length);
			AWSSignatureV4Test.assertTrue("certificato della chiave", leaf.equals(chain[0]) && leaf.equals(ks.getCertificate(ALIAS_SIGN_RSA)));
			AWSSignatureV4Test.assertTrue("intermedia e radice", intermediateCert.equals(chain[1]) && rootCert.equals(chain[2]));
			// la catena è coerente: ogni certificato è firmato dal successivo
			chain[0].verify(chain[1].getPublicKey());
			chain[1].verify(chain[2].getPublicKey());
			// la verifica con la chiave pubblica di KMS riguarda il certificato della chiave
			PrivateKey k = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
			byte[] data = "catena".getBytes(StandardCharsets.UTF_8);
			verify(SHA256_WITH_RSA, null, leaf.getPublicKey(), data, sign(SHA256_WITH_RSA, null, k, data));
			// con il wrapper di GovWay
			org.openspcoop2.utils.certificate.KeyStore wrapper = new org.openspcoop2.utils.certificate.KeyStore(ks, true);
			AWSSignatureV4Test.assertEquals("catena dal wrapper GovWay", 3, wrapper.getCertificateChain(ALIAS_SIGN_RSA).length);
		}
	}

	/* === Forme dell'identificativo della chiave === */

	public static void testKeyIdForms() throws Exception {
		try (Env env = env()) {
			KeyPair kp = rsa();
			String arn = env.mock.getKmsAsymmetricKeys().add("alias/govway-test-forms", kp, "RSA_2048", AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
			String id = arn.substring(arn.lastIndexOf('/') + 1);
			byte[] data = "forme del keyId".getBytes(StandardCharsets.UTF_8);
			String[][] forms = { { "alias", "alias/govway-test-forms" }, { "id", id }, { "arn", arn } };
			for (String[] f : forms) {
				KeyStore ks = env.keystore("forms" + f[0], ALIAS_SIGN_RSA + PEM, "key.forms.keyId=" + f[1] + "\n");
				PrivateKey k = (PrivateKey) ks.getKey("forms", null);
				AWSSignatureV4Test.assertTrue("chiave di KMS (" + f[0] + ")", k instanceof AWSKmsRSAPrivateKey);
				verify(SHA256_WITH_RSA, null, kp.getPublic(), data, sign(SHA256_WITH_RSA, null, k, data));
			}
		}
	}

	/* === Accordo di chiave su P-384 e P-521 === */

	public static void testKeyAgreementCurves() throws Exception {
		try (Env env = env()) {
			String[][] curves = { { "secp384r1", "ECC_NIST_P384" }, { "secp521r1", "ECC_NIST_P521" } };
			StringBuilder extra = new StringBuilder();
			KeyPair[] kps = new KeyPair[curves.length];
			for (int i = 0; i < curves.length; i++) {
				kps[i] = ec(curves[i][0]);
				String alias = "agree-" + curves[i][0];
				env.mock.getKmsAsymmetricKeys().add("alias/govway-test-" + alias, kps[i], curves[i][1], AWSMockKmsAsymmetricKeys.USAGE_KEY_AGREEMENT);
				writePem(new File(env.dir, alias + PEM), selfSigned(kps[i], "kms-" + alias, SHA256_WITH_ECDSA));
				extra.append("key.").append(alias).append(".keyId=alias/govway-test-").append(alias).append("\n")
					.append("key.").append(alias).append(".certificate=").append(alias).append(PEM).append("\n");
			}
			KeyStore ks = env.keystore("curves", ALIAS_SIGN_RSA + PEM, extra.toString());
			for (int i = 0; i < curves.length; i++) {
				String alias = "agree-" + curves[i][0];
				KeyPair peer = ec(curves[i][0]);
				KeyAgreement kms = KeyAgreement.getInstance("ECDH");
				kms.init(ks.getKey(alias, null));
				kms.doPhase(peer.getPublic(), true);
				KeyAgreement local = KeyAgreement.getInstance("ECDH");
				local.init(peer.getPrivate());
				local.doPhase(kps[i].getPublic(), true);
				AWSSignatureV4Test.assertTrue("stesso segreto condiviso " + curves[i][0], Arrays.equals(local.generateSecret(), kms.generateSecret()));
				for (String alg : new String[] { "ECDH-ES", "ECDH-ES+A128KW", "ECDH-ES+A192KW", "ECDH-ES+A256KW" }) {
					jwe(ks, alias, alg);
				}
			}
			AWSSignatureV4Test.assertEquals("operazione", AWSKmsCostanti.OPERATION_DERIVE_SHARED_SECRET, env.mock.getLastKmsOperation());
		}
	}

	/* === Failover tra regioni === */

	private static final String SECOND_REGION = "eu-south-1";
	private static final String KMS_INTERNAL = "KMSInternalException";

	public static void testFailover() throws Exception {
		try (Env env = env(); AWSMockServer second = new AWSMockServer()) {
			second.setKmsCallerCredentials(new AWSCredentials(AK, SK));
			second.setKmsRegion(SECOND_REGION);
			second.getKmsAsymmetricKeys().add("alias/govway-test-sign-rsa", env.signRsa, "RSA_2048", AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
			KeyStore ks = env.keystore("failover", ALIAS_SIGN_RSA + PEM,
					"aws.region=" + AWSMockServer.STS_REGION + "," + SECOND_REGION + "\n" +
					"aws.kms.endpoint." + SECOND_REGION + "=" + second.getUrl() + AWSMockServer.KMS_PATH + "\n" +
					"aws.kms.retry=false\n");
			PrivateKey k = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
			byte[] data = "failover".getBytes(StandardCharsets.UTF_8);
			verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, k, data));
			AWSSignatureV4Test.assertEquals("prima regione disponibile: seconda non usata", 0, second.getKmsRequests());
			// errore del servizio (5xx) nella prima regione: la firma è eseguita dalla seconda
			env.mock.failNextKms(1, 500, KMS_INTERNAL, "simulated");
			verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, k, data));
			AWSSignatureV4Test.assertEquals("failover sulla seconda regione", 1, second.getKmsRequests());
			AWSSignatureV4Test.assertEquals("firma verificata dalla seconda regione", "ok", second.getLastKmsSignatureCheck());
			// errore della richiesta (4xx): nessun failover
			env.mock.failNextKms(1, 400, "AccessDeniedException", "denied");
			expect("nessun failover su 4xx", java.security.SignatureException.class, "AccessDeniedException", () -> sign(SHA256_WITH_RSA, null, k, data));
			AWSSignatureV4Test.assertEquals("seconda regione non invocata sul 4xx", 1, second.getKmsRequests());
		}
	}

	/* === Sorgenti delle credenziali === */

	/** Configurazione con le credenziali indicate al posto di quelle statiche di default. */
	private static KeyStore keystoreWithCredentials(Env env, String name, String credentials) throws Exception {
		StringBuilder sb = new StringBuilder();
		for (String line : env.config(name, ALIAS_SIGN_RSA + PEM).split("\n")) {
			if (!line.startsWith("aws.credentials.")) {
				sb.append(line).append('\n');
			}
		}
		File f = new File(env.dir, name + ".properties");
		Files.writeString(f.toPath(), sb + credentials, StandardCharsets.UTF_8);
		Provider configured = Security.getProvider(AWSKmsCostanti.PROVIDER_NAME).configure(f.getAbsolutePath());
		KeyStore ks = KeyStore.getInstance(AWSKmsCostanti.KEYSTORE_TYPE, configured);
		ks.load(null, PIN.toCharArray());
		return ks;
	}

	private static void signAndCheck(Env env, KeyStore ks, String label, String expectedAccessKeyId) throws Exception {
		PrivateKey k = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
		byte[] data = label.getBytes(StandardCharsets.UTF_8);
		verify(SHA256_WITH_RSA, null, env.signRsa.getPublic(), data, sign(SHA256_WITH_RSA, null, k, data));
		AWSSignatureV4Test.assertEquals(label + ": credenziali usate", expectedAccessKeyId, env.mock.getLastKmsAccessKeyId());
		AWSSignatureV4Test.assertEquals(label + ": firma SigV4", "ok", env.mock.getLastKmsSignatureCheck());
	}

	public static void testCredentialsSources() throws Exception {
		try (Env env = env()) {
			env.mock.setKmsAcceptKnownCredentials(true);
			String imdsAccessKeyId = "ASIAKMSPROVIDERIMDS1";
			env.mock.setImdsAccessKeyId(imdsAccessKeyId);
			KeyStore imds = keystoreWithCredentials(env, "imds",
					"aws.credentials.source=instanceProfile\naws.credentials.instanceProfile.endpoint=" + env.mock.getUrl() + "\n");
			signAndCheck(env, imds, "instanceProfile", imdsAccessKeyId);
			AWSSignatureV4Test.assertTrue("credenziali lette dall'IMDS", env.mock.getImdsCredentialsRequests() > 0);

			env.mock.setStsCallerCredentials(new AWSCredentials(AK, SK));
			KeyStore assumeRole = keystoreWithCredentials(env, "assumerole",
					"aws.credentials.source=static\naws.credentials.accessKeyId=" + AK + "\naws.credentials.secretAccessKey=" + SK + "\n" +
					"aws.credentials.assumeRole.roleArn=arn:aws:iam::123456789012:role/govway-runtime\n" +
					"aws.credentials.assumeRole.stsEndpoint=" + env.mock.getUrl() + AWSMockServer.STS_PATH + "\n");
			signAndCheck(env, assumeRole, "assumeRole", AWSMockServer.STS_ISSUED_ACCESS_KEY_ID);
			AWSSignatureV4Test.assertTrue("una chiamata a STS", env.mock.getStsRequests() > 0);

			// più keystore con credenziali diverse in contemporanea: ognuno usa le proprie
			KeyStore staticKs = env.keystore();
			signAndCheck(env, staticKs, "static", AK);
			signAndCheck(env, imds, "instanceProfile dopo static", imdsAccessKeyId);
			signAndCheck(env, assumeRole, "assumeRole dopo instanceProfile", AWSMockServer.STS_ISSUED_ACCESS_KEY_ID);
			signAndCheck(env, staticKs, "static dopo assumeRole", AK);
		}
	}

	/* === Dettaglio degli errori === */

	public static void testErrorDetail() throws Exception {
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			PrivateKey k = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
			env.mock.getKmsAsymmetricKeys().setDisabled("alias/govway-test-sign-rsa", true);
			byte[] data = "errore".getBytes(StandardCharsets.UTF_8);
			Exception failure = null;
			try {
				sign(SHA256_WITH_RSA, null, k, data);
			} catch (java.security.SignatureException e) {
				failure = e;
			}
			AWSSignatureV4Test.assertTrue("errore atteso", failure != null);
			String msg = failure.getMessage();
			for (String expected : new String[] { AWSKmsCostanti.OPERATION_SIGN, "alias/govway-test-sign-rsa", "HTTP 400", DISABLED, AWSMockServer.KMS_REQUEST_ID }) {
				AWSSignatureV4Test.assertTrue("messaggio con '" + expected + "': " + msg, msg.contains(expected));
			}
		}
	}

	/* === Limiti dichiarati === */

	public static void testLimitations() throws Exception {
		if (Security.getProvider("ApacheXMLDSig") == null) {
			Security.insertProviderAt(new org.apache.jcp.xml.dsig.internal.dom.XMLDSigRI(), 2);
		}
		try (Env env = env()) {
			KeyStore ks = env.keystore();
			PrivateKey decrypt = (PrivateKey) ks.getKey(ALIAS_DECRYPT_RSA, null);
			// RSA1_5: AWS KMS non offre la decifratura RSA PKCS#1 v1.5, nessun provider accetta la chiave
			expect("RSA1_5 non supportato", java.security.InvalidKeyException.class, AWSKmsRSAPrivateKey.class.getSimpleName(), () -> {
				Cipher c = Cipher.getInstance("RSA/ECB/PKCS1Padding");
				c.init(Cipher.DECRYPT_MODE, decrypt);
			});
			// URI legacy sha256-rsa-MGF1: santuario imposta i parametri PSS prima della chiave, la selezione ritardata del
			// provider non trova quello di KMS (va usato l'URI rsa-pss di XML Signature 1.1, verificato in testXml)
			org.openspcoop2.utils.certificate.KeyStore wrapper = new org.openspcoop2.utils.certificate.KeyStore(ks, true);
			expect("URI PSS legacy non supportato", UtilsException.class, "InvalidKeyException",
					() -> xml(wrapper, ALIAS_SIGN_RSA, env.signRsa.getPublic(), "http://www.w3.org/2007/05/xmldsig-more#sha256-rsa-MGF1"));
		}
	}

	/* === Algoritmi di firma === */

	public static void testSignatureAlgorithms() throws Exception {
		try (Env env = env()) {
			String[] curves = { "secp384r1", "secp521r1" };
			String[] keySpecs = { "ECC_NIST_P384", "ECC_NIST_P521" };
			StringBuilder extra = new StringBuilder();
			KeyPair[] ecKeys = new KeyPair[curves.length];
			for (int i = 0; i < curves.length; i++) {
				ecKeys[i] = ec(curves[i]);
				String keyId = "alias/govway-test-sign-" + curves[i];
				env.mock.getKmsAsymmetricKeys().add(keyId, ecKeys[i], keySpecs[i], AWSMockKmsAsymmetricKeys.USAGE_SIGN_VERIFY);
				extra.append("key.").append(curves[i]).append(".keyId=").append(keyId).append('\n');
			}
			KeyStore ks = env.keystore("algorithms", ALIAS_SIGN_RSA + PEM, extra.toString());
			byte[] data = "tutti gli algoritmi".getBytes(StandardCharsets.UTF_8);

			PrivateKey rsa = (PrivateKey) ks.getKey(ALIAS_SIGN_RSA, null);
			String[][] rsaHashes = { { "256", SHA_256 }, { "384", "SHA-384" }, { "512", "SHA-512" } };
			for (String[] h : rsaHashes) {
				verify("SHA" + h[0] + "withRSA", null, env.signRsa.getPublic(), data, sign("SHA" + h[0] + "withRSA", null, rsa, data));
				int saltLength = Integer.parseInt(h[0]) / 8;
				PSSParameterSpec pss = new PSSParameterSpec(h[1], MGF1, new MGF1ParameterSpec(h[1]), saltLength, 1);
				verify(RSASSA_PSS, pss, env.signRsa.getPublic(), data, sign(RSASSA_PSS, pss, rsa, data));
				verify(RSASSA_PSS, pss, env.signRsa.getPublic(), data, sign("SHA" + h[0] + "withRSAandMGF1", null, rsa, data));
				verify(RSASSA_PSS, pss, env.signRsa.getPublic(), data, sign("SHA" + h[0] + "withRSA/PSS", null, rsa, data));
			}

			// curva, hash e lunghezza della firma R||S
			Object[][] ecCases = {
				{ ks.getKey(ALIAS_SIGN_ECC, null), env.signEcc, "256", 64 },
				{ ks.getKey(curves[0], null), ecKeys[0], "384", 96 },
				{ ks.getKey(curves[1], null), ecKeys[1], "512", 132 } };
			for (Object[] c : ecCases) {
				PrivateKey k = (PrivateKey) c[0];
				PublicKey pub = ((KeyPair) c[1]).getPublic();
				String alg = "SHA" + c[2] + "withECDSA";
				verify(alg, null, pub, data, sign(alg, null, k, data));
				byte[] p1363 = sign(alg + "inP1363Format", null, k, data);
				AWSSignatureV4Test.assertEquals("lunghezza R||S " + alg, c[3], p1363.length);
				verify(alg + "inP1363Format", null, pub, data, p1363);
			}
			AWSSignatureV4Test.assertEquals("ultima operazione", AWSKmsCostanti.OPERATION_SIGN, env.mock.getLastKmsOperation());
		}
	}

	/* === Utilità === */

	/** Firma con selezione ritardata del provider; i parametri PSS sono impostati dopo initSign. */
	private static byte[] sign(String algorithm, PSSParameterSpec pss, PrivateKey key, byte[] data) throws Exception {
		Signature s = Signature.getInstance(algorithm);
		s.initSign(key);
		if (pss != null) {
			s.setParameter(pss);
		}
		AWSSignatureV4Test.assertTrue(algorithm + ": provider " + s.getProvider().getName(), s.getProvider().getName().startsWith(AWSKmsCostanti.PROVIDER_NAME));
		s.update(data);
		return s.sign();
	}

	private static void verify(String algorithm, PSSParameterSpec pss, PublicKey publicKey, byte[] data, byte[] signature) throws Exception {
		Signature v = Signature.getInstance(algorithm);
		v.initVerify(publicKey);
		if (pss != null) {
			v.setParameter(pss);
		}
		v.update(data);
		AWSSignatureV4Test.assertTrue(algorithm + ": firma verificata con la chiave pubblica", v.verify(signature));
	}

	/** Azione di un caso negativo. */
	@FunctionalInterface
	public interface Action {
		void run() throws Exception;
	}

	/** L'azione deve fallire con un'eccezione del tipo indicato, il cui messaggio contiene il testo atteso. */
	public static void expect(String label, Class<? extends Exception> type, String expected, Action action) throws UtilsException {
		Exception failure = null;
		try {
			action.run();
		} catch (Exception e) {
			failure = e;
		}
		if (failure == null) {
			throw new UtilsException(label + ": exception " + type.getSimpleName() + " expected");
		}
		AWSSignatureV4Test.assertTrue(label + ": " + failure, type.isInstance(failure) && failure.getMessage() != null && failure.getMessage().contains(expected));
	}

	static KeyPair rsa() throws Exception {
		KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
		g.initialize(2048);
		return g.generateKeyPair();
	}

	static KeyPair ec() throws Exception {
		return ec("secp256r1");
	}

	static KeyPair ec(String curve) throws Exception {
		KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
		g.initialize(new ECGenParameterSpec(curve));
		return g.generateKeyPair();
	}

	/** Certificato emesso da una CA (per le catene). */
	static X509Certificate issued(PublicKey subjectKey, String cn, PrivateKey caKey, X509Certificate caCert) throws Exception {
		long now = DateManager.getTimeMillis();
		X500Name issuer = X500Name.getInstance(caCert.getSubjectX500Principal().getEncoded());
		JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(issuer, BigInteger.valueOf(now).add(BigInteger.valueOf(cn.hashCode() & 0xffff)),
				toDate(now - 60_000L), toDate(now + 86_400_000L), new X500Name("CN=" + cn + ",O=GovWay Test"), subjectKey);
		return new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder(SHA256_WITH_RSA).build(caKey)));
	}

	static X509Certificate selfSigned(KeyPair kp, String cn, String algorithm) throws Exception {
		long now = DateManager.getTimeMillis();
		X500Name name = new X500Name("CN=" + cn + ",O=GovWay Test");
		JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now), toDate(now - 60_000L), toDate(now + 86_400_000L),
				name, kp.getPublic());
		return new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder(algorithm).build(kp.getPrivate())));
	}

	/** Istante per le API che richiedono java.util.Date (BouncyCastle). */
	private static java.util.Date toDate(long millis) {
		return DateUtils.convertToDateViaInstant(LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC), ZoneOffset.UTC);
	}

	static void writePem(File f, X509Certificate cert) throws Exception {
		Files.writeString(f.toPath(), CertificateUtils.toPEM(cert), StandardCharsets.US_ASCII);
	}

	/** KeyManager che usa sempre l'alias indicato, come la configurazione dei connettori di GovWay. */
	private static final class ForcedAliasKeyManager extends X509ExtendedKeyManager {
		private final X509KeyManager delegate;
		private final String alias;

		ForcedAliasKeyManager(X509KeyManager delegate, String alias) {
			this.delegate = delegate;
			this.alias = alias;
		}
		@Override
		public String chooseClientAlias(String[] keyType, Principal[] issuers, Socket socket) {
			return this.alias;
		}
		@Override
		public String chooseEngineClientAlias(String[] keyType, Principal[] issuers, SSLEngine engine) {
			return this.alias;
		}
		@Override
		public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) {
			return null;
		}
		@Override
		public String[] getClientAliases(String keyType, Principal[] issuers) {
			return new String[] { this.alias };
		}
		@Override
		public String[] getServerAliases(String keyType, Principal[] issuers) {
			return new String[0];
		}
		@Override
		public X509Certificate[] getCertificateChain(String a) {
			return this.delegate.getCertificateChain(a);
		}
		@Override
		public PrivateKey getPrivateKey(String a) {
			return this.delegate.getPrivateKey(a);
		}
	}

}
