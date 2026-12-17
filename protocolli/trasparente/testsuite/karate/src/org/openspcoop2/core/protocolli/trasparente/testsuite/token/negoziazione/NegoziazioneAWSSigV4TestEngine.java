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
package org.openspcoop2.core.protocolli.trasparente.testsuite.token.negoziazione;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Bodies;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Utils;
import org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.utils.HttpLibraryMode;
import org.openspcoop2.protocol.engine.constants.Costanti;
import org.openspcoop2.protocol.sdk.constants.EsitoTransazioneName;
import org.openspcoop2.protocol.utils.EsitiProperties;
import org.openspcoop2.utils.json.JSONUtils;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSSecretMasker;
import org.openspcoop2.utils.security.aws.test.AWSMockServer;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Token policy di negoziazione 'AWS Signature V4': GovWay firma le richieste verso il backend (simulatore AWS) con le
 * credenziali della policy. Il simulatore verifica la firma su /echo e restituisce l'esito ('signatureCheck').
 * <p>
 * Tutti i casi vengono eseguiti con il connettore indicato dalla sottoclasse (HttpURLConnection, HttpCore BIO o NIO),
 * forzato tramite l'header 'GovWay-TestSuite-HttpLibrary' (vedi RUN.README) e verificato nei diagnostici della
 * transazione. Sono coperti: POST, GET senza body e PUT oltre la soglia di serializzazione su file; le sorgenti delle
 * credenziali (statiche con e senza session token, instance profile con e senza ruolo, catena di default, AssumeRole
 * sopra credenziali statiche e sopra instance profile); gli errori nell'ottenere le credenziali; il dump della richiesta
 * in uscita; ogni campo della policy definito con un valore dinamico, compreso nella chiave della cache.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public abstract class NegoziazioneAWSSigV4TestEngine extends ConfigLoader {

	private static final String ESITO_VERIFICA = "Esito della verifica: ";
	private static final String CHIAMATE_STS = "Chiamate a STS";
	private static final String ROLE_ARN_JSON = "\"roleArn\":\"";
	private static final String DUMP_PREFIX = "Dump '";
	private static final String REGIONE_FIRMA = "Regione della firma: ";

	private static final String API = "TestNegoziazioneTokenAWS";
	private static final String PROP_MOCK_PORT = "token.negoziazione.aws.mock.port";
	private static final String MOCK_PORT_DEFAULT = "8098";
	private static final String MOCK_URL = "http://127.0.0.1:"+System.getProperty(PROP_MOCK_PORT, MOCK_PORT_DEFAULT);
	private static final String ENDPOINT_NON_DISPONIBILE = "http://127.0.0.1:9";

	/** Credenziali fittizie (documentazione AWS) indicate nella policy 'TestNegoziazioneAWSStatic'. */
	private static final String AK = "AKIDEXAMPLE";
	private static final String SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
	/** Access key restituita dall'instance profile simulato. */
	private static final String IMDS_AK = "ASIAIMDSEXAMPLE0001";
	/** Credenziali statiche temporanee (policy 'TestNegoziazioneAWSStaticSessionToken' e, via header, 'TestNegoziazioneAWSDinamicaCredenziali'). */
	private static final String SESSION_AK = "AKIDSESSIONEXAMPLE";
	private static final String SESSION_SK = "sessionSecretAccessKeyExample0123456789";
	private static final String SESSION_ST = "sessionTokenExampleTestsuite0123456789abcdefghij";
	/** Seconda terna di credenziali, fornita via header alla policy 'TestNegoziazioneAWSDinamicaCredenziali'. */
	private static final String DINAMICO_AK = "AKIDDINAMICOEXAMPLE";
	private static final String DINAMICO_SK = "dinamicoSecretAccessKeyExample012345678";
	private static final String DINAMICO_ST = "dinamicoSessionTokenExample0123456789abcdefghijk";
	private static final String ROLE_PREFIX = "arn:aws:iam::123456789012:role/";
	private static final String ROLE_NEGATO = ROLE_PREFIX+"govway-test-negato";
	private static final String ROLE_A = ROLE_PREFIX+"govway-dinamico-a";
	private static final String ROLE_B = ROLE_PREFIX+"govway-dinamico-b";

	private static final String OP_STATIC = "static";
	private static final String OP_ASSUME_ROLE = "assumeRole";
	private static final String OP_INSTANCE_PROFILE = "instanceProfile";
	private static final String OP_CREDENZIALI_ERRATE = "credenzialiErrate";
	private static final String OP_DUMP_BINARIO = "dumpBinario";
	private static final String OP_DUMP_PARSING = "dumpParsing";
	private static final String OP_STATIC_SESSION_TOKEN = "staticSessionToken";
	private static final String OP_INSTANCE_PROFILE_RUOLO = "instanceProfileRuolo";
	private static final String OP_CATENA_DEFAULT = "catenaDefault";
	private static final String OP_ASSUME_ROLE_COMPLETO = "assumeRoleCompleto";
	private static final String OP_ASSUME_ROLE_NEGATO = "assumeRoleNegato";
	private static final String OP_IMDS_NON_DISPONIBILE = "imdsNonDisponibile";
	private static final String OP_DINAMICA = "dinamica";
	private static final String OP_DINAMICA_CREDENZIALI = "dinamicaCredenziali";
	private static final String OP_DINAMICA_INSTANCE_PROFILE = "dinamicaInstanceProfile";

	/* Header da cui le policy dinamiche leggono i valori: uno per ogni campo della policy */
	private static final String HDR_REGION = "test-aws-region";
	private static final String HDR_SERVICE = "test-aws-service";
	private static final String HDR_AK = "test-aws-ak";
	private static final String HDR_SK = "test-aws-sk";
	private static final String HDR_ST = "test-aws-st";
	private static final String HDR_IMDS_ENDPOINT = "test-aws-imds-endpoint";
	private static final String HDR_IMDS_ROLE = "test-aws-imds-role";
	private static final String HDR_ROLE = "test-aws-role";
	private static final String HDR_SESSION_NAME = "test-aws-session-name";
	private static final String HDR_EXTERNAL_ID = "test-aws-external-id";
	private static final String HDR_STS_REGION = "test-aws-sts-region";
	private static final String HDR_STS_ENDPOINT = "test-aws-sts-endpoint";

	/* Header inviati dal client e sostituiti da quelli della firma */
	private static final String CLIENT_AUTHORIZATION = "Bearer token-fittizio-del-client";
	private static final String CLIENT_X_AMZ_DATE = "20000101T000000Z";
	private static final String DUMP_RICHIESTA_USCITA = "RichiestaUscita";
	private static final String DUMP_RICHIESTA_USCITA_BINARIO = "RichiestaUscitaDumpBinario";

	private static final String HEADER_X_AMZ_TARGET = "X-Amz-Target";
	private static final String HEADER_TRANSACTION_ID = "GovWay-Transaction-ID";
	private static final String SIGNATURE_OK = "ok";
	private static final String SIGNATURE_CHECK = "signatureCheck";
	private static final String AUTHORIZATION = "authorization";
	private static final String GRANT_TYPE = "\"grantType\":\"awsv4\"";
	private static final String REGION_DEFAULT = "eu-west-1";
	private static final String SERVICE_DEFAULT = "execute-api";
	private static final String TEMPORARY = "\"temporary\":true";
	private static final String SOURCE_INSTANCE_PROFILE = "\"credentialsSource\":\"instanceProfile\"";
	private static final String ERRORE_CREDENZIALI = "(Credenziali AWS non disponibili)";

	/** Body delle richieste (salvo PUT oltre soglia e GET). */
	private static final byte[] SMALL_BODY = Bodies.getJson(Bodies.SMALL_SIZE).getBytes();

	private static AWSMockServer mock;

	private final HttpLibraryMode mode;

	protected NegoziazioneAWSSigV4TestEngine(HttpLibraryMode mode) {
		this.mode = mode;
	}

	@BeforeClass
	public static void startMock() throws Exception {
		int port = Integer.parseInt(System.getProperty(PROP_MOCK_PORT, MOCK_PORT_DEFAULT));
		mock = new AWSMockServer(port);
		AWSCredentials credentials = new AWSCredentials(AK, SK);
		mock.addEchoCallerCredentials(credentials);
		mock.setStsCallerCredentials(credentials);
		mock.setImdsAccessKeyId(IMDS_AK);
		mock.addEchoCallerCredentials(new AWSCredentials(SESSION_AK, SESSION_SK, SESSION_ST, null, null));
		mock.addEchoCallerCredentials(new AWSCredentials(DINAMICO_AK, DINAMICO_SK, DINAMICO_ST, null, null));
		// AssumeRole sopra l'instance profile: STS accetta anche le credenziali emesse dall'IMDS simulato
		mock.setStsAcceptKnownCredentials(true);
		mock.setStsDeniedRoleArn(ROLE_NEGATO);
	}

	@AfterClass
	public static void stopMock() {
		if(mock!=null) {
			mock.close();
			mock = null;
		}
	}


	/* === Credenziali statiche: POST, GET senza body, PUT oltre la soglia di serializzazione su file === */

	@Test
	public void staticPost() throws Exception {
		Utils.resetCacheToken(logCore);
		HttpRequest request = newRequest(HttpRequestMethod.POST, OP_STATIC, SMALL_BODY);
		request.addHeader(HEADER_X_AMZ_TARGET, "TestService.Echo");
		HttpResponse response = send(request);
		JsonNode echo = verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		// l'header X-Amz-Target inoltrato dal client viene firmato
		assertTrue("x-amz-target non firmato: "+authorization(echo), authorization(echo).contains("x-amz-target"));
		verifyTokenInfo(response, AK, "\"credentialsSource\":\"static\"", "\"service\":\""+SERVICE_DEFAULT+"\"", "\"region\":\""+REGION_DEFAULT+"\"");
	}

	@Test
	public void staticGet() throws Exception {
		HttpResponse response = send(newRequest(HttpRequestMethod.GET, OP_STATIC, null));
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.GET, 0);
		verifyTokenInfo(response, AK);
	}

	@Test
	public void staticPutBig() throws Exception {
		byte[] body = Bodies.getJson(Bodies.BIG_SIZE).getBytes();
		HttpResponse response = send(newRequest(HttpRequestMethod.PUT, OP_STATIC, body));
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.PUT, body.length);
		verifyTokenInfo(response, AK);
	}

	@Test
	public void staticSessionToken() throws Exception {
		Utils.resetCacheToken(logCore);
		HttpResponse response = invokePost(OP_STATIC_SESSION_TOKEN, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, SESSION_AK, "\"credentialsSource\":\"static\"", TEMPORARY);
	}

	@Test
	public void credenzialiErrate() throws Exception {
		Utils.resetCacheToken(logCore);
		HttpResponse response = invokePost(OP_CREDENZIALI_ERRATE, null);
		JsonNode echo = verifyEcho(response, 403, null, HttpRequestMethod.POST, SMALL_BODY.length);
		assertTrue(ESITO_VERIFICA+echo.path(SIGNATURE_CHECK).asText(), echo.path(SIGNATURE_CHECK).asText().startsWith("signature mismatch"));
		verifyEsito(response, EsitoTransazioneName.HTTP_4xx, GRANT_TYPE, "\"accessKeyId\":\""+AK+"\"");
	}


	/* === Instance profile, catena di default, AssumeRole === */

	@Test
	public void instanceProfile() throws Exception {
		Utils.resetCacheToken(logCore);
		int imdsBefore = mock.getImdsCredentialsRequests();
		HttpResponse response = invokePost(OP_INSTANCE_PROFILE, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		assertTrue("Credenziali non lette da IMDS", mock.getImdsCredentialsRequests() > imdsBefore);
		verifyTokenInfo(response, IMDS_AK, SOURCE_INSTANCE_PROFILE, TEMPORARY);
	}

	@Test
	public void instanceProfileRuolo() throws Exception {
		Utils.resetCacheToken(logCore);
		int roleBefore = mock.getImdsRoleRequests();
		int credBefore = mock.getImdsCredentialsRequests();
		HttpResponse response = invokePost(OP_INSTANCE_PROFILE_RUOLO, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		assertEquals("Con il ruolo indicato non deve essere interrogato l'elenco dei ruoli", roleBefore, mock.getImdsRoleRequests());
		assertTrue("Credenziali non lette da IMDS", mock.getImdsCredentialsRequests() > credBefore);
		verifyTokenInfo(response, IMDS_AK, SOURCE_INSTANCE_PROFILE);
	}

	/** Senza variabili AWS nella JVM di GovWay (vedi RUN.README) la catena di default ricade sull'instance profile. */
	@Test
	public void catenaDefault() throws Exception {
		Utils.resetCacheToken(logCore);
		HttpResponse response = invokePost(OP_CATENA_DEFAULT, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, IMDS_AK, SOURCE_INSTANCE_PROFILE);
	}

	@Test
	public void assumeRole() throws Exception {
		Utils.resetCacheToken(logCore);
		int stsBefore = mock.getStsRequests();
		HttpResponse response = invokePost(OP_ASSUME_ROLE, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		assertEquals(CHIAMATE_STS, stsBefore+1, mock.getStsRequests());
		assertEquals("Firma della chiamata a STS", SIGNATURE_OK, mock.getLastStsSignatureCheck());
		assertTrue("RoleSessionName non inviato a STS: "+mock.getLastStsBody(), mock.getLastStsBody().contains("RoleSessionName=govway-testsuite"));
		verifyTokenInfo(response, AWSMockServer.STS_ISSUED_ACCESS_KEY_ID, TEMPORARY,
				ROLE_ARN_JSON+ROLE_PREFIX+"govway-test-role\"", "\"expiresIn\":");

		// seconda richiesta: credenziali in cache, nessuna nuova chiamata a STS
		response = invokePost(OP_ASSUME_ROLE, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		assertEquals("Chiamate a STS dopo la seconda richiesta", stsBefore+1, mock.getStsRequests());
		verifyEsito(response, EsitoTransazioneName.OK);
	}

	/** AssumeRole sopra l'instance profile con External ID, durata, nome sessione e regione STS. */
	@Test
	public void assumeRoleCompleto() throws Exception {
		Utils.resetCacheToken(logCore);
		int stsBefore = mock.getStsRequests();
		HttpResponse response = invokePost(OP_ASSUME_ROLE_COMPLETO, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		assertEquals(CHIAMATE_STS, stsBefore+1, mock.getStsRequests());
		assertStsBody(ROLE_PREFIX+"govway-test-completo", "RoleSessionName=govway-completo", "DurationSeconds=1800", "ExternalId=ext-12345");
		assertStsAuthorization("Credential="+IMDS_AK+"/", "/eu-south-1/sts/aws4_request");
		verifyTokenInfo(response, AWSMockServer.STS_ISSUED_ACCESS_KEY_ID, ROLE_ARN_JSON+ROLE_PREFIX+"govway-test-completo\"");
	}


	/* === Nuovo tentativo sugli errori transitori di STS e IMDS (org.openspcoop2.pdd.retrieveToken.aws.credentials.retry, default true) === */

	/** Un errore transitorio di STS viene ripetuto: la richiesta va a buon fine e STS riceve due chiamate. */
	@Test
	public void retryAssumeRole() throws Exception {
		Utils.resetCacheToken(logCore);
		int stsBefore = mock.getStsRequests();
		mock.failNextSts(1, 503, "ServiceUnavailable", "Service is unavailable (testsuite)");
		HttpResponse response = invokePost(OP_ASSUME_ROLE, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		assertEquals("Errore STS restituito a GovWay", 0, mock.getStsInjectedFailuresRemaining());
		assertEquals("Chiamate a STS (errore + nuovo tentativo)", stsBefore+2, mock.getStsRequests());
		verifyTokenInfo(response, AWSMockServer.STS_ISSUED_ACCESS_KEY_ID, TEMPORARY);
		verifyEsito(response, EsitoTransazioneName.OK);
	}

	/** Un solo nuovo tentativo: con due errori consecutivi di STS la negoziazione fallisce. */
	@Test
	public void retryAssumeRoleDueErrori() throws Exception {
		Utils.resetCacheToken(logCore);
		int stsBefore = mock.getStsRequests();
		mock.failNextSts(2, 500, "InternalFailure", "Internal failure (testsuite)");
		verifyErroreNegoziazione(invokePost(OP_ASSUME_ROLE, null), "InternalFailure");
		assertEquals("Chiamate a STS (errore + un solo nuovo tentativo)", stsBefore+2, mock.getStsRequests());
	}

	/** Un errore transitorio di IMDS nella lettura delle credenziali viene ripetuto. */
	@Test
	public void retryInstanceProfile() throws Exception {
		Utils.resetCacheToken(logCore);
		int imdsBefore = mock.getImdsCredentialsRequests();
		mock.failNextImds(1, 500);
		HttpResponse response = invokePost(OP_INSTANCE_PROFILE, null);
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		assertEquals("Errore IMDS restituito a GovWay", 0, mock.getImdsInjectedFailuresRemaining());
		assertTrue("Credenziali lette da IMDS al nuovo tentativo", mock.getImdsCredentialsRequests() > imdsBefore);
		verifyTokenInfo(response, IMDS_AK, SOURCE_INSTANCE_PROFILE, TEMPORARY);
	}


	/* === Errori nell'ottenere le credenziali: errore di negoziazione === */

	@Test
	public void assumeRoleNegato() throws Exception {
		Utils.resetCacheToken(logCore);
		verifyErroreNegoziazione(invokePost(OP_ASSUME_ROLE_NEGATO, null), "AccessDenied");
	}

	@Test
	public void imdsNonDisponibile() throws Exception {
		Utils.resetCacheToken(logCore);
		verifyErroreNegoziazione(invokePost(OP_IMDS_NON_DISPONIBILE, null), ERRORE_CREDENZIALI);
	}


	/* === Dump della richiesta in uscita: header della firma al posto di quelli inviati dal client === */

	@Test
	public void dumpBinario() throws Exception {
		dump(OP_DUMP_BINARIO, DUMP_RICHIESTA_USCITA_BINARIO);
	}
	@Test
	public void dumpParsing() throws Exception {
		dump(OP_DUMP_PARSING, DUMP_RICHIESTA_USCITA);
	}
	private void dump(String operazione, String tipoDump) throws Exception {
		HttpRequest request = newRequest(HttpRequestMethod.POST, operazione, SMALL_BODY);
		request.addHeader(HttpConstants.AUTHORIZATION, CLIENT_AUTHORIZATION);
		request.addHeader("X-Amz-Date", CLIENT_X_AMZ_DATE);
		HttpResponse response = send(request);
		// il backend riceve un solo Authorization, quello della firma, e la verifica riesce con la data della firma
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, AK);

		String idTransazione = idTransazione(response);
		assertEquals(DUMP_PREFIX+tipoDump+"' con X-Amz-Date del client", 0, countDumpHeader(idTransazione, tipoDump, "x-amz-date", CLIENT_X_AMZ_DATE));
		assertEquals(DUMP_PREFIX+tipoDump+"' con Authorization del client", 0, countDumpHeader(idTransazione, tipoDump, AUTHORIZATION, "Bearer%"));
		assertTrue(DUMP_PREFIX+tipoDump+"' senza X-Amz-Date della firma", countDumpHeader(idTransazione, tipoDump, "x-amz-date", "%Z") > 0);
		if(DUMP_RICHIESTA_USCITA_BINARIO.equals(tipoDump)) {
			// il dump binario registra tutti gli header spediti, compresi quelli generati dalla firma
			assertTrue(DUMP_PREFIX+tipoDump+"' senza Authorization della firma",
					countDumpHeader(idTransazione, tipoDump, AUTHORIZATION, "AWS4-HMAC-SHA256 Credential="+AK+"/%") > 0);
		}
	}


	/* === Valori dinamici: un test per ogni campo della policy === */

	// --- Firma: regione e servizio (policy 'TestNegoziazioneAWSDinamica') ---

	@Test
	public void dinamicaRegione() throws Exception {
		Utils.resetCacheToken(logCore);
		JsonNode echo = verifyDinamicaOk(dinamica(HDR_REGION, "eu-south-1"), ROLE_A);
		assertTrue(REGIONE_FIRMA+authorization(echo), authorization(echo).contains("/eu-south-1/"+SERVICE_DEFAULT+"/aws4_request"));
		echo = verifyDinamicaOk(dinamica(HDR_REGION, "eu-central-1"), ROLE_A);
		assertTrue(REGIONE_FIRMA+authorization(echo), authorization(echo).contains("/eu-central-1/"+SERVICE_DEFAULT+"/aws4_request"));
	}

	@Test
	public void dinamicaServizio() throws Exception {
		Utils.resetCacheToken(logCore);
		JsonNode echo = verifyDinamicaOk(dinamica(HDR_SERVICE, "lambda"), ROLE_A);
		assertTrue("Servizio della firma: "+authorization(echo), authorization(echo).contains("/"+REGION_DEFAULT+"/lambda/aws4_request"));
		echo = verifyDinamicaOk(dinamica(HDR_SERVICE, "bedrock"), ROLE_A);
		assertTrue("Servizio della firma: "+authorization(echo), authorization(echo).contains("/"+REGION_DEFAULT+"/bedrock/aws4_request"));
	}

	// --- AssumeRole: ruolo, nome sessione, External ID, regione ed endpoint STS ---

	@Test
	public void dinamicaRoleArn() throws Exception {
		Utils.resetCacheToken(logCore);
		verifyDinamicaOk(dinamica(HDR_ROLE, ROLE_A), ROLE_A);
		assertStsBody(ROLE_A);
		verifyDinamicaOk(dinamica(HDR_ROLE, ROLE_B), ROLE_B);
		assertStsBody(ROLE_B);
		// ruolo non valido: verificato sul valore risolto
		verifyErroreNegoziazione(invokePost(OP_DINAMICA, dinamica(HDR_ROLE, "ruolo-non-valido")), "role ARN must start with");
	}

	@Test
	public void dinamicaNomeSessione() throws Exception {
		Utils.resetCacheToken(logCore);
		verifyDinamicaOk(dinamica(HDR_SESSION_NAME, "govway-sessione-a"), ROLE_A);
		assertStsBody(ROLE_A, "RoleSessionName=govway-sessione-a");
		verifyDinamicaOk(dinamica(HDR_SESSION_NAME, "govway-sessione-b"), ROLE_A);
		assertStsBody(ROLE_A, "RoleSessionName=govway-sessione-b");
	}

	@Test
	public void dinamicaExternalId() throws Exception {
		Utils.resetCacheToken(logCore);
		verifyDinamicaOk(dinamica(HDR_EXTERNAL_ID, "ext-a"), ROLE_A);
		assertStsBody(ROLE_A, "ExternalId=ext-a");
		verifyDinamicaOk(dinamica(HDR_EXTERNAL_ID, "ext-b"), ROLE_A);
		assertStsBody(ROLE_A, "ExternalId=ext-b");
	}

	@Test
	public void dinamicaRegioneSts() throws Exception {
		Utils.resetCacheToken(logCore);
		verifyDinamicaOk(dinamica(HDR_STS_REGION, "eu-south-1"), ROLE_A);
		assertStsAuthorization("/eu-south-1/sts/aws4_request");
		JsonNode echo = verifyDinamicaOk(dinamica(HDR_STS_REGION, "eu-central-1"), ROLE_A);
		assertStsAuthorization("/eu-central-1/sts/aws4_request");
		// la regione STS non cambia quella della firma verso il backend
		assertTrue(REGIONE_FIRMA+authorization(echo), authorization(echo).contains("/"+REGION_DEFAULT+"/"+SERVICE_DEFAULT+"/aws4_request"));
	}

	@Test
	public void dinamicaEndpointSts() throws Exception {
		Utils.resetCacheToken(logCore);
		verifyDinamicaOk(dinamica(HDR_STS_ENDPOINT, MOCK_URL+AWSMockServer.STS_PATH), ROLE_A);
		// endpoint STS errato: la chiamata a STS fallisce, errore di negoziazione
		verifyErroreNegoziazione(invokePost(OP_DINAMICA, dinamica(HDR_STS_ENDPOINT, MOCK_URL+"/sts-assente/")), "HTTP 404");
	}

	/** I valori risolti concorrono alla chiave della cache: stessi valori, negoziazione in cache; un valore diverso, nuova negoziazione. */
	@Test
	public void dinamicaCache() throws Exception {
		Utils.resetCacheToken(logCore);
		int stsBefore = mock.getStsRequests();
		verifyDinamicaOk(dinamica(HDR_ROLE, ROLE_A), ROLE_A);
		assertEquals(CHIAMATE_STS, stsBefore+1, mock.getStsRequests());
		verifyDinamicaOk(dinamica(HDR_ROLE, ROLE_A), ROLE_A);
		assertEquals("Chiamate a STS con gli stessi valori", stsBefore+1, mock.getStsRequests());
		// i campi dell'AssumeRole cambiano le credenziali temporanee: nuova chiamata a STS
		for (String header : new String[] {HDR_SESSION_NAME, HDR_EXTERNAL_ID, HDR_STS_REGION}) {
			int before = mock.getStsRequests();
			verifyDinamicaOk(dinamica(header, "valore-diverso-"+header.substring("test-aws-".length())), ROLE_A);
			assertEquals("Chiamate a STS cambiando '"+header+"'", before+1, mock.getStsRequests());
		}
		// il servizio interviene solo nella firma verso il backend: nuova negoziazione (le informazioni registrate riportano
		// il nuovo valore, verificato da verifyDinamicaOk) con le stesse credenziali temporanee, senza chiamare STS
		int before = mock.getStsRequests();
		verifyDinamicaOk(dinamica(HDR_SERVICE, "valore-diverso-service"), ROLE_A);
		assertEquals("Chiamate a STS cambiando '"+HDR_SERVICE+"'", before, mock.getStsRequests());
		// la regione della firma: nuova negoziazione con il nuovo valore registrato
		verifyDinamicaOk(dinamica(HDR_REGION, "valore-diverso-region"), ROLE_A);
	}

	// --- Credenziali statiche: access key, secret, session token (policy 'TestNegoziazioneAWSDinamicaCredenziali') ---

	@Test
	public void dinamicaAccessKeyId() throws Exception {
		Utils.resetCacheToken(logCore);
		HttpResponse response = invokePost(OP_DINAMICA_CREDENZIALI, credenziali(SESSION_AK, SESSION_SK, SESSION_ST));
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, SESSION_AK);
		response = invokePost(OP_DINAMICA_CREDENZIALI, credenziali(DINAMICO_AK, DINAMICO_SK, DINAMICO_ST));
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, DINAMICO_AK);
	}

	@Test
	public void dinamicaSecretAccessKey() throws Exception {
		Utils.resetCacheToken(logCore);
		HttpResponse response = invokePost(OP_DINAMICA_CREDENZIALI, credenziali(SESSION_AK, SESSION_SK, SESSION_ST));
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, SESSION_AK);
		// stessa access key con un segreto diverso: nuova negoziazione, la firma viene rifiutata dal backend
		response = invokePost(OP_DINAMICA_CREDENZIALI, credenziali(SESSION_AK, "altroSecretAccessKeyExample0123456789ab", SESSION_ST));
		JsonNode echo = verifyEcho(response, 403, null, HttpRequestMethod.POST, SMALL_BODY.length);
		String signatureCheck = echo.path(SIGNATURE_CHECK).asText();
		assertTrue(ESITO_VERIFICA+signatureCheck, signatureCheck.startsWith("signature mismatch"));
		// come AWS, il backend riporta la canonical request con il session token: GovWay lo maschera prima di restituire la risposta
		assertTrue("Session token non restituito al chiamante: "+signatureCheck, !new String(response.getContent()).contains(SESSION_ST));
		assertTrue("Segnaposto del session token: "+signatureCheck,
				signatureCheck.contains("x-amz-security-token:"+AWSSecretMasker.SESSION_TOKEN_MASKED+"\n"));
		verifyEsito(response, EsitoTransazioneName.HTTP_4xx);
	}

	@Test
	public void dinamicaSessionToken() throws Exception {
		Utils.resetCacheToken(logCore);
		HttpResponse response = invokePost(OP_DINAMICA_CREDENZIALI, credenziali(SESSION_AK, SESSION_SK, SESSION_ST));
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, SESSION_AK, TEMPORARY);
		// session token diverso: inviato nell'header X-Amz-Security-Token e rifiutato dal backend
		response = invokePost(OP_DINAMICA_CREDENZIALI, credenziali(SESSION_AK, SESSION_SK, "altroSessionTokenExample0123456789abcdefghijk"));
		JsonNode echo = verifyEcho(response, 403, null, HttpRequestMethod.POST, SMALL_BODY.length);
		assertTrue(ESITO_VERIFICA+echo.path(SIGNATURE_CHECK).asText(), echo.path(SIGNATURE_CHECK).asText().contains("X-Amz-Security-Token"));
		verifyEsito(response, EsitoTransazioneName.HTTP_4xx);
	}

	// --- Instance profile: endpoint e ruolo (policy 'TestNegoziazioneAWSDinamicaInstanceProfile') ---

	@Test
	public void dinamicaEndpointImds() throws Exception {
		Utils.resetCacheToken(logCore);
		HttpResponse response = invokePost(OP_DINAMICA_INSTANCE_PROFILE, instanceProfile(MOCK_URL, AWSMockServer.ROLE));
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, IMDS_AK, SOURCE_INSTANCE_PROFILE);
		// endpoint IMDS non raggiungibile: errore di negoziazione
		verifyErroreNegoziazione(invokePost(OP_DINAMICA_INSTANCE_PROFILE, instanceProfile(ENDPOINT_NON_DISPONIBILE, AWSMockServer.ROLE)), ERRORE_CREDENZIALI);
	}

	@Test
	public void dinamicaRuoloImds() throws Exception {
		Utils.resetCacheToken(logCore);
		int roleBefore = mock.getImdsRoleRequests();
		HttpResponse response = invokePost(OP_DINAMICA_INSTANCE_PROFILE, instanceProfile(MOCK_URL, AWSMockServer.ROLE));
		verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		assertEquals("Con il ruolo indicato non deve essere interrogato l'elenco dei ruoli", roleBefore, mock.getImdsRoleRequests());
		verifyTokenInfo(response, IMDS_AK, SOURCE_INSTANCE_PROFILE);
		// ruolo inesistente: IMDS risponde 404, errore di negoziazione
		verifyErroreNegoziazione(invokePost(OP_DINAMICA_INSTANCE_PROFILE, instanceProfile(MOCK_URL, "ruolo-inesistente")), ERRORE_CREDENZIALI);
	}


	/* === Utilità === */

	/** Valori di default della policy 'TestNegoziazioneAWSDinamica', con un campo modificato. */
	private static Map<String, String> dinamica(String header, String valore) {
		Map<String, String> headers = new HashMap<>();
		headers.put(HDR_REGION, REGION_DEFAULT);
		headers.put(HDR_SERVICE, SERVICE_DEFAULT);
		headers.put(HDR_ROLE, ROLE_A);
		headers.put(HDR_SESSION_NAME, "govway-dinamica");
		headers.put(HDR_EXTERNAL_ID, "ext-default");
		headers.put(HDR_STS_REGION, REGION_DEFAULT);
		headers.put(HDR_STS_ENDPOINT, MOCK_URL+AWSMockServer.STS_PATH);
		headers.put(header, valore);
		return headers;
	}
	private static Map<String, String> credenziali(String ak, String sk, String st) {
		Map<String, String> headers = new HashMap<>();
		headers.put(HDR_AK, ak);
		headers.put(HDR_SK, sk);
		headers.put(HDR_ST, st);
		return headers;
	}
	private static Map<String, String> instanceProfile(String endpoint, String role) {
		Map<String, String> headers = new HashMap<>();
		headers.put(HDR_IMDS_ENDPOINT, endpoint);
		headers.put(HDR_IMDS_ROLE, role);
		return headers;
	}

	/** Invocazione della policy 'TestNegoziazioneAWSDinamica' con esito positivo; restituisce la risposta del backend. */
	private JsonNode verifyDinamicaOk(Map<String, String> headers, String roleArn) throws Exception {
		HttpResponse response = invokePost(OP_DINAMICA, headers);
		JsonNode echo = verifyEcho(response, 200, SIGNATURE_OK, HttpRequestMethod.POST, SMALL_BODY.length);
		verifyTokenInfo(response, AWSMockServer.STS_ISSUED_ACCESS_KEY_ID, ROLE_ARN_JSON+roleArn+"\"",
				"\"region\":\""+headers.get(HDR_REGION)+"\"", "\"service\":\""+headers.get(HDR_SERVICE)+"\"");
		return echo;
	}

	private static void assertStsBody(String role, String ... attesi) {
		String stsBody = mock.getLastStsBody();
		assertTrue("Ruolo non inviato a STS: "+stsBody, stsBody.contains("RoleArn="+URLEncoder.encode(role, StandardCharsets.UTF_8)));
		for (String atteso : attesi) {
			assertTrue("'"+atteso+"' non inviato a STS: "+stsBody, stsBody.contains(atteso));
		}
	}
	private static void assertStsAuthorization(String ... attesi) {
		String stsAuthorization = mock.getLastStsAuthorization();
		for (String atteso : attesi) {
			assertTrue("'"+atteso+"' non presente nella firma della chiamata a STS: "+stsAuthorization, stsAuthorization.contains(atteso));
		}
	}

	private static String authorization(JsonNode echo) {
		return echo.path(AUTHORIZATION).asText();
	}

	/** Header registrati nel dump della richiesta in uscita (LIKE: la colonna 'valore' è un CLOB su Oracle). */
	private static int countDumpHeader(String idTransazione, String tipoDump, String nome, String valoreLike) throws Exception {
		String query = "select count(*) from dump_header_trasporto h join dump_messaggi m on h.id_messaggio = m.id "+
				"where m.id_transazione = ? and m.tipo_messaggio = ? and lower(h.nome) = ? and h.valore LIKE ?";
		return ConfigLoader.getDbUtils().readValue(query, Integer.class, idTransazione, tipoDump, nome, valoreLike);
	}

	private HttpResponse invokePost(String operazione, Map<String, String> headers) throws Exception {
		HttpRequest request = newRequest(HttpRequestMethod.POST, operazione, SMALL_BODY);
		if(headers!=null) {
			for (Map.Entry<String, String> h : headers.entrySet()) {
				request.addHeader(h.getKey(), h.getValue());
			}
		}
		return send(request);
	}

	/** Richiesta con il connettore della sottoclasse, forzato tramite l'header 'GovWay-TestSuite-HttpLibrary'. */
	private HttpRequest newRequest(HttpRequestMethod method, String operazione, byte[] body) {
		HttpRequest request = new HttpRequest();
		request.setReadTimeout(20000);
		request.setMethod(method);
		request.setUrl(System.getProperty("govway_base_path")+"/in/SoggettoInternoTest/"+API+"/v1/"+operazione);
		if(body!=null) {
			request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
			request.setContent(body);
		}
		this.mode.patchRequest(request);
		return request;
	}

	private static HttpResponse send(HttpRequest request) throws Exception {
		HttpResponse response = HttpUtilities.httpInvoke(request);
		assertNotNull(HEADER_TRANSACTION_ID, response.getHeaderFirstValue(HEADER_TRANSACTION_ID));
		return response;
	}

	private static JsonNode verifyEcho(HttpResponse response, int code, String signatureCheck, HttpRequestMethod method, int bodyLength) throws Exception {
		String content = response.getContent()==null ? "" : new String(response.getContent());
		assertEquals("Risposta: "+content, code, response.getResultHTTPOperation());
		JsonNode echo = JSONUtils.getInstance().getAsNode(content);
		if(signatureCheck!=null) {
			assertEquals("Verifica della firma: "+content, signatureCheck, echo.path(SIGNATURE_CHECK).asText());
		}
		assertEquals("Metodo ricevuto dal backend", method.name(), echo.path("method").asText());
		assertEquals("Lunghezza del body ricevuto dal backend", bodyLength, echo.path("bodyLength").asInt());
		assertEquals("Header Authorization ricevuti", 1, echo.path("authorizationHeaders").asInt());
		return echo;
	}

	/**
	 * Esito della transazione e connettore effettivamente usato (diagnostici, come nei test dei connettori),
	 * con eventuali verifiche sulle informazioni della negoziazione.
	 */
	private void verifyEsito(HttpResponse response, EsitoTransazioneName esito, String ... tokenInfoCheck) throws Exception {
		String idTransazione = idTransazione(response);
		long esitoExpected = EsitiProperties.getInstanceFromProtocolName(logCore, Costanti.TRASPARENTE_PROTOCOL_NAME).convertoToCode(esito);
		org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.utils.DBVerifier.verify(idTransazione, esitoExpected, this.mode);
		if(tokenInfoCheck!=null && tokenInfoCheck.length>0) {
			DBVerifier.verify(idTransazione, esitoExpected, null, tokenInfoCheck);
		}
	}

	/** Informazioni sulla negoziazione registrate nella transazione: dati delle credenziali, mai i segreti. */
	private void verifyTokenInfo(HttpResponse response, String accessKeyId, String ... checks) throws Exception {
		String [] all = new String[checks.length+2];
		all[0] = GRANT_TYPE;
		all[1] = "\"accessKeyId\":\""+accessKeyId+"\"";
		System.arraycopy(checks, 0, all, 2, checks.length);
		verifyEsito(response, EsitoTransazioneName.OK, all);

		String tokenInfo = DBVerifier.readTokenInfo(idTransazione(response));
		for (String segreto : new String[] {SK, SESSION_SK, SESSION_ST, DINAMICO_SK, DINAMICO_ST, "SecretAccessKeyExample", "SessionTokenExample"}) {
			assertFalse("Valore riservato presente nelle informazioni del token: "+tokenInfo, tokenInfo.contains(segreto));
		}
	}

	private void verifyErroreNegoziazione(HttpResponse response, String diagnostico) throws Exception {
		assertEquals("Codice http", 503, response.getResultHTTPOperation());
		String idTransazione = idTransazione(response);
		long esitoExpected = EsitiProperties.getInstanceFromProtocolName(logCore, Costanti.TRASPARENTE_PROTOCOL_NAME).convertoToCode(EsitoTransazioneName.ERRORE_NEGOZIAZIONE_TOKEN);
		org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.utils.DBVerifier.verify(idTransazione, esitoExpected, this.mode);
		DBVerifier.verify(idTransazione, esitoExpected, diagnostico, GRANT_TYPE, "\"valid\":false");
	}

	private static String idTransazione(HttpResponse response) {
		return response.getHeaderFirstValue(HEADER_TRANSACTION_ID);
	}

}
