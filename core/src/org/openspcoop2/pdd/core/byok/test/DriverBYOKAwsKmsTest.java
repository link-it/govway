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
package org.openspcoop2.pdd.core.byok.test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.openspcoop2.core.byok.BYOKUtilities;
import org.openspcoop2.core.byok.BYOKWrappedValue;
import org.openspcoop2.pdd.core.byok.DriverBYOK;
import org.openspcoop2.pdd.core.dynamic.Costanti;
import org.openspcoop2.security.SecurityException;
import org.openspcoop2.security.keystore.StoreUtils;
import org.openspcoop2.utils.DynamicStringReplace;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.byok.BYOKAwsKmsContent;
import org.openspcoop2.utils.certificate.byok.BYOKInstance;
import org.openspcoop2.utils.certificate.byok.BYOKManager;
import org.openspcoop2.utils.certificate.byok.BYOKRequestParams;
import org.openspcoop2.utils.certificate.byok.BYOKShortFormVariables;
import org.openspcoop2.utils.random.RandomUtilities;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.test.AWSMockServer;
import org.slf4j.Logger;

import static org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test.assertEquals;
import static org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test.assertTrue;

/**
 * Modalità BYOK 'aws-kms' nel gateway, contro il simulatore AWS KMS (nessun accesso ad AWS):
 * <ul>
 * <li>informazioni sensibili: wrap e unwrap tramite security engine ({@link DriverBYOK}), con il prefisso della policy;</li>
 * <li>keystore: cifratura con context aggiuntivo ({@link DriverBYOK#processInstance(BYOKInstance, boolean, Map)}, come
 * l'opzione '-context' di govway_vault) e decifratura al caricamento ({@link StoreUtils#unwrapBYOK}, {@code BYOKStore}),
 * anche di un contenuto cifrato tramite security engine (con il prefisso);</li>
 * <li>context atteso non presente: errore senza invocare KMS.</li>
 * </ul>
 * Il BYOKManager è un singleton: la configurazione viene caricata una sola volta per JVM.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class DriverBYOKAwsKmsTest {

	public static final String TEST_SECRETS = "secrets";
	public static final String TEST_KEYSTORE = "keystore";
	public static final String TEST_KEYSTORE_SECURITY = "keystoreSecurity";
	public static final String TEST_EXPECTED_CONTEXT = "expectedContext";
	public static final String TEST_EXPECTED_CONTEXT_VARIABLES = "expectedContextVariables";
	public static final String TEST_SHORT_FORM_VARIABLES = "shortFormVariables";
	public static final String TEST_SHORT_FORM_READERS = "shortFormReaders";

	private static final Logger LOG = LoggerWrapperFactory.getLogger(DriverBYOKAwsKmsTest.class);

	private static final String AK = "AKIDEXAMPLE";
	private static final String SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
	private static final String KEY_ID = "alias/govway-test-byok";

	private static final String SECURITY_POLICY = "gw-aws-kms-test";
	private static final String KMS_WRAP = "aws-kms-test-wrap";
	private static final String KMS_UNWRAP = "aws-kms-test-unwrap";
	private static final String KMS_KEYSTORE_WRAP = "aws-kms-test-keystore-wrap";
	private static final String KMS_KEYSTORE_UNWRAP = "aws-kms-test-keystore-unwrap";
	private static final String KMS_VARIABLES_UNWRAP = "aws-kms-test-variables-unwrap";
	private static final String KMS_SYSTEM_UNWRAP = "aws-kms-test-system-unwrap";
	private static final String KMS_SHORT_FORM_UNWRAP = "aws-kms-test-shortform-unwrap";
	private static final String KMS_SYSTEM_SHORT_FORM_UNWRAP = "aws-kms-test-system-shortform-unwrap";
	private static final String JAVA_PROPERTY = "govway.test.byok.aws.java";
	/** Nel BYOK le variabili si indicano nella forma read(..): la forma breve ${envj:NOME} non viene convertita. */
	private static final String ENVJ_PROPERTY = "govway.test.byok.aws.envj";
	private static final String ENV_VARIABLE = "PATH";

	private static final String ENTE = "ente";
	private static final String ENTE_VALUE = "core-test";
	private static final String USO = "uso";
	private static final String USO_VALUE = "db-secrets";
	private static final String FILE = "file";
	private static final String FILE_VALUE = "keystore";

	private static AWSMockServer mock;

	@FunctionalInterface
	private interface TestBody {
		void run() throws Exception;
	}

	private static Map<String, TestBody> tests() {
		Map<String, TestBody> tests = new LinkedHashMap<>();
		tests.put(TEST_SECRETS, DriverBYOKAwsKmsTest::testSecrets);
		tests.put(TEST_KEYSTORE, DriverBYOKAwsKmsTest::testKeystore);
		tests.put(TEST_KEYSTORE_SECURITY, DriverBYOKAwsKmsTest::testKeystoreSecurity);
		tests.put(TEST_EXPECTED_CONTEXT, DriverBYOKAwsKmsTest::testExpectedContext);
		tests.put(TEST_EXPECTED_CONTEXT_VARIABLES, DriverBYOKAwsKmsTest::testExpectedContextVariables);
		tests.put(TEST_SHORT_FORM_VARIABLES, DriverBYOKAwsKmsTest::testShortFormVariables);
		tests.put(TEST_SHORT_FORM_READERS, DriverBYOKAwsKmsTest::testShortFormReaders);
		return tests;
	}

	public static void main(String[] args) throws Exception {
		String test = args != null && args.length > 0 ? args[0] : null;
		init();
		for (Map.Entry<String, TestBody> entry : tests().entrySet()) {
			if (test == null || entry.getKey().equals(test)) {
				entry.getValue().run();
			}
		}
		System.out.println("Test '" + (test == null ? "all" : test) + "' ok");
		if (test == null) {
			// esecuzione completa da riga di comando: il simulatore (thread non daemon) va chiuso per terminare la JVM;
			// con un singolo test (wrapper TestNG) resta attivo per i test successivi, come il BYOKManager
			mock.close();
		}
	}

	private static synchronized void init() throws IOException, UtilsException {
		if (mock != null) {
			return;
		}
		if (BYOKManager.getInstance() != null) {
			throw new UtilsException("BYOKManager already initialized in this JVM");
		}
		mock = new AWSMockServer();
		mock.setKmsCallerCredentials(new AWSCredentials(AK, SK));
		File f = File.createTempFile("byok-aws-kms", ".properties");
		f.deleteOnExit();
		Files.writeString(f.toPath(), byokProperties(mock.getUrl() + AWSMockServer.KMS_PATH), StandardCharsets.UTF_8);
		BYOKManager.init(f, true, LOG);
	}

	private static final String SECURITY_PREFIX = "security." + SECURITY_POLICY + ".";
	private static final String MODE_WRAP = "wrap";
	private static final String MODE_UNWRAP = "unwrap";
	private static final String KMS_PARAM = "${kms:";
	private static final String AWS_CONTEXT = "aws.context.";
	private static final String AWS_EXPECTED_CONTEXT = "aws.expectedContext.";
	private static final String AWS_KEY_ID = "aws.kms.keyId";

	private static String byokProperties(String endpoint) {
		StringBuilder sb = new StringBuilder();
		line(sb, SECURITY_PREFIX + "kms.wrap", KMS_WRAP);
		line(sb, SECURITY_PREFIX + "kms.unwrap", KMS_UNWRAP);
		line(sb, SECURITY_PREFIX + "kms.param." + ENTE, ENTE_VALUE);
		line(sb, SECURITY_PREFIX + "kms.param." + USO, USO_VALUE);
		// informazioni sensibili: context dai parametri del security engine
		kms(sb, KMS_WRAP, MODE_WRAP, endpoint, true);
		kmsLine(sb, KMS_WRAP, AWS_KEY_ID, KEY_ID);
		kmsLine(sb, KMS_WRAP, AWS_CONTEXT + ENTE, KMS_PARAM + ENTE + "}");
		kmsLine(sb, KMS_WRAP, AWS_CONTEXT + USO, KMS_PARAM + USO + "}");
		kms(sb, KMS_UNWRAP, MODE_UNWRAP, endpoint, true);
		kmsLine(sb, KMS_UNWRAP, AWS_KEY_ID, KEY_ID);
		kmsLine(sb, KMS_UNWRAP, AWS_EXPECTED_CONTEXT + ENTE, KMS_PARAM + ENTE + "}");
		kmsLine(sb, KMS_UNWRAP, AWS_EXPECTED_CONTEXT + USO, KMS_PARAM + USO + "}");
		// keystore: envelope e context aggiuntivo atteso in decifratura
		kms(sb, KMS_KEYSTORE_WRAP, MODE_WRAP, endpoint, false);
		kmsLine(sb, KMS_KEYSTORE_WRAP, AWS_KEY_ID, KEY_ID);
		kmsLine(sb, KMS_KEYSTORE_WRAP, "aws.kms.wrapMode", "envelope");
		kmsLine(sb, KMS_KEYSTORE_WRAP, AWS_CONTEXT + ENTE, ENTE_VALUE);
		kms(sb, KMS_KEYSTORE_UNWRAP, MODE_UNWRAP, endpoint, false);
		kmsLine(sb, KMS_KEYSTORE_UNWRAP, AWS_EXPECTED_CONTEXT + ENTE, ENTE_VALUE);
		kmsLine(sb, KMS_KEYSTORE_UNWRAP, AWS_EXPECTED_CONTEXT + FILE, FILE_VALUE);
		// context atteso dalle variabili di GovWay ammesse: proprietà java, variabili d'ambiente, envj (ambiente o java)
		kms(sb, KMS_VARIABLES_UNWRAP, MODE_UNWRAP, endpoint, false);
		kmsLine(sb, KMS_VARIABLES_UNWRAP, AWS_EXPECTED_CONTEXT + ENTE, ENTE_VALUE);
		kmsLine(sb, KMS_VARIABLES_UNWRAP, AWS_EXPECTED_CONTEXT + "java", "${java:read(" + JAVA_PROPERTY + ")}");
		kmsLine(sb, KMS_VARIABLES_UNWRAP, AWS_EXPECTED_CONTEXT + "env", "${env:read(" + ENV_VARIABLE + ")}");
		kmsLine(sb, KMS_VARIABLES_UNWRAP, AWS_EXPECTED_CONTEXT + "envj", "${envj:read(" + ENVJ_PROPERTY + ")}");
		// proprietà di sistema di GovWay (configurazione): non disponibili senza la configurazione del gateway
		kms(sb, KMS_SYSTEM_UNWRAP, MODE_UNWRAP, endpoint, false);
		kmsLine(sb, KMS_SYSTEM_UNWRAP, AWS_EXPECTED_CONTEXT + "system", "${system:read(govway.test.byok.aws.system)}");
		// stesse variabili nella forma breve ${env:NOME}, tradotta in ${env:read(NOME)}
		kms(sb, KMS_SHORT_FORM_UNWRAP, MODE_UNWRAP, endpoint, false);
		kmsLine(sb, KMS_SHORT_FORM_UNWRAP, AWS_EXPECTED_CONTEXT + ENTE, ENTE_VALUE);
		kmsLine(sb, KMS_SHORT_FORM_UNWRAP, AWS_EXPECTED_CONTEXT + "java", "${java:" + JAVA_PROPERTY + "}");
		kmsLine(sb, KMS_SHORT_FORM_UNWRAP, AWS_EXPECTED_CONTEXT + "env", "${env:" + ENV_VARIABLE + "}");
		kmsLine(sb, KMS_SHORT_FORM_UNWRAP, AWS_EXPECTED_CONTEXT + "envj", "${envj:" + ENVJ_PROPERTY + "}");
		kms(sb, KMS_SYSTEM_SHORT_FORM_UNWRAP, MODE_UNWRAP, endpoint, false);
		kmsLine(sb, KMS_SYSTEM_SHORT_FORM_UNWRAP, AWS_EXPECTED_CONTEXT + "system", "${system:govway.test.byok.aws.system}");
		return sb.toString();
	}

	private static void kms(StringBuilder sb, String id, String mode, String endpoint, boolean params) {
		kmsLine(sb, id, "label", id);
		kmsLine(sb, id, "type", id);
		kmsLine(sb, id, "mode", mode);
		kmsLine(sb, id, "encryptionMode", "aws-kms");
		if (params) {
			kmsLine(sb, id, "input.param1.name", ENTE);
			kmsLine(sb, id, "input.param1.label", ENTE);
			kmsLine(sb, id, "input.param2.name", USO);
			kmsLine(sb, id, "input.param2.label", USO);
		}
		kmsLine(sb, id, "aws.region", AWSMockServer.STS_REGION);
		kmsLine(sb, id, "aws.kms.endpoint", endpoint);
		kmsLine(sb, id, "aws.credentials.source", "static");
		kmsLine(sb, id, "aws.credentials.accessKeyId", AK);
		kmsLine(sb, id, "aws.credentials.secretAccessKey", SK);
	}

	private static void kmsLine(StringBuilder sb, String id, String name, String value) {
		line(sb, "kms." + id + "." + name, value);
	}

	private static void line(StringBuilder sb, String name, String value) {
		sb.append(name).append('=').append(value).append('\n');
	}

	/** Informazioni sensibili: wrap con il prefisso del security engine (direct) e unwrap. */
	public static void testSecrets() throws Exception {
		init();
		DriverBYOK driver = new DriverBYOK(LOG, SECURITY_POLICY, null);
		String secret = "password-segreta";
		int before = mock.getKmsRequests();
		BYOKWrappedValue wrapped = driver.wrap(secret);
		String prefix = BYOKUtilities.newPrefixWrappedValue(SECURITY_POLICY);
		assertTrue("prefisso del security engine", wrapped.getWrappedValue().startsWith(prefix));
		BYOKAwsKmsContent content = BYOKAwsKmsContent.parse(BYOKUtilities.getRawWrappedValue(wrapped.getWrappedValue()).getBytes(StandardCharsets.UTF_8));
		assertEquals("modalità", BYOKAwsKmsContent.MODE_DIRECT, content.getMode());
		assertEquals("context", Map.of(ENTE, ENTE_VALUE, USO, USO_VALUE), content.getEncryptionContext());
		assertEquals("unwrap", secret, new String(driver.unwrap(wrapped.getWrappedValue()), StandardCharsets.UTF_8));
		assertEquals("unwrapAsString", secret, driver.unwrapAsString(wrapped.getWrappedValue()));
		assertEquals("chiamate KMS (Encrypt, 2 Decrypt)", before + 3, mock.getKmsRequests());
		// un valore già cifrato non viene cifrato di nuovo
		assertEquals("wrap di un valore cifrato", wrapped.getWrappedValue(), driver.wrap(wrapped.getWrappedValue()).getWrappedValue());
		assertEquals("nessuna chiamata per un valore già cifrato", before + 3, mock.getKmsRequests());
	}

	/** Keystore: cifratura con context aggiuntivo (envelope) e decifratura al caricamento. */
	public static void testKeystore() throws Exception {
		init();
		byte[] keystore = randomBytes(6000);
		byte[] encrypted = wrapKeystore(keystore, Map.of(FILE, FILE_VALUE));
		BYOKAwsKmsContent content = BYOKAwsKmsContent.parse(encrypted);
		assertEquals("modalità", BYOKAwsKmsContent.MODE_ENVELOPE, content.getMode());
		assertEquals("context", Map.of(ENTE, ENTE_VALUE, FILE, FILE_VALUE), content.getEncryptionContext());
		byte[] decrypted = StoreUtils.unwrapBYOK(encrypted, params(KMS_KEYSTORE_UNWRAP, new HashMap<>()));
		assertTrue("keystore decifrato", java.util.Arrays.equals(keystore, decrypted));
		// il context aggiuntivo non ha effetto in decifratura: è letto dal contenuto
		BYOKInstance unwrap = BYOKInstance.newInstance(LOG, params(KMS_KEYSTORE_UNWRAP, new HashMap<>()), encrypted);
		assertTrue("context aggiuntivo ignorato in decifratura",
				java.util.Arrays.equals(keystore, DriverBYOK.processInstance(unwrap, false, Map.of(FILE, "altro"))));
	}

	/** Keystore cifrato tramite security engine (con il prefisso): decifrato con i parametri del security engine, come per le policy BYOK dei keystore. */
	public static void testKeystoreSecurity() throws Exception {
		init();
		byte[] keystore = randomBytes(2000);
		DriverBYOK driver = new DriverBYOK(LOG, SECURITY_POLICY, null);
		byte[] wrapped = driver.wrap(keystore).getWrappedValue().getBytes(StandardCharsets.UTF_8);
		assertTrue("prefisso del security engine", BYOKUtilities.isWrappedValue(wrapped));
		BYOKRequestParams p = DriverBYOK.getBYOKRequestParamsBySecurityPolicy(false, SECURITY_POLICY, DriverBYOK.buildDynamicMap(LOG));
		assertTrue("keystore decifrato", java.util.Arrays.equals(keystore, StoreUtils.unwrapBYOK(wrapped, p)));
	}

	/** Context atteso assente o diverso: errore prima di invocare KMS. */
	public static void testExpectedContext() throws Exception {
		init();
		byte[] keystore = randomBytes(100);
		byte[] noContext = wrapKeystore(keystore, null);
		byte[] otherContext = wrapKeystore(keystore, Map.of(FILE, "altro"));
		int before = mock.getKmsRequests();
		for (byte[] encrypted : new byte[][] { noContext, otherContext }) {
			try {
				StoreUtils.unwrapBYOK(encrypted, params(KMS_KEYSTORE_UNWRAP, new HashMap<>()));
				throw new UtilsException("decifratura senza il context atteso riuscita");
			} catch (SecurityException e) {
				assertTrue("errore sul context atteso: " + e.getMessage(), e.getMessage().contains("does not contain the expected '" + FILE + "=" + FILE_VALUE + "'"));
			}
		}
		assertEquals("nessuna chiamata a KMS", before, mock.getKmsRequests());
	}

	/** Context atteso dalle variabili ${java:..}, ${env:..}, ${envj:..}, risolte con la mappa dinamica di GovWay. */
	public static void testExpectedContextVariables() throws Exception {
		init();
		System.setProperty(JAVA_PROPERTY, "valore-java");
		System.setProperty(ENVJ_PROPERTY, "valore-envj");
		try {
			byte[] keystore = randomBytes(100);
			Map<String, String> context = new HashMap<>();
			context.put("java", "valore-java");
			context.put("env", System.getenv(ENV_VARIABLE));
			context.put("envj", "valore-envj");
			byte[] encrypted = wrapKeystore(keystore, context);
			assertTrue("decifratura con il context atteso dalle variabili",
					java.util.Arrays.equals(keystore, StoreUtils.unwrapBYOK(encrypted, params(KMS_VARIABLES_UNWRAP, new HashMap<>()))));
			Map<String, String> otherEnv = new HashMap<>(context);
			otherEnv.put("env", "altro");
			byte[] encryptedOtherEnv = wrapKeystore(keystore, otherEnv);
			int before = mock.getKmsRequests();
			// valore della variabile diverso da quello registrato: errore senza invocare KMS
			System.setProperty(JAVA_PROPERTY, "altro-java");
			expectContextError(encrypted, "java=altro-java");
			System.setProperty(JAVA_PROPERTY, "valore-java");
			System.setProperty(ENVJ_PROPERTY, "altro-envj");
			expectContextError(encrypted, "envj=altro-envj");
			System.setProperty(ENVJ_PROPERTY, "valore-envj");
			expectContextError(encryptedOtherEnv, "env=" + System.getenv(ENV_VARIABLE));
			assertEquals("nessuna chiamata a KMS", before, mock.getKmsRequests());
			// ${system:..}: proprietà di sistema della configurazione di GovWay, assenti senza il gateway avviato;
			// si verifica che la variabile sia risolta dal lettore delle proprietà di sistema
			try {
				StoreUtils.unwrapBYOK(encrypted, params(KMS_SYSTEM_UNWRAP, new HashMap<>()));
				throw new UtilsException("decifratura con proprietà di sistema non configurata riuscita");
			} catch (SecurityException e) {
				assertTrue("variabile risolta dal lettore delle proprietà di sistema: " + e.getMessage(),
						e.getMessage().contains("SystemPropertiesReader") && e.getMessage().contains("return null object"));
			}
		} finally {
			System.clearProperty(JAVA_PROPERTY);
			System.clearProperty(ENVJ_PROPERTY);
		}
	}

	private static void expectContextError(byte[] encrypted, String expected) throws UtilsException {
		expectContextError(KMS_VARIABLES_UNWRAP, encrypted, expected);
	}
	private static void expectContextError(String kmsId, byte[] encrypted, String expected) throws UtilsException {
		try {
			StoreUtils.unwrapBYOK(encrypted, params(kmsId, new HashMap<>()));
			throw new UtilsException("decifratura con un context atteso diverso riuscita (" + expected + ")");
		} catch (SecurityException e) {
			assertTrue("errore sul context atteso '" + expected + "': " + e.getMessage(), e.getMessage().contains("does not contain the expected '" + expected + "'"));
		}
	}

	/**
	 * Forma breve ${java:NOME}, ${env:NOME}, ${envj:NOME}, ${system:NOME} nel context atteso: stesso risultato della forma read(NOME).
	 * Verifica anche, sulla mappa dinamica reale di GovWay, che i valori risolti già prima della traduzione restino invariati.
	 */
	public static void testShortFormVariables() throws Exception {
		init();
		System.setProperty(JAVA_PROPERTY, "valore-java");
		System.setProperty(ENVJ_PROPERTY, "valore-envj");
		try {
			byte[] keystore = randomBytes(100);
			Map<String, String> context = new HashMap<>();
			context.put("java", "valore-java");
			context.put("env", System.getenv(ENV_VARIABLE));
			context.put("envj", "valore-envj");
			byte[] encrypted = wrapKeystore(keystore, context);
			assertTrue("decifratura con il context atteso dalle variabili in forma breve",
					java.util.Arrays.equals(keystore, StoreUtils.unwrapBYOK(encrypted, params(KMS_SHORT_FORM_UNWRAP, new HashMap<>()))));
			int before = mock.getKmsRequests();
			System.setProperty(JAVA_PROPERTY, "altro-java");
			expectContextError(KMS_SHORT_FORM_UNWRAP, encrypted, "java=altro-java");
			System.setProperty(JAVA_PROPERTY, "valore-java");
			System.setProperty(ENVJ_PROPERTY, "altro-envj");
			expectContextError(KMS_SHORT_FORM_UNWRAP, encrypted, "envj=altro-envj");
			System.setProperty(ENVJ_PROPERTY, "valore-envj");
			assertEquals("nessuna chiamata a KMS", before, mock.getKmsRequests());
			// ${system:NOME}: risolta dal lettore delle proprietà di sistema, come la forma read(NOME)
			try {
				StoreUtils.unwrapBYOK(encrypted, params(KMS_SYSTEM_SHORT_FORM_UNWRAP, new HashMap<>()));
				throw new UtilsException("decifratura con proprietà di sistema non configurata riuscita");
			} catch (SecurityException e) {
				assertTrue("variabile in forma breve risolta dal lettore delle proprietà di sistema: " + e.getMessage(),
						e.getMessage().contains("SystemPropertiesReader") && e.getMessage().contains("return null object"));
			}
			checkShortFormOnGovWayMap();
		} finally {
			System.clearProperty(JAVA_PROPERTY);
			System.clearProperty(ENVJ_PROPERTY);
		}
	}

	private static void checkShortFormOnGovWayMap() throws UtilsException {
		Map<String, Object> map = DriverBYOK.buildDynamicMap(LOG);
		// valori risolti anche prima della traduzione: invariati, testo e valore
		for (String value : List.of("${env:read(" + ENV_VARIABLE + ")}", "${java:read(\"" + JAVA_PROPERTY + "\")}",
				"${envj:exists(" + ENVJ_PROPERTY + ")}", "${java:isExists(" + JAVA_PROPERTY + ")}", "${env:isEmpty(" + ENV_VARIABLE + ")}",
				"${env:isNotEmpty(" + ENV_VARIABLE + ")}", "${env:class.simpleName}", "${java:class}")) {
			assertEquals("valore già risolto prima della traduzione: " + value, value, BYOKShortFormVariables.translate(value, map));
			DynamicStringReplace.replace(value, map, true);
		}
		// forma breve: stesso valore della forma read(NOME)
		assertEquals("env", System.getenv(ENV_VARIABLE), DynamicStringReplace.replace(BYOKShortFormVariables.translate("${env:" + ENV_VARIABLE + "}", map), map, true));
		assertEquals("java", "valore-java", DynamicStringReplace.replace(BYOKShortFormVariables.translate("${java:" + JAVA_PROPERTY + "}", map), map, true));
		assertEquals("envj", "valore-envj", DynamicStringReplace.replace(BYOKShortFormVariables.translate("${envj:" + ENVJ_PROPERTY + "}", map), map, true));
	}

	/**
	 * La traduzione della forma breve presuppone che i lettori di proprietà della mappa dinamica non espongano getter pubblici
	 * senza parametri, oltre a quelli elencati in {@link BYOKShortFormVariables#READER_GETTERS}: con un nuovo getter getX(),
	 * la variabile ${env:x}, oggi risolta da quel metodo, verrebbe invece tradotta in ${env:read(x)}.
	 */
	public static void testShortFormReaders() throws Exception {
		assertEquals("chiavi dei lettori allineate alle costanti del core",
				List.of(Costanti.MAP_ENV_PROPERTY, Costanti.MAP_JAVA_PROPERTY, Costanti.MAP_ENV_JAVA_PROPERTY, Costanti.MAP_SYSTEM_PROPERTY),
				BYOKShortFormVariables.READER_KEYS);
		checkShortFormReaders(DriverBYOK.buildDynamicMap(LOG));
	}
	static void checkShortFormReaders(Map<String, Object> map) throws UtilsException {
		for (String key : BYOKShortFormVariables.READER_KEYS) {
			Object reader = map.get(key);
			assertTrue("lettore '" + key + "' presente nella mappa dinamica", reader != null);
			for (Method m : reader.getClass().getMethods()) {
				String x = getterName(m);
				if (x != null && !BYOKShortFormVariables.READER_GETTERS.contains(x)) {
					throw new UtilsException("La classe " + reader.getClass().getName() + " (lettore '${" + key + ":..}' della mappa dinamica) espone il metodo pubblico senza parametri '"
							+ m.getName() + "()': la variabile '${" + key + ":" + x + "}' oggi è risolta da questo metodo, mentre la traduzione della forma breve del BYOK"
							+ " la trasformerebbe in '${" + key + ":read(" + x + ")}', cambiandone il valore. Rivedere la traduzione in "
							+ BYOKShortFormVariables.class.getName() + " in modo che salti esattamente questa X: aggiungere '" + x
							+ "' a READER_GETTERS (oppure rendere il metodo non pubblico o con parametri).");
				}
			}
		}
	}

	/** Nome X risolto da DynamicStringReplace con un getter pubblico senza parametri (getX() o isX()), null se il metodo non è un getter. */
	private static String getterName(Method m) {
		if (m.getParameterCount() > 0 || Modifier.isStatic(m.getModifiers())) {
			return null;
		}
		String name = m.getName();
		if (name.startsWith("get") && name.length() > 3) {
			return BYOKShortFormVariables.decapitalize(name.substring(3));
		}
		if (name.startsWith("is") && name.length() > 2) {
			return BYOKShortFormVariables.decapitalize(name.substring(2));
		}
		return null;
	}

	private static byte[] randomBytes(int size) {
		byte[] b = new byte[size];
		RandomUtilities.getSecureRandom().nextBytes(b);
		return b;
	}

	private static byte[] wrapKeystore(byte[] keystore, Map<String, String> context) throws UtilsException {
		BYOKInstance instance = BYOKInstance.newInstance(LOG, params(KMS_KEYSTORE_WRAP, new HashMap<>()), keystore);
		return DriverBYOK.processInstance(instance, false, context);
	}

	private static BYOKRequestParams params(String kmsId, Map<String, String> inputMap) throws UtilsException {
		return DriverBYOK.getBYOKRequestParamsByKmsId(kmsId, inputMap, DriverBYOK.buildDynamicMap(LOG));
	}

}
