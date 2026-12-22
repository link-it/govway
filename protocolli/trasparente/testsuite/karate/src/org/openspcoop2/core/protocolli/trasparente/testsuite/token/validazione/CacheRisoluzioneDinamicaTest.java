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
package org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import java.io.File;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.protocol.sdk.constants.EsitoTransazioneName;

/**
 * Cache delle risposte della validazione (JWT, introspection, userinfo).
 *
 * Lo stesso token viene inviato con valori risolti diversi: l'esito salvato in cache per una risoluzione
 * non deve essere riutilizzato per una risoluzione diversa (che deve essere rifiutata o restituire un altro soggetto),
 * mentre per la stessa risoluzione viene riutilizzato.
 * Se la policy non contiene parti dinamiche la chiave della cache contiene solamente il token.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CacheRisoluzioneDinamicaTest extends ConfigLoader {

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}

	private static final String VALIDAZIONE_JWT = "ValidazioneJWT";
	private static final String INTROSPECTION = "Introspection";
	private static final String USER_INFO = "UserInfo";

	private static String prefisso(String funzione, String policy) {
		return funzione+"_"+policy+"_PA_";
	}
	/** Chiavi della cache relative al token per la funzione e la policy indicate */
	private static List<String> chiavi(String funzione, String policy, String token) throws Exception {
		String prefisso = prefisso(funzione, policy);
		return chiaviCacheToken().stream().filter(k -> k.startsWith(prefisso) && k.contains(token)).toList();
	}
	/** Policy senza parti dinamiche: un'unica chiave contenente solamente il token */
	private static void verificaChiaveSoloToken(String funzione, String policy, String token) throws Exception {
		assertEquals(List.of(prefisso(funzione, policy)+token), chiavi(funzione, policy, token));
	}
	/** Policy con parti dinamiche: una chiave per ogni risoluzione diversa andata a buon fine, mai con il solo token */
	private static void verificaChiaviDinamiche(String funzione, String policy, String token, int attese) throws Exception {
		List<String> chiavi = chiavi(funzione, policy, token);
		assertEquals("Chiavi: "+chiavi, attese, chiavi.size());
		assertFalse("Chiavi: "+chiavi, chiavi.contains(prefisso(funzione, policy)+token));
	}



	// *** Policy senza parti dinamiche ***

	@Test
	public void staticoJws() throws Exception {
		fileFisso("statico-jws", "jwks", jwksContent(EROGATORE));
		String token = jws(EROGATORE);
		verifyOk(invoke("statico-jws", bearer(headers(), token)), EROGATORE.getSubject());
		verifyOk(invoke("statico-jws", bearer(headers(), token)), EROGATORE.getSubject());
		verificaChiaveSoloToken(VALIDAZIONE_JWT, "RD-Statico-JWS", token);
	}

	@Test
	public void staticoDiscovery() throws Exception {
		File jwks = fileFisso("statico-discovery", "jwks", jwksContent(EROGATORE));
		fileFisso("statico-discovery", "json", "{\"issuer\":\"rd-issuer\",\"jwks_uri\":\""+echoUrl(jwks)+"\",\"introspection_endpoint\":\"-\",\"userinfo_endpoint\":\"-\"}");
		String token = jws(EROGATORE);
		verifyOk(invoke("statico-discovery", bearer(headers(), token)), EROGATORE.getSubject());
		verifyOk(invoke("statico-discovery", bearer(headers(), token)), EROGATORE.getSubject());
		verificaChiaveSoloToken(VALIDAZIONE_JWT, "RD-Statico-Discovery", token);
	}

	@Test
	public void staticoIntrospection() throws Exception {
		introspectionResponseFissa("statico-introspection", EROGATORE.getSubject());
		String token = opaco();
		verifyOk(invoke("statico-introspection", bearer(headers(), token)), EROGATORE.getSubject());
		verifyOk(invoke("statico-introspection", bearer(headers(), token)), EROGATORE.getSubject());
		verificaChiaveSoloToken(INTROSPECTION, "RD-Statico-Introspection", token);
	}

	@Test
	public void staticoUserInfo() throws Exception {
		userInfoResponseFissa("statico-userinfo", EROGATORE.getSubject());
		String token = opaco();
		verifyOk(invoke("statico-userinfo", bearer(headers(), token)), EROGATORE.getSubject());
		verifyOk(invoke("statico-userinfo", bearer(headers(), token)), EROGATORE.getSubject());
		verificaChiaveSoloToken(USER_INFO, "RD-Statico-UserInfo", token);
	}



	// *** Validazione JWT: stesso token, valore risolto corretto, errato e di nuovo corretto ***

	/** Header della richiesta per il valore risolto indicato */
	@FunctionalInterface
	private interface Valore {
		Map<String, String> headers(String valore) throws Exception;
	}
	/**
	 * Corretto (salvato in cache), errato (deve essere rifiutato e non trovato in cache), corretto (trovato in cache):
	 * un'unica chiave, contenente anche la risoluzione dei valori dinamici.
	 */
	private static void sequenza(String azione, String funzione, String policy, String token, String subject,
			Valore richiesta, String corretto, String errato) throws Exception {
		verifyOk(invoke(azione, bearer(richiesta.headers(corretto), token)), subject);
		verifyKoToken(invoke(azione, bearer(richiesta.headers(errato), token)));
		verifyOk(invoke(azione, bearer(richiesta.headers(corretto), token)), subject);
		verificaChiaviDinamiche(funzione, policy, token, 1);
	}

	@Test
	public void jwtLocation() throws Exception {
		sequenza("jws-jwk-file", VALIDAZIONE_JWT, "RD-JWS-JWK-File", jws(EROGATORE), EROGATORE.getSubject(),
				v -> headers(HDR_KEYSTORE, v),
				jwks(EROGATORE).getAbsolutePath(), jwks(SOGGETTO1).getAbsolutePath());
	}

	@Test
	public void jwtAlias() throws Exception {
		// erogatore.jks contiene sia il certificato 'erogatore' che il certificato 'soggetto1'
		sequenza("jws-keystore-file", VALIDAZIONE_JWT, "RD-JWS-Keystore-File", jws(EROGATORE), EROGATORE.getSubject(),
				v -> headers(HDR_KEYSTORE, EROGATORE.getFile(), HDR_KEYSTORE_TYPE, JKS, HDR_KEYSTORE_ALIAS, v, HDR_KEYSTORE_PS, EROGATORE.getPs()),
				EROGATORE.getAlias(), SOGGETTO1.getAlias());
	}

	@Test
	public void jwtCrl() throws Exception {
		sequenza("jws-crl", VALIDAZIONE_JWT, "RD-JWS-Crl", jwsX5c(XCA_CLIENT, XCA_CLIENT_ALIAS), XCA_SUBJECT,
				v -> headers(HDR_CRL, v),
				copy(CRL_VALIDA).getAbsolutePath(), pathInesistente(".crl"));
	}

	@Test
	public void jweKeyPassword() throws Exception {
		// il keystore con la password errata è una copia: i keystore vengono salvati in cache per path
		String keystoreCorretto = EROGATORE.getFile();
		String keystoreErrato = copy(EROGATORE.getFile()).getAbsolutePath();
		sequenza("jwe-keystore-file", VALIDAZIONE_JWT, "RD-JWE-Keystore-File", RisoluzioneDinamicaUtils.jwe(EROGATORE), EROGATORE.getSubject(),
				v -> headers(HDR_KEYSTORE, PS_ERRATA.equals(v) ? keystoreErrato : keystoreCorretto, HDR_KEYSTORE_TYPE, JKS,
						HDR_KEYSTORE_ALIAS, EROGATORE.getAlias(), HDR_KEYSTORE_PS, EROGATORE.getPs(), HDR_KEY_PS, v),
				EROGATORE.getKeyPs(), PS_ERRATA);
	}

	@Test
	public void discoveryEndpoint() throws Exception {
		sequenza("discovery", VALIDAZIONE_JWT, "RD-Discovery", jws(EROGATORE), EROGATORE.getSubject(),
				v -> headers(HDR_DISCOVERY, v),
				discoveryDocument(echoUrl(jwks(EROGATORE)), "-", "-").getAbsolutePath(),
				discoveryDocument(echoUrl(jwks(SOGGETTO1)), "-", "-").getAbsolutePath());
	}

	@Test
	public void discoveryJwksUri() throws Exception {
		// stesso documento di discovery (stessa risoluzione dei valori della policy): cambia solamente il jwks_uri, che contiene una parte dinamica
		String discovery = discoveryDocument(ECHO_HTTP+"?destFile=${header:"+HDR_KEYSTORE+"}&destFileContentType=application/json", "-", "-").getAbsolutePath();
		sequenza("discovery", VALIDAZIONE_JWT, "RD-Discovery", jws(EROGATORE), EROGATORE.getSubject(),
				v -> headers(HDR_DISCOVERY, discovery, HDR_KEYSTORE, v),
				jwks(EROGATORE).getAbsolutePath(), jwks(SOGGETTO1).getAbsolutePath());
	}



	// *** Introspection e userinfo ***

	/** Stesso token con un valore atteso dal servizio e un valore diverso: la richiesta con il valore diverso deve essere rifiutata */
	private static void sequenzaHttp(String azione, String funzione, String policy, Valore richiesta, String atteso, String diverso) throws Exception {
		String token = opaco();
		verifyOk(invoke(azione, bearer(richiesta.headers(atteso), token)), EROGATORE.getSubject());
		verifyKo(invoke(azione, bearer(richiesta.headers(diverso), token)), 401, EsitoTransazioneName.ERRORE_TOKEN);
		verifyOk(invoke(azione, bearer(richiesta.headers(atteso), token)), EROGATORE.getSubject());
		verificaChiaviDinamiche(funzione, policy, token, 1);
	}
	/** Stesso token con due risposte diverse (soggetti diversi) restituite dall'endpoint risolto: A, B, A */
	private static void sequenzaRisposte(String azione, String funzione, String policy, Valore richiesta, File rispostaA, File rispostaB) throws Exception {
		String token = opaco();
		verifyOk(invoke(azione, bearer(richiesta.headers(rispostaA.getAbsolutePath()), token)), EROGATORE.getSubject());
		verifyOk(invoke(azione, bearer(richiesta.headers(rispostaB.getAbsolutePath()), token)), SOGGETTO1.getSubject());
		verifyOk(invoke(azione, bearer(richiesta.headers(rispostaA.getAbsolutePath()), token)), EROGATORE.getSubject());
		verificaChiaviDinamiche(funzione, policy, token, 2);
	}

	@Test
	public void introspectionUrl() throws Exception {
		sequenzaRisposte("introspection-url", INTROSPECTION, "RD-Introspection-Url", v -> headers(HDR_INTROSPECTION, v),
				introspectionResponse(EROGATORE.getSubject()), introspectionResponse(SOGGETTO1.getSubject()));
	}

	@Test
	public void introspectionTokenParam() throws Exception {
		introspectionResponseFissa("introspection", EROGATORE.getSubject());
		sequenzaHttp("introspection", INTROSPECTION, "RD-Introspection", v -> headers(HDR_TOKEN_PARAM, v),
				TOKEN_PARAM_ATTESO, "rd_token_diverso");
	}

	@Test
	public void introspectionBasic() throws Exception {
		introspectionResponseFissa("introspection-basic", EROGATORE.getSubject());
		sequenzaHttp("introspection-basic", INTROSPECTION, "RD-Introspection-Basic", v -> headers(HDR_BASIC_USERNAME, BASIC_USERNAME_ATTESO, HDR_BASIC_PS, v),
				BASIC_PS_ATTESA, PS_ERRATA);
	}

	@Test
	public void userInfoUrl() throws Exception {
		sequenzaRisposte("userinfo-url", USER_INFO, "RD-UserInfo-Url", v -> headers(HDR_USERINFO, v),
				userInfoResponse(EROGATORE.getSubject()), userInfoResponse(SOGGETTO1.getSubject()));
	}

	@Test
	public void discoveryIntrospection() throws Exception {
		// endpoint di introspection, restituito dal discovery, con una parte dinamica
		String discovery = discoveryDocument("-",
				ECHO_HTTP+"?destFile=${header:"+HDR_INTROSPECTION+"}&destFileContentType=application/json&existsQueryParameters="+TOKEN_PARAM_ATTESO, "-").getAbsolutePath();
		sequenzaRisposte("discovery-introspection", INTROSPECTION, "RD-Discovery-Introspection", v -> headers(HDR_DISCOVERY, discovery, HDR_INTROSPECTION, v),
				introspectionResponse(EROGATORE.getSubject()), introspectionResponse(SOGGETTO1.getSubject()));
	}

	@Test
	public void discoveryUserInfo() throws Exception {
		// endpoint di userinfo, restituito dal discovery, con una parte dinamica
		String discovery = discoveryDocument("-", "-",
				ECHO_HTTP+"?destFile=${header:"+HDR_USERINFO+"}&destFileContentType=application/json").getAbsolutePath();
		sequenzaRisposte("discovery-userinfo", USER_INFO, "RD-Discovery-UserInfo", v -> headers(HDR_DISCOVERY, discovery, HDR_USERINFO, v),
				userInfoResponse(EROGATORE.getSubject()), userInfoResponse(SOGGETTO1.getSubject()));
	}

}
