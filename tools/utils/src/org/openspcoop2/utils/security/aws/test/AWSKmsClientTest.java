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

import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSRetryPolicy;
import org.openspcoop2.utils.security.aws.AWSStaticCredentialsProvider;
import org.openspcoop2.utils.security.aws.kms.AWSKmsClient;
import org.openspcoop2.utils.security.aws.kms.AWSKmsConfig;
import org.openspcoop2.utils.security.aws.kms.AWSKmsCostanti;
import org.openspcoop2.utils.security.aws.kms.AWSKmsException;

/**
 * Client AWS KMS: operazioni sulle chiavi simmetriche (Encrypt, GenerateDataKey, Decrypt), failover tra regioni,
 * timeout e nuovo tentativo, lettura di regioni ed endpoint dalla configurazione. KMS simulato in locale.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSKmsClientTest {

	private static final String AK = "AKIDKMSCLIENTTEST001";
	private static final String SK = "kmsClientTestSecretAccessKeyExample01234";
	private static final String KEY_ID = "alias/govway-test-byok";
	private static final String REGION_2 = "eu-south-1";
	private static final Map<String, String> CONTEXT = Map.of("ente", "comune-x", "uso", "keystore");
	private static final byte[] DATA = "contenuto di prova".getBytes(StandardCharsets.UTF_8);
	private static final String KMS_INTERNAL = "KMSInternalException";
	private static final String SIMULATED = "simulated";
	private static final String REGION_PROPERTY = "aws.region";
	private static final String VPCE_1 = "https://vpce-1.kms.eu-west-1.vpce.amazonaws.com/";

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("AWSKmsClientTest", "client AWS KMS: chiavi simmetriche, failover tra regioni, timeout e retry");
		r.run("testSymmetric", "Encrypt, GenerateDataKey e Decrypt con encryption context; context o chiave diversi rifiutati", AWSKmsClientTest::testSymmetric);
		r.run("testFailover5xx", "failover alla seconda regione su HTTP 5xx, con e senza retry; la chiamata successiva riparte dalla prima", AWSKmsClientTest::testFailover5xx);
		r.run("testFailoverCommunication", "failover su porta chiusa e su timeout di lettura", AWSKmsClientTest::testFailoverCommunication);
		r.run("testNoFailover4xx", "nessun failover su AccessDenied e ThrottlingException", AWSKmsClientTest::testNoFailover4xx);
		r.run("testFailoverAllDown", "tutte le regioni non disponibili: errore dell'ultima", AWSKmsClientTest::testFailoverAllDown);
		r.run("testTimeouts", "aws.kms.readTimeout e aws.kms.connectTimeout", AWSKmsClientTest::testTimeouts);
		r.run("testRetryOptions", "aws.kms.retry true/false, retry.waitMs e retry.throttling.waitMs", AWSKmsClientTest::testRetryOptions);
		r.run("testConfigEndpoints", "aws.region con una o più regioni, aws.kms.endpoint e aws.kms.endpoint.<regione>, endpoint di default", AWSKmsClientTest::testConfigEndpoints);
		r.end();
	}

	private static AWSMockServer mock(String region) throws java.io.IOException {
		AWSMockServer m = new AWSMockServer();
		m.setKmsCallerCredentials(new AWSCredentials(AK, SK));
		m.setKmsRegion(region);
		return m;
	}

	private static AWSKmsClient.Endpoint endpoint(String region, AWSMockServer m) throws UtilsException {
		return AWSKmsClient.Endpoint.of(region, m.getUrl() + AWSMockServer.KMS_PATH);
	}

	private static AWSKmsClient client(List<AWSKmsClient.Endpoint> endpoints, boolean retry, int readTimeoutMs) throws UtilsException {
		return new AWSKmsClient(endpoints, new AWSStaticCredentialsProvider(new AWSCredentials(AK, SK)),
				new AWSKmsClient.Options(2000, readTimeoutMs, retry, 10, 10), null);
	}

	/** Porta libera senza servizio in ascolto (connessione rifiutata). */
	private static int closedPort() throws java.io.IOException {
		try (ServerSocket s = new ServerSocket(0)) {
			return s.getLocalPort();
		}
	}

	public static void testSymmetric() throws Exception {
		try (AWSMockServer m = mock(AWSMockServer.STS_REGION)) {
			AWSKmsClient c = client(List.of(endpoint(AWSMockServer.STS_REGION, m)), true, 5000);
			byte[] blob = c.encrypt(KEY_ID, DATA, CONTEXT);
			AWSSignatureV4Test.assertTrue("decrypt senza KeyId", Arrays.equals(DATA, c.decryptData(null, blob, CONTEXT)));
			AWSSignatureV4Test.assertTrue("decrypt con KeyId", Arrays.equals(DATA, c.decryptData(KEY_ID, blob, CONTEXT)));
			AWSKmsProviderTest.expect("context diverso", AWSKmsException.class, "InvalidCiphertextException",
					() -> c.decryptData(null, blob, Map.of("ente", "comune-y", "uso", "keystore")));
			AWSKmsProviderTest.expect("chiave diversa", AWSKmsException.class, "IncorrectKeyException", () -> c.decryptData("alias/altra", blob, CONTEXT));
			AWSKmsClient.DataKey dk = c.generateDataKey(KEY_ID, CONTEXT);
			AWSSignatureV4Test.assertEquals("data key AES-256", 32, dk.getPlaintext().length);
			AWSSignatureV4Test.assertTrue("data key cifrata decifrabile", Arrays.equals(dk.getPlaintext(), c.decryptData(null, dk.getCiphertextBlob(), CONTEXT)));
			dk.clear();
			AWSSignatureV4Test.assertTrue("data key azzerata", Arrays.equals(new byte[32], dk.getPlaintext()));
			AWSKmsProviderTest.expect("oltre 4096 byte", AWSKmsException.class, "ValidationException",
					() -> c.encrypt(KEY_ID, new byte[AWSKmsCostanti.MAX_ENCRYPT_PLAINTEXT_BYTES + 1], CONTEXT));
		}
	}

	public static void testFailover5xx() throws Exception {
		try (AWSMockServer m1 = mock(AWSMockServer.STS_REGION); AWSMockServer m2 = mock(REGION_2)) {
			List<AWSKmsClient.Endpoint> eps = List.of(endpoint(AWSMockServer.STS_REGION, m1), endpoint(REGION_2, m2));
			// senza retry: un solo tentativo sulla prima regione, poi la seconda
			AWSKmsClient noRetry = client(eps, false, 5000);
			m1.failNextKms(1, 500, KMS_INTERNAL, SIMULATED);
			byte[] blob = noRetry.encrypt(KEY_ID, DATA, CONTEXT);
			AWSSignatureV4Test.assertEquals("prima regione: un tentativo", 1, m1.getKmsRequests());
			AWSSignatureV4Test.assertEquals("seconda regione (firma con la sua regione)", 1, m2.getKmsRequests());
			AWSSignatureV4Test.assertEquals("firma della seconda regione", "ok", m2.getLastKmsSignatureCheck());
			// la chiamata successiva riparte dalla prima regione
			AWSSignatureV4Test.assertTrue("decrypt dalla prima regione", Arrays.equals(DATA, noRetry.decryptData(null, blob, CONTEXT)));
			AWSSignatureV4Test.assertEquals("prima regione di nuovo", 2, m1.getKmsRequests());
			AWSSignatureV4Test.assertEquals("seconda regione non usata", 1, m2.getKmsRequests());
			// con retry: due tentativi sulla prima regione, poi la seconda
			AWSKmsClient retry = client(eps, true, 5000);
			m1.failNextKms(2, 503, "ServiceUnavailableException", SIMULATED);
			retry.encrypt(KEY_ID, DATA, CONTEXT);
			AWSSignatureV4Test.assertEquals("prima regione: tentativo e nuovo tentativo", 4, m1.getKmsRequests());
			AWSSignatureV4Test.assertEquals("poi la seconda regione", 2, m2.getKmsRequests());
		}
	}

	public static void testFailoverCommunication() throws Exception {
		try (AWSMockServer m2 = mock(REGION_2); AWSMockServer slow = mock(AWSMockServer.STS_REGION)) {
			AWSKmsClient.Endpoint closed = AWSKmsClient.Endpoint.of(AWSMockServer.STS_REGION, "http://" + AWSMockServer.HOST + ":" + closedPort() + AWSMockServer.KMS_PATH);
			AWSKmsClient c = client(List.of(closed, endpoint(REGION_2, m2)), true, 5000);
			c.encrypt(KEY_ID, DATA, CONTEXT);
			AWSSignatureV4Test.assertEquals("porta chiusa: seconda regione", 1, m2.getKmsRequests());
			slow.setKmsDelayMillis(1500);
			AWSKmsClient t = client(List.of(endpoint(AWSMockServer.STS_REGION, slow), endpoint(REGION_2, m2)), false, 300);
			t.encrypt(KEY_ID, DATA, CONTEXT);
			AWSSignatureV4Test.assertEquals("timeout di lettura: seconda regione", 2, m2.getKmsRequests());
		}
	}

	public static void testNoFailover4xx() throws Exception {
		try (AWSMockServer m1 = mock(AWSMockServer.STS_REGION); AWSMockServer m2 = mock(REGION_2)) {
			AWSKmsClient c = client(List.of(endpoint(AWSMockServer.STS_REGION, m1), endpoint(REGION_2, m2)), true, 5000);
			m1.failNextKms(1, 400, "AccessDeniedException", "denied");
			AWSKmsProviderTest.expect("AccessDenied", AWSKmsException.class, "AccessDeniedException", () -> c.encrypt(KEY_ID, DATA, CONTEXT));
			m1.failNextKms(2, 400, "ThrottlingException", "Rate exceeded");
			AWSKmsProviderTest.expect("limitazione del traffico", AWSKmsException.class, "ThrottlingException", () -> c.encrypt(KEY_ID, DATA, CONTEXT));
			AWSSignatureV4Test.assertEquals("seconda regione mai usata", 0, m2.getKmsRequests());
		}
	}

	public static void testFailoverAllDown() throws Exception {
		try (AWSMockServer m2 = mock(REGION_2)) {
			AWSKmsClient.Endpoint closed = AWSKmsClient.Endpoint.of(AWSMockServer.STS_REGION, "http://" + AWSMockServer.HOST + ":" + closedPort() + AWSMockServer.KMS_PATH);
			AWSKmsClient c = client(List.of(closed, endpoint(REGION_2, m2)), false, 5000);
			m2.failNextKms(1, 500, KMS_INTERNAL, SIMULATED);
			AWSKmsProviderTest.expect("errore dell'ultima regione", AWSKmsException.class, KMS_INTERNAL, () -> c.encrypt(KEY_ID, DATA, CONTEXT));
		}
	}

	public static void testTimeouts() throws Exception {
		try (AWSMockServer m = mock(AWSMockServer.STS_REGION)) {
			m.setKmsDelayMillis(1500);
			AWSKmsClient c = client(List.of(endpoint(AWSMockServer.STS_REGION, m)), false, 300);
			long start = System.nanoTime();
			AWSKmsProviderTest.expect("timeout di lettura", AWSKmsException.class, "communication error", () -> c.encrypt(KEY_ID, DATA, CONTEXT));
			AWSSignatureV4Test.assertTrue("entro il timeout", (System.nanoTime() - start) / 1_000_000 < 1400);
			// connessione verso un indirizzo non instradabile: interrotta dal connectTimeout
			AWSKmsClient unreachable = new AWSKmsClient(List.of(AWSKmsClient.Endpoint.of(AWSMockServer.STS_REGION, "http://10.255.255.1:9/")),
					new AWSStaticCredentialsProvider(new AWSCredentials(AK, SK)), new AWSKmsClient.Options(300, 5000, false, 10, 10), null);
			start = System.nanoTime();
			AWSKmsProviderTest.expect("timeout di connessione", AWSKmsException.class, "communication error", () -> unreachable.encrypt(KEY_ID, DATA, CONTEXT));
			AWSSignatureV4Test.assertTrue("entro il timeout di connessione", (System.nanoTime() - start) / 1_000_000 < 4000);
		}
	}

	public static void testRetryOptions() throws Exception {
		try (AWSMockServer m = mock(AWSMockServer.STS_REGION)) {
			List<AWSKmsClient.Endpoint> eps = List.of(endpoint(AWSMockServer.STS_REGION, m));
			// retry=false: l'errore transitorio arriva al chiamante
			m.failNextKms(1, 500, KMS_INTERNAL, SIMULATED);
			AWSKmsProviderTest.expect("retry=false", AWSKmsException.class, KMS_INTERNAL, () -> client(eps, false, 5000).encrypt(KEY_ID, DATA, CONTEXT));
			// retry=true: recuperato
			m.failNextKms(1, 500, KMS_INTERNAL, SIMULATED);
			client(eps, true, 5000).encrypt(KEY_ID, DATA, CONTEXT);
			AWSSignatureV4Test.assertEquals("errore consumato", 0, m.getKmsInjectedFailuresRemaining());
			// attese lette dalla configurazione e usate come limite dell'attesa casuale
			Properties p = new Properties();
			p.setProperty(REGION_PROPERTY, AWSMockServer.STS_REGION);
			p.setProperty(AWSKmsCostanti.PROPERTY_RETRY, "false");
			p.setProperty(AWSKmsCostanti.PROPERTY_RETRY_WAIT_MS, "250");
			p.setProperty(AWSKmsCostanti.PROPERTY_RETRY_THROTTLING_WAIT_MS, "750");
			p.setProperty(AWSKmsCostanti.PROPERTY_CONNECT_TIMEOUT, "1234");
			p.setProperty(AWSKmsCostanti.PROPERTY_READ_TIMEOUT, "4321");
			AWSKmsClient.Options o = AWSKmsConfig.readOptions(p);
			AWSSignatureV4Test.assertTrue("opzioni lette", !o.retry() && o.retryWaitMs() == 250 && o.retryThrottlingWaitMs() == 750
					&& o.connectTimeoutMs() == 1234 && o.readTimeoutMs() == 4321);
			for (int i = 0; i < 50; i++) {
				AWSSignatureV4Test.assertTrue("attesa errore transitorio <= waitMs",
						AWSRetryPolicy.getWaitMillis(AWSRetryPolicy.Reason.TRANSIENT, o.retryWaitMs(), o.retryThrottlingWaitMs()) <= 250);
				AWSSignatureV4Test.assertTrue("attesa throttling <= throttling.waitMs",
						AWSRetryPolicy.getWaitMillis(AWSRetryPolicy.Reason.THROTTLING, o.retryWaitMs(), o.retryThrottlingWaitMs()) <= 750);
			}
			AWSKmsClient.Options d = AWSKmsConfig.readOptions(new Properties());
			AWSSignatureV4Test.assertTrue("default", d.retry() && d.connectTimeoutMs() == AWSKmsCostanti.DEFAULT_CONNECT_TIMEOUT_MS
					&& d.readTimeoutMs() == AWSKmsCostanti.DEFAULT_READ_TIMEOUT_MS);
			p.setProperty(AWSKmsCostanti.PROPERTY_RETRY, "forse");
			AWSKmsProviderTest.expect("retry non booleano", UtilsException.class, "true or false expected", () -> AWSKmsConfig.readOptions(p));
			p.setProperty(AWSKmsCostanti.PROPERTY_RETRY, "true");
			p.setProperty(AWSKmsCostanti.PROPERTY_READ_TIMEOUT, "-1");
			AWSKmsProviderTest.expect("timeout negativo", UtilsException.class, "non-negative integer expected", () -> AWSKmsConfig.readOptions(p));
		}
	}

	public static void testConfigEndpoints() throws Exception {
		Properties p = new Properties();
		p.setProperty(REGION_PROPERTY, "eu-west-1");
		List<AWSKmsClient.Endpoint> l = AWSKmsConfig.readEndpoints(p);
		AWSSignatureV4Test.assertEquals("endpoint di default", "https://kms.eu-west-1.amazonaws.com/", l.get(0).uri().toString());
		p.setProperty(AWSKmsCostanti.PROPERTY_ENDPOINT, VPCE_1);
		AWSSignatureV4Test.assertEquals("aws.kms.endpoint", VPCE_1, AWSKmsConfig.readEndpoints(p).get(0).uri().toString());
		p.setProperty(REGION_PROPERTY, " eu-west-1 , eu-south-1 ");
		p.setProperty(AWSKmsCostanti.PROPERTY_ENDPOINT + ".eu-south-1", "https://vpce-2.kms.eu-south-1.vpce.amazonaws.com/");
		l = AWSKmsConfig.readEndpoints(p);
		AWSSignatureV4Test.assertEquals("due regioni", 2, l.size());
		AWSSignatureV4Test.assertEquals("prima regione: aws.kms.endpoint", VPCE_1, l.get(0).uri().toString());
		AWSSignatureV4Test.assertTrue("seconda regione: aws.kms.endpoint.<regione>", "eu-south-1".equals(l.get(1).region())
				&& "https://vpce-2.kms.eu-south-1.vpce.amazonaws.com/".equals(l.get(1).uri().toString()));
		p.setProperty(AWSKmsCostanti.PROPERTY_ENDPOINT + ".eu-west-1", "https://kms-fips.eu-west-1.amazonaws.com/");
		AWSSignatureV4Test.assertEquals("aws.kms.endpoint.<regione> prevale", "https://kms-fips.eu-west-1.amazonaws.com/", AWSKmsConfig.readEndpoints(p).get(0).uri().toString());
		p.setProperty(REGION_PROPERTY, "eu-west-1,eu-west-1");
		AWSKmsProviderTest.expect("regione duplicata", UtilsException.class, "empty or duplicated region", () -> AWSKmsConfig.readEndpoints(p));
		p.setProperty(REGION_PROPERTY, "eu-west-1,");
		AWSKmsProviderTest.expect("regione vuota", UtilsException.class, "empty or duplicated region", () -> AWSKmsConfig.readEndpoints(p));
		p.remove(REGION_PROPERTY);
		AWSKmsProviderTest.expect("regione assente", UtilsException.class, "'aws.region' undefined", () -> AWSKmsConfig.readEndpoints(p));
	}

}
