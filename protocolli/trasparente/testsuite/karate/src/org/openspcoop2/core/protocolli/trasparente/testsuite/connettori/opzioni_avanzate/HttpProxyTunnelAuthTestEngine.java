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
package org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.opzioni_avanzate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Bodies;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.utils.DBVerifier;
import org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.utils.HttpLibraryMode;
import org.openspcoop2.protocol.engine.constants.Costanti;
import org.openspcoop2.protocol.sdk.constants.EsitoTransazioneName;
import org.openspcoop2.protocol.utils.EsitiProperties;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;

/**
 * Proxy autenticato e backend https con un proxy che, come alcuni proxy reali (es. mitmproxy 5.x), chiude la connessione dopo aver
 * risposto 407 a un CONNECT privo di credenziali: le credenziali devono essere fornite già nel primo CONNECT che apre il tunnel.
 * Vengono riutilizzate le erogazioni dei test HttpProxy*Test con il proxy {@link HttpProxyTunnelServer} in ascolto sulla porta del proxy autenticato.
 *
 * @author Andrea Poli (poli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public abstract class HttpProxyTunnelAuthTestEngine extends ConfigLoader {

	private static final String CREDENZIALI_ERRATE = "password-errata";

	/** Superiore a 'validateAfterInactivity' (2000ms) dei pool di connessioni: vedi {@link #attendiValidazionePool()} */
	private static final int ATTESA_VALIDAZIONE_POOL_MS = 3000;

	private HttpLibraryMode mode = null;
	protected void setHttpLibraryMode(HttpLibraryMode mode) {
		this.mode = mode;
	}

	/**
	 * Il proxy viene chiuso al termine di ogni test insieme ai tunnel aperti: una connessione rimasta nel pool del connettore
	 * verrebbe riutilizzata senza essere verificata se la richiesta successiva arriva entro 'validateAfterInactivity',
	 * senza passare da un nuovo CONNECT.
	 */
	@Before
	public void attendiValidazionePool() throws InterruptedException {
		Thread.sleep(ATTESA_VALIDAZIONE_POOL_MS);
	}

	@Test
	public void erogazioneRestGEThttpsAuth() throws Exception {
		testOk(false, HttpRequestMethod.GET, HttpProxyUtils.ACTION_HTTPS_AUTH);
	}
	@Test
	public void erogazioneRestPOSThttpsAuth() throws Exception {
		testOk(false, HttpRequestMethod.POST, HttpProxyUtils.ACTION_HTTPS_AUTH);
	}
	@Test
	public void erogazioneRestGEThttpsCustomAuth() throws Exception {
		testOk(false, HttpRequestMethod.GET, HttpProxyUtils.ACTION_HTTPS_CUSTOM_AUTH);
	}
	@Test
	public void erogazioneRestPOSThttpsCustomAuth() throws Exception {
		testOk(false, HttpRequestMethod.POST, HttpProxyUtils.ACTION_HTTPS_CUSTOM_AUTH);
	}
	@Test
	public void erogazioneSoapHttpsAuth() throws Exception {
		testOk(true, HttpRequestMethod.POST, HttpProxyUtils.ACTION_HTTPS_AUTH);
	}
	@Test
	public void erogazioneSoapHttpsCustomAuth() throws Exception {
		testOk(true, HttpRequestMethod.POST, HttpProxyUtils.ACTION_HTTPS_CUSTOM_AUTH);
	}
	@Test
	public void erogazioneRestCredenzialiErrate() throws Exception {
		testCredenzialiErrate(false, HttpProxyUtils.ACTION_HTTPS_AUTH);
	}
	@Test
	public void erogazioneSoapCredenzialiErrate() throws Exception {
		testCredenzialiErrate(true, HttpProxyUtils.ACTION_HTTPS_CUSTOM_AUTH);
	}

	private void testOk(boolean soap, HttpRequestMethod method, String action) throws Exception {
		ConfigLoader.resetCache();
		try (HttpProxyTunnelServer proxy = new HttpProxyTunnelServer(HttpProxyThread.PORT_AUTH, HttpProxyUtils.PROXY_USERNAME, HttpProxyUtils.PROXY_PASSWORD)) {
			HttpResponse response = invoke(soap, method, action);
			String idTransazione = response.getHeaderFirstValue("GovWay-Transaction-ID");
			assertNotNull(idTransazione);
			assertEquals("id["+idTransazione+"] CONNECT senza credenziali ricevuti dal proxy", 0, proxy.getConnectSenzaCredenziali());
			assertEquals("id["+idTransazione+"] CONNECT con credenziali errate ricevuti dal proxy", 0, proxy.getConnectCredenzialiErrate());
			assertTrue("id["+idTransazione+"] nessun CONNECT autenticato ricevuto dal proxy", proxy.getConnectAutenticati()>0);
			assertEquals("id["+idTransazione+"] expectedReturnCode", 200, response.getResultHTTPOperation());
			long esitoExpected = EsitiProperties.getInstanceFromProtocolName(logCore, Costanti.TRASPARENTE_PROTOCOL_NAME).convertoToCode(EsitoTransazioneName.OK);
			DBVerifier.verify(idTransazione, esitoExpected, this.mode);
		}
	}

	private void testCredenzialiErrate(boolean soap, String action) throws Exception {
		ConfigLoader.resetCache();
		try (HttpProxyTunnelServer proxy = new HttpProxyTunnelServer(HttpProxyThread.PORT_AUTH, HttpProxyUtils.PROXY_USERNAME, CREDENZIALI_ERRATE)) {
			HttpResponse response = invoke(soap, HttpRequestMethod.POST, action);
			String idTransazione = response.getHeaderFirstValue("GovWay-Transaction-ID");
			assertNotNull(idTransazione);
			assertEquals("id["+idTransazione+"] CONNECT senza credenziali ricevuti dal proxy", 0, proxy.getConnectSenzaCredenziali());
			assertTrue("id["+idTransazione+"] nessun CONNECT con le credenziali configurate ricevuto dal proxy", proxy.getConnectCredenzialiErrate()>0);
			assertEquals("id["+idTransazione+"] CONNECT autenticati ricevuti dal proxy", 0, proxy.getConnectAutenticati());
			// come nei test HttpProxy*Test: il 407 del proxy viene restituito al client per le API REST, mentre per SOAP viene generato un fault
			EsitoTransazioneName esito = soap ? EsitoTransazioneName.ERRORE_INVOCAZIONE : EsitoTransazioneName.HTTP_4xx;
			assertEquals("id["+idTransazione+"] expectedReturnCode", soap ? 500 : 407, response.getResultHTTPOperation());
			long esitoExpected = EsitiProperties.getInstanceFromProtocolName(logCore, Costanti.TRASPARENTE_PROTOCOL_NAME).convertoToCode(esito);
			DBVerifier.verify(idTransazione, esitoExpected, soap ? "(407) Proxy Authentication Required" : "errore HTTP 407", this.mode);
		}
	}

	private HttpResponse invoke(boolean soap, HttpRequestMethod method, String action) throws Exception {
		String api = soap ? HttpProxySoapTestEngine.API : HttpProxyRestTestEngine.API;
		HttpRequest request = new HttpRequest();
		request.setUrl(System.getProperty("govway_base_path") + "/in/SoggettoInternoTest/"+api+"/v1/"+action);
		request.setMethod(method);
		request.setReadTimeout(20000);
		if(soap) {
			request.addHeader(HttpConstants.SOAP11_MANDATORY_HEADER_HTTP_SOAP_ACTION, action);
			request.setContentType(HttpConstants.CONTENT_TYPE_SOAP_1_1);
			request.setContent(Bodies.getSOAPEnvelope11(Bodies.SMALL_SIZE).getBytes());
		}
		else if(HttpRequestMethod.POST.equals(method)) {
			request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
			request.setContent(Bodies.getJson(Bodies.SMALL_SIZE).getBytes());
		}
		if(this.mode!=null) {
			this.mode.patchRequest(request);
		}
		return HttpUtilities.httpInvoke(request);
	}
}
