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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.security.aws.AWSAssumeRoleCredentialsProvider;
import org.openspcoop2.utils.security.aws.AWSCachingCredentialsProvider;
import org.openspcoop2.utils.security.aws.AWSContainerCredentialsProvider;
import org.openspcoop2.utils.security.aws.AWSCostanti;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSCredentialsConfig;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.openspcoop2.utils.security.aws.AWSCredentialsSource;
import org.openspcoop2.utils.security.aws.AWSDefaultCredentialsProviderChain;
import org.openspcoop2.utils.security.aws.AWSEnvironmentCredentialsProvider;
import org.openspcoop2.utils.security.aws.AWSInstanceProfileCredentialsProvider;
import org.openspcoop2.utils.security.aws.AWSStaticCredentialsProvider;
import org.openspcoop2.utils.security.aws.IAWSCredentialsProvider;

/**
 * Test dei provider di credenziali AWS. IMDSv2, endpoint dei container e STS sono simulati da
 * {@link AWSMockServer} in locale: nessuna chiamata verso AWS.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSCredentialsProviderTest {

	private static final String ACCESS_KEY_LABEL = "access key";
	private static final String AK_ENV = "ASIAENV";
	private static final String AK_IMDS = "ASIAIMDSEXAMPLE0001";
	private static final String ROTATED_TOKEN = "rotated-token";
	private static final String AK_STS = "ASIASTSEXAMPLE01";
	private static final String ACCESS_DENIED = "AccessDenied";
	private static final String PREFIX_AWS = "aws.";
	private static final String SOURCE_INSTANCE_PROFILE = "instanceProfile";
	private static final String AK_CACHE2 = "ASIACACHE2";

	private static final String AK = "AKIDEXAMPLE";
	private static final String SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
	private static final String ROLE_ARN = "arn:aws:iam::123456789012:role/govway-test-role";
	/** Endpoint senza servizio in ascolto: la porta 1 è riservata (tcpmux) e di norma chiusa. */
	private static final String UNREACHABLE = "http://127.0.0.1:1";

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("AWSCredentialsProviderTest",
				"provider di credenziali AWS (IMDSv2, container e STS simulati in locale)");
		r.run("testStatic", "credenziali statiche permanenti, senza scadenza", AWSCredentialsProviderTest::testStatic);
		r.run("testEnvironment", "credenziali dalle variabili AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, AWS_SESSION_TOKEN; errore se assenti",
				AWSCredentialsProviderTest::testEnvironment);
		r.run("testInstanceProfile", "IMDSv2: token con TTL 6 ore riusato, ruolo letto da IMDS, credenziali temporanee",
				AWSCredentialsProviderTest::testInstanceProfile);
		r.run("testInstanceProfileConfiguredRole", "IMDSv2 con ruolo configurato: nessuna lettura del ruolo; errore se il ruolo non esiste",
				AWSCredentialsProviderTest::testInstanceProfileConfiguredRole);
		r.run("testInstanceProfileTokenRenewedOn401", "IMDSv2: un 401 porta a un nuovo token e a un secondo tentativo riuscito",
				AWSCredentialsProviderTest::testInstanceProfileTokenRenewedOn401);
		r.run("testInstanceProfileTokenRefused", "IMDSv2: token rifiutato (HTTP 403), nessun ripiego su IMDSv1",
				AWSCredentialsProviderTest::testInstanceProfileTokenRefused);
		r.run("testInstanceProfileUnreachable", "IMDS non raggiungibile: errore 'unreachable'",
				AWSCredentialsProviderTest::testInstanceProfileUnreachable);
		r.run("testInstanceProfileEndpointFromEnvironment", "endpoint IMDS: campo configurato, poi AWS_EC2_METADATA_SERVICE_ENDPOINT, poi http://169.254.169.254",
				AWSCredentialsProviderTest::testInstanceProfileEndpointFromEnvironment);
		r.run("testContainer", "endpoint dei container (EKS Pod Identity): token da file riletto a ogni chiamata e da variabile",
				AWSCredentialsProviderTest::testContainer);
		r.run("testContainerHostNotAllowed", "endpoint dei container: host http non ammesso, provider non configurato",
				AWSCredentialsProviderTest::testContainerHostNotAllowed);
		r.run("testDefaultChain", "catena di default: variabili d'ambiente prima di IMDS; errore se nessuna sorgente risponde",
				AWSCredentialsProviderTest::testDefaultChain);
		r.run("testAssumeRole", "STS AssumeRole firmato con credenziali statiche: firma SigV4 verificata dal mock",
				AWSCredentialsProviderTest::testAssumeRole);
		r.run("testAssumeRoleOverInstanceProfile", "STS AssumeRole firmato con le credenziali temporanee di IMDS; firma errata rifiutata",
				AWSCredentialsProviderTest::testAssumeRoleOverInstanceProfile);
		r.run("testRetryStsAndImds", "nuovo tentativo singolo: STS ServiceUnavailable e IMDS HTTP 500 seguiti da successo; due errori consecutivi o AccessDenied senza ulteriori tentativi; credentials.retry=false",
				AWSCredentialsProviderTest::testRetryStsAndImds);
		r.run("testAssumeRoleDenied", "STS AssumeRole negato: errore HTTP 403 AccessDenied",
				AWSCredentialsProviderTest::testAssumeRoleDenied);
		r.run("testCaching", "cache (orologio simulato, nessuna attesa reale): rinnovo entro 5 minuti dalla scadenza, credenziali in cache se il rinnovo fallisce, nuovo tentativo dopo 30 secondi",
				AWSCredentialsProviderTest::testCaching);
		r.run("testCachingConcurrentRefresh", "cache: 32 richieste concorrenti a cache vuota, una sola lettura dalla sorgente",
				AWSCredentialsProviderTest::testCachingConcurrentRefresh);
		r.run("testCachingRefreshMargin", "credentials.refreshMarginSeconds: margine letto dalle proprietà (default 300) e applicato al rinnovo; valori non validi rifiutati",
				AWSCredentialsProviderTest::testCachingRefreshMargin);
		r.run("testConfigAndFactory", "lettura e validazione delle proprietà, factory con istanza condivisa, AssumeRole sopra IMDS",
				AWSCredentialsProviderTest::testConfigAndFactory);
		r.end();
	}

	public static void testStatic() throws Exception {
		AWSCredentials c = new AWSStaticCredentialsProvider(AK, SK, null).getCredentials();
		assertEquals(ACCESS_KEY_LABEL, AK, c.accessKeyId());
		assertTrue("permanenti", !c.isTemporary() && c.expiration() == null);
		assertEquals("sorgente", AWSCredentialsSource.STATIC.getValue(), c.source());
	}

	public static void testEnvironment() throws Exception {
		Map<String, String> env = new HashMap<>();
		AWSEnvironmentCredentialsProvider p = new AWSEnvironmentCredentialsProvider(env::get);
		assertTrue("non disponibile senza variabili", !p.isAvailable());
		expectError("variabili assenti", p, AWSCostanti.ENV_ACCESS_KEY_ID);
		env.put(AWSCostanti.ENV_ACCESS_KEY_ID, AK_ENV);
		env.put(AWSCostanti.ENV_SECRET_ACCESS_KEY, SK);
		env.put(AWSCostanti.ENV_SESSION_TOKEN, "env-session-token");
		AWSCredentials c = p.getCredentials();
		assertEquals(ACCESS_KEY_LABEL, AK_ENV, c.accessKeyId());
		assertEquals("session token", "env-session-token", c.sessionToken());
	}

	/** Flusso IMDSv2 completo con ruolo letto da IMDS; il token di sessione è riusato. */
	public static void testInstanceProfile() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			AWSInstanceProfileCredentialsProvider p = imds(mock.getUrl(), null);
			AWSCredentials c = p.getCredentials();
			assertEquals(ACCESS_KEY_LABEL, AK_IMDS, c.accessKeyId());
			assertTrue("temporanee con scadenza", c.isTemporary() && c.expiration() != null);
			assertEquals("TTL del token", "21600", mock.getLastImdsTokenTtl());
			p.getCredentials();
			assertEquals("un solo token per due letture", 1, mock.getImdsTokenRequests());
			assertEquals("ruolo letto due volte", 2, mock.getImdsRoleRequests());
			assertEquals("credenziali lette due volte (nessuna cache nel provider)", 2, mock.getImdsCredentialsRequests());
		}
	}

	public static void testInstanceProfileConfiguredRole() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			imds(mock.getUrl(), AWSMockServer.ROLE).getCredentials();
			assertEquals("ruolo non richiesto", 0, mock.getImdsRoleRequests());
			expectError("ruolo inesistente", imds(mock.getUrl(), "altro-ruolo"), "not found");
		}
	}

	/** Un 401 di IMDS (token scaduto o revocato) porta a un nuovo token e a un secondo tentativo. */
	public static void testInstanceProfileTokenRenewedOn401() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			AWSInstanceProfileCredentialsProvider p = imds(mock.getUrl(), AWSMockServer.ROLE);
			p.getCredentials();
			mock.setRejectNextCredentialsWith401(true);
			AWSCredentials c = p.getCredentials();
			assertTrue("credenziali ottenute dopo il rinnovo", c != null);
			assertEquals("token richiesto due volte", 2, mock.getImdsTokenRequests());
		}
	}

	/** Solo IMDSv2: se il PUT del token è rifiutato non c'è ripiego su IMDSv1. */
	public static void testInstanceProfileTokenRefused() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			mock.setImdsTokenDisabled(true);
			expectError("token IMDSv2 rifiutato", imds(mock.getUrl(), null), "HTTP 403");
			assertEquals("nessuna lettura senza token", 0, mock.getImdsCredentialsRequests());
		}
	}

	public static void testInstanceProfileUnreachable() throws Exception {
		expectError("IMDS non raggiungibile", imds(UNREACHABLE, null), "unreachable");
	}

	public static void testInstanceProfileEndpointFromEnvironment() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			Map<String, String> env = new HashMap<>();
			env.put(AWSCostanti.ENV_EC2_METADATA_SERVICE_ENDPOINT, mock.getUrl() + "/");
			AWSInstanceProfileCredentialsProvider p = new AWSInstanceProfileCredentialsProvider(null, null, env::get, null);
			assertEquals("endpoint dalla variabile", mock.getUrl(), p.getEndpoint());
			assertEquals(ACCESS_KEY_LABEL, AK_IMDS, p.getCredentials().accessKeyId());
			// l'endpoint configurato prevale sulla variabile d'ambiente
			env.put(AWSCostanti.ENV_EC2_METADATA_SERVICE_ENDPOINT, UNREACHABLE);
			AWSCredentialsConfig c = new AWSCredentialsConfig();
			c.setInstanceProfileEndpoint(mock.getUrl());
			AWSInstanceProfileCredentialsProvider configured = new AWSInstanceProfileCredentialsProvider(c, null, env::get, null);
			assertEquals("endpoint configurato", mock.getUrl(), configured.getEndpoint());
			assertEquals(ACCESS_KEY_LABEL, AK_IMDS, configured.getCredentials().accessKeyId());
			// né configurazione né variabile: indirizzo di default
			AWSInstanceProfileCredentialsProvider byDefault = new AWSInstanceProfileCredentialsProvider(null, null, name -> null, null);
			assertEquals("endpoint di default", AWSCostanti.IMDS_DEFAULT_ENDPOINT, byDefault.getEndpoint());
		}
	}

	/** URL completa con token letto da file (EKS Pod Identity). */
	public static void testContainer() throws Exception {
		File tokenFile = File.createTempFile("aws-container-token", ".txt");
		try (AWSMockServer mock = new AWSMockServer()) {
			Files.write(tokenFile.toPath(), "pod-identity-token\n".getBytes(StandardCharsets.UTF_8));
			mock.setContainerAuthorization("pod-identity-token");
			Map<String, String> env = new HashMap<>();
			env.put(AWSCostanti.ENV_CONTAINER_CREDENTIALS_FULL_URI, mock.getUrl() + AWSMockServer.CONTAINER_PATH);
			env.put(AWSCostanti.ENV_CONTAINER_AUTHORIZATION_TOKEN_FILE, tokenFile.getAbsolutePath());
			AWSContainerCredentialsProvider p = new AWSContainerCredentialsProvider(env::get, 0, 0, null);
			assertTrue("disponibile", p.isAvailable());
			assertEquals(ACCESS_KEY_LABEL, "ASIACONTEXAMPLE", p.getCredentials().accessKeyId());

			// token ruotato sul file: il provider lo rilegge
			Files.write(tokenFile.toPath(), ROTATED_TOKEN.getBytes(StandardCharsets.UTF_8));
			expectError("token vecchio sul mock", p, "HTTP 403");
			mock.setContainerAuthorization(ROTATED_TOKEN);
			p.getCredentials();

			// token da variabile
			env.remove(AWSCostanti.ENV_CONTAINER_AUTHORIZATION_TOKEN_FILE);
			env.put(AWSCostanti.ENV_CONTAINER_AUTHORIZATION_TOKEN, ROTATED_TOKEN);
			p.getCredentials();
			assertEquals("tre letture riuscite e un rifiuto", 4, mock.getContainerRequests());
		} finally {
			Files.deleteIfExists(tokenFile.toPath());
		}
	}

	/** In http l'URL completa è ammessa solo verso loopback o gli indirizzi di ECS/EKS. */
	public static void testContainerHostNotAllowed() throws Exception {
		Map<String, String> env = new HashMap<>();
		env.put(AWSCostanti.ENV_CONTAINER_CREDENTIALS_FULL_URI, "http://example.org/credentials");
		expectError("host non ammesso", new AWSContainerCredentialsProvider(env::get, 0, 0, null), "not allowed");
		Map<String, String> none = new HashMap<>();
		AWSContainerCredentialsProvider p = new AWSContainerCredentialsProvider(none::get, 0, 0, null);
		assertTrue("non disponibile", !p.isAvailable());
		expectError("non configurato", p, "not configured");
	}

	/** Catena: variabili d'ambiente se presenti, altrimenti instance profile. */
	public static void testDefaultChain() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			Map<String, String> env = new HashMap<>();
			UnaryOperator<String> e = env::get;
			AWSDefaultCredentialsProviderChain chain = new AWSDefaultCredentialsProviderChain(new AWSEnvironmentCredentialsProvider(e),
					new AWSContainerCredentialsProvider(e, 0, 0, null), imds(mock.getUrl(), null));
			assertEquals("da IMDS", AK_IMDS, chain.getCredentials().accessKeyId());
			env.put(AWSCostanti.ENV_ACCESS_KEY_ID, AK_ENV);
			env.put(AWSCostanti.ENV_SECRET_ACCESS_KEY, SK);
			assertEquals("dalle variabili", AK_ENV, chain.getCredentials().accessKeyId());
			AWSDefaultCredentialsProviderChain broken = new AWSDefaultCredentialsProviderChain(
					new AWSEnvironmentCredentialsProvider(new HashMap<String, String>()::get),
					new AWSContainerCredentialsProvider(new HashMap<String, String>()::get, 0, 0, null), imds(UNREACHABLE, null));
			expectError("nessuna sorgente", broken, "No AWS credentials found");
		}
	}

	/** AssumeRole firmato con credenziali statiche: il mock verifica la firma SigV4 ricevuta. */
	public static void testAssumeRole() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			AWSCredentials source = new AWSCredentials(AK, SK);
			mock.setStsCallerCredentials(source);
			AWSAssumeRoleCredentialsProvider p = assumeRole(mock, new AWSStaticCredentialsProvider(source));
			AWSCredentials c = p.getCredentials();
			assertEquals("firma verificata dal mock", "ok", mock.getLastStsSignatureCheck());
			assertEquals("access key temporanea", AK_STS, c.accessKeyId());
			assertTrue("temporanee", c.isTemporary() && c.expiration() != null);
			assertTrue("corpo AssumeRole", mock.getLastStsBody().contains("Action=AssumeRole") &&
					mock.getLastStsBody().contains("RoleArn=arn%3Aaws%3Aiam%3A%3A123456789012%3Arole%2Fgovway-test-role"));
		}
	}

	/** AssumeRole firmato con le credenziali temporanee dell'instance profile (con session token). */
	public static void testAssumeRoleOverInstanceProfile() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			AWSInstanceProfileCredentialsProvider imds = imds(mock.getUrl(), AWSMockServer.ROLE);
			mock.setStsCallerCredentials(imds.getCredentials());
			assertEquals("access key temporanea", AK_STS, assumeRole(mock, imds).getCredentials().accessKeyId());
			assertEquals("firma con session token verificata", "ok", mock.getLastStsSignatureCheck());

			// credenziali sbagliate: il mock rifiuta la firma
			mock.setStsCallerCredentials(new AWSCredentials(AK, SK));
			expectError("firma rifiutata", assumeRole(mock, imds), "SignatureDoesNotMatch");
		}
	}

	public static void testAssumeRoleDenied() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			mock.setStsErrorCode(ACCESS_DENIED);
			expectError(ACCESS_DENIED, assumeRole(mock, new AWSStaticCredentialsProvider(AK, SK, null)), "HTTP 403 [AccessDenied");
		}
	}

	/**
	 * Nuovo tentativo singolo (vedi AWSRetryPolicy): un errore transitorio di STS o di IMDS seguito da una risposta
	 * corretta non arriva al chiamante; due errori consecutivi sì; un errore non transitorio non viene ripetuto.
	 */
	public static void testRetryStsAndImds() throws Exception {
		try (AWSMockServer mock = new AWSMockServer()) {
			IAWSCredentialsProvider statiche = new AWSStaticCredentialsProvider(AK, SK, null);

			mock.failNextSts(1, 503, "ServiceUnavailable", "Service is unavailable");
			assertEquals("AssumeRole dopo un errore transitorio", AWSMockServer.STS_ISSUED_ACCESS_KEY_ID, assumeRole(mock, statiche).getCredentials().accessKeyId());
			assertEquals("STS: due richieste (errore + nuovo tentativo)", 2, mock.getStsRequests());

			mock.failNextSts(1, 400, "Throttling", "Rate exceeded");
			assumeRole(mock, statiche).getCredentials();
			assertEquals("STS: nuovo tentativo dopo la limitazione del traffico", 4, mock.getStsRequests());

			mock.failNextSts(2, 500, "InternalFailure", "internal error");
			expectError("due errori consecutivi", assumeRole(mock, statiche), "HTTP 500 [InternalFailure");
			assertEquals("STS: un solo nuovo tentativo", 6, mock.getStsRequests());

			mock.failNextSts(1, 403, ACCESS_DENIED, "not authorized");
			expectError("errore non transitorio", assumeRole(mock, statiche), "HTTP 403 [AccessDenied");
			assertEquals("STS: AccessDenied non ripetuto", 7, mock.getStsRequests());

			mock.failNextImds(1, 500);
			assertEquals("IMDS dopo un errore transitorio", AK_IMDS, imds(mock.getUrl(), AWSMockServer.ROLE).getCredentials().accessKeyId());
			mock.failNextImds(2, 503);
			expectError("IMDS: due errori consecutivi", imds(mock.getUrl(), AWSMockServer.ROLE), "HTTP 503");

			// 'credentials.retry=false': nessun nuovo tentativo
			Properties p = new Properties();
			p.setProperty(PREFIX_AWS + AWSCostanti.PROPERTY_CREDENTIALS_SOURCE, SOURCE_INSTANCE_PROFILE);
			p.setProperty(PREFIX_AWS + AWSCostanti.PROPERTY_CREDENTIALS_IMDS_ENDPOINT, mock.getUrl());
			p.setProperty(PREFIX_AWS + AWSCostanti.PROPERTY_CREDENTIALS_IMDS_ROLE, AWSMockServer.ROLE);
			p.setProperty(PREFIX_AWS + AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_ARN, ROLE_ARN);
			p.setProperty(PREFIX_AWS + AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_STS_ENDPOINT, mock.getUrl() + AWSMockServer.STS_PATH);
			p.setProperty(PREFIX_AWS + AWSCostanti.PROPERTY_CREDENTIALS_RETRY, "false");
			AWSCredentialsConfig senzaRetry = AWSCredentialsConfig.read(p, PREFIX_AWS);
			assertTrue("proprietà letta", !senzaRetry.isRetry());
			mock.failNextImds(1, 500);
			expectError("IMDS senza nuovo tentativo", new AWSInstanceProfileCredentialsProvider(senzaRetry, null, new HashMap<String, String>()::get, null), "HTTP 500");
			int sts = mock.getStsRequests();
			mock.failNextSts(1, 503, "ServiceUnavailable", "Service is unavailable");
			expectError("STS senza nuovo tentativo", new AWSAssumeRoleCredentialsProvider(statiche, senzaRetry, AWSMockServer.STS_REGION, null, null),
					"HTTP 503 [ServiceUnavailable");
			assertEquals("STS: una sola richiesta", sts + 1, mock.getStsRequests());
			p.setProperty(PREFIX_AWS + AWSCostanti.PROPERTY_CREDENTIALS_RETRY, "forse");
			checkInvalidRetryRejected(p);
		}
	}

	private static void checkInvalidRetryRejected(Properties p) throws UtilsException {
		try {
			AWSCredentialsConfig.read(p, PREFIX_AWS);
			throw new UtilsException("valore non booleano accettato");
		} catch (UtilsException e) {
			assertTrue("valore non booleano rifiutato: " + e.getMessage(), e.getMessage().contains("true or false expected"));
		}
	}

	/** Cache: rinnovo dentro il margine, uso delle credenziali in cache se il rinnovo fallisce, errore se scadute. */
	public static void testCaching() throws Exception {
		AtomicLong now = new AtomicLong(1_000_000_000L);
		AtomicInteger calls = new AtomicInteger();
		AtomicInteger failFrom = new AtomicInteger(Integer.MAX_VALUE);
		IAWSCredentialsProvider source = new IAWSCredentialsProvider() {
			@Override
			public AWSCredentials getCredentials() throws UtilsException {
				int n = calls.incrementAndGet();
				if (n >= failFrom.get()) {
					throw new UtilsException("source down");
				}
				// valide 1 ora dall'istante corrente
				return new AWSCredentials("ASIACACHE" + n, SK, "t" + n, Instant.ofEpochMilli(now.get() + 3600_000L), "test");
			}
			@Override
			public String getDescription() {
				return "counting";
			}
		};
		AWSCachingCredentialsProvider cache = new AWSCachingCredentialsProvider(source, 300, null, now::get);
		assertEquals("prima lettura", "ASIACACHE1", cache.getCredentials().accessKeyId());
		now.addAndGet(3000_000L); // a 10 minuti dalla scadenza: fuori dal margine di 5
		assertEquals("ancora in cache", "ASIACACHE1", cache.getCredentials().accessKeyId());
		assertEquals("una sola lettura", 1, calls.get());
		now.addAndGet(360_000L); // a 4 minuti dalla scadenza: dentro il margine
		assertEquals("rinnovate", AK_CACHE2, cache.getCredentials().accessKeyId());

		failFrom.set(3);
		now.addAndGet(3400_000L); // dentro il margine della seconda, non scadute
		assertEquals("rinnovo fallito: si usano quelle in cache", AK_CACHE2, cache.getCredentials().accessKeyId());
		int callsAfterFailure = calls.get();
		assertEquals("nessun nuovo tentativo prima di 30 secondi", AK_CACHE2, cache.getCredentials().accessKeyId());
		assertEquals("tentativi invariati", callsAfterFailure, calls.get());
		now.addAndGet(31_000L);
		cache.getCredentials();
		assertEquals("nuovo tentativo dopo 30 secondi", callsAfterFailure + 1, calls.get());
		now.addAndGet(600_000L); // scadute
		try {
			cache.getCredentials();
			throw new UtilsException("[scadute e sorgente giù] attesa eccezione");
		} catch (UtilsException e) {
			assertTrue("errore della sorgente", e.getMessage().contains("source down"));
		}

		// credenziali permanenti: lette una volta sola
		AtomicInteger staticCalls = new AtomicInteger();
		AWSCachingCredentialsProvider permanent = new AWSCachingCredentialsProvider(new IAWSCredentialsProvider() {
			@Override
			public AWSCredentials getCredentials() {
				staticCalls.incrementAndGet();
				return new AWSCredentials(AK, SK);
			}
			@Override
			public String getDescription() {
				return "static";
			}
		}, 300, null, now::get);
		permanent.getCredentials();
		now.addAndGet(365L * 24 * 3600_000L);
		permanent.getCredentials();
		assertEquals("permanenti lette una volta", 1, staticCalls.get());
	}

	/** Molti thread insieme a cache vuota: una sola lettura dalla sorgente. */
	/** Margine di rinnovo configurato: con 900 secondi le credenziali a 10 minuti dalla scadenza vengono già rinnovate. */
	public static void testCachingRefreshMargin() throws Exception {
		String pre = "http.aws.";
		Properties p = new Properties();
		p.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_SOURCE, "static");
		p.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_ACCESS_KEY_ID, AK);
		p.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_SECRET_ACCESS_KEY, SK);
		assertEquals("margine di default", AWSCostanti.CREDENTIALS_REFRESH_MARGIN_SECONDS_DEFAULT, AWSCredentialsConfig.read(p, pre).getRefreshMarginSeconds());
		p.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_REFRESH_MARGIN, "900");
		int margin = AWSCredentialsConfig.read(p, pre).getRefreshMarginSeconds();
		assertEquals("margine configurato", 900, margin);

		AtomicLong now = new AtomicLong(1_000_000_000L);
		AtomicInteger calls = new AtomicInteger();
		IAWSCredentialsProvider source = new IAWSCredentialsProvider() {
			@Override
			public AWSCredentials getCredentials() {
				int n = calls.incrementAndGet();
				return new AWSCredentials("ASIAMARGIN" + n, SK, "t" + n, Instant.ofEpochMilli(now.get() + 3600_000L), "test");
			}
			@Override
			public String getDescription() {
				return "counting";
			}
		};
		AWSCachingCredentialsProvider withMargin = new AWSCachingCredentialsProvider(source, margin, null, now::get);
		assertEquals("prima lettura", "ASIAMARGIN1", withMargin.getCredentials().accessKeyId());
		now.addAndGet(2400_000L); // a 20 minuti dalla scadenza: fuori dal margine di 15
		assertEquals("ancora in cache", "ASIAMARGIN1", withMargin.getCredentials().accessKeyId());
		now.addAndGet(600_000L); // a 10 minuti dalla scadenza: dentro il margine di 15 (fuori da quello di default di 5)
		assertEquals("rinnovate con il margine di 15 minuti", "ASIAMARGIN2", withMargin.getCredentials().accessKeyId());

		p.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_REFRESH_MARGIN, "dieci");
		expectConfigError("margine non numerico", p, pre, "integer expected");
	}

	public static void testCachingConcurrentRefresh() throws Exception {
		AtomicInteger calls = new AtomicInteger();
		CountDownLatch release = new CountDownLatch(1);
		IAWSCredentialsProvider slow = new IAWSCredentialsProvider() {
			@Override
			public AWSCredentials getCredentials() throws UtilsException {
				calls.incrementAndGet();
				try {
					// la lettura resta bloccata finché tutti i thread non sono stati avviati
					if (!release.await(30, TimeUnit.SECONDS)) {
						throw new UtilsException("latch timeout");
					}
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new UtilsException("interrupted", e);
				}
				return new AWSCredentials("ASIASLOW", SK, "t", Instant.ofEpochMilli(DateManager.getTimeMillis()).plusSeconds(3600), "slow");
			}
			@Override
			public String getDescription() {
				return "slow";
			}
		};
		AWSCachingCredentialsProvider cache = new AWSCachingCredentialsProvider(slow);
		ExecutorService pool = Executors.newFixedThreadPool(16);
		try {
			List<Future<AWSCredentials>> results = new ArrayList<>();
			for (int i = 0; i < 32; i++) {
				results.add(pool.submit(cache::getCredentials));
			}
			release.countDown();
			for (Future<AWSCredentials> f : results) {
				assertEquals("credenziali condivise", "ASIASLOW", f.get(30, TimeUnit.SECONDS).accessKeyId());
			}
		} finally {
			pool.shutdownNow();
		}
		assertEquals("una sola lettura", 1, calls.get());
	}

	/** Lettura da proprietà con prefisso, validazione, factory con istanza condivisa. */
	public static void testConfigAndFactory() throws Exception {
		String pre = "http.aws.";
		Properties p = new Properties();
		p.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_SOURCE, "static");
		p.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_ACCESS_KEY_ID, AK);
		expectConfigError("secret mancante", p, pre, "secretAccessKey required");
		p.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_SECRET_ACCESS_KEY, SK);
		AWSCredentialsConfig c = AWSCredentialsConfig.read(p, pre);
		assertTrue("toString senza secret", !c.toString().contains(SK));
		assertTrue("chiave di cache senza secret", !c.toCacheKey().contains(SK));
		AWSCachingCredentialsProvider a = AWSCredentialsProviderFactory.getProvider(c, "eu-west-1", null, null);
		AWSCachingCredentialsProvider b = AWSCredentialsProviderFactory.getProvider(AWSCredentialsConfig.read(p, pre), "eu-west-1", null, null);
		assertTrue("stessa configurazione, stessa istanza", a == b);
		assertEquals("credenziali statiche", AK, a.getCredentials().accessKeyId());

		Properties bad = new Properties();
		expectConfigError("sorgente mancante", bad, pre, "undefined");
		bad.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_SOURCE, "file");
		expectConfigError("sorgente sconosciuta", bad, pre, "unknown value");
		bad.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_SOURCE, SOURCE_INSTANCE_PROFILE);
		bad.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_ARN, "role/x");
		expectConfigError("ARN non valido", bad, pre, "must start with");
		bad.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_ARN, ROLE_ARN);
		bad.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_DURATION, "60");
		expectConfigError("durata fuori intervallo", bad, pre, "out of range");
		bad.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_DURATION, "un'ora");
		expectConfigError("durata non numerica", bad, pre, "integer expected");

		// instance profile + AssumeRole costruiti dalla factory, verso il mock
		try (AWSMockServer mock = new AWSMockServer()) {
			Properties ir = new Properties();
			ir.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_SOURCE, SOURCE_INSTANCE_PROFILE);
			ir.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_IMDS_ENDPOINT, mock.getUrl());
			ir.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_ARN, ROLE_ARN);
			ir.setProperty(pre + AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_STS_ENDPOINT, mock.getUrl() + AWSMockServer.STS_PATH);
			AWSCachingCredentialsProvider f = AWSCredentialsProviderFactory.newProvider(AWSCredentialsConfig.read(ir, pre),
					AWSMockServer.STS_REGION, null, null);
			assertEquals("AssumeRole sopra IMDS", AK_STS, f.getCredentials().accessKeyId());
			f.getCredentials();
			assertEquals("STS chiamato una volta (cache)", 1, mock.getStsRequests());
			assertEquals("IMDS letto una volta", 1, mock.getImdsCredentialsRequests());
		}
		AWSCredentialsProviderFactory.reset();
	}


	/* === Utility === */

	private static AWSInstanceProfileCredentialsProvider imds(String endpoint, String role) {
		AWSCredentialsConfig c = new AWSCredentialsConfig();
		c.setInstanceProfileEndpoint(endpoint);
		c.setInstanceProfileRole(role);
		return new AWSInstanceProfileCredentialsProvider(c, null, new HashMap<String, String>()::get, null);
	}

	private static AWSAssumeRoleCredentialsProvider assumeRole(AWSMockServer mock, IAWSCredentialsProvider source) {
		AWSCredentialsConfig c = new AWSCredentialsConfig();
		c.setAssumeRoleArn(ROLE_ARN);
		c.setAssumeRoleSessionName("govway");
		c.setAssumeRoleStsEndpoint(mock.getUrl() + AWSMockServer.STS_PATH);
		return new AWSAssumeRoleCredentialsProvider(source, c, AWSMockServer.STS_REGION, null, null);
	}

	private static void expectError(String label, IAWSCredentialsProvider p, String expectedFragment) throws UtilsException {
		try {
			p.getCredentials();
		} catch (UtilsException e) {
			if (e.getMessage() == null || !e.getMessage().contains(expectedFragment)) {
				throw new UtilsException("[" + label + "] messaggio inatteso: " + e.getMessage(), e);
			}
			return;
		}
		throw new UtilsException("[" + label + "] attesa eccezione contenente '" + expectedFragment + "'");
	}

	private static void expectConfigError(String label, Properties p, String prefix, String expectedFragment) throws UtilsException {
		try {
			AWSCredentialsConfig.read(p, prefix);
		} catch (UtilsException e) {
			if (e.getMessage() == null || !e.getMessage().contains(expectedFragment)) {
				throw new UtilsException("[" + label + "] messaggio inatteso: " + e.getMessage(), e);
			}
			return;
		}
		throw new UtilsException("[" + label + "] attesa eccezione contenente '" + expectedFragment + "'");
	}

	private static void assertEquals(String label, Object expected, Object actual) throws UtilsException {
		AWSSignatureV4Test.assertEquals(label, expected, actual);
	}

	private static void assertTrue(String label, boolean condition) throws UtilsException {
		AWSSignatureV4Test.assertTrue(label, condition);
	}

}
