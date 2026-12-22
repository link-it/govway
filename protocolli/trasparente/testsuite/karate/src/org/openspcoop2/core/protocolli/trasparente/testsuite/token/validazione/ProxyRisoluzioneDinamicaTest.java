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

import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import java.io.File;
import java.util.Map;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.opzioni_avanzate.HttpProxyThread;

/**
 * Proxy configurato nella token policy (e nell'attribute authority):
 * il download del keystore (location http della validazione JWT, jwks_uri del dynamic discovery,
 * risposta JWS dell'attribute authority) deve transitare dal proxy, con porta e credenziali corrette.
 *
 * Il proxy di test (mitmdump) aggiunge ad ogni richiesta inoltrata l'header {@link RisoluzioneDinamicaUtils#HDR_VIA_PROXY};
 * il servizio che restituisce il keystore ne verifica la presenza: un download diretto (senza proxy) fallisce.
 *
 * Vengono inoltre verificati i campi del proxy definiti tramite parti dinamiche (validazione JWT e introspection).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ProxyRisoluzioneDinamicaTest extends ConfigLoader {

	/** Il proxy senza autenticazione ignora le credenziali */
	private static final String PROXY_USERNAME_NON_UTILIZZATO = "rd-non-utilizzato";

	private static HttpProxyThread proxyNoAuth;
	private static HttpProxyThread proxyAuth;

	@BeforeClass
	public static void startProxies() throws Exception {
		proxyNoAuth = startProxy(PORT_PROXY_NO_AUTH, null, null);
		proxyAuth = startProxy(PORT_PROXY_AUTH, PROXY_USERNAME, PROXY_PS);
	}
	@AfterClass
	public static void stopProxies() throws Exception {
		try {
			stopProxy(proxyNoAuth);
		}finally {
			stopProxy(proxyAuth);
		}
	}

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}


	// *** Validazione JWT: proxy definito con costanti ***

	private void jwksViaProxy(String azione, Chiave chiave) throws Exception {
		verifyOk(invoke(azione, bearer(headers(HDR_KEYSTORE, jwks(chiave).getAbsolutePath()), jws(chiave))), chiave.getSubject());
	}

	@Test
	public void jwsProxy() throws Exception {
		jwksViaProxy("jws-proxy", EROGATORE);
		jwksViaProxy("jws-proxy", SOGGETTO1);
	}

	@Test
	public void jwsProxyAutenticazione() throws Exception {
		jwksViaProxy("jws-proxy-auth", EROGATORE);
		jwksViaProxy("jws-proxy-auth", SOGGETTO1);
	}

	@Test
	public void jwsProxyAutenticazioneCredenzialiErrate() throws Exception {
		// le credenziali errate devono essere rifiutate dal proxy
		verifyKoToken(invoke("jws-proxy-auth-errata", bearer(headers(HDR_KEYSTORE, jwks(EROGATORE).getAbsolutePath()), jws(EROGATORE))));
	}

	@Test
	public void jwsProxyNonDisponibile() throws Exception {
		// il keystore è raggiungibile anche direttamente: con il proxy non disponibile il download non deve avvenire
		verifyKoToken(invoke("jws-proxy-non-disponibile", bearer(headers(HDR_KEYSTORE, jwks(EROGATORE).getAbsolutePath()), jws(EROGATORE))));
	}


	// *** Validazione JWT: proxy definito con parti dinamiche ***

	private static final String AZIONE_JWS_PROXY_DINAMICO = "jws-proxy-dinamico";

	/** Hostname non risolvibile (dominio riservato .invalid) */
	private static final String PROXY_HOST_INESISTENTE = "rd-proxy-inesistente.invalid";
	private static final String PROXY_HOST = "127.0.0.1";

	private Map<String, String> jwsProxyDinamico(Chiave chiave, String host, int port, String username, String ps) throws Exception {
		return bearer(headers(HDR_KEYSTORE, jwks(chiave).getAbsolutePath(), HDR_PROXY_HOST, host, HDR_PROXY_PORT, port+"",
				HDR_PROXY_USERNAME, username, HDR_PROXY_PS, ps), jws(chiave));
	}

	@Test
	public void jwsProxyDinamicoHostname() throws Exception {
		sequenzaChiave(AZIONE_JWS_PROXY_DINAMICO, EROGATORE, SOGGETTO1,
				c -> jwsProxyDinamico(c, PROXY_HOST, PORT_PROXY_NO_AUTH, PROXY_USERNAME_NON_UTILIZZATO, PS_ERRATA),
				c -> jwsProxyDinamico(c, PROXY_HOST_INESISTENTE, PORT_PROXY_NO_AUTH, PROXY_USERNAME_NON_UTILIZZATO, PS_ERRATA), Ko.token());
	}

	@Test
	public void jwsProxyDinamicoPorta() throws Exception {
		// la porta del proxy con autenticazione, con credenziali non valide, deve portare al rifiuto
		sequenzaChiave(AZIONE_JWS_PROXY_DINAMICO, EROGATORE, SOGGETTO1,
				c -> jwsProxyDinamico(c, PROXY_HOST, PORT_PROXY_NO_AUTH, PROXY_USERNAME_NON_UTILIZZATO, PS_ERRATA),
				c -> jwsProxyDinamico(c, PROXY_HOST, PORT_PROXY_AUTH, PROXY_USERNAME_NON_UTILIZZATO, PS_ERRATA), Ko.token());
	}

	@Test
	public void jwsProxyDinamicoCredenziali() throws Exception {
		sequenzaChiave(AZIONE_JWS_PROXY_DINAMICO, EROGATORE, SOGGETTO1,
				c -> jwsProxyDinamico(c, PROXY_HOST, PORT_PROXY_AUTH, PROXY_USERNAME, PROXY_PS),
				c -> jwsProxyDinamico(c, PROXY_HOST, PORT_PROXY_AUTH, PROXY_USERNAME, PS_ERRATA), Ko.token());
	}


	// *** Dynamic Discovery: documento e jwks_uri tramite proxy ***

	@Test
	public void discoveryProxy() throws Exception {
		File discoveryA = discoveryDocument(echoUrl(jwks(EROGATORE), viaProxyQuery()), "-", "-");
		File discoveryB = discoveryDocument(echoUrl(jwks(SOGGETTO1), viaProxyQuery()), "-", "-");
		verifyOk(invoke("discovery-proxy", bearer(headers(HDR_DISCOVERY, discoveryA.getAbsolutePath()), jws(EROGATORE))), EROGATORE.getSubject());
		// documento diverso: richiede anche la chiave di cache del discovery basata sull'endpoint risolto
		verifyOk(invoke("discovery-proxy", bearer(headers(HDR_DISCOVERY, discoveryB.getAbsolutePath()), jws(SOGGETTO1))), SOGGETTO1.getSubject());
	}


	// *** Introspection: proxy definito con parti dinamiche ***

	private static final String AZIONE_INTROSPECTION_PROXY = "introspection-proxy";

	private Map<String, String> introspectionProxy(int port, String username, String ps) {
		return introspectionProxy(PROXY_HOST, port, username, ps);
	}
	private Map<String, String> introspectionProxy(String host, int port, String username, String ps) {
		return bearer(headers(HDR_PROXY_HOST, host, HDR_PROXY_PORT, port+"", HDR_PROXY_USERNAME, username, HDR_PROXY_PS, ps), opaco());
	}

	@Test
	public void introspectionProxyDinamicoHostname() throws Exception {
		sequenzaIntrospection(AZIONE_INTROSPECTION_PROXY, () -> introspectionProxy(PROXY_HOST, PORT_PROXY_NO_AUTH, PROXY_USERNAME_NON_UTILIZZATO, PS_ERRATA),
				() -> introspectionProxy(PROXY_HOST_INESISTENTE, PORT_PROXY_NO_AUTH, PROXY_USERNAME_NON_UTILIZZATO, PS_ERRATA));
	}

	@Test
	public void introspectionProxyDinamicoPorta() throws Exception {
		// il proxy con autenticazione rifiuta la richiesta senza credenziali valide
		sequenzaIntrospection(AZIONE_INTROSPECTION_PROXY, () -> introspectionProxy(PORT_PROXY_NO_AUTH, PROXY_USERNAME_NON_UTILIZZATO, PS_ERRATA),
				() -> introspectionProxy(PORT_PROXY_AUTH, PROXY_USERNAME_NON_UTILIZZATO, PS_ERRATA));
	}

	@Test
	public void introspectionProxyDinamicoCredenziali() throws Exception {
		sequenzaIntrospection(AZIONE_INTROSPECTION_PROXY, () -> introspectionProxy(PORT_PROXY_AUTH, PROXY_USERNAME, PROXY_PS),
				() -> introspectionProxy(PORT_PROXY_AUTH, PROXY_USERNAME, PS_ERRATA));
	}

}
