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
package org.openspcoop2.core.protocolli.trasparente.testsuite.awskms.x509;

import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Date;
import java.util.Properties;

import org.openspcoop2.core.protocolli.trasparente.testsuite.Bodies;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.DBVerifier;
import org.openspcoop2.protocol.engine.constants.Costanti;
import org.openspcoop2.protocol.sdk.constants.EsitoTransazioneName;
import org.openspcoop2.protocol.utils.EsitiProperties;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.security.JOSESerialization;
import org.openspcoop2.utils.security.JWEOptions;
import org.openspcoop2.utils.security.JWSOptions;
import org.openspcoop2.utils.security.JsonEncrypt;
import org.openspcoop2.utils.security.JsonSignature;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;
import org.slf4j.Logger;

/**
 * Invocazioni e verifiche dei test 'awskms.x509': stessi scenari dei test 'pkcs11.x509' con le chiavi private in AWS KMS
 * (simulato da {@link org.openspcoop2.utils.security.aws.test.AWSKmsTestsuiteMock}). I token costruiti dal client di test usano le chiavi software corrispondenti.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class Utils {

	private Utils() {}

	/* DN dei certificati delle chiavi KMS (stessi certificati dei keystore di test in /etc/govway/keys) */
	public static final String DN_CLIENT1 = "CN=client,OU=trasparente,O=openspcoop.org,L=Pisa,ST=Italy,C=IT";
	public static final String DN_CLIENT2 = "CN=client2,OU=trasparente,O=openspcoop.org,L=Pisa,ST=Italy,C=IT";
	public static final String DN_EROGATORE = "CN=Erogatore,OU=test,O=openspcoop.org,L=Pisa,ST=Italy,C=IT";
	public static final String DN_SOGGETTO2 = "CN=Soggetto2,OU=test,O=openspcoop.org,L=Pisa,ST=Italy,C=IT";
	/** Certificato autofirmato della chiave KMS EC P-256 'alias/govway-test-es256' (awskms/etc/es256.pem). */
	public static final String DN_ES256 = "CN=ExampleES256,OU=test,O=openspcoop.org,L=Pisa,ST=Italy,C=IT";

	/** Tipo di errore KMS restituito dal simulatore per una chiave disabilitata, riportato nei diagnostici di GovWay. */
	public static final String KMS_DISABLED = "DisabledException";

	private static final String HEADER_ID_TRANSAZIONE = "GovWay-Transaction-ID";
	private static final String HEADER_ID_TRANSAZIONE_EROGAZIONE = "GovWay-Transaction-ID-Erogazione";

	private static final String EROGATORE_JKS = "/erogatore.jks";
	private static final String EROGATORE_JKS_PS = "openspcoop";

	public static HttpResponse testJson(Logger logCore, String api, String operazione, String msgErroreFruizione, String msgErroreErogazione,
			String mittente, String msgRequestDetail, String msgResponseDetail) throws Exception {
		return test(new Richiesta(HttpConstants.CONTENT_TYPE_JSON, Bodies.getJson(Bodies.SMALL_SIZE).getBytes(), api, operazione),
				logCore, new Attese(msgErroreFruizione, msgErroreErogazione, mittente, msgRequestDetail, msgResponseDetail));
	}
	public static HttpResponse testXml(Logger logCore, String api, String operazione,
			String msgRequestDetail, String msgResponseDetail) throws Exception {
		return test(new Richiesta(HttpConstants.CONTENT_TYPE_XML, Bodies.getXML(Bodies.SMALL_SIZE).getBytes(), api, operazione),
				logCore, new Attese(null, null, null, msgRequestDetail, msgResponseDetail));
	}
	public static HttpResponse testSoap11(Logger logCore, String api, String operazione,
			String msgRequestDetail, String msgResponseDetail) throws Exception {
		return test(new Richiesta(HttpConstants.CONTENT_TYPE_SOAP_1_1, Bodies.getSOAPEnvelope11(Bodies.SMALL_SIZE).getBytes(), api, operazione),
				logCore, new Attese(null, null, null, msgRequestDetail, msgResponseDetail));
	}
	public static HttpResponse testSoap12(Logger logCore, String api, String operazione,
			String msgRequestDetail, String msgResponseDetail) throws Exception {
		return test(new Richiesta(HttpConstants.CONTENT_TYPE_SOAP_1_2, Bodies.getSOAPEnvelope12(Bodies.SMALL_SIZE).getBytes(), api, operazione),
				logCore, new Attese(null, null, null, msgRequestDetail, msgResponseDetail));
	}

	/** Dati della richiesta. */
	private record Richiesta(String contentType, byte[] content, String api, String operazione) {}

	/** Esiti attesi (come nei test 'pkcs11.x509'). */
	private record Attese(String msgErroreFruizione, String msgErroreErogazione, String mittente, String msgRequestDetail, String msgResponseDetail) {}

	private static boolean isValidazione(String api) {
		return AuthorizationServerValidazioneTest.API.equals(api);
	}
	private static boolean isForward(String api, String operazione) {
		return isValidazione(api) &&
				(AuthorizationServerValidazioneTest.FORWARD_GOVWAY_JWS.equals(operazione) ||
				AuthorizationServerValidazioneTest.FORWARD_JWS.equals(operazione) ||
				AuthorizationServerValidazioneTest.FORWARD_JWE.equals(operazione));
	}
	/** Le API che si invocano direttamente sull'erogazione (le altre tramite la fruizione). */
	private static boolean isErogazione(String api, String operazione) {
		return (isValidazione(api) && !isForward(api, operazione)) ||
				AuthorizationServerNegoziazioneTest.API.equals(api) ||
				AttributeAuthorityTest.API.equals(api);
	}

	private static String url(String api, String operazione) {
		String base = System.getProperty("govway_base_path");
		if(isErogazione(api, operazione)) {
			return base + "/SoggettoInternoTest/" + api + "/v1/" + operazione;
		}
		return base + "/out/SoggettoInternoTestFruitore/SoggettoInternoTest/" + api + "/v1/" + operazione;
	}

	private static HttpRequest buildRequest(Richiesta r, String operazione) {
		HttpRequest request = new HttpRequest();
		request.setReadTimeout(20000);
		request.setMethod(HttpRequestMethod.POST);
		request.setContentType(r.contentType());
		request.setContent(r.content());
		request.setUrl(url(r.api(), operazione));
		if(HttpConstants.CONTENT_TYPE_SOAP_1_1.equals(r.contentType())) {
			request.addHeader(HttpConstants.SOAP11_MANDATORY_HEADER_HTTP_SOAP_ACTION, operazione);
		}
		return request;
	}

	/** Identificativo (correlazione applicativa) della transazione dell'erogazione da verificare, se cercata così. */
	private static String testId(String api, String operazione) {
		if(isValidazione(api)) {
			return isForward(api, operazione) ? null : operazione;
		}
		if(AuthorizationServerNegoziazioneTest.API.equals(api)) {
			return AuthorizationServerNegoziazioneTest.OP_DPOP.equals(operazione) ? AuthorizationServerNegoziazioneTest.OP_SIGNED_JWT : operazione;
		}
		if(AttributeAuthorityTest.API.equals(api)) {
			return operazione;
		}
		return null;
	}

	private static HttpResponse test(Richiesta richiesta, Logger logCore, Attese attese) throws Exception {

		Date now = DateManager.getDate();

		String api = richiesta.api();
		String operazione = richiesta.operazione();
		boolean signatureNone = false;
		if(isValidazione(api) && AuthorizationServerValidazioneTest.VALIDAZIONE_JWS_NONE.equals(operazione)) {
			signatureNone = true;
			operazione = AuthorizationServerValidazioneTest.VALIDAZIONE_JWS;
		}

		HttpRequest request = buildRequest(richiesta, operazione);

		boolean checkErogatore = true;
		if(isValidazione(api)) {
			String token = null;
			if(AuthorizationServerValidazioneTest.VALIDAZIONE_JWS.equals(operazione)) {
				token = buildJwsToken(logCore, false, signatureNone);
				checkErogatore = false;
			}
			else if(AuthorizationServerValidazioneTest.VALIDAZIONE_JWE.equals(operazione)) {
				token = buildJweToken(logCore, false);
				checkErogatore = false;
			}
			else if(AuthorizationServerValidazioneTest.FORWARD_JWE.equals(operazione)) {
				token = buildJweToken(logCore, true);
			}
			else {
				token = buildJwsToken(logCore, true, signatureNone);
			}
			request.addHeader(HttpConstants.AUTHORIZATION, HttpConstants.AUTHORIZATION_PREFIX_BEARER+token);
		}
		String testId = testId(api, operazione);

		HttpResponse response = HttpUtilities.httpInvoke(request);

		String idTransazione = response.getHeaderFirstValue(HEADER_ID_TRANSAZIONE);
		assertNotNull(idTransazione);

		EsitiProperties esiti = EsitiProperties.getInstanceFromProtocolName(logCore, Costanti.TRASPARENTE_PROTOCOL_NAME);
		long esitoExpectedFruizione = esiti.convertoToCode(EsitoTransazioneName.OK);
		long esitoExpectedErogazione = esiti.convertoToCode(EsitoTransazioneName.OK);
		if(attese.msgErroreFruizione()!=null || attese.msgErroreErogazione()!=null) {
			if(operazione.equals(TlsTest.TRUST_NO_KEY_ALIAS)) {
				esitoExpectedFruizione = esiti.convertoToCode(EsitoTransazioneName.ERRORE_APPLICATIVO);
				esitoExpectedErogazione = esiti.convertoToCode(EsitoTransazioneName.ERRORE_AUTORIZZAZIONE);
				org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.Utils.verifyKo(response,
						org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.Utils.AUTHORIZATION_DENY, 403,
						org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.Utils.AUTHORIZATION_DENY_MESSAGE, false);
			}
			else if(signatureNone) {
				esitoExpectedFruizione = esiti.convertoToCode(EsitoTransazioneName.ERRORE_TOKEN);
				org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.Utils.verifyKo(response,
						org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.Utils.INVALID_TOKEN, 401,
						org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.Utils.INVALID_TOKEN_MESSAGE, true);
			}
		}
		else {
			org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.Utils.verifyOk(response, 200, richiesta.contentType());
		}

		String fruizioneRequestContent = AttributeAuthorityTest.API.equals(api) ? null : attese.msgRequestDetail();
		DBVerifier.verify(idTransazione, esitoExpectedFruizione, attese.msgErroreFruizione(),
				null, fruizioneRequestContent, attese.msgResponseDetail());
		if(checkErogatore && (attese.msgErroreErogazione()==null || attese.mittente()!=null)) {
			if(testId!=null) {
				idTransazione = DBVerifier.getIdTransazione(now, testId);
			}
			else {
				idTransazione = response.getHeaderFirstValue(HEADER_ID_TRANSAZIONE_EROGAZIONE);
			}
			assertNotNull(idTransazione);
			DBVerifier.verify(idTransazione, esitoExpectedErogazione, attese.msgErroreErogazione(),
					attese.mittente(), attese.msgRequestDetail(), attese.msgResponseDetail());
		}

		return response;
	}

	/**
	 * Caso negativo: con la chiave KMS disabilitata nel simulatore l'operazione di GovWay fallisce; si verifica che
	 * la risposta sia un errore (se atteso) e che il diagnostico di una transazione dell'API riporti l'errore KMS.
	 */
	public static void testChiaveDisabilitata(Logger logCore, String api, String operazione, String contentType, boolean erroreAtteso) throws Exception {
		Date now = DateManager.getDate();
		byte[] content = null;
		if(HttpConstants.CONTENT_TYPE_JSON.equals(contentType)) {
			content = Bodies.getJson(Bodies.SMALL_SIZE).getBytes();
		}
		else if(HttpConstants.CONTENT_TYPE_XML.equals(contentType)) {
			content = Bodies.getXML(Bodies.SMALL_SIZE).getBytes();
		}
		else {
			content = Bodies.getSOAPEnvelope11(Bodies.SMALL_SIZE).getBytes();
		}
		Richiesta richiesta = new Richiesta(contentType, content, api, operazione);
		HttpRequest request = buildRequest(richiesta, operazione);
		if(isValidazione(api) && AuthorizationServerValidazioneTest.VALIDAZIONE_JWE.equals(operazione)) {
			request.addHeader(HttpConstants.AUTHORIZATION, HttpConstants.AUTHORIZATION_PREFIX_BEARER+buildJweToken(logCore, false));
		}
		HttpResponse response = HttpUtilities.httpInvoke(request);
		if(erroreAtteso) {
			assertNotEquals("Atteso un errore con la chiave KMS disabilitata", 200, response.getResultHTTPOperation());
		}
		verificaDiagnosticoKms(now, api);
	}

	private static void verificaDiagnosticoKms(Date now, String api) throws Exception {
		String query = "select count(*) from msgdiagnostici m, transazioni t where m.id_transazione = t.id and t.data_ingresso_richiesta > ? and t.nome_servizio = ? and m.messaggio LIKE '%"+KMS_DISABLED+"%'";
		int count = 0;
		for (int i = 0; i < 10 && count==0; i++) {
			// la scrittura su database avviene dopo aver risposto al client
			Utilities.sleep(500);
			count = ConfigLoader.getDbUtils().readValue(query, Integer.class, new java.sql.Timestamp(now.getTime()), api);
		}
		assertTrue("Diagnostico con l'errore KMS '"+KMS_DISABLED+"' non trovato nelle transazioni dell'API "+api, count>0);
	}

	/**
	 * JWS firmato dal client di test: con la chiave di soggetto1 per i token inoltrati, con quella di 'erogatore'
	 * (stessa chiave della chiave KMS 'alias/govway-test-erogatore') per la validazione.
	 */
	private static String buildJwsToken(Logger log, boolean soggetto1, boolean signatureNone) throws Exception {
		String alias = soggetto1 ? "soggetto1_multipleou" : "erogatore"; // soggetto1_multipleou: certificato generato con RSA256
		Properties props = new Properties();
		if(soggetto1) {
			props.put("rs.security.keystore.file", ConfigLoader.getGovwayCfgKeys() + "/soggetto1_multipleOU.jks");
			props.put("rs.security.keystore.password", "123456");
			props.put("rs.security.key.password", "123456");
		}
		else {
			props.put("rs.security.keystore.file", ConfigLoader.getGovwayCfgKeys() + EROGATORE_JKS);
			props.put("rs.security.keystore.password", EROGATORE_JKS_PS);
			props.put("rs.security.key.password", EROGATORE_JKS_PS);
		}
		props.put("rs.security.keystore.type", "jks");
		props.put("rs.security.keystore.alias", alias);
		if(signatureNone) {
			props.put("rs.security.signature.algorithm", "NONE");
			props.put("rs.security.signature.include.cert", "false");
			props.put("rs.security.signature.include.key.id", "false");
		}
		else {
			props.put("rs.security.signature.algorithm", "RS256");
			props.put("rs.security.signature.include.cert", "true");
			props.put("rs.security.signature.include.key.id", "true");
		}
		props.put("rs.security.signature.include.public.key", "false");
		props.put("rs.security.signature.include.cert.sha1", "false");
		props.put("rs.security.signature.include.cert.sha256", "false");
		log.debug("JWS firmato con l'alias '{}'", alias);
		return new JsonSignature(props, new JWSOptions(JOSESerialization.COMPACT)).sign(claims(alias));
	}

	/**
	 * JWE cifrato dal client di test con RSA-OAEP-256 (KMS non decifra RSA1_5): per il certificato di soggetto1 per i
	 * token inoltrati (la fruizione lo decifra con la chiave software e lo cifra di nuovo per 'client2'), per il
	 * certificato 'client2' (decifrato da GovWay con la chiave KMS 'alias/govway-test-client2-decrypt') per la validazione.
	 */
	private static String buildJweToken(Logger log, boolean soggetto1) throws Exception {
		String alias = soggetto1 ? "soggetto1_multipleou" : "client2";
		Properties props = new Properties();
		props.put("rs.security.keystore.file", ConfigLoader.getGovwayCfgKeys() + EROGATORE_JKS);
		props.put("rs.security.keystore.type", "jks");
		props.put("rs.security.keystore.alias", alias);
		props.put("rs.security.keystore.password", EROGATORE_JKS_PS);
		props.put("rs.security.encryption.key.algorithm", "RSA-OAEP-256");
		props.put("rs.security.encryption.content.algorithm", "A256GCM");
		props.put("rs.security.encryption.include.cert", "true");
		props.put("rs.security.encryption.include.public.key", "false");
		props.put("rs.security.encryption.include.key.id", "true");
		props.put("rs.security.encryption.include.cert.sha1", "false");
		props.put("rs.security.encryption.include.cert.sha256", "false");
		log.debug("JWE cifrato per l'alias '{}'", alias);
		return new JsonEncrypt(props, new JWEOptions(JOSESerialization.COMPACT)).encrypt(claims(alias));
	}

	private static String claims(String alias) {
		long now = DateManager.getTimeMillis()/1000;
		return "{\n"+
				"\"iss\": \"http://iss/"+alias+"\",\n"+
				"\"sub\": \"testSub-"+alias+"\",\n"+
				"\"client_id\": \"testClientId-"+alias+"\",\n"+
				"\"azp\": \"testClientId-"+alias+"\",\n"+
				"\"username\": \"testUser-"+alias+"\",\n"+
				"\"preferred_username\": \"testUser-"+alias+"\",\n"+
				"\"aud\": \"testAud-"+alias+"\",\n"+
				"\"iat\": "+now+",\n"+
				"\"exp\": "+(now+300)+",\n"+
				"\"jti\": \""+java.util.UUID.randomUUID().toString()+"\"\n"+
				"}";
	}

}
