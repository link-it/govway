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
package org.openspcoop2.utils.certificate.byok.test;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.byok.BYOKConfig;
import org.openspcoop2.utils.certificate.byok.BYOKCostanti;
import org.openspcoop2.utils.certificate.byok.BYOKInstance;
import org.openspcoop2.utils.certificate.byok.BYOKRemoteUtils;
import org.openspcoop2.utils.certificate.byok.BYOKRequestParams;
import org.openspcoop2.utils.security.auth.HttpAuthenticationConfig;
import org.openspcoop2.utils.security.auth.HttpAuthenticationCostanti;
import org.openspcoop2.utils.security.auth.HttpAuthenticationType;
import org.openspcoop2.utils.security.auth.HttpTokenSourceType;
import org.openspcoop2.utils.security.aws.AWSCostanti;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.openspcoop2.utils.security.aws.AWSSecretMasker;
import org.openspcoop2.utils.security.aws.AWSSignatureV4;
import org.openspcoop2.utils.security.aws.test.AWSMockServer;
import org.openspcoop2.utils.security.aws.test.AWSTestRunner;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.slf4j.Logger;

/**
 * BYOK remoto con autenticazione 'http.auth': AWS KMS con firma AWS Signature V4, bearer e header con token. KMS è simulato da {@link AWSMockServer},
 * che verifica la firma ricevuta e lega il ciphertext all'EncryptionContext come il servizio reale.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKAwsKmsTest {

	private static final String STATO_HTTP = "stato HTTP";
	private static final String TIPO_ERRORE_KMS = "tipo d'errore KMS nel dettaglio: ";
	private static final String INVALID_SIGNATURE = "InvalidSignatureException";
	private static final String KMS_INTERNAL = "KMSInternalException";
	private static final String INTERNAL_ERROR_MSG = "An internal error occurred";
	private static final String HTTP_400 = "400";
	private static final String POLICY_AWS_BAD = "aws-bad";
	private static final String MODE_UNWRAP = "unwrap";
	private static final String CREDENTIALS_SOURCE = "credentials.source";
	private static final String POLICY_BEARER = "byok-bearer";
	private static final String POLICY_AWS_WRAP = "aws-kms-wrap";

	private static final Logger LOG = LoggerWrapperFactory.getLogger(BYOKAwsKmsTest.class);

	private static final String AK = "AKIDEXAMPLE";
	private static final String SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
	private static final String ST = "IQoJb3JpZ2luX2VjEXAMPLEbyokSessionToken0123456789";
	private static final String SESSION_TOKEN_PROPERTY = "credentials.sessionToken";
	private static final String KEY_ID = "alias/govway-test-byok";
	private static final String ENTE = "ente";
	private static final String ENTE_VALORE = "comune-x";
	private static final String USO_VALORE = "pdnd-interop";
	private static final String USO = "uso";
	private static final String INPUT_SK = "awsSecretAccessKey";
	private static final String AUTH = BYOKCostanti.PROPERTY_SUFFIX_HTTP_AUTH;
	private static final String AWS = AUTH + "." + HttpAuthenticationType.AWS_SIGV4.getValue() + ".";
	private static final String BEARER = AUTH + "." + HttpAuthenticationType.BEARER.getValue() + ".";
	private static final String HEADER = AUTH + "." + HttpAuthenticationType.HEADER.getValue() + ".";
	private static final byte[] PLAINTEXT = "-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBgkqhkiG9w0BAQEFAASC\n-----END PRIVATE KEY-----\n"
			.getBytes(StandardCharsets.UTF_8);

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("BYOKAwsKmsTest", "BYOK remoto verso AWS KMS con firma SigV4 (KMS simulato in locale)");
		r.run("testWrapUnwrap", "wrap con kms:Encrypt e unwrap con kms:Decrypt, encryption context dai parametri; firma verificata dal mock",
				BYOKAwsKmsTest::testWrapUnwrap);
		r.run("testWrongContext", "unwrap con un context diverso: InvalidCiphertextException e requestId nel dettaglio d'errore",
				BYOKAwsKmsTest::testWrongContext);
		r.run("testPlaintextTooLarge", "wrap oltre 4096 byte: KMS risponde ValidationException (serve la cifratura envelope)",
				BYOKAwsKmsTest::testPlaintextTooLarge);
		r.run("testWrongSignatureSessionTokenMasked", "firma errata con session token: il token riportato da KMS nel messaggio è mascherato nel dettaglio d'errore",
				BYOKAwsKmsTest::testWrongSignatureSessionTokenMasked);
		r.run("testRetryTransientErrors", "nuovo tentativo singolo con nuova firma su KMSInternalException, ThrottlingException, firma non riconosciuta e DependencyTimeoutException",
				BYOKAwsKmsTest::testRetryTransientErrors);
		r.run("testRetryOnlyOnce", "due errori transitori consecutivi: un solo nuovo tentativo, al chiamante il secondo errore",
				BYOKAwsKmsTest::testRetryOnlyOnce);
		r.run("testNoRetry", "nessun nuovo tentativo su AccessDenied, chiave disabilitata o inesistente, firma scaduta, con la configurazione di default e con http.retry=false",
				BYOKAwsKmsTest::testNoRetry);
		r.run("testWrongCredentials", "firma con credenziali diverse da quelle attese: KMS risponde InvalidSignatureException",
				BYOKAwsKmsTest::testWrongCredentials);
		r.run("testSignatureAtSend", "firma calcolata all'invio: fuori dalla chiave di cache, un solo Authorization a ogni nuovo invio",
				BYOKAwsKmsTest::testSignatureAtSend);
		r.run("testCredentialsFromParameters", "secret access key indicata con una variabile ${kms:...} risolta dai parametri",
				BYOKAwsKmsTest::testCredentialsFromParameters);
		r.run("testBearerFromFile", "bearer con token da file: letto a ogni invio (rotazione senza nuova istanza), fuori dalla chiave di cache",
				BYOKAwsKmsTest::testBearerFromFile);
		r.run("testHeaderStatic", "header X-Vault-Token con token statico risolto da ${kms:...}",
				BYOKAwsKmsTest::testHeaderStatic);
		r.run("testInvalidConfiguration", "configurazioni 'http.auth' errate: regione o servizio mancanti, http.username insieme a http.auth, sorgente o tipo sconosciuti",
				BYOKAwsKmsTest::testInvalidConfiguration);
		r.run("testCredentialsInstanceProfile", "sorgente instanceProfile: endpoint, ruolo configurato o letto da IMDS, TTL del token; ruolo inesistente rifiutato",
				BYOKAwsKmsTest::testCredentialsInstanceProfile);
		r.run("testCredentialsInstanceProfileTimeouts", "sorgente instanceProfile: connectTimeout e readTimeout applicati alle chiamate a IMDS",
				BYOKAwsKmsTest::testCredentialsInstanceProfileTimeouts);
		r.run("testCredentialsAssumeRole", "AssumeRole: roleArn, sessionName, durationSeconds, externalId, region e stsEndpoint inviati a STS; KMS firmato con le credenziali emesse",
				BYOKAwsKmsTest::testCredentialsAssumeRole);
		r.run("testCredentialsRetry", "credentials.retry: nuovo tentativo su errore transitorio di IMDS e STS con true (default), nessun tentativo con false",
				BYOKAwsKmsTest::testCredentialsRetry);
		r.run("testCredentialsEnvironmentSources", "sorgenti env, container e default senza variabili nell'ambiente: errori espliciti, default che ripiega sull'instance profile",
				BYOKAwsKmsTest::testCredentialsEnvironmentSources);
		r.end();
	}

	/** Wrap e unwrap di un PEM: il ciphertext prodotto dal wrap torna in chiaro solo con lo stesso context. */
	public static void testWrapUnwrap() throws Exception {
		try (AWSMockServer mock = newMock()) {
			byte[] wrapped = execute(wrapConfig(mock, null), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
			assertEquals("firma della Encrypt", "ok", mock.getLastKmsSignatureCheck());
			byte[] unwrapped = execute(unwrapConfig(mock, null), inputs(ENTE_VALORE, USO_VALORE), wrapped);
			assertEquals("firma della Decrypt", "ok", mock.getLastKmsSignatureCheck());
			assertTrue("plaintext ripristinato", Arrays.equals(PLAINTEXT, unwrapped));
		}
	}

	/** KMS rifiuta la decifratura con un context diverso; il dettaglio riporta tipo d'errore e requestId. */
	public static void testWrongContext() throws Exception {
		try (AWSMockServer mock = newMock()) {
			byte[] wrapped = execute(wrapConfig(mock, null), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
			BYOKInstance unwrap = BYOKInstance.newInstance(LOG, params(unwrapConfig(mock, null), inputs("comune-y", USO_VALORE)), wrapped);
			HttpResponse res = BYOKRemoteUtils.invoke(unwrap);
			assertEquals(STATO_HTTP, 400, res.getResultHTTPOperation());
			String detail = BYOKRemoteUtils.getErrorDetail(res);
			assertTrue(TIPO_ERRORE_KMS + detail, detail.startsWith("InvalidCiphertextException"));
			assertTrue("requestId nel dettaglio: " + detail, detail.contains(AWSMockServer.KMS_REQUEST_ID));
		}
	}

	/** kms:Encrypt accetta al massimo 4096 byte: oltre, l'errore di KMS arriva leggibile nel dettaglio. */
	public static void testPlaintextTooLarge() throws Exception {
		try (AWSMockServer mock = newMock()) {
			byte[] large = new byte[AWSMockServer.KMS_MAX_PLAINTEXT_BYTES + 1];
			Arrays.fill(large, (byte) 'a');
			BYOKInstance wrap = BYOKInstance.newInstance(LOG, params(wrapConfig(mock, null), inputs(ENTE_VALORE, USO_VALORE)), large);
			HttpResponse res = BYOKRemoteUtils.invoke(wrap);
			assertEquals(STATO_HTTP, 400, res.getResultHTTPOperation());
			String detail = BYOKRemoteUtils.getErrorDetail(res);
			assertTrue("ValidationException nel dettaglio: " + detail, detail.startsWith("ValidationException"));
			assertTrue("4096 byte esattamente accettati", execute(wrapConfig(mock, null), inputs(ENTE_VALORE, USO_VALORE),
					Arrays.copyOf(large, AWSMockServer.KMS_MAX_PLAINTEXT_BYTES)).length > 0);
		}
	}

	/** Controllo del mock: con credenziali diverse la firma non è valida e KMS la rifiuta. */
	public static void testWrongCredentials() throws Exception {
		try (AWSMockServer mock = newMock()) {
			mock.setKmsCallerCredentials(new AWSCredentials(AK, "otherSecretAccessKeyExample0123456789abc"));
			BYOKInstance wrap = BYOKInstance.newInstance(LOG, params(wrapConfig(mock, null), inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
			HttpResponse res = BYOKRemoteUtils.invoke(wrap);
			assertEquals(STATO_HTTP, 400, res.getResultHTTPOperation());
			String detail = BYOKRemoteUtils.getErrorDetail(res);
			assertTrue(TIPO_ERRORE_KMS + detail, detail.startsWith(INVALID_SIGNATURE));
		}
	}

	/**
	 * Firma errata con credenziali temporanee: come AWS, il mock riporta nel messaggio la canonical request con il
	 * session token, che nel dettaglio d'errore (diagnostici e log) deve comparire solo mascherato.
	 */
	public static void testWrongSignatureSessionTokenMasked() throws Exception {
		try (AWSMockServer mock = newMock()) {
			mock.setKmsCallerCredentials(new AWSCredentials(AK, "otherSecretAccessKeyExample0123456789abc", ST, null, "test"));
			BYOKInstance wrap = BYOKInstance.newInstance(LOG, params(wrapConfig(mock, null, ST), inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
			HttpResponse res = BYOKRemoteUtils.invoke(wrap);
			assertEquals(STATO_HTTP, 400, res.getResultHTTPOperation());
			assertTrue("il mock riporta il session token come AWS", new String(res.getContent()).contains(ST));
			String detail = BYOKRemoteUtils.getErrorDetail(res);
			assertTrue(TIPO_ERRORE_KMS + detail, detail.startsWith(INVALID_SIGNATURE));
			assertTrue("session token assente dal dettaglio: " + detail, !detail.contains(ST));
			assertTrue("segnaposto evidente nel dettaglio: " + detail,
					detail.contains("x-amz-security-token:" + AWSSecretMasker.SESSION_TOKEN_MASKED));
		}
	}

	/**
	 * Nuovo tentativo singolo, con una nuova firma, sugli errori transitori di KMS (errore interno, limitazione del
	 * traffico, firma non riconosciuta): il chiamante ottiene la risposta corretta e KMS riceve due richieste.
	 */
	public static void testRetryTransientErrors() throws Exception {
		String[][] errori = {
				{ "500", KMS_INTERNAL, INTERNAL_ERROR_MSG },
				{ HTTP_400, "ThrottlingException", "Rate exceeded" },
				{ HTTP_400, INVALID_SIGNATURE, "The request signature we calculated does not match the signature you provided." },
				{ "503", "DependencyTimeoutException", "The system timed out while trying to fulfill the request" } };
		try (AWSMockServer mock = newMock()) {
			int attese = 0;
			for (String[] e : errori) {
				mock.failNextKms(1, Integer.parseInt(e[0]), e[1], e[2]);
				byte[] wrapped = execute(wrapConfigWith(mock, fastRetry()), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
				attese += 2;
				assertTrue(e[1] + ": wrap riuscito al secondo tentativo", wrapped.length > 0);
				assertEquals(e[1] + ": due richieste a KMS", attese, mock.getKmsRequests());
				assertEquals(e[1] + ": firma del secondo tentativo verificata", "ok", mock.getLastKmsSignatureCheck());
				assertEquals(e[1] + ": un solo Authorization nel secondo tentativo", 1, mock.getLastKmsAuthorizationHeaders());
			}
		}
	}

	/** Un solo nuovo tentativo: con due errori consecutivi il chiamante riceve il secondo errore. */
	public static void testRetryOnlyOnce() throws Exception {
		try (AWSMockServer mock = newMock()) {
			mock.failNextKms(2, 500, KMS_INTERNAL, INTERNAL_ERROR_MSG);
			BYOKInstance wrap = BYOKInstance.newInstance(LOG, params(wrapConfigWith(mock, fastRetry()), inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
			HttpResponse res = BYOKRemoteUtils.invoke(wrap, LOG);
			assertEquals("stato HTTP del secondo errore", 500, res.getResultHTTPOperation());
			assertTrue("dettaglio d'errore", BYOKRemoteUtils.getErrorDetail(res).startsWith(KMS_INTERNAL));
			assertEquals("due richieste a KMS", 2, mock.getKmsRequests());
		}
	}

	/**
	 * Nessun nuovo tentativo sugli errori della richiesta (permessi, chiave disabilitata, context errato), sulla firma
	 * scaduta per l'orologio sfasato e con 'http.retry=false'.
	 */
	public static void testNoRetry() throws Exception {
		String[][] errori = {
				{ HTTP_400, "AccessDeniedException", "User is not authorized to perform: kms:Encrypt" },
				{ HTTP_400, "DisabledException", "key is disabled" },
				{ HTTP_400, "NotFoundException", "Alias is not found" },
				{ HTTP_400, INVALID_SIGNATURE, "Signature expired: 20261209T073716Z is now earlier than 20261209T075216Z" } };
		try (AWSMockServer mock = newMock()) {
			int attese = 0;
			for (String[] e : errori) {
				mock.failNextKms(1, Integer.parseInt(e[0]), e[1], e[2]);
				BYOKInstance wrap = BYOKInstance.newInstance(LOG, params(wrapConfigWith(mock, fastRetry()), inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
				HttpResponse res = BYOKRemoteUtils.invoke(wrap, LOG);
				attese++;
				assertEquals(e[1] + ": errore restituito", Integer.parseInt(e[0]), res.getResultHTTPOperation());
				assertEquals(e[1] + ": una sola richiesta a KMS", attese, mock.getKmsRequests());
			}
			// default: nuovo tentativo disabilitato
			mock.failNextKms(1, 500, KMS_INTERNAL, INTERNAL_ERROR_MSG);
			BYOKInstance wrap = BYOKInstance.newInstance(LOG, params(wrapConfigWith(mock, new Properties()), inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
			assertEquals("default: errore restituito", 500, BYOKRemoteUtils.invoke(wrap, LOG).getResultHTTPOperation());
			assertEquals("default: una sola richiesta a KMS", attese + 1, mock.getKmsRequests());
			Properties disattivo = new Properties();
			disattivo.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RETRY, "false");
			mock.failNextKms(1, 500, KMS_INTERNAL, INTERNAL_ERROR_MSG);
			wrap = BYOKInstance.newInstance(LOG, params(wrapConfigWith(mock, disattivo), inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
			assertEquals("http.retry=false: errore restituito", 500, BYOKRemoteUtils.invoke(wrap, LOG).getResultHTTPOperation());
			assertEquals("http.retry=false: una sola richiesta a KMS", attese + 2, mock.getKmsRequests());

			checkNegativeWaitRejected(mock);
		}
	}

	private static void checkNegativeWaitRejected(AWSMockServer mock) throws Exception {
		Properties negativo = new Properties();
		negativo.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RETRY_WAIT_MS, "-1");
		try {
			wrapConfigWith(mock, negativo);
			throw new UtilsException("attesa negativa accettata");
		} catch (UtilsException e) {
			assertTrue("attesa negativa rifiutata: " + e.getMessage(), e.getMessage().contains("must be >= 0"));
		}
	}

	/** Nuovo tentativo abilitato (default disabilitato) con attese brevi (default 100 ms, 500 ms per la limitazione del traffico). */
	private static Properties fastRetry() {
		Properties p = new Properties();
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RETRY, "true");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RETRY_WAIT_MS, "10");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RETRY_THROTTLING_WAIT_MS, "20");
		return p;
	}

	/**
	 * La chiave di cache dipende solo dalla richiesta configurata, non dalla firma; un secondo invio della stessa
	 * istanza sostituisce gli header SigV4 invece di accodarli.
	 */
	public static void testSignatureAtSend() throws Exception {
		try (AWSMockServer mock = newMock()) {
			BYOKConfig config = wrapConfig(mock, null);
			BYOKInstance a = BYOKInstance.newInstance(LOG, params(config, inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
			BYOKInstance b = BYOKInstance.newInstance(LOG, params(config, inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
			String keyCache = a.getKeyCache();
			assertEquals("stessa chiave di cache per la stessa richiesta", keyCache, b.getKeyCache());
			assertTrue("nessun header di firma nella chiave di cache", !keyCache.contains(AWSSignatureV4.HEADER_AUTHORIZATION)
					&& !keyCache.contains(AWSSignatureV4.HEADER_X_AMZ_DATE));
			assertTrue("richiesta non ancora firmata", a.getHttpRequest().getHeaderFirstValue(AWSSignatureV4.HEADER_AUTHORIZATION) == null);

			assertEquals("primo invio", 200, BYOKRemoteUtils.invoke(a).getResultHTTPOperation());
			assertEquals("primo invio: un solo Authorization", 1, mock.getLastKmsAuthorizationHeaders());
			assertEquals("secondo invio", 200, BYOKRemoteUtils.invoke(a).getResultHTTPOperation());
			assertEquals("secondo invio: firma verificata", "ok", mock.getLastKmsSignatureCheck());
			assertEquals("secondo invio: un solo Authorization", 1, mock.getLastKmsAuthorizationHeaders());
			assertEquals("chiave di cache invariata dopo l'invio", keyCache, a.getKeyCache());
		}
	}

	/** Le credenziali statiche accettano le variabili del BYOK, come gli altri parametri. */
	public static void testCredentialsFromParameters() throws Exception {
		try (AWSMockServer mock = newMock()) {
			Map<String, String> in = inputs(ENTE_VALORE, "pdnd-service");
			in.put(INPUT_SK, SK);
			String secretFromInput = "${kms:" + INPUT_SK + "}";
			byte[] wrapped = execute(wrapConfig(mock, secretFromInput), in, PLAINTEXT);
			assertEquals("firma con la secret risolta", "ok", mock.getLastKmsSignatureCheck());
			assertTrue("roundtrip", Arrays.equals(PLAINTEXT, execute(unwrapConfig(mock, secretFromInput), in, wrapped)));
		}
	}

	/** Errori di configurazione rilevati alla lettura di 'http.aws.*'. */
	public static void testInvalidConfiguration() throws Exception {
		Properties base = kmsProperties(POLICY_AWS_BAD, MODE_UNWRAP, "http://127.0.0.1:1/kms/", "Decrypt", "{}");
		base.setProperty(AUTH, HttpAuthenticationType.AWS_SIGV4.getValue());
		base.setProperty(AWS + CREDENTIALS_SOURCE, "static");
		base.setProperty(AWS + "credentials.accessKeyId", AK);
		base.setProperty(AWS + "credentials.secretAccessKey", SK);
		expectConfigError("regione mancante", base, "'" + AWS + HttpAuthenticationCostanti.PROPERTY_AWS_REGION + "' undefined");

		base.setProperty(AWS + HttpAuthenticationCostanti.PROPERTY_AWS_REGION, AWSMockServer.STS_REGION);
		expectConfigError("servizio mancante", base, "'" + AWS + HttpAuthenticationCostanti.PROPERTY_AWS_SERVICE + "' undefined");

		base.setProperty(AWS + HttpAuthenticationCostanti.PROPERTY_AWS_SERVICE, "kms");
		Properties basic = copy(base);
		basic.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_USERNAME, "user");
		expectConfigError("http.username insieme a http.auth", basic, "not allowed with");

		Properties unknown = copy(base);
		unknown.setProperty(AWS + CREDENTIALS_SOURCE, "file");
		expectConfigError("sorgente sconosciuta", unknown, "unknown value 'file'");

		Properties unknownType = copy(base);
		unknownType.setProperty(AUTH, "kerberos");
		expectConfigError("tipo sconosciuto", unknownType, "unknown authentication type 'kerberos'");

		HttpAuthenticationConfig auth = new TestBYOKConfig(POLICY_AWS_BAD, base).getRemoteConfig().getHttpAuthentication();
		assertEquals("configurazione completa valida", HttpAuthenticationType.AWS_SIGV4, auth.getType());
	}

	/**
	 * Autenticazione bearer con token da file: il token è letto all'invio (un file che ruota non richiede una nuova
	 * istanza) e non entra nella chiave di cache.
	 */
	public static void testBearerFromFile() throws Exception {
		Path tokenFile = Files.createTempFile(POLICY_BEARER, ".token");
		try (AWSMockServer mock = newMock()) {
			Files.write(tokenFile, "token-1\n".getBytes(StandardCharsets.UTF_8));
			Properties p = echoProperties(mock, POLICY_BEARER);
			p.setProperty(AUTH, HttpAuthenticationType.BEARER.getValue());
			p.setProperty(BEARER + HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, HttpTokenSourceType.FILE.getValue());
			p.setProperty(BEARER + HttpAuthenticationCostanti.PROPERTY_TOKEN_FILE_PATH, tokenFile.toString());
			BYOKInstance instance = BYOKInstance.newInstance(LOG, params(new TestBYOKConfig(POLICY_BEARER, p), inputs(ENTE_VALORE, USO_VALORE)), PLAINTEXT);
			assertEquals("primo token", "Bearer token-1", new String(send(instance), StandardCharsets.UTF_8));
			Files.write(tokenFile, "token-2".getBytes(StandardCharsets.UTF_8));
			assertEquals("token ruotato, stessa istanza", "Bearer token-2", new String(send(instance), StandardCharsets.UTF_8));
			assertTrue("token fuori dalla chiave di cache", !instance.getKeyCache().contains("token-"));
		} finally {
			Files.deleteIfExists(tokenFile);
		}
	}

	/** Autenticazione con un header a scelta (es. X-Vault-Token) e token statico risolto dai parametri. */
	public static void testHeaderStatic() throws Exception {
		try (AWSMockServer mock = newMock()) {
			Properties p = echoProperties(mock, "byok-header");
			p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH, "$.vaultToken");
			p.setProperty(AUTH, HttpAuthenticationType.HEADER.getValue());
			p.setProperty(HEADER + HttpAuthenticationCostanti.PROPERTY_HEADER_NAME, AWSMockServer.ECHO_HEADER_VAULT_TOKEN);
			p.setProperty(HEADER + HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, HttpTokenSourceType.STATIC.getValue());
			p.setProperty(HEADER + HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE, "${kms:" + INPUT_SK + "}");
			Map<String, String> in = inputs(ENTE_VALORE, USO_VALORE);
			in.put(INPUT_SK, "hvs.vault-token-example");
			BYOKInstance instance = BYOKInstance.newInstance(LOG, params(new TestBYOKConfig("byok-header", p), in), PLAINTEXT);
			assertEquals("token nell'header", "hvs.vault-token-example", new String(send(instance), StandardCharsets.UTF_8));
		}
	}


	/* === Sorgenti delle credenziali (http.auth.aws-sigv4.credentials.*) === */

	private static final String SOURCE_INSTANCE_PROFILE = "instanceProfile";
	private static final String IMDS_ENDPOINT = "credentials.instanceProfile.endpoint";
	private static final String IMDS_ROLE = "credentials.instanceProfile.role";
	private static final String ASSUME_ROLE_ARN = "credentials.assumeRole.roleArn";
	private static final String ASSUME_ROLE_STS_ENDPOINT = "credentials.assumeRole.stsEndpoint";
	private static final String CREDENTIALS_RETRY = "credentials.retry";
	private static final String IMDS_ACCESS_KEY_ID = "ASIABYOKIMDSEXAMPLE1";
	private static final String ROLE_ARN = "arn:aws:iam::123456789012:role/govway-byok";

	/** Instance profile: credenziali lette da IMDS e usate per firmare la richiesta a KMS. */
	public static void testCredentialsInstanceProfile() throws Exception {
		try (AWSMockServer mock = newMock()) {
			mock.setKmsAcceptKnownCredentials(true);
			mock.setImdsAccessKeyId(IMDS_ACCESS_KEY_ID);
			// ruolo letto da IMDS e TTL del token di default
			execute(wrapConfigCredentials(mock, instanceProfile(mock)), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
			assertEquals("KMS firmato con le credenziali dell'instance profile", IMDS_ACCESS_KEY_ID, mock.getLastKmsAccessKeyId());
			assertEquals("ruolo letto da IMDS", 1, mock.getImdsRoleRequests());
			assertEquals("TTL di default del token IMDS", String.valueOf(AWSCostanti.IMDS_TOKEN_TTL_SECONDS_DEFAULT), mock.getLastImdsTokenTtl());

			// ruolo e TTL configurati
			AWSCredentialsProviderFactory.reset();
			Properties configurato = instanceProfile(mock);
			configurato.setProperty(IMDS_ROLE, AWSMockServer.ROLE);
			configurato.setProperty("credentials.instanceProfile.tokenTtlSeconds", "120");
			execute(wrapConfigCredentials(mock, configurato), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
			assertEquals("ruolo configurato: nessuna nuova lettura del ruolo", 1, mock.getImdsRoleRequests());
			assertEquals("TTL configurato del token IMDS", "120", mock.getLastImdsTokenTtl());
			assertEquals("firma con il ruolo configurato", IMDS_ACCESS_KEY_ID, mock.getLastKmsAccessKeyId());

			// ruolo inesistente
			Properties inesistente = instanceProfile(mock);
			inesistente.setProperty(IMDS_ROLE, "ruolo-inesistente");
			expectCredentialsError("ruolo inesistente", mock, inesistente, "not found in instance metadata");
		}
	}

	/** Timeout verso IMDS: un endpoint che non accetta connessioni e una risposta lenta terminano entro il timeout configurato. */
	public static void testCredentialsInstanceProfileTimeouts() throws Exception {
		InetAddress loopback = InetAddress.getLoopbackAddress();
		try (AWSMockServer mock = newMock();
				ServerSocket piena = new ServerSocket(0, 1, loopback);
				Socket s1 = new Socket(loopback, piena.getLocalPort());
				Socket s2 = new Socket(loopback, piena.getLocalPort())) {
			// coda di accettazione piena: la connessione resta in attesa fino al connectTimeout (default 1000 ms)
			Properties connect = instanceProfile(mock);
			connect.setProperty(IMDS_ENDPOINT, "http://127.0.0.1:" + piena.getLocalPort());
			connect.setProperty("credentials.instanceProfile.connectTimeout", "200");
			long start = System.currentTimeMillis();
			expectCredentialsError("connectTimeout", mock, connect, "");
			long elapsed = System.currentTimeMillis() - start;
			assertTrue("connectTimeout di 200 ms applicato (" + elapsed + " ms)", elapsed >= 150 && elapsed < AWSCostanti.IMDS_CONNECT_TIMEOUT_MS_DEFAULT - 100);

			// risposta di IMDS più lenta del readTimeout (default 2000 ms)
			mock.setImdsDelayMillis(1500);
			Properties read = instanceProfile(mock);
			read.setProperty("credentials.instanceProfile.readTimeout", "300");
			start = System.currentTimeMillis();
			expectCredentialsError("readTimeout", mock, read, "");
			elapsed = System.currentTimeMillis() - start;
			assertTrue("readTimeout di 300 ms applicato (" + elapsed + " ms)", elapsed >= 250 && elapsed < 1200);
			mock.setImdsDelayMillis(0);
		}
	}

	/** AssumeRole sopra credenziali statiche: tutti i parametri arrivano a STS e KMS è firmato con le credenziali emesse. */
	public static void testCredentialsAssumeRole() throws Exception {
		try (AWSMockServer mock = newMock()) {
			mock.setKmsAcceptKnownCredentials(true);
			mock.setStsCallerCredentials(new AWSCredentials(AK, SK));
			Properties p = assumeRole(mock);
			p.setProperty("credentials.assumeRole.sessionName", "govway-byok-test");
			p.setProperty("credentials.assumeRole.durationSeconds", "1800");
			p.setProperty("credentials.assumeRole.externalId", "ext-byok-123");
			p.setProperty("credentials.assumeRole.region", "eu-south-1");
			execute(wrapConfigCredentials(mock, p), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
			String body = URLDecoder.decode(mock.getLastStsBody(), StandardCharsets.UTF_8);
			assertTrue("RoleArn: " + body, body.contains("RoleArn=" + ROLE_ARN));
			assertTrue("RoleSessionName: " + body, body.contains("RoleSessionName=govway-byok-test"));
			assertTrue("DurationSeconds: " + body, body.contains("DurationSeconds=1800"));
			assertTrue("ExternalId: " + body, body.contains("ExternalId=ext-byok-123"));
			assertTrue("regione STS nello scope della firma: " + mock.getLastStsAuthorization(), mock.getLastStsAuthorization().contains("/eu-south-1/sts/"));
			assertEquals("firma STS verificata", "ok", mock.getLastStsSignatureCheck());
			assertEquals("KMS firmato con le credenziali emesse da STS", AWSMockServer.STS_ISSUED_ACCESS_KEY_ID, mock.getLastKmsAccessKeyId());
		}
	}

	/** credentials.retry: un solo nuovo tentativo sugli errori transitori di IMDS e STS, disattivabile. */
	public static void testCredentialsRetry() throws Exception {
		try (AWSMockServer mock = newMock()) {
			mock.setKmsAcceptKnownCredentials(true);
			mock.setImdsAccessKeyId(IMDS_ACCESS_KEY_ID);
			mock.failNextImds(1, 500);
			execute(wrapConfigCredentials(mock, instanceProfile(mock)), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
			assertEquals("IMDS: errore iniettato consumato dal nuovo tentativo (default true)", 0, mock.getImdsInjectedFailuresRemaining());
			assertEquals("IMDS: firma con le credenziali lette al secondo tentativo", IMDS_ACCESS_KEY_ID, mock.getLastKmsAccessKeyId());

			mock.failNextImds(1, 500);
			Properties noRetry = instanceProfile(mock);
			noRetry.setProperty(CREDENTIALS_RETRY, "false");
			expectCredentialsError("IMDS con credentials.retry=false", mock, noRetry, "500");

			mock.setStsCallerCredentials(new AWSCredentials(AK, SK));
			AWSCredentialsProviderFactory.reset();
			mock.failNextSts(1, 503, "ServiceUnavailable", "Service unavailable");
			Properties stsRetry = assumeRole(mock);
			stsRetry.setProperty(CREDENTIALS_RETRY, "true");
			execute(wrapConfigCredentials(mock, stsRetry), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
			assertEquals("STS: errore iniettato consumato dal nuovo tentativo", 0, mock.getStsInjectedFailuresRemaining());
			assertEquals("STS: firma con le credenziali emesse al secondo tentativo", AWSMockServer.STS_ISSUED_ACCESS_KEY_ID, mock.getLastKmsAccessKeyId());

			mock.failNextSts(1, 503, "ServiceUnavailable", "Service unavailable");
			Properties stsNoRetry = assumeRole(mock);
			stsNoRetry.setProperty(CREDENTIALS_RETRY, "false");
			expectCredentialsError("STS con credentials.retry=false", mock, stsNoRetry, "ServiceUnavailable");
		}
	}

	/**
	 * Sorgenti che leggono l'ambiente del processo (variabili non impostabili dal test): senza variabili 'env' e 'container'
	 * danno un errore esplicito e 'default' ripiega sull'instance profile. Se l'ambiente di esecuzione definisce le
	 * variabili AWS la verifica non è significativa e viene saltata.
	 */
	public static void testCredentialsEnvironmentSources() throws Exception {
		if (System.getenv(AWSCostanti.ENV_ACCESS_KEY_ID) != null || System.getenv(AWSCostanti.ENV_CONTAINER_CREDENTIALS_RELATIVE_URI) != null
				|| System.getenv(AWSCostanti.ENV_CONTAINER_CREDENTIALS_FULL_URI) != null) {
			LOG.warn("testCredentialsEnvironmentSources saltato: variabili AWS presenti nell'ambiente di esecuzione");
			return;
		}
		try (AWSMockServer mock = newMock()) {
			mock.setKmsAcceptKnownCredentials(true);
			mock.setImdsAccessKeyId(IMDS_ACCESS_KEY_ID);
			Properties env = new Properties();
			env.setProperty(CREDENTIALS_SOURCE, "env");
			expectCredentialsError("env senza variabili", mock, env, AWSCostanti.ENV_ACCESS_KEY_ID);
			Properties container = new Properties();
			container.setProperty(CREDENTIALS_SOURCE, "container");
			expectCredentialsError("container senza variabili", mock, container, AWSCostanti.ENV_CONTAINER_CREDENTIALS_RELATIVE_URI);

			AWSCredentialsProviderFactory.reset();
			Properties def = new Properties();
			def.setProperty(CREDENTIALS_SOURCE, "default");
			def.setProperty(IMDS_ENDPOINT, mock.getUrl());
			execute(wrapConfigCredentials(mock, def), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
			assertEquals("default: ripiego sull'instance profile", IMDS_ACCESS_KEY_ID, mock.getLastKmsAccessKeyId());
		}
	}

	private static Properties instanceProfile(AWSMockServer mock) {
		Properties p = new Properties();
		p.setProperty(CREDENTIALS_SOURCE, SOURCE_INSTANCE_PROFILE);
		p.setProperty(IMDS_ENDPOINT, mock.getUrl());
		return p;
	}

	/** Credenziali statiche con AssumeRole verso lo STS simulato. */
	private static Properties assumeRole(AWSMockServer mock) {
		Properties p = new Properties();
		p.setProperty(CREDENTIALS_SOURCE, "static");
		p.setProperty("credentials.accessKeyId", AK);
		p.setProperty("credentials.secretAccessKey", SK);
		p.setProperty(ASSUME_ROLE_ARN, ROLE_ARN);
		p.setProperty(ASSUME_ROLE_STS_ENDPOINT, mock.getUrl() + AWSMockServer.STS_PATH);
		return p;
	}

	/** Wrap con autenticazione aws-sigv4 e le sole proprietà 'credentials.*' indicate (senza prefisso). */
	private static BYOKConfig wrapConfigCredentials(AWSMockServer mock, Properties credentials) throws UtilsException {
		String payload = "{\"KeyId\":\"" + KEY_ID + "\",\"Plaintext\":\"" + BYOKCostanti.VARIABILE_KMS_KEY_BASE64 + "\"," + contextJson() + "}";
		Properties p = kmsProperties(POLICY_AWS_WRAP, "wrap", mock.getUrl() + AWSMockServer.KMS_PATH, "Encrypt", payload);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH, "$.CiphertextBlob");
		p.setProperty(AUTH, HttpAuthenticationType.AWS_SIGV4.getValue());
		p.setProperty(AWS + HttpAuthenticationCostanti.PROPERTY_AWS_REGION, AWSMockServer.STS_REGION);
		p.setProperty(AWS + HttpAuthenticationCostanti.PROPERTY_AWS_SERVICE, "kms");
		for (String name : credentials.stringPropertyNames()) {
			p.setProperty(AWS + name, credentials.getProperty(name));
		}
		return new TestBYOKConfig(POLICY_AWS_WRAP, p);
	}

	/** La richiesta a KMS fallisce nell'ottenimento delle credenziali; la factory viene azzerata per non riusare provider precedenti. */
	private static void expectCredentialsError(String label, AWSMockServer mock, Properties credentials, String expectedFragment) throws UtilsException {
		AWSCredentialsProviderFactory.reset();
		try {
			execute(wrapConfigCredentials(mock, credentials), inputs(ENTE_VALORE, USO_VALORE), PLAINTEXT);
		} catch (Exception e) {
			StringBuilder msg = new StringBuilder();
			for (Throwable t = e; t != null; t = t.getCause()) {
				msg.append(t.getMessage()).append(" / ");
			}
			assertTrue(label + ": atteso '" + expectedFragment + "' in [" + msg + "]", msg.toString().contains(expectedFragment));
			return;
		}
		throw new UtilsException(label + ": attesa un'eccezione");
	}

	/* === Configurazioni BYOK verso il KMS simulato === */

	private static AWSMockServer newMock() throws Exception {
		AWSCredentialsProviderFactory.reset();
		AWSMockServer mock = new AWSMockServer();
		mock.setKmsCallerCredentials(new AWSCredentials(AK, SK));
		return mock;
	}

	/** Wrap: kms:Encrypt del valore in base64, risposta = CiphertextBlob (base64). */
	private static BYOKConfig wrapConfig(AWSMockServer mock, String secret) throws UtilsException {
		return wrapConfig(mock, secret, null);
	}
	/** Wrap con proprietà aggiuntive della policy (es. 'http.retry'). */
	private static BYOKConfig wrapConfigWith(AWSMockServer mock, Properties extra) throws UtilsException {
		String payload = "{\"KeyId\":\"" + KEY_ID + "\",\"Plaintext\":\"" + BYOKCostanti.VARIABILE_KMS_KEY_BASE64 + "\"," + contextJson() + "}";
		Properties p = kmsProperties(POLICY_AWS_WRAP, "wrap", mock.getUrl() + AWSMockServer.KMS_PATH, "Encrypt", payload);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH, "$.CiphertextBlob");
		setAws(p, null);
		p.putAll(extra);
		return new TestBYOKConfig(POLICY_AWS_WRAP, p);
	}

	private static BYOKConfig wrapConfig(AWSMockServer mock, String secret, String sessionToken) throws UtilsException {
		String payload = "{\"KeyId\":\"" + KEY_ID + "\",\"Plaintext\":\"" + BYOKCostanti.VARIABILE_KMS_KEY_BASE64 + "\"," + contextJson() + "}";
		Properties p = kmsProperties(POLICY_AWS_WRAP, "wrap", mock.getUrl() + AWSMockServer.KMS_PATH, "Encrypt", payload);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH, "$.CiphertextBlob");
		setAws(p, secret);
		if (sessionToken != null) {
			p.setProperty(AWS + SESSION_TOKEN_PROPERTY, sessionToken);
		}
		return new TestBYOKConfig(POLICY_AWS_WRAP, p);
	}

	/** Unwrap: kms:Decrypt del CiphertextBlob (base64), risposta = Plaintext decodificato. */
	private static BYOKConfig unwrapConfig(AWSMockServer mock, String secret) throws UtilsException {
		String payload = "{\"CiphertextBlob\":\"" + BYOKCostanti.VARIABILE_KMS_KEY + "\",\"KeyId\":\"" + KEY_ID + "\"," + contextJson() + "}";
		Properties p = kmsProperties("aws-kms-unwrap", MODE_UNWRAP, mock.getUrl() + AWSMockServer.KMS_PATH, "Decrypt", payload);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH, "$.Plaintext");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH_BASE64_ENCODED, "true");
		setAws(p, secret);
		return new TestBYOKConfig("aws-kms-unwrap", p);
	}

	private static String contextJson() {
		return "\"EncryptionContext\":{\"ente\":\"${kms:" + ENTE + "}\",\"uso\":\"${kms:" + USO + "}\"}";
	}

	private static Properties kmsProperties(String id, String mode, String endpoint, String operation, String payload) {
		Properties p = new Properties();
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_TYPE, id);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LABEL, id);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_MODE, mode);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_ENCRYPTION_MODE, "remote");
		addInput(p, "param1", ENTE);
		addInput(p, "param2", USO);
		addInput(p, "param3", INPUT_SK);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_ENDPOINT, endpoint);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_METHOD, "POST");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_HEADER + "Content-Type", "application/x-amz-json-1.1");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_HEADER + "X-Amz-Target", "TrentService." + operation);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_PAYLOAD_INLINE, payload);
		return p;
	}

	private static void addInput(Properties p, String id, String name) {
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_INPUT + id + BYOKCostanti.PROPERTY_SUFFIX_INPUT_NAME, name);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_INPUT + id + BYOKCostanti.PROPERTY_SUFFIX_INPUT_LABEL, name);
	}

	private static void setAws(Properties p, String secret) {
		p.setProperty(AUTH, HttpAuthenticationType.AWS_SIGV4.getValue());
		p.setProperty(AWS + HttpAuthenticationCostanti.PROPERTY_AWS_REGION, AWSMockServer.STS_REGION);
		p.setProperty(AWS + HttpAuthenticationCostanti.PROPERTY_AWS_SERVICE, "kms");
		p.setProperty(AWS + CREDENTIALS_SOURCE, "static");
		p.setProperty(AWS + "credentials.accessKeyId", AK);
		p.setProperty(AWS + "credentials.secretAccessKey", secret == null ? SK : secret);
	}

	/** Richiesta verso l'endpoint /echo del mock: la risposta è l'header Authorization ricevuto. */
	private static Properties echoProperties(AWSMockServer mock, String id) {
		Properties p = kmsProperties(id, MODE_UNWRAP, mock.getUrl() + AWSMockServer.ECHO_PATH, "Decrypt", "{}");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH, "$.authorization");
		return p;
	}

	private static byte[] send(BYOKInstance instance) throws UtilsException {
		HttpResponse res = BYOKRemoteUtils.invoke(instance);
		if (res.getResultHTTPOperation() != 200) {
			throw new UtilsException("HTTP " + res.getResultHTTPOperation());
		}
		return BYOKRemoteUtils.normalizeResponse(instance, res.getContent(), LOG);
	}

	private static Map<String, String> inputs(String ente, String uso) {
		Map<String, String> in = new HashMap<>();
		in.put(ENTE, ente);
		in.put(USO, uso);
		return in;
	}

	private static BYOKRequestParams params(BYOKConfig config, Map<String, String> inputMap) {
		BYOKRequestParams p = new BYOKRequestParams();
		p.setConfig(config);
		p.setInputMap(inputMap);
		p.setDynamicMap(new HashMap<>());
		p.setKeyIdentity(config.getId());
		return p;
	}

	/** Invia la richiesta e restituisce il contenuto normalizzato, come fa GovWay. */
	private static byte[] execute(BYOKConfig config, Map<String, String> inputMap, byte[] key) throws UtilsException {
		BYOKInstance instance = BYOKInstance.newInstance(LOG, params(config, inputMap), key);
		HttpResponse res = BYOKRemoteUtils.invoke(instance);
		if (res.getResultHTTPOperation() != 200) {
			throw new UtilsException("KMS HTTP " + res.getResultHTTPOperation() + ": " + BYOKRemoteUtils.getErrorDetail(res));
		}
		return BYOKRemoteUtils.normalizeResponse(instance, res.getContent(), LOG);
	}

	private static Properties copy(Properties p) {
		Properties c = new Properties();
		c.putAll(p);
		return c;
	}

	private static void expectConfigError(String label, Properties p, String expectedFragment) throws UtilsException {
		try {
			new TestBYOKConfig(POLICY_AWS_BAD, p);
		} catch (UtilsException e) {
			if (e.getMessage() == null || !e.getMessage().contains(expectedFragment)) {
				throw new UtilsException("[" + label + "] messaggio inatteso: " + e.getMessage(), e);
			}
			return;
		}
		throw new UtilsException("[" + label + "] attesa eccezione contenente '" + expectedFragment + "'");
	}

	private static void assertEquals(String label, Object expected, Object actual) throws UtilsException {
		if (expected == null ? actual != null : !expected.equals(actual)) {
			throw new UtilsException("[" + label + "] atteso: " + expected + ", ottenuto: " + actual);
		}
	}

	private static void assertTrue(String label, boolean condition) throws UtilsException {
		if (!condition) {
			throw new UtilsException("[" + label + "] condizione non verificata");
		}
	}

	/** Configurazione BYOK costruita direttamente dalle proprietà (il costruttore di BYOKConfig è protected). */
	private static class TestBYOKConfig extends BYOKConfig {
		private static final long serialVersionUID = 1L;
		TestBYOKConfig(String id, Properties p) throws UtilsException {
			super(id, p, LOG, BYOKCostanti.PROPERTY_PREFIX_KMS);
		}
	}

}
