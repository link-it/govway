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
package org.openspcoop2.utils.security.auth.test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.security.auth.AWSSigV4HttpRequestAuthenticator;
import org.openspcoop2.utils.security.auth.HttpAuthenticationConfig;
import org.openspcoop2.utils.security.auth.HttpAuthenticationCostanti;
import org.openspcoop2.utils.security.auth.HttpAuthenticationType;
import org.openspcoop2.utils.security.auth.HttpAuthenticationUtils;
import org.openspcoop2.utils.security.auth.HttpTokenSourceType;
import org.openspcoop2.utils.security.auth.IHttpRequestAuthenticator;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.openspcoop2.utils.security.aws.AWSSignatureV4;
import org.openspcoop2.utils.security.aws.test.AWSTestRunner;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;

/**
 * Test dell'autenticazione delle richieste HTTP ({@code basic}, {@code aws-sigv4}, {@code bearer}, {@code header},
 * {@code custom}), della configurazione e dell'applicazione a una {@link HttpRequest}. Nessuna chiamata di rete.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class HttpAuthenticationTest {

	private static final String USERNAME = "username";
	private static final String HEADER_API_KEY = "X-Api-Key";
	private static final String HEADER_VAULT_TOKEN = "X-Vault-Token";
	private static final String SOURCE_STATIC = "static";
	private static final String REGION = "eu-west-1";
	private static final String SERVICE_KMS = "kms";

	private static final String KEY = "http.auth";
	private static final String URL = "https://kms.eu-west-1.amazonaws.com/";
	private static final String AK = "AKIDEXAMPLE";
	private static final String SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
	private static final byte[] BODY = "{\"KeyId\":\"alias/govway-test-byok\"}".getBytes(StandardCharsets.UTF_8);

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("HttpAuthenticationTest", "autenticazione delle richieste HTTP (http.auth)");
		r.run("testBasic", "basic: header Authorization Basic; username con ':' rifiutata", HttpAuthenticationTest::testBasic);
		r.run("testBearerStatic", "bearer con token statico", HttpAuthenticationTest::testBearerStatic);
		r.run("testHeaderWithPrefix", "header a scelta con prefisso", HttpAuthenticationTest::testHeaderWithPrefix);
		r.run("testFileToken", "token da file riletto a ogni richiesta; file vuoto o assente rifiutato", HttpAuthenticationTest::testFileToken);
		r.run("testHeaderInjection", "caratteri di controllo nel token, nel prefisso o nel nome dell'header rifiutati",
				HttpAuthenticationTest::testHeaderInjection);
		r.run("testAwsSigV4", "aws-sigv4: firma uguale a quella calcolata direttamente, un solo Authorization a ogni invio",
				HttpAuthenticationTest::testAwsSigV4);
		r.run("testCustom", "custom: classe istanziata e inizializzata con le proprietà del proprio spazio di nomi; errori di classe",
				HttpAuthenticationTest::testCustom);
		r.run("testApplyRequest", "apply: header inviati (Content-Type della richiesta prevale), corpo solo se richiesto",
				HttpAuthenticationTest::testApplyRequest);
		r.run("testResolver", "valori risolti a runtime con il nome completo della proprietà", HttpAuthenticationTest::testResolver);
		r.run("testInvalidConfiguration", "tipo, sorgente o parametri obbligatori mancanti o sconosciuti", HttpAuthenticationTest::testInvalidConfiguration);
		r.end();
	}

	public static void testBasic() throws Exception {
		Properties p = props(HttpAuthenticationType.BASIC, USERNAME, "user", "password", "secret:with:colons");
		HttpRequest req = request();
		HttpAuthenticationUtils.apply(authenticator(p), req);
		assertEquals("Authorization", "Basic dXNlcjpzZWNyZXQ6d2l0aDpjb2xvbnM=", req.getHeaderFirstValue(HttpAuthenticationCostanti.HEADER_AUTHORIZATION));
		expectError("username con ':'", () -> authenticator(props(HttpAuthenticationType.BASIC, USERNAME, "us:er", "password", "x")), "invalid or undefined username");
	}

	public static void testBearerStatic() throws Exception {
		Properties p = props(HttpAuthenticationType.BEARER, HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, HttpTokenSourceType.STATIC.getValue(),
				HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE, "eyJhbGciOi.example.token");
		assertEquals("Authorization", "Bearer eyJhbGciOi.example.token", firstHeader(authenticator(p), HttpAuthenticationCostanti.HEADER_AUTHORIZATION));
	}

	public static void testHeaderWithPrefix() throws Exception {
		Properties p = props(HttpAuthenticationType.HEADER, HttpAuthenticationCostanti.PROPERTY_HEADER_NAME, HEADER_API_KEY,
				HttpAuthenticationCostanti.PROPERTY_HEADER_PREFIX, "Key",
				HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, HttpTokenSourceType.STATIC.getValue(),
				HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE, "abc123");
		assertEquals(HEADER_API_KEY, "Key abc123", firstHeader(authenticator(p), HEADER_API_KEY));
	}

	public static void testFileToken() throws Exception {
		Path file = Files.createTempFile("http-auth", ".token");
		try {
			Files.write(file, "first-token\n".getBytes(StandardCharsets.UTF_8));
			IHttpRequestAuthenticator a = authenticator(props(HttpAuthenticationType.HEADER, HttpAuthenticationCostanti.PROPERTY_HEADER_NAME, HEADER_VAULT_TOKEN,
					HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, HttpTokenSourceType.FILE.getValue(),
					HttpAuthenticationCostanti.PROPERTY_TOKEN_FILE_PATH, file.toString()));
			assertEquals("primo token, a capo finale ignorato", "first-token", firstHeader(a, HEADER_VAULT_TOKEN));
			Files.write(file, "second-token".getBytes(StandardCharsets.UTF_8));
			assertEquals("token ruotato", "second-token", firstHeader(a, HEADER_VAULT_TOKEN));
			Files.write(file, new byte[0]);
			expectError("file vuoto", () -> firstHeader(a, HEADER_VAULT_TOKEN), "empty value");
			Files.delete(file);
			expectError("file assente", () -> firstHeader(a, HEADER_VAULT_TOKEN), "Unable to read token file");
		} finally {
			Files.deleteIfExists(file);
		}
	}

	public static void testHeaderInjection() throws Exception {
		expectError("CRLF nel token", () -> authenticator(props(HttpAuthenticationType.BEARER, HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, SOURCE_STATIC,
				HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE, "abc\r\nX-Injected: 1")), "control characters not allowed");
		expectError("CR nel prefisso", () -> authenticator(props(HttpAuthenticationType.HEADER, HttpAuthenticationCostanti.PROPERTY_HEADER_NAME, "X-Key",
				HttpAuthenticationCostanti.PROPERTY_HEADER_PREFIX, "a\rb", HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, SOURCE_STATIC,
				HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE, "v")), "control characters not allowed");
		expectError("nome header non valido", () -> authenticator(props(HttpAuthenticationType.HEADER, HttpAuthenticationCostanti.PROPERTY_HEADER_NAME, "X Key:",
				HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, SOURCE_STATIC, HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE, "v")), "Invalid header name");
	}

	public static void testAwsSigV4() throws Exception {
		AWSCredentialsProviderFactory.reset();
		Properties p = props(HttpAuthenticationType.AWS_SIGV4, HttpAuthenticationCostanti.PROPERTY_AWS_REGION, REGION,
				HttpAuthenticationCostanti.PROPERTY_AWS_SERVICE, SERVICE_KMS, "credentials.source", SOURCE_STATIC,
				"credentials.accessKeyId", AK, "credentials.secretAccessKey", SK);
		IHttpRequestAuthenticator a = authenticator(p);
		assertTrue("tipo", a instanceof AWSSigV4HttpRequestAuthenticator);
		assertTrue("richiede il corpo", a.requiresBody());
		HttpRequest req = request();
		HttpAuthenticationUtils.apply(a, req);
		String date = req.getHeaderFirstValue(AWSSignatureV4.HEADER_X_AMZ_DATE);
		AWSSignatureV4 direct = new AWSSignatureV4(new AWSCredentials(AK, SK), REGION, SERVICE_KMS);
		String expected = direct.sign("POST", java.net.URI.create(URL), Map.of(HttpConstants.CONTENT_TYPE, "application/x-amz-json-1.1",
				"X-Amz-Target", "TrentService.Decrypt"), BODY, AWSSignatureV4.parseAmzDate(date), null).get(AWSSignatureV4.HEADER_AUTHORIZATION);
		assertEquals("firma", expected, req.getHeaderFirstValue(AWSSignatureV4.HEADER_AUTHORIZATION));
		HttpAuthenticationUtils.apply(a, req);
		assertEquals("secondo invio: un solo Authorization", 1, req.getHeaderValues(AWSSignatureV4.HEADER_AUTHORIZATION).size());
		assertTrue("descrizione senza secret", !a.getDescription().contains(SK));
	}

	public static void testCustom() throws Exception {
		Properties p = props(HttpAuthenticationType.CUSTOM, HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS, CapturingHttpRequestAuthenticator.class.getName(),
				CapturingHttpRequestAuthenticator.PROPERTY_HEADER, "X-Signed-By", CapturingHttpRequestAuthenticator.PROPERTY_VALUE, "plugin");
		CapturingHttpRequestAuthenticator a = (CapturingHttpRequestAuthenticator) authenticator(p);
		assertEquals("header della classe", "plugin", firstHeader(a, "X-Signed-By"));
		assertTrue("init senza la proprietà 'class'", a.getInitProperties().getProperty(HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS) == null);
		expectError("classe inesistente", () -> authenticator(props(HttpAuthenticationType.CUSTOM, HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS, "org.example.NotExists")),
				"unable to instantiate class");
		expectError("classe che non implementa l'interfaccia", () -> authenticator(props(HttpAuthenticationType.CUSTOM, HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS,
				String.class.getName())), "does not implement");
	}

	public static void testApplyRequest() throws Exception {
		CapturingHttpRequestAuthenticator noBody = new CapturingHttpRequestAuthenticator();
		HttpRequest req = request();
		req.setContentType("application/json");
		HttpAuthenticationUtils.apply(noBody, req);
		Map<String, String> sent = noBody.getLastRequest().headers();
		assertEquals("Content-Type della richiesta prevale sull'header", "application/json", sent.get(HttpConstants.CONTENT_TYPE));
		assertEquals("nessun altro Content-Type", 1L, sent.keySet().stream().filter(HttpConstants.CONTENT_TYPE::equalsIgnoreCase).count());
		assertEquals("metodo", "POST", noBody.getLastRequest().method());
		assertTrue("corpo non passato se non richiesto", noBody.getLastBody() == null);

		CapturingHttpRequestAuthenticator withBody = new CapturingHttpRequestAuthenticator();
		Properties init = new Properties();
		init.setProperty(CapturingHttpRequestAuthenticator.PROPERTY_REQUIRES_BODY, "true");
		withBody.init(init, null);
		HttpAuthenticationUtils.apply(withBody, request());
		assertTrue("corpo passato se richiesto", Arrays.equals(BODY, withBody.getLastBody()));
	}

	public static void testResolver() throws Exception {
		Properties p = props(HttpAuthenticationType.BEARER, HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, SOURCE_STATIC,
				HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE, "${env:TOKEN}");
		StringBuilder names = new StringBuilder();
		IHttpRequestAuthenticator a = HttpAuthenticationConfig.read(p, KEY).newAuthenticator((name, value) -> {
			names.append(name).append(';');
			return "${env:TOKEN}".equals(value) ? "resolved-token" : value;
		}, null);
		assertEquals("valore risolto", "Bearer resolved-token", firstHeader(a, HttpAuthenticationCostanti.HEADER_AUTHORIZATION));
		assertTrue("nome completo della proprietà", names.toString().contains(KEY + ".bearer." + HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE + ";"));
	}

	public static void testInvalidConfiguration() throws Exception {
		Properties none = new Properties();
		assertTrue("non configurata", !HttpAuthenticationConfig.isDefined(none, KEY));
		expectError("lettura senza tipo", () -> HttpAuthenticationConfig.read(none, KEY), "'" + KEY + "' undefined");
		Properties unknown = new Properties();
		unknown.setProperty(KEY, "ntlm");
		expectError("tipo sconosciuto", () -> HttpAuthenticationConfig.read(unknown, KEY), "unknown authentication type 'ntlm'");
		expectError("basic senza password", () -> HttpAuthenticationConfig.read(props(HttpAuthenticationType.BASIC, USERNAME, "u"), KEY), "'http.auth.basic.password' undefined");
		expectError("bearer senza sorgente", () -> HttpAuthenticationConfig.read(props(HttpAuthenticationType.BEARER), KEY), "'http.auth.bearer.token.source' undefined");
		expectError("sorgente sconosciuta", () -> HttpAuthenticationConfig.read(props(HttpAuthenticationType.BEARER, HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, "vault"), KEY),
				"unknown token source 'vault'");
		expectError("file senza path", () -> HttpAuthenticationConfig.read(props(HttpAuthenticationType.BEARER, HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, "file"), KEY),
				"'http.auth.bearer.token.file.path' undefined");
		expectError("header senza nome", () -> HttpAuthenticationConfig.read(props(HttpAuthenticationType.HEADER, HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE, SOURCE_STATIC,
				HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE, "v"), KEY), "'http.auth.header.name' undefined");
		expectError("custom senza classe", () -> HttpAuthenticationConfig.read(props(HttpAuthenticationType.CUSTOM), KEY), "'http.auth.custom.class' undefined");
		expectError("aws senza regione", () -> HttpAuthenticationConfig.read(props(HttpAuthenticationType.AWS_SIGV4, "service", SERVICE_KMS, "credentials.source", "env"), KEY),
				"'http.auth.aws-sigv4.region' undefined");
		expectError("aws senza credenziali", () -> HttpAuthenticationConfig.read(props(HttpAuthenticationType.AWS_SIGV4, "region", REGION, "service", SERVICE_KMS), KEY),
				"credentials.source' undefined");
	}


	/* === Utility === */

	/** Proprietà con il tipo e i parametri (nome relativo allo spazio di nomi del tipo, valore) indicati. */
	private static Properties props(HttpAuthenticationType type, String... nameValues) {
		Properties p = new Properties();
		p.setProperty(KEY, type.getValue());
		for (int i = 0; i + 1 < nameValues.length; i += 2) {
			p.setProperty(KEY + "." + type.getValue() + "." + nameValues[i], nameValues[i + 1]);
		}
		return p;
	}

	private static IHttpRequestAuthenticator authenticator(Properties p) throws UtilsException {
		return HttpAuthenticationConfig.read(p, KEY).newAuthenticator(null, null);
	}

	private static HttpRequest request() {
		HttpRequest req = new HttpRequest();
		req.setUrl(URL);
		req.setMethod(HttpRequestMethod.POST);
		req.addHeader(HttpConstants.CONTENT_TYPE, "application/x-amz-json-1.1");
		req.addHeader("X-Amz-Target", "TrentService.Decrypt");
		req.setContent(BODY);
		return req;
	}

	private static String firstHeader(IHttpRequestAuthenticator a, String name) throws UtilsException {
		HttpRequest req = request();
		HttpAuthenticationUtils.apply(a, req);
		List<String> values = req.getHeaderValues(name);
		return values == null || values.isEmpty() ? null : values.get(0);
	}

	@FunctionalInterface
	private interface Action {
		void run() throws Exception;
	}

	private static void expectError(String label, Action action, String expectedFragment) throws UtilsException {
		try {
			action.run();
		} catch (Exception e) {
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

}
