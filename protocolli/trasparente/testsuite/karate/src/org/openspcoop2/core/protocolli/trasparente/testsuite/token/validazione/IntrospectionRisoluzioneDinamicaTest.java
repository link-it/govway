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

import static org.junit.Assert.assertTrue;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.protocol.sdk.constants.EsitoTransazioneName;
import org.openspcoop2.utils.transport.http.HttpResponse;

/**
 * Chiamata http di introspection della token policy, con URL fissa, e parti dinamiche in:
 * nome del parametro/header/form che contiene il token, content-type, credenziali basic e bearer,
 * timeout, truststore e keystore client della connessione https.
 *
 * Il servizio verifica un valore atteso fisso: sulla stessa policy vengono alternati il valore atteso e uno diverso,
 * in entrambi gli ordini, e ogni richiesta deve essere gestita con il proprio valore risolto
 * e non con quello della richiesta precedente.
 * Ogni richiesta utilizza un token diverso, in modo che l'esito della introspection non venga recuperato dalla cache.
 *
 * Le URL di introspection e userinfo con parti dinamiche sono verificate in IntrospectionUserInfoUrlRisoluzioneDinamicaTest.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class IntrospectionRisoluzioneDinamicaTest extends ConfigLoader {

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}


	// *** Nome del parametro, dell'header e del form che contengono il token, content-type ***

	@Test
	public void tokenQueryParameter() throws Exception {
		sequenzaIntrospection("introspection",
				() -> bearer(headers(HDR_TOKEN_PARAM, TOKEN_PARAM_ATTESO), opaco()),
				() -> bearer(headers(HDR_TOKEN_PARAM, "rd_token_diverso"), opaco()));
	}

	private static final String AZIONE_HEADER = "introspection-header";

	@Test
	public void tokenHeader() throws Exception {
		sequenzaIntrospection(AZIONE_HEADER,
				() -> bearer(headers(HDR_TOKEN_HEADER, TOKEN_HEADER_ATTESO, HDR_CONTENT_TYPE, CONTENT_TYPE_ATTESO), opaco()),
				() -> bearer(headers(HDR_TOKEN_HEADER, "rd-token-diverso", HDR_CONTENT_TYPE, CONTENT_TYPE_ATTESO), opaco()));
	}

	@Test
	public void contentType() throws Exception {
		sequenzaIntrospection(AZIONE_HEADER,
				() -> bearer(headers(HDR_TOKEN_HEADER, TOKEN_HEADER_ATTESO, HDR_CONTENT_TYPE, CONTENT_TYPE_ATTESO), opaco()),
				() -> bearer(headers(HDR_TOKEN_HEADER, TOKEN_HEADER_ATTESO, HDR_CONTENT_TYPE, "text/plain"), opaco()));
	}

	@Test
	public void tokenForm() throws Exception {
		sequenzaIntrospection("introspection-form",
				() -> bearer(headers(HDR_TOKEN_PARAM, TOKEN_PARAM_ATTESO), opaco()),
				() -> bearer(headers(HDR_TOKEN_PARAM, "rd_token_diverso"), opaco()));
	}


	// *** Autenticazione verso il servizio ***

	private static final String AZIONE_BASIC = "introspection-basic";

	@Test
	public void basicUsername() throws Exception {
		sequenzaIntrospection(AZIONE_BASIC,
				() -> bearer(headers(HDR_BASIC_USERNAME, BASIC_USERNAME_ATTESO, HDR_BASIC_PS, BASIC_PS_ATTESA), opaco()),
				() -> bearer(headers(HDR_BASIC_USERNAME, "rd-utente-diverso", HDR_BASIC_PS, BASIC_PS_ATTESA), opaco()));
	}

	@Test
	public void basicPassword() throws Exception {
		sequenzaIntrospection(AZIONE_BASIC,
				() -> bearer(headers(HDR_BASIC_USERNAME, BASIC_USERNAME_ATTESO, HDR_BASIC_PS, BASIC_PS_ATTESA), opaco()),
				() -> bearer(headers(HDR_BASIC_USERNAME, BASIC_USERNAME_ATTESO, HDR_BASIC_PS, PS_ERRATA), opaco()));
	}

	@Test
	public void bearerToken() throws Exception {
		sequenzaIntrospection("introspection-bearer",
				() -> bearer(headers(HDR_BEARER, BEARER_ATTESO), opaco()),
				() -> bearer(headers(HDR_BEARER, "rd-bearer-diverso"), opaco()));
	}


	// *** Timeout ***

	@Test
	public void readTimeout() throws Exception {
		// il servizio risponde dopo SLEEP_READ_TIMEOUT ms
		sequenzaIntrospection("introspection-read-timeout",
				() -> bearer(headers(HDR_READ_TIMEOUT, "15000", HDR_CONNECTION_TIMEOUT, "10000"), opaco()),
				() -> bearer(headers(HDR_READ_TIMEOUT, (SLEEP_READ_TIMEOUT/4)+"", HDR_CONNECTION_TIMEOUT, "10000"), opaco()),
				EsitoTransazioneName.ERRORE_RESPONSE_TIMEOUT);
	}

	private static final String AZIONE_CONNECTION_TIMEOUT = "introspection-connection-timeout";
	private static final int CONNECTION_TIMEOUT_LUNGO = 4000;
	private static final int CONNECTION_TIMEOUT_BREVE = 1000;

	@Test
	public void connectionTimeout() throws Exception {
		// il servizio non è raggiungibile (regola iptables DROP): la durata della richiesta dipende dal connection timeout risolto
		connectionTimeout(CONNECTION_TIMEOUT_LUNGO);
		connectionTimeout(CONNECTION_TIMEOUT_BREVE);
		connectionTimeout(CONNECTION_TIMEOUT_LUNGO);
		resetCacheRisoluzioneDinamica();
		connectionTimeout(CONNECTION_TIMEOUT_BREVE);
		connectionTimeout(CONNECTION_TIMEOUT_LUNGO);
	}
	private void connectionTimeout(int timeout) throws Exception {
		long start = System.currentTimeMillis();
		HttpResponse response = invoke(AZIONE_CONNECTION_TIMEOUT, bearer(headers(HDR_READ_TIMEOUT, "15000", HDR_CONNECTION_TIMEOUT, timeout+""), opaco()));
		long elapsed = System.currentTimeMillis() - start;
		verifyKo(response, 401, EsitoTransazioneName.ERRORE_CONNECTION_TIMEOUT);
		if(timeout == CONNECTION_TIMEOUT_LUNGO) {
			assertTrue("Tempo di risposta "+elapsed+"ms: connection timeout ("+timeout+"ms) non applicato", elapsed >= (CONNECTION_TIMEOUT_LUNGO - 500));
		}
		else {
			assertTrue("Tempo di risposta "+elapsed+"ms: connection timeout ("+timeout+"ms) non applicato", elapsed < (CONNECTION_TIMEOUT_LUNGO - 1000));
		}
	}


	// *** Https: truststore e crl ***

	private static final String AZIONE_HTTPS = "introspection-https";

	private Map<String, String> https(String location, String ps, String type){
		return bearer(headers(HDR_SSL_LOCATION, location, HDR_SSL_PS, ps, HDR_SSL_TYPE, type), opaco());
	}
	private Map<String, String> httpsOk() throws Exception{
		return https(copy(TRUSTSTORE_SSL).getAbsolutePath(), TRUSTSTORE_SSL_PS, JKS);
	}

	@Test
	public void httpsTruststoreLocation() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS, this::httpsOk,
				() -> https(pathInesistente(".jks"), TRUSTSTORE_SSL_PS, JKS));
	}

	@Test
	public void httpsTruststorePassword() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS, this::httpsOk,
				() -> https(copy(TRUSTSTORE_SSL).getAbsolutePath(), PS_ERRATA, JKS));
	}

	@Test
	public void httpsTruststoreType() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS, this::httpsOk,
				() -> https(copy(TRUSTSTORE_SSL).getAbsolutePath(), TRUSTSTORE_SSL_PS, "tipo-errato"));
	}

	@Test
	public void httpsTruststoreAlgoritmo() throws Exception {
		sequenzaIntrospection("introspection-https-algoritmo",
				() -> bearer(headers(HDR_SSL_ALGORITHM, ALGORITMO_TRUST_MANAGER), opaco()),
				() -> bearer(headers(HDR_SSL_ALGORITHM, ALGORITMO_INESISTENTE), opaco()));
	}

	@Test
	public void httpsTruststoreCrl() throws Exception {
		sequenzaIntrospection("introspection-https-crl",
				() -> bearer(headers(HDR_SSL_CRL, copy(CRL_VALIDA).getAbsolutePath()), opaco()),
				() -> bearer(headers(HDR_SSL_CRL, pathInesistente(".crl")), opaco()));
	}


	// *** Https con autenticazione client: keystore ***

	private static final String AZIONE_HTTPS_CLIENT = "introspection-https-client";

	private Map<String, String> httpsClient(String location, String ps, String type, String alias, String keyPs){
		return httpsClient(location, ps, type, alias, keyPs, ALGORITMO_KEY_MANAGER);
	}
	private Map<String, String> httpsClient(String location, String ps, String type, String alias, String keyPs, String algoritmo){
		return bearer(headers(HDR_CLIENT_LOCATION, location, HDR_CLIENT_PS, ps, HDR_CLIENT_TYPE, type, HDR_CLIENT_ALIAS, alias, HDR_CLIENT_KEY_PS, keyPs,
				HDR_CLIENT_ALGORITHM, algoritmo), opaco());
	}
	private Map<String, String> httpsClientOk() throws Exception{
		return httpsClient(copy(SOGGETTO1.getFile()).getAbsolutePath(), SOGGETTO1.getPs(), JKS, SOGGETTO1.getAlias(), SOGGETTO1.getKeyPs());
	}

	@Test
	public void httpsClientKeystoreLocation() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS_CLIENT, this::httpsClientOk,
				() -> httpsClient(pathInesistente(".jks"), SOGGETTO1.getPs(), JKS, SOGGETTO1.getAlias(), SOGGETTO1.getKeyPs()));
	}

	@Test
	public void httpsClientKeystorePassword() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS_CLIENT, this::httpsClientOk,
				() -> httpsClient(copy(SOGGETTO1.getFile()).getAbsolutePath(), PS_ERRATA, JKS, SOGGETTO1.getAlias(), SOGGETTO1.getKeyPs()));
	}

	@Test
	public void httpsClientKeystoreType() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS_CLIENT, this::httpsClientOk,
				() -> httpsClient(copy(SOGGETTO1.getFile()).getAbsolutePath(), SOGGETTO1.getPs(), "tipo-errato", SOGGETTO1.getAlias(), SOGGETTO1.getKeyPs()));
	}

	@Test
	public void httpsClientKeyAlias() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS_CLIENT, this::httpsClientOk,
				() -> httpsClient(copy(SOGGETTO1.getFile()).getAbsolutePath(), SOGGETTO1.getPs(), JKS, "alias-inesistente", SOGGETTO1.getKeyPs()));
	}

	@Test
	public void httpsClientKeyAlgoritmo() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS_CLIENT, this::httpsClientOk,
				() -> httpsClient(copy(SOGGETTO1.getFile()).getAbsolutePath(), SOGGETTO1.getPs(), JKS, SOGGETTO1.getAlias(), SOGGETTO1.getKeyPs(), ALGORITMO_INESISTENTE));
	}

	@Test
	public void httpsClientKeyPassword() throws Exception {
		sequenzaIntrospection(AZIONE_HTTPS_CLIENT, this::httpsClientOk,
				() -> httpsClient(copy(SOGGETTO1.getFile()).getAbsolutePath(), SOGGETTO1.getPs(), JKS, SOGGETTO1.getAlias(), PS_ERRATA));
	}

}
