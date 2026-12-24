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

package org.openspcoop2.pdd.core.connettori.httpcore5;

import java.net.URI;
import java.net.URL;
import java.util.concurrent.TimeUnit;

import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.impl.auth.BasicScheme;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.net.URIAuthority;
import org.apache.hc.client5.http.classic.methods.HttpDelete;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpHead;
import org.apache.hc.client5.http.classic.methods.HttpOptions;
import org.apache.hc.client5.http.classic.methods.HttpPatch;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpPut;
import org.apache.hc.client5.http.classic.methods.HttpTrace;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.core5.http.config.Http1Config;
import org.apache.hc.core5.http2.config.H2Config;
import org.openspcoop2.pdd.config.OpenSPCoop2Properties;
import org.openspcoop2.pdd.core.connettori.AbstractConnettoreConnectionConfig;
import org.openspcoop2.pdd.core.connettori.ConnettoreException;
import org.openspcoop2.pdd.core.connettori.ConnettoreHttpPoolParams;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpUtilities;

/**
 * ConnettoreHTTPCOREUtils
 *
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ConnettoreHTTPCOREUtils {

	private ConnettoreHTTPCOREUtils() {}
	
	public static ConnectionConfig buildConnectionConfig(ConnettoreHttpPoolParams poolParams, long connectionTimeout,
			boolean idleConnectionEvictorEnabled, int sleepTimeSeconds) {
		ConnectionConfig.Builder buider = ConnectionConfig.custom();
		buider.setConnectTimeout(connectionTimeout, TimeUnit.MILLISECONDS);
		/**
		 * specifica l'intervallo di tempo di inattività dopo il quale le connessioni persistenti dovrebbero essere convalidate prima di essere riutilizzate. 
		 * Questo è importante per evitare l'uso di connessioni che potrebbero essere state chiuse dal server o interrotte per altri motivi.
		 * Un parametro troppo basso, a meno che non ci sia una necessità specifica, non va usato poiché ciò potrebbe introdurre un overhead significativo e influire sulle prestazioni complessive dell'applicazione.
		 **/
		if(poolParams.getValidateAfterInactivity()!=null) {
			buider.setValidateAfterInactivity(poolParams.getValidateAfterInactivity().intValue(), TimeUnit.MILLISECONDS);
		}
		
		if(idleConnectionEvictorEnabled) {
			// Defines the total span of time connections can be kept alive or execute requests
			buider.setTimeToLive(sleepTimeSeconds, TimeUnit.SECONDS);
		}
		
		return buider.build();
	}

	/**
	 * Limiti applicati durante la lettura degli header HTTP/1.1 della risposta ricevuta dal backend.
	 *
	 * A partire dalla versione 5.4.3 della libreria httpcore5, i default di 'Http1Config' sono diventati restrittivi
	 * (maxLineLength: 8192, maxHeaderCount: 100; precedentemente entrambi i controlli erano disabilitati).
	 * Un singolo header più grande del limite (es. header di sicurezza ModI che veicolano un token JWT
	 * con certificato x5c) provoca una 'MessageConstraintException' che viene rilevata come errore di connettore.
	 * I limiti sono quindi configurabili tramite le proprietà 'connettori.syncClient.http1.maxHeaderLineLength',
	 * 'connettori.syncClient.http1.maxHeaderCount' e le corrispondenti 'asyncClient.*'; un valore minore o uguale a 0
	 * disabilita il controllo.
	 *
	 * Nota: 'maxLineLength' viene applicato, in bytes, ad ogni singolo header nella forma 'Nome: valore' e alla riga di stato
	 * della risposta; non si tratta quindi della dimensione complessiva di tutti gli header.
	 * I limiti sono utilizzati dai soli parser HTTP/1.1 (BIO e NIO); su una connessione negoziata in HTTP/2 non hanno effetto,
	 * poiche' vige il limite complessivo 'H2Config.maxHeaderListSize' gestito dal metodo 'buildH2Config'.
	 **/
	public static Http1Config buildHttp1Config(int maxHeaderLineLength, int maxHeaderCount) {
		return Http1Config.custom()
				.setMaxLineLength(maxHeaderLineLength)
				.setMaxHeaderCount(maxHeaderCount)
				.build();
	}

	/**
	 * Limite applicato durante la lettura degli header di una risposta ricevuta dal backend su una connessione HTTP/2.
	 *
	 * A differenza dei limiti HTTP/1.1, 'maxHeaderListSize' (SETTINGS_MAX_HEADER_LIST_SIZE) esprime, in bytes, la dimensione
	 * massima complessiva della lista di header e non quella di ogni singolo header; il protocollo non prevede infatti un
	 * limite per singolo header. Il valore viene annunciato al backend nel SETTINGS della connessione e utilizzato
	 * localmente in fase di decodifica HPACK.
	 *
	 * Il protocollo non ammette un valore non positivo (il metodo 'setMaxHeaderListSize' della libreria genera un errore):
	 * il controllo non e' quindi disabilitabile e, per un valore minore o uguale a 0, viene ritornato null in modo da
	 * lasciare attivo il default della libreria.
	 **/
	public static H2Config buildH2Config(int maxHeaderListSize) {
		if(maxHeaderListSize<=0) {
			return null;
		}
		return H2Config.custom()
				.setMaxHeaderListSize(maxHeaderListSize)
				.build();
	}

	public static void setTimeout(RequestConfig.Builder requestConfigBuilder, AbstractConnettoreConnectionConfig connectionConfig) {
		int connectionTimeout = -1;
		if(connectionConfig.getConnectionTimeout()!=null) {
			connectionTimeout = connectionConfig.getConnectionTimeout();
		}
		else {
			connectionTimeout = HttpUtilities.HTTP_CONNECTION_TIMEOUT;
		}
		requestConfigBuilder.setConnectionRequestTimeout(connectionTimeout, TimeUnit.MILLISECONDS); // quanto tempo il client aspetterà per ottenere una connessione dal pool.
		/** requestConfigBuilder.setConnectTimeout(connectionTimeout, TimeUnit.MILLISECONDS); spostato in initialize della connnection */
		
		
		int readTimeout = -1;
		if(connectionConfig.getReadTimeout()!=null) {
			readTimeout = connectionConfig.getReadTimeout();
		}
		else {
			readTimeout = HttpUtilities.HTTP_READ_CONNECTION_TIMEOUT;
		}
		requestConfigBuilder.setResponseTimeout( readTimeout, TimeUnit.MILLISECONDS  ); // // Defines the socket timeout (SO_TIMEOUT) in milliseconds, which is the timeout for waiting for data or, put differently, a maximum period inactivity between two consecutive data packets).
		
	}
	
	public static void setRedirect(RequestConfig.Builder requestConfigBuilder, AbstractConnettoreConnectionConfig connectionConfig) {
		requestConfigBuilder.setRedirectsEnabled(connectionConfig.isFollowRedirect());
		requestConfigBuilder.setCircularRedirectsAllowed(true); // da file properties
		requestConfigBuilder.setMaxRedirects(connectionConfig.getMaxNumberRedirects());
	}
	
	public static HttpUriRequestBase buildHttpRequest(HttpRequestMethod httpMethod, URL url) throws ConnettoreException {
		if(httpMethod==null){
			throw new ConnettoreException("HttpRequestMethod non definito");
		}
		HttpUriRequestBase httpRequest = null;
		switch (httpMethod) {
			case GET:
				httpRequest = new HttpGet(url.toString());
				break;
			case DELETE:
				httpRequest = new HttpDelete(url.toString());
				break;
			case HEAD:
				httpRequest = new HttpHead(url.toString());
				break;
			case POST:
				httpRequest = new HttpPost(url.toString());
				break;
			case PUT:
				httpRequest = new HttpPut(url.toString());
				break;
			case OPTIONS:
				httpRequest = new HttpOptions(url.toString());
				break;
			case TRACE:
				httpRequest = new HttpTrace(url.toString());
				break;
			case PATCH:
				httpRequest = new HttpPatch(url.toString());
				break;	
			default:
				httpRequest = new CustomHttpCoreEntity(httpMethod, url.toString());
				break;
		}
		return httpRequest;
	}

	/**
	 * Costruisce l'{@link HttpHost} di destinazione a partire da una request gia' valorizzata.
	 *
	 * La via standard {@code HttpHost.create(request.getUri())} si affida a {@link java.net.URI#getHost()},
	 * che implementa RFC 2396 e restituisce {@code null} per host "registry-based" (es. contenenti underscore '_'):
	 * in tal caso {@code HttpHost.create(URI)} solleva {@code NullPointerException: Host name}.
	 * L'authority della request risulta invece correttamente popolata anche in questi casi (e' il dato usato
	 * dal connettore NIO, che infatti non va in errore): quando l'host non e' riconosciuto da {@code java.net.URI}
	 * si costruisce quindi l'{@link HttpHost} da scheme+authority. Per gli host normali il comportamento resta
	 * invariato (percorso {@code HttpHost.create(URI)}).
	 *
	 * Il fallback e' disattivabile impostando in govway.properties la proprieta'
	 * {@code org.openspcoop2.pdd.connettori.http.registryBasedHost.enabled=false}.
	 *
	 * @param httpRequest request HTTP da cui ricavare l'host di destinazione
	 * @return l'host di destinazione
	 */
	public static HttpHost buildHttpHost(HttpUriRequestBase httpRequest) throws java.net.URISyntaxException {
		URI uriRichiesta = httpRequest.getUri();
		URIAuthority authorityRichiesta = httpRequest.getAuthority();
		if(uriRichiesta.getHost()==null && authorityRichiesta!=null &&
				OpenSPCoop2Properties.getInstance().isConnettoreHttpRegistryBasedHostEnabled()) {
			return new HttpHost(httpRequest.getScheme(), authorityRichiesta.getHostName(), authorityRichiesta.getPort());
		}
		return HttpHost.create(uriRichiesta);
	}

	/**
	 * Crea il contesto di esecuzione della richiesta.
	 * Con un proxy autenticato e un backend https le credenziali vengono fornite già nel CONNECT che apre il tunnel (autenticazione 'Basic' preventiva),
	 * senza attendere la richiesta di autenticazione (407) del proxy: alcuni proxy chiudono la connessione dopo il 407 e il CONNECT
	 * ripetuto dal client con le credenziali fallirebbe con "The target server failed to respond".
	 *
	 * @param proxyHostname host del proxy, null se non è configurato
	 * @param proxyPort porta del proxy
	 * @param proxyUsername username del proxy, fornita nel CONNECT solo se presente insieme alla password
	 * @param proxyPassword password del proxy
	 * @return il contesto di esecuzione
	 */
	public static HttpClientContext buildHttpClientContext(String proxyHostname, int proxyPort, String proxyUsername, String proxyPassword) {
		HttpClientContext context = HttpClientContext.create();
		if(proxyHostname!=null && proxyUsername!=null && proxyPassword!=null) {
			// stesso host utilizzato per configurare il proxy del client (vedi ConnettoreHTTPCOREConnectionManager.setProxy)
			HttpHost proxy = new HttpHost(proxyHostname, proxyPort);
			BasicScheme basicScheme = new BasicScheme();
			basicScheme.initPreemptive(new UsernamePasswordCredentials(proxyUsername, proxyPassword.toCharArray()));
			context.getAuthExchange(proxy).select(basicScheme);
		}
		return context;
	}

}
