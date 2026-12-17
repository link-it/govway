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

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.byok.BYOKAwsKmsContent;
import org.openspcoop2.utils.certificate.byok.BYOKAwsKmsEngine;
import org.openspcoop2.utils.certificate.byok.BYOKConfig;
import org.openspcoop2.utils.certificate.byok.BYOKCostanti;
import org.openspcoop2.utils.certificate.byok.BYOKEncryptionMode;
import org.openspcoop2.utils.certificate.byok.BYOKInstance;
import org.openspcoop2.utils.certificate.byok.BYOKRequestParams;
import org.openspcoop2.utils.json.JSONUtils;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.openspcoop2.utils.security.aws.kms.AWSKmsCostanti;
import org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest;
import org.openspcoop2.utils.security.aws.test.AWSMockServer;
import org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test;
import org.openspcoop2.utils.security.aws.test.AWSTestRunner;
import org.slf4j.Logger;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Modalità BYOK 'aws-kms': formato 'govway-kms', wrapMode (auto, direct, envelope) con i limiti di dimensione,
 * encryption context (fisso, aggiuntivo, atteso), chiave attesa, sorgenti delle credenziali, retry e failover,
 * validazione della configurazione. KMS simulato in locale.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKAwsKmsModeTest {

	private static final Logger LOG = LoggerWrapperFactory.getLogger(BYOKAwsKmsModeTest.class);

	private static final String AK = "AKIDBYOKAWSKMSMODE01";
	private static final String SK = "byokAwsKmsModeSecretAccessKeyExample012";
	private static final String KEY_ID = "alias/govway-test-byok";
	private static final String ENTE = "ente";
	private static final String USO = "uso";
	private static final String COMUNE_X = "comune-x";
	private static final String KEYSTORE = "keystore";
	private static final String WRAP = "wrap";
	private static final String UNWRAP = "unwrap";
	private static final String ID_WRAP = "aws-kms-wrap";
	private static final String ID_UNWRAP = "aws-kms-unwrap";
	private static final String ENCRYPT = "Encrypt";
	private static final String GENERATE_DATA_KEY = "GenerateDataKey";
	private static final String DECRYPT = "Decrypt";
	private static final String MODE_FIELD = "mode";
	private static final String KEY_ID_PROPERTY = BYOKCostanti.PROPERTY_AWS_KMS_KEY_ID;
	private static final String WRAP_MODE = BYOKCostanti.PROPERTY_AWS_KMS_WRAP_MODE;
	private static final String CONTEXT = BYOKCostanti.PROPERTY_PREFIX_AWS_CONTEXT;
	private static final String EXPECTED = BYOKCostanti.PROPERTY_PREFIX_AWS_EXPECTED_CONTEXT;
	private static final String CREDENTIALS_SOURCE = "aws.credentials.source";
	private static final String CIPHERTEXT = "ciphertext";
	private static final String KMS_INTERNAL = "KMSInternalException";
	private static final String SIMULATED = "simulated";
	private static final int MAX = AWSKmsCostanti.MAX_ENCRYPT_PLAINTEXT_BYTES;

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("BYOKAwsKmsModeTest", "BYOK in modalità 'aws-kms' (formato govway-kms, KMS simulato in locale)");
		r.run("testWrapModeAuto", "wrapMode=auto (default): 4096 byte direct, 4097 envelope; decifratura di entrambi", BYOKAwsKmsModeTest::testWrapModeAuto);
		r.run("testWrapModeDirect", "wrapMode=direct: 4096 byte ok, 4097 errore senza chiamare KMS", BYOKAwsKmsModeTest::testWrapModeDirect);
		r.run("testWrapModeEnvelope", "wrapMode=envelope: anche 10 byte in envelope; la modalità si legge dal contenuto", BYOKAwsKmsModeTest::testWrapModeEnvelope);
		r.run("testFormat", "format, version, mode sconosciuti; JSON non valido; campi mancanti o non base64", BYOKAwsKmsModeTest::testFormat);
		r.run("testTampering", "intestazione o contenuto alterati: AAD in envelope, context in direct", BYOKAwsKmsModeTest::testTampering);
		r.run("testContext", "context fisso (aws.context), aggiuntivo (es. govway_vault -context), conflitto, context da ${kms:..}", BYOKAwsKmsModeTest::testContext);
		r.run("testExpectedContext", "aws.expectedContext assente, corretto, errato (senza chiamare KMS)", BYOKAwsKmsModeTest::testExpectedContext);
		r.run("testExpectedKeyId", "aws.kms.keyId in decifratura: chiave attesa, IncorrectKeyException se diversa", BYOKAwsKmsModeTest::testExpectedKeyId);
		r.run("testKeyIdForms", "aws.kms.keyId come alias, identificativo o ARN, in cifratura (direct ed envelope) e come chiave attesa in decifratura", BYOKAwsKmsModeTest::testKeyIdForms);
		r.run("testVariablesInProperties", "parametri del KMS (${kms:..}) nella chiave, in cifratura e come chiave attesa in decifratura", BYOKAwsKmsModeTest::testVariablesInProperties);
		r.run("testCredentialsSources", "credentials.source static, instanceProfile (IMDS simulato) e assumeRole (STS simulato); sorgente sconosciuta", BYOKAwsKmsModeTest::testCredentialsSources);
		r.run("testRetry", "aws.kms.retry true (default) e false", BYOKAwsKmsModeTest::testRetry);
		r.run("testFailover", "aws.region con due regioni: failover su 5xx, nessun failover su 4xx", BYOKAwsKmsModeTest::testFailover);
		r.run("testInvalidConfiguration", "encryptionMode aws-kms; regione, chiave, wrapMode, variabili non ammesse", BYOKAwsKmsModeTest::testInvalidConfiguration);
		r.end();
	}

	/* === Configurazione === */

	private static class TestBYOKConfig extends BYOKConfig {
		private static final long serialVersionUID = 1L;
		TestBYOKConfig(String id, Properties p) throws UtilsException {
			super(id, p, LOG, BYOKCostanti.PROPERTY_PREFIX_KMS);
		}
	}

	private static AWSMockServer mock() throws java.io.IOException {
		AWSMockServer m = new AWSMockServer();
		m.setKmsCallerCredentials(new AWSCredentials(AK, SK));
		return m;
	}

	/** Proprietà di base di un KMS 'aws-kms' verso il simulatore (credenziali statiche). */
	private static Properties base(String id, String mode, AWSMockServer m) {
		Properties p = new Properties();
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_TYPE, id);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LABEL, id);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_MODE, mode);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_ENCRYPTION_MODE, BYOKCostanti.PROPERTY_ENCRYPTION_MODE_AWS_KMS);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_INPUT + "param1" + BYOKCostanti.PROPERTY_SUFFIX_INPUT_NAME, ENTE);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_INPUT + "param1" + BYOKCostanti.PROPERTY_SUFFIX_INPUT_LABEL, ENTE);
		p.setProperty(AWSKmsCostanti.PROPERTY_REGION, AWSMockServer.STS_REGION);
		p.setProperty(AWSKmsCostanti.PROPERTY_ENDPOINT, m.getUrl() + AWSMockServer.KMS_PATH);
		p.setProperty(AWSKmsCostanti.PROPERTY_RETRY_WAIT_MS, "10");
		p.setProperty(CREDENTIALS_SOURCE, "static");
		p.setProperty("aws.credentials.accessKeyId", AK);
		p.setProperty("aws.credentials.secretAccessKey", SK);
		if (WRAP.equals(mode)) {
			p.setProperty(KEY_ID_PROPERTY, KEY_ID);
			p.setProperty(CONTEXT + USO, KEYSTORE);
			p.setProperty(CONTEXT + ENTE, "${kms:" + ENTE + "}");
		}
		return p;
	}

	private static byte[] run(Properties p, String id, byte[] data, Map<String, String> extraContext) throws UtilsException {
		BYOKConfig config = new TestBYOKConfig(id, p);
		BYOKRequestParams params = new BYOKRequestParams();
		params.setConfig(config);
		Map<String, String> in = new HashMap<>();
		in.put(ENTE, COMUNE_X);
		params.setInputMap(in);
		params.setDynamicMap(new HashMap<>());
		params.setKeyIdentity(id);
		BYOKInstance instance = BYOKInstance.newInstance(LOG, params, data);
		return BYOKAwsKmsEngine.process(instance, extraContext, LOG);
	}

	private static byte[] wrap(Properties p, byte[] data) throws UtilsException {
		return run(p, ID_WRAP, data, null);
	}

	private static byte[] unwrap(Properties p, byte[] data) throws UtilsException {
		return run(p, ID_UNWRAP, data, null);
	}

	private static byte[] data(int size) {
		byte[] b = new byte[size];
		Arrays.fill(b, (byte) 'k');
		return b;
	}

	private static String mode(byte[] content) throws UtilsException {
		return BYOKAwsKmsContent.parse(content).getMode();
	}

	private static void roundTrip(AWSMockServer m, Properties wrap, int size, String expectedMode, String expectedOperation) throws UtilsException {
		byte[] d = data(size);
		byte[] c = wrap(wrap, d);
		AWSSignatureV4Test.assertEquals(size + " byte: modalità", expectedMode, mode(c));
		AWSSignatureV4Test.assertEquals(size + " byte: operazione KMS", expectedOperation, m.getLastKmsOperation());
		AWSSignatureV4Test.assertTrue(size + " byte: decifrato", Arrays.equals(d, unwrap(base(ID_UNWRAP, UNWRAP, m), c)));
		AWSSignatureV4Test.assertEquals("decifratura con Decrypt", DECRYPT, m.getLastKmsOperation());
	}

	/* === Test === */

	public static void testWrapModeAuto() throws Exception {
		try (AWSMockServer m = mock()) {
			Properties w = base(ID_WRAP, WRAP, m);
			roundTrip(m, w, MAX, BYOKAwsKmsContent.MODE_DIRECT, ENCRYPT);
			roundTrip(m, w, MAX + 1, BYOKAwsKmsContent.MODE_ENVELOPE, GENERATE_DATA_KEY);
			w.setProperty(WRAP_MODE, "AUTO");
			roundTrip(m, w, 1, BYOKAwsKmsContent.MODE_DIRECT, ENCRYPT);
			AWSSignatureV4Test.assertTrue("PKCS12 grande (50 KB) in envelope", BYOKAwsKmsContent.MODE_ENVELOPE.equals(mode(wrap(w, data(50 * 1024)))));
		}
	}

	public static void testWrapModeDirect() throws Exception {
		try (AWSMockServer m = mock()) {
			Properties w = base(ID_WRAP, WRAP, m);
			w.setProperty(WRAP_MODE, BYOKCostanti.AWS_KMS_WRAP_MODE_DIRECT);
			roundTrip(m, w, MAX, BYOKAwsKmsContent.MODE_DIRECT, ENCRYPT);
			int before = m.getKmsRequests();
			AWSKmsProviderTest.expect("4097 byte in direct", UtilsException.class, "exceeds the 4096 bytes accepted by kms:Encrypt", () -> wrap(w, data(MAX + 1)));
			AWSSignatureV4Test.assertEquals("nessuna chiamata a KMS", before, m.getKmsRequests());
		}
	}

	public static void testWrapModeEnvelope() throws Exception {
		try (AWSMockServer m = mock()) {
			Properties w = base(ID_WRAP, WRAP, m);
			w.setProperty(WRAP_MODE, BYOKCostanti.AWS_KMS_WRAP_MODE_ENVELOPE);
			roundTrip(m, w, 10, BYOKAwsKmsContent.MODE_ENVELOPE, GENERATE_DATA_KEY);
			roundTrip(m, w, MAX + 1, BYOKAwsKmsContent.MODE_ENVELOPE, GENERATE_DATA_KEY);
			byte[] c = wrap(w, data(10));
			AWSSignatureV4Test.assertTrue("nessun dato in chiaro nel contenuto", !new String(c, StandardCharsets.UTF_8).contains("kkkkkkkkkk"));
			// stessa policy di decifratura per contenuti direct ed envelope
			Properties d = base(ID_WRAP, WRAP, m);
			d.setProperty(WRAP_MODE, BYOKCostanti.AWS_KMS_WRAP_MODE_DIRECT);
			byte[] direct = wrap(d, data(10));
			Properties u = base(ID_UNWRAP, UNWRAP, m);
			AWSSignatureV4Test.assertTrue("direct ed envelope con la stessa policy", Arrays.equals(unwrap(u, c), unwrap(u, direct)));
		}
	}

	private static byte[] edit(byte[] content, String field, String value) throws UtilsException {
		ObjectNode n = (ObjectNode) JSONUtils.getInstance().getAsNode(content);
		if (value == null) {
			n.remove(field);
		} else {
			n.put(field, value);
		}
		return JSONUtils.getInstance().toByteArray(n);
	}

	public static void testFormat() throws Exception {
		try (AWSMockServer m = mock()) {
			byte[] c = wrap(base(ID_WRAP, WRAP, m), data(10));
			Properties u = base(ID_UNWRAP, UNWRAP, m);
			AWSKmsProviderTest.expect("non JSON", UtilsException.class, "not a JSON document", () -> unwrap(u, "abc".getBytes(StandardCharsets.UTF_8)));
			AWSKmsProviderTest.expect("format", UtilsException.class, "is not 'govway-kms'", () -> unwrap(u, edit(c, "format", "altro")));
			ObjectNode v = (ObjectNode) JSONUtils.getInstance().getAsNode(c);
			v.put("version", 2);
			AWSKmsProviderTest.expect("version", UtilsException.class, "unsupported version '2'", () -> unwrap(u, JSONUtils.getInstance().toByteArray(v)));
			AWSKmsProviderTest.expect("mode", UtilsException.class, "unsupported mode 'hybrid'", () -> unwrap(u, edit(c, MODE_FIELD, "hybrid")));
			AWSKmsProviderTest.expect("ciphertext mancante", UtilsException.class, "field 'ciphertext' missing", () -> unwrap(u, edit(c, CIPHERTEXT, null)));
			AWSKmsProviderTest.expect("ciphertext non base64", UtilsException.class, "field 'ciphertext' is not base64", () -> unwrap(u, edit(c, CIPHERTEXT, "%%%")));
			AWSSignatureV4Test.assertTrue("riconoscimento del formato", BYOKAwsKmsContent.isContent(c) && !BYOKAwsKmsContent.isContent("x".getBytes(StandardCharsets.UTF_8)));
		}
	}

	public static void testTampering() throws Exception {
		try (AWSMockServer m = mock()) {
			Properties w = base(ID_WRAP, WRAP, m);
			w.setProperty(WRAP_MODE, BYOKCostanti.AWS_KMS_WRAP_MODE_ENVELOPE);
			byte[] e = wrap(w, data(100));
			Properties u = base(ID_UNWRAP, UNWRAP, m);
			// envelope: la chiave nell'intestazione fa parte dell'AAD
			AWSKmsProviderTest.expect("envelope, keyId alterato", UtilsException.class, "Integrity check", () -> unwrap(u, edit(e, "keyId", "alias/altra")));
			ObjectNode n = (ObjectNode) JSONUtils.getInstance().getAsNode(e);
			byte[] ct = java.util.Base64.getDecoder().decode(n.get(CIPHERTEXT).asText());
			ct[0] ^= 1;
			n.put(CIPHERTEXT, java.util.Base64.getEncoder().encodeToString(ct));
			AWSKmsProviderTest.expect("envelope, contenuto alterato", UtilsException.class, "Integrity check", () -> unwrap(u, JSONUtils.getInstance().toByteArray(n)));
			// direct: il context alterato non corrisponde a quello di cifratura
			byte[] d = wrap(base(ID_WRAP, WRAP, m), data(100));
			ObjectNode dn = (ObjectNode) JSONUtils.getInstance().getAsNode(d);
			((ObjectNode) dn.get("encryptionContext")).put(ENTE, "comune-y");
			AWSKmsProviderTest.expect("direct, context alterato", UtilsException.class, "InvalidCiphertextException", () -> unwrap(u, JSONUtils.getInstance().toByteArray(dn)));
		}
	}

	public static void testContext() throws Exception {
		try (AWSMockServer m = mock()) {
			Properties w = base(ID_WRAP, WRAP, m);
			byte[] c = run(w, ID_WRAP, data(10), Map.of("scopo", "pdnd"));
			Map<String, String> ctx = BYOKAwsKmsContent.parse(c).getEncryptionContext();
			AWSSignatureV4Test.assertEquals("context: fisso, da ${kms:ente} e aggiuntivo", Map.of(USO, KEYSTORE, ENTE, COMUNE_X, "scopo", "pdnd"), ctx);
			AWSSignatureV4Test.assertTrue("decifrato con il context del contenuto", Arrays.equals(data(10), unwrap(base(ID_UNWRAP, UNWRAP, m), c)));
			AWSKmsProviderTest.expect("conflitto", UtilsException.class, "defined with different values", () -> run(w, ID_WRAP, data(10), Map.of(USO, "altro")));
			// stesso valore: nessun conflitto
			run(w, ID_WRAP, data(10), Map.of(USO, KEYSTORE));
			// context fisso dei segreti su DB (nessun context aggiuntivo)
			Properties db = base(ID_WRAP, WRAP, m);
			db.remove(CONTEXT + ENTE);
			db.setProperty(CONTEXT + USO, "db-secrets");
			AWSSignatureV4Test.assertEquals("segreti su DB", Map.of(USO, "db-secrets"), BYOKAwsKmsContent.parse(wrap(db, data(10))).getEncryptionContext());
		}
	}

	public static void testExpectedContext() throws Exception {
		try (AWSMockServer m = mock()) {
			byte[] c = wrap(base(ID_WRAP, WRAP, m), data(10));
			Properties u = base(ID_UNWRAP, UNWRAP, m);
			unwrap(u, c);
			u.setProperty(EXPECTED + USO, KEYSTORE);
			u.setProperty(EXPECTED + ENTE, "${kms:" + ENTE + "}");
			AWSSignatureV4Test.assertTrue("context atteso corretto (fisso e ${kms:..})", Arrays.equals(data(10), unwrap(u, c)));
			u.setProperty(EXPECTED + ENTE, "comune-y");
			int before = m.getKmsRequests();
			AWSKmsProviderTest.expect("context atteso errato", UtilsException.class, "does not contain the expected 'ente=comune-y'", () -> unwrap(u, c));
			AWSSignatureV4Test.assertEquals("nessuna chiamata a KMS", before, m.getKmsRequests());
			u.remove(EXPECTED + ENTE);
			u.setProperty(EXPECTED + "assente", "x");
			AWSKmsProviderTest.expect("chiave attesa assente", UtilsException.class, "does not contain the expected 'assente=x'", () -> unwrap(u, c));
		}
	}

	public static void testExpectedKeyId() throws Exception {
		try (AWSMockServer m = mock()) {
			byte[] c = wrap(base(ID_WRAP, WRAP, m), data(10));
			Properties u = base(ID_UNWRAP, UNWRAP, m);
			u.setProperty(KEY_ID_PROPERTY, KEY_ID);
			AWSSignatureV4Test.assertTrue("chiave attesa", Arrays.equals(data(10), unwrap(u, c)));
			u.setProperty(KEY_ID_PROPERTY, "alias/altra");
			AWSKmsProviderTest.expect("chiave diversa", UtilsException.class, "IncorrectKeyException", () -> unwrap(u, c));
		}
	}

	/** Le proprietà 'aws.*' accettano le variabili dei KMS: la chiave dipende dal parametro 'ente' della richiesta. */
	public static void testVariablesInProperties() throws Exception {
		try (AWSMockServer m = mock()) {
			m.addKmsSymmetricKey("alias/" + COMUNE_X);
			m.addKmsSymmetricKey(KEY_ID);
			Properties w = base(ID_WRAP, WRAP, m);
			w.setProperty(KEY_ID_PROPERTY, "alias/${kms:" + ENTE + "}");
			byte[] c = wrap(w, data(10));
			AWSSignatureV4Test.assertEquals("chiave risolta dal parametro", "alias/" + COMUNE_X, BYOKAwsKmsContent.parse(c).getKeyId());
			Properties u = base(ID_UNWRAP, UNWRAP, m);
			u.setProperty(KEY_ID_PROPERTY, "alias/${kms:" + ENTE + "}");
			AWSSignatureV4Test.assertTrue("chiave attesa risolta dal parametro", Arrays.equals(data(10), unwrap(u, c)));
			// la chiave attesa risolta non corrisponde a quella del contenuto cifrato con un'altra chiave
			Properties other = base(ID_WRAP, WRAP, m);
			byte[] c2 = wrap(other, data(10));
			AWSKmsProviderTest.expect("chiave attesa risolta diversa", UtilsException.class, "IncorrectKeyException", () -> unwrap(u, c2));
		}
	}

	/** La stessa chiave KMS indicata tramite alias, identificativo o ARN: KMS le considera equivalenti. */
	public static void testKeyIdForms() throws Exception {
		try (AWSMockServer m = mock()) {
			String arn = m.addKmsSymmetricKey(KEY_ID);
			String id = arn.substring(arn.lastIndexOf('/') + 1);
			m.addKmsSymmetricKey("alias/altra");
			String[] forms = { KEY_ID, id, arn };
			for (String wrapMode : new String[] { BYOKCostanti.AWS_KMS_WRAP_MODE_DIRECT, BYOKCostanti.AWS_KMS_WRAP_MODE_ENVELOPE }) {
				for (String wrapKeyId : forms) {
					Properties w = base(ID_WRAP, WRAP, m);
					w.setProperty(KEY_ID_PROPERTY, wrapKeyId);
					w.setProperty(WRAP_MODE, wrapMode);
					byte[] c = wrap(w, data(10));
					AWSSignatureV4Test.assertEquals("modalità " + wrapMode, wrapMode, mode(c));
					AWSSignatureV4Test.assertEquals("chiave registrata nel contenuto", wrapKeyId, BYOKAwsKmsContent.parse(c).getKeyId());
					// senza chiave attesa e con la chiave attesa in ciascuna forma
					Properties u = base(ID_UNWRAP, UNWRAP, m);
					AWSSignatureV4Test.assertTrue("decifratura senza chiave attesa (" + wrapKeyId + ")", Arrays.equals(data(10), unwrap(u, c)));
					for (String expectedKeyId : forms) {
						u.setProperty(KEY_ID_PROPERTY, expectedKeyId);
						AWSSignatureV4Test.assertTrue("cifrato con " + wrapKeyId + ", atteso " + expectedKeyId, Arrays.equals(data(10), unwrap(u, c)));
					}
					u.setProperty(KEY_ID_PROPERTY, "alias/altra");
					AWSKmsProviderTest.expect("chiave attesa diversa (" + wrapMode + ")", UtilsException.class, "IncorrectKeyException", () -> unwrap(u, c));
				}
			}
		}
	}

	public static void testCredentialsSources() throws Exception {
		try (AWSMockServer m = mock()) {
			m.setKmsAcceptKnownCredentials(true);
			// static
			byte[] c = wrap(base(ID_WRAP, WRAP, m), data(10));
			AWSSignatureV4Test.assertEquals("static", AK, m.getLastKmsAccessKeyId());
			// instanceProfile (IMDSv2 simulato)
			AWSCredentialsProviderFactory.reset();
			Properties ip = base(ID_UNWRAP, UNWRAP, m);
			ip.setProperty(CREDENTIALS_SOURCE, "instanceProfile");
			ip.remove("aws.credentials.accessKeyId");
			ip.remove("aws.credentials.secretAccessKey");
			ip.setProperty("aws.credentials.instanceProfile.endpoint", m.getUrl());
			AWSSignatureV4Test.assertTrue("instanceProfile", Arrays.equals(data(10), unwrap(ip, c)));
			AWSSignatureV4Test.assertTrue("credenziali dall'IMDS", m.getImdsCredentialsRequests() > 0 && !AK.equals(m.getLastKmsAccessKeyId()));
			AWSSignatureV4Test.assertEquals("firma con le credenziali dell'IMDS", "ok", m.getLastKmsSignatureCheck());
			// assumeRole (STS simulato) con credenziali statiche di partenza
			AWSCredentialsProviderFactory.reset();
			m.setStsCallerCredentials(new AWSCredentials(AK, SK));
			Properties ar = base(ID_UNWRAP, UNWRAP, m);
			ar.setProperty("aws.credentials.assumeRole.roleArn", "arn:aws:iam::123456789012:role/govway-runtime");
			ar.setProperty("aws.credentials.assumeRole.stsEndpoint", m.getUrl() + AWSMockServer.STS_PATH);
			AWSSignatureV4Test.assertTrue("assumeRole", Arrays.equals(data(10), unwrap(ar, c)));
			AWSSignatureV4Test.assertEquals("credenziali emesse da STS", AWSMockServer.STS_ISSUED_ACCESS_KEY_ID, m.getLastKmsAccessKeyId());
			AWSSignatureV4Test.assertTrue("una chiamata a STS", m.getStsRequests() > 0);
			// sorgente sconosciuta
			Properties bad = base(ID_UNWRAP, UNWRAP, m);
			bad.setProperty(CREDENTIALS_SOURCE, "boh");
			AWSKmsProviderTest.expect("sorgente sconosciuta", UtilsException.class, "boh", () -> unwrap(bad, c));
		} finally {
			AWSCredentialsProviderFactory.reset();
		}
	}

	public static void testRetry() throws Exception {
		try (AWSMockServer m = mock()) {
			byte[] c = wrap(base(ID_WRAP, WRAP, m), data(10));
			Properties u = base(ID_UNWRAP, UNWRAP, m);
			m.failNextKms(1, 500, KMS_INTERNAL, SIMULATED);
			AWSSignatureV4Test.assertTrue("retry di default", Arrays.equals(data(10), unwrap(u, c)));
			u.setProperty(AWSKmsCostanti.PROPERTY_RETRY, "false");
			m.failNextKms(1, 500, KMS_INTERNAL, SIMULATED);
			AWSKmsProviderTest.expect("retry=false", UtilsException.class, KMS_INTERNAL, () -> unwrap(u, c));
		}
	}

	public static void testFailover() throws Exception {
		try (AWSMockServer m1 = mock(); AWSMockServer m2 = mock()) {
			m2.setKmsRegion("eu-south-1");
			byte[] c = wrap(base(ID_WRAP, WRAP, m1), data(10));
			Properties u = base(ID_UNWRAP, UNWRAP, m1);
			u.setProperty(AWSKmsCostanti.PROPERTY_REGION, AWSMockServer.STS_REGION + ",eu-south-1");
			u.setProperty(AWSKmsCostanti.PROPERTY_ENDPOINT + ".eu-south-1", m2.getUrl() + AWSMockServer.KMS_PATH);
			u.setProperty(AWSKmsCostanti.PROPERTY_RETRY, "false");
			m1.failNextKms(1, 503, "ServiceUnavailableException", SIMULATED);
			AWSSignatureV4Test.assertTrue("failover", Arrays.equals(data(10), unwrap(u, c)));
			AWSSignatureV4Test.assertEquals("seconda regione", 1, m2.getKmsRequests());
			m1.failNextKms(1, 400, "AccessDeniedException", "denied");
			AWSKmsProviderTest.expect("nessun failover su 4xx", UtilsException.class, "AccessDeniedException", () -> unwrap(u, c));
			AWSSignatureV4Test.assertEquals("seconda regione non usata", 1, m2.getKmsRequests());
		}
	}

	public static void testInvalidConfiguration() throws Exception {
		try (AWSMockServer m = mock()) {
			AWSSignatureV4Test.assertEquals("encryptionMode", BYOKEncryptionMode.AWS_KMS, new TestBYOKConfig(ID_WRAP, base(ID_WRAP, WRAP, m)).getEncryptionMode());
			Properties noRegion = base(ID_UNWRAP, UNWRAP, m);
			noRegion.remove(AWSKmsCostanti.PROPERTY_REGION);
			AWSKmsProviderTest.expect("regione", UtilsException.class, "'kms." + ID_UNWRAP + ".aws.region' undefined", () -> new TestBYOKConfig(ID_UNWRAP, noRegion));
			Properties noKey = base(ID_WRAP, WRAP, m);
			noKey.remove(KEY_ID_PROPERTY);
			AWSKmsProviderTest.expect("chiave in cifratura", UtilsException.class, "aws.kms.keyId' undefined", () -> new TestBYOKConfig(ID_WRAP, noKey));
			Properties badMode = base(ID_WRAP, WRAP, m);
			badMode.setProperty(WRAP_MODE, "hybrid");
			AWSKmsProviderTest.expect("wrapMode", UtilsException.class, "'auto', 'direct' or 'envelope' expected", () -> new TestBYOKConfig(ID_WRAP, badMode));
			Properties busta = base(ID_UNWRAP, UNWRAP, m);
			busta.setProperty(EXPECTED + ENTE, "${busta:mittente}");
			AWSKmsProviderTest.expect("variabile della richiesta nel context atteso", UtilsException.class, "variable 'busta' not allowed", () -> new TestBYOKConfig(ID_UNWRAP, busta));
			Properties header = base(ID_UNWRAP, UNWRAP, m);
			header.setProperty(EXPECTED + ENTE, "?{header:x}");
			AWSKmsProviderTest.expect("variabile opzionale della richiesta", UtilsException.class, "variable 'header' not allowed", () -> new TestBYOKConfig(ID_UNWRAP, header));
			Properties env = base(ID_UNWRAP, UNWRAP, m);
			env.setProperty(EXPECTED + ENTE, "${envj:read(GOVWAY_ENTE)}");
			env.setProperty(EXPECTED + USO, "${system:govway.uso}");
			new TestBYOKConfig(ID_UNWRAP, env);
			Properties kmsKey = base(ID_WRAP, WRAP, m);
			kmsKey.setProperty(CONTEXT + "x", BYOKCostanti.VARIABILE_KMS_KEY);
			AWSKmsProviderTest.expect("contenuto nella configurazione", UtilsException.class, "the content to be encrypted cannot be used", () -> new TestBYOKConfig(ID_WRAP, kmsKey));
			Properties badMode2 = base(ID_WRAP, WRAP, m);
			badMode2.setProperty(BYOKCostanti.PROPERTY_SUFFIX_ENCRYPTION_MODE, "aws");
			AWSKmsProviderTest.expect("encryptionMode sconosciuto", UtilsException.class, "encryptionMode", () -> new TestBYOKConfig(ID_WRAP, badMode2));
		}
	}

}
