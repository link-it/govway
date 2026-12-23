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




package org.openspcoop2.pdd.core.connettori;

import java.io.FileInputStream;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.core.constants.CostantiConnettori;
import org.openspcoop2.core.constants.TransferLengthModes;
import org.openspcoop2.core.transazioni.constants.TipoMessaggio;
import org.openspcoop2.message.OpenSPCoop2SoapMessage;
import org.openspcoop2.message.constants.Costanti;
import org.openspcoop2.message.constants.MessageType;
import org.openspcoop2.message.soap.TunnelSoapUtils;
import org.openspcoop2.pdd.config.CostantiProprieta;
import org.openspcoop2.pdd.mdb.ConsegnaContenutiApplicativi;
import org.openspcoop2.utils.NameValue;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.io.Base64Utilities;
import org.openspcoop2.utils.io.DumpByteArrayOutputStream;
import org.openspcoop2.utils.transport.TransportUtils;
import org.openspcoop2.utils.transport.http.HttpBodyParameters;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpUtilities;
import org.openspcoop2.utils.transport.http.RFC2047Utilities;
import org.openspcoop2.utils.transport.http.SSLUtilities;
import org.openspcoop2.utils.transport.http.WrappedLogSSLSocketFactory;



/**
 * Classe utilizzata per effettuare consegne di messaggi Soap, attraverso
 * l'invocazione di un server http. 
 *
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */

public class ConnettoreHTTP extends ConnettoreExtBaseHTTP {

	// NOTA: HttpMethod PATCH/LINK/UNLINK funziona solo con java 8
	// Con java7 si ottiene l'errore:
	// Caused by: java.net.ProtocolException: HTTP method PATCH doesn't support output
	//    at sun.net.www.protocol.http.HttpURLConnection.getOutputStream(HttpURLConnection.java:1081)

	public static final String ENDPOINT_TYPE = "httpUrlConn";
	
	/* ********  F I E L D S  P R I V A T I  ******** */
	
	/** Connessione */
	protected HttpURLConnection httpConn = null;
	
	/** KeepAlive */
	protected boolean keepAlive = false;
			
	/* Costruttori */
	public ConnettoreHTTP(){
		super();
	}
	public ConnettoreHTTP(boolean https){
		super(https);
	}
	
	
	
	/* ********  METODI  ******** */
	
	/**
	 * Si occupa di effettuare la consegna HTTP_POST (sbustando il messaggio SOAP).
	 * Si aspetta di ricevere una risposta non sbustata.
	 *
	 * @return true in caso di consegna con successo, false altrimenti
	 * 
	 */
	@Override
	protected boolean sendHTTP(ConnettoreMsg request){
		
		int connectionTimeout = -1;
		boolean connectionTimeoutConfigurazioneGlobale = true;
		int readConnectionTimeout = -1;
		boolean readConnectionTimeoutConfigurazioneGlobale = true;
		try{

			// Creazione URL
			if(this.debug)
				this.logger.debug("Creazione URL...");
			this.buildLocation();		
			if(this.debug)
				this.logger.debug("Creazione URL ["+this.location+"]...");
			URL url = new URI( this.location ).toURL();	

			
			// Collezione header di trasporto per dump
			Map<String, List<String>> propertiesTrasportoDebug = null;
			if(this.isDumpBinarioRichiesta()) {
				propertiesTrasportoDebug = new HashMap<>();
			}

			
			// Creazione Connessione
			URLConnection connection = null;
			if(this.proxyType==null){
				if(this.debug)
					this.logger.info("Creazione connessione alla URL ["+this.location+"]...",false);
				connection = url.openConnection();
			}
			else{
				if(this.debug)
					this.logger.info("Creazione connessione alla URL ["+this.location+"] (via proxy "+
								this.proxyHostname+":"+this.proxyPort+") ("+getProxyCredentialsLogDescription()+")...",false);
				
				// Proxy Authentication BASIC per un backend https: le credenziali vanno fornite nel CONNECT che apre il tunnel,
				// tramite un Authenticator associato alla sola connessione (vedi anche la creazione dell'header Proxy-Authorization, solo per http)
				boolean proxyAuthenticationTunnel = this.proxyUsername!=null && this.proxyPassword!=null && isLocationHttps();
				if(proxyAuthenticationTunnel && ProxyTunnelingAuthentication.isBasicDisabled()) {
					throw new ConnettoreException("Proxy authentication 'Basic' for HTTPS connections (CONNECT tunnel) is disabled in the JVM by the system property '"+
							ProxyTunnelingAuthentication.PROPERTY_DISABLED_SCHEMES+"': set -D"+ProxyTunnelingAuthentication.PROPERTY_DISABLED_SCHEMES+
							"=\"\" in the application server JVM or use the HttpCore library for the connector");
				}
				
				Proxy proxy = new Proxy(this.proxyType, new InetSocketAddress(this.proxyHostname, this.proxyPort));
				connection = url.openConnection(proxy);
				if(proxyAuthenticationTunnel) {
					((HttpURLConnection) connection).setAuthenticator(new HttpAuthenticator(this.proxyHostname, this.proxyPort, this.proxyUsername, this.proxyPassword));
				}
			}
			this.httpConn = (HttpURLConnection) connection;	
			
			
			// Imposta Contesto SSL se attivo
			if(this.sslContextProperties!=null){
				HttpsURLConnection httpsConn = (HttpsURLConnection) this.httpConn;
				SSLSocketFactory sslSocketFactory = buildSSLContextFactory().getSslSocketFactory(this.requestInfo);
				if(this.debug) {
					String clientCertificateConfigurated = this.sslContextProperties.getKeyStoreLocation();
					sslSocketFactory = new WrappedLogSSLSocketFactory(sslSocketFactory, 
							this.logger.getLogger(), this.logger.buildMsg(""),
							clientCertificateConfigurated);
				}		
				httpsConn.setSSLSocketFactory(sslSocketFactory);
				
				StringBuilder bfLog = new StringBuilder();
				HostnameVerifier hostnameVerifier = SSLUtilities.generateHostnameVerifier(this.sslContextProperties, bfLog, 
						this.logger.getLogger(), this.loader);
				if(this.debug)
					this.logger.debug(bfLog.toString());
				if(hostnameVerifier!=null){
					httpsConn.setHostnameVerifier(hostnameVerifier);
				}
			}
			else {
				if(this.debug && (this.httpConn instanceof HttpsURLConnection httpsConn) &&
					httpsConn.getSSLSocketFactory()!=null) {
					SSLSocketFactory sslSocketFactory = httpsConn.getSSLSocketFactory();
					String clientCertificateConfigurated = SSLUtilities.getJvmHttpsClientCertificateConfigurated();
					sslSocketFactory = new WrappedLogSSLSocketFactory(sslSocketFactory, 
							this.logger.getLogger(), this.logger.buildMsg(""),
							clientCertificateConfigurated);
					httpsConn.setSSLSocketFactory(sslSocketFactory);
				}
			}

			
			// Gestione automatica del redirect
			// The HttpURLConnection‘s follow redirect is just an indicator, in fact it won’t help you to do the “real” http redirection, you still need to handle it manually.
			/**
			if(followRedirect){
				this.httpConn.setInstanceFollowRedirects(true);
			}
			*/
			// Deve essere impostato a false, altrimenti nel caso si intenda leggere gli header o l'input stream di un 302
			// si ottiene il seguente errore:
			//    java.net.HttpRetryException: cannot retry due to redirection, in streaming mode
			this.httpConn.setInstanceFollowRedirects(false);

			
			
			// Tipologia di servizio
			MessageType requestMessageType = this.requestMsg.getMessageType();
			OpenSPCoop2SoapMessage soapMessageRequest = null;
			if(this.debug)
				this.logger.debug("Tipologia Servizio: "+this.requestMsg.getServiceBinding());
			if(this.isSoap){
				soapMessageRequest = this.requestMsg.castAsSoap();
			}
			
			
			// Alcune implementazioni richiedono di aggiornare il Content-Type
			this.requestMsg.updateContentType();
			
			
			
			// Proxy Authentication BASIC (solo per un backend http: per https le credenziali vengono fornite nel CONNECT, vedi creazione della connessione)
			if(this.proxyType!=null && this.proxyUsername!=null && this.proxyPassword!=null && !isLocationHttps()){
				if(this.debug)
					this.logger.debug("Impostazione autenticazione per proxy ("+getProxyCredentialsLogDescription()+") ...");
				String authentication = this.proxyUsername + ":" + this.proxyPassword;
				authentication = HttpConstants.AUTHORIZATION_PREFIX_BASIC + Base64Utilities.encodeAsString(authentication.getBytes());
				setRequestHeader(HttpConstants.PROXY_AUTHORIZATION,authentication, propertiesTrasportoDebug);
			}
			
			
					
			// Impostazione Content-Type della Spedizione su HTTP	        
			String contentTypeRichiesta = null;
			if(this.debug)
				this.logger.debug("Impostazione content type...");
			if(this.isSoap){
				if(this.sbustamentoSoap && soapMessageRequest.countAttachments()>0 && TunnelSoapUtils.isTunnelOpenSPCoopSoap(soapMessageRequest)){
					contentTypeRichiesta = TunnelSoapUtils.getContentTypeTunnelOpenSPCoopSoap(soapMessageRequest.getSOAPBody());
				}else{
					contentTypeRichiesta = this.requestMsg.getContentType();
				}
				if(contentTypeRichiesta==null){
					throw new ConnettoreException("Content-Type del messaggio da spedire non definito");
				}
			}
			else{
				contentTypeRichiesta = this.requestMsg.getContentType();
				// Content-Type non obbligatorio in REST
			}
			
			
			// HttpMethod
			if(this.httpMethod==null){
				throw new ConnettoreException("HttpRequestMethod non definito");
			}
			
			
			// Inoltro del contenuto
			boolean sendContent = this.isSendRequestContent(request, contentTypeRichiesta);
			if(sendContent && HttpRequestMethod.GET.equals(this.httpMethod) && !request.isForceSendContent()) {
				// HttpURLConnection trasformerebbe la richiesta in una POST
				throw new ConnettoreException("Inoltro del contenuto della richiesta con metodo HTTP GET non supportato dalla libreria HttpURLConnection (la richiesta verrebbe trasformata in POST); disabilitare la proprietà '"+
						CostantiProprieta.CONNETTORE_REQUEST_FORCE_SEND_CONTENT_ENABLED+"' o utilizzare un connettore basato sulla libreria HttpCore");
			}
			
			
			// Il Content-Type viene inoltrato solamente se viene inoltrato anche il contenuto
			if(sendContent && contentTypeRichiesta!=null){
				if(this.debug)
					this.logger.info("Impostazione http Content-Type ["+contentTypeRichiesta+"]",false);
				setRequestHeader(HttpConstants.CONTENT_TYPE,contentTypeRichiesta, propertiesTrasportoDebug);
			}

			
			// Impostazione transfer-length
			if(this.debug)
				this.logger.debug("Impostazione transfer-length...");			
			if(TransferLengthModes.TRANSFER_ENCODING_CHUNKED.equals(this.tlm) && sendContent){
				this.httpConn.setChunkedStreamingMode(this.chunkLength);
			}
			if(this.debug)
				this.logger.info("Impostazione transfer-length effettuata (chunkLength:"+this.chunkLength+"): "+this.tlm,false);
			
			
			// Impostazione timeout
			if(this.debug)
				this.logger.debug("Impostazione timeout...");
			if(this.properties.get(CostantiConnettori.CONNETTORE_CONNECTION_TIMEOUT)!=null){
				try{
					connectionTimeout = Integer.parseInt(this.properties.get(CostantiConnettori.CONNETTORE_CONNECTION_TIMEOUT));
					connectionTimeoutConfigurazioneGlobale = this.properties.containsKey(CostantiConnettori.CONNETTORE_CONNECTION_TIMEOUT_GLOBALE);
				}catch(Exception e){
					this.logger.error("Parametro '"+CostantiConnettori.CONNETTORE_CONNECTION_TIMEOUT+"' errato",e);
				}
			}
			if(connectionTimeout==-1){
				connectionTimeout = HttpUtilities.HTTP_CONNECTION_TIMEOUT;
			}
			if(this.properties.get(CostantiConnettori.CONNETTORE_READ_CONNECTION_TIMEOUT)!=null){
				try{
					readConnectionTimeout = Integer.parseInt(this.properties.get(CostantiConnettori.CONNETTORE_READ_CONNECTION_TIMEOUT));
					readConnectionTimeoutConfigurazioneGlobale = this.properties.containsKey(CostantiConnettori.CONNETTORE_READ_CONNECTION_TIMEOUT_GLOBALE);
				}catch(Exception e){
					this.logger.error("Parametro "+CostantiConnettori.CONNETTORE_READ_CONNECTION_TIMEOUT+" errato",e);
				}
			}
			if(readConnectionTimeout==-1){
				readConnectionTimeout = HttpUtilities.HTTP_READ_CONNECTION_TIMEOUT;
			}
			if(this.debug)
				this.logger.info("Impostazione http timeout CT["+connectionTimeout+"] RT["+readConnectionTimeout+"]",false);
			this.httpConn.setConnectTimeout(connectionTimeout);
			this.httpConn.setReadTimeout(readConnectionTimeout);


			
			// Authentication BASIC
			if(this.debug)
				this.logger.debug("Impostazione autenticazione...");
			String user = null;
			String password = null;
			if(this.credenziali!=null){
				user = this.credenziali.getUser();
				password = this.credenziali.getPassword();
			}else{
				user = this.properties.get(CostantiConnettori.CONNETTORE_USERNAME);
				password = this.properties.get(CostantiConnettori.CONNETTORE_PASSWORD);
			}
			if(user!=null && password!=null){
				String authentication = user + ":" + password;
				authentication = HttpConstants.AUTHORIZATION_PREFIX_BASIC + Base64Utilities.encodeAsString(authentication.getBytes());
				setRequestHeader(HttpConstants.AUTHORIZATION,authentication, propertiesTrasportoDebug);
				if(this.debug)
					this.logger.info("Impostazione autenticazione (username:"+user+" password:"+password+") ["+authentication+"]",false);
			}

			
			// Authentication Token
			// Ensure token negotiation is done (may already be done in buildLocation if URL params used)
			this.ensureTokenNegotiated(this.httpMethod);
			NameValue nv = this.getTokenHeader();
	    	if(nv!=null) {
	    		if(this.requestMsg!=null && this.requestMsg.getTransportRequestContext()!=null) {
	    			this.requestMsg.getTransportRequestContext().removeHeader(nv.getName()); // Fix: senno sovrascriveva il vecchio token
	    		}
	    		setRequestHeader(nv.getName(),nv.getValue(), propertiesTrasportoDebug);
	    		if(this.debug) {
					this.logger.info("Impostazione autenticazione token (header-name '"+nv.getName()+"' value '"+nv.getValue()+"')",false);
	    		}
	    	}

	    	// DPoP Backend Header (RFC 9449)
	    	NameValue dpopNv = this.getDpopBackendHeader();
	    	if(dpopNv!=null) {
	    		setRequestHeader(dpopNv.getName(), dpopNv.getValue(), propertiesTrasportoDebug);
	    		if(this.debug) {
					this.logger.info("Impostazione DPoP backend (header-name '"+dpopNv.getName()+"' value '"+dpopNv.getValue()+"')",false);
	    		}
	    	}
	    	
	    	
	    	
	    	// Authentication Api Key
			String apiKey = this.properties.get(CostantiConnettori.CONNETTORE_APIKEY);
			if(apiKey!=null && StringUtils.isNotEmpty(apiKey)){
				String apiKeyHeader = this.properties.get(CostantiConnettori.CONNETTORE_APIKEY_HEADER);
				if(apiKeyHeader==null || StringUtils.isEmpty(apiKeyHeader)) {
					apiKeyHeader = CostantiConnettori.DEFAULT_HEADER_API_KEY;
				}
				setRequestHeader(apiKeyHeader,apiKey, propertiesTrasportoDebug);
				if(this.debug)
					this.logger.info("Impostazione autenticazione api key ["+apiKeyHeader+"]=["+apiKey+"]",false);
				
				String appId = this.properties.get(CostantiConnettori.CONNETTORE_APIKEY_APPID);
				if(appId!=null && StringUtils.isNotEmpty(appId)){
					String appIdHeader = this.properties.get(CostantiConnettori.CONNETTORE_APIKEY_APPID_HEADER);
					if(appIdHeader==null || StringUtils.isEmpty(appIdHeader)) {
						appIdHeader = CostantiConnettori.DEFAULT_HEADER_APP_ID;
					}
					setRequestHeader(appIdHeader,appId, propertiesTrasportoDebug);
					if(this.debug)
						this.logger.info("Impostazione autenticazione api key (app id) ["+appIdHeader+"]=["+appId+"]",false);
				}
			}
	    	
	    	
	    	// ForwardProxy
	    	if(this.forwardProxyHeaderName!=null && this.forwardProxyHeaderValue!=null) {
	    		if(this.requestMsg!=null && this.requestMsg.getTransportRequestContext()!=null) {
	    			this.requestMsg.getTransportRequestContext().removeHeader(this.forwardProxyHeaderName); // Fix: senno sovrascriveva il vecchio token
	    		}
	    		setRequestHeader(this.forwardProxyHeaderName,this.forwardProxyHeaderValue, propertiesTrasportoDebug);
	    		if(this.debug) {
					this.logger.info("Impostazione ForwardProxy (header-name '"+this.forwardProxyHeaderName+"' value '"+this.forwardProxyHeaderValue+"')",false);
	    		}
	    	}
	    	
			
			// Impostazione Proprieta del trasporto
			if(this.debug)
				this.logger.debug("Impostazione header di trasporto...");
			this.forwardHttpRequestHeader();
			if(this.propertiesTrasporto != null){
				Iterator<String> keys = this.propertiesTrasporto.keySet().iterator();
				while (keys.hasNext()) {
					String key = keys.next();
					List<String> values = this.propertiesTrasporto.get(key);
					if(this.debug &&
			    		values!=null && !values.isEmpty()) {
						for (String value : values) {
							this.logger.info("Set Transport Header ["+key+"]=["+value+"]",false);
						}
			    	}
					
					if(this.encodingRFC2047){
						List<String> valuesEncoded = new ArrayList<>();
						if(values!=null && !values.isEmpty()) {
			        		for (String value : values) {
			        			if(!RFC2047Utilities.isAllCharactersInCharset(value, this.charsetRFC2047)){
									String encoded = RFC2047Utilities.encode(value+"", this.charsetRFC2047, this.encodingAlgorithmRFC2047);
									/**System.out.println("@@@@ CODIFICA ["+value+"] in ["+encoded+"]");*/
									if(this.debug)
										this.logger.info("RFC2047 Encoded value in ["+encoded+"] (charset:"+this.charsetRFC2047+" encoding-algorithm:"+this.encodingAlgorithmRFC2047+")",false);
									valuesEncoded.add(encoded);
								}
								else{
									valuesEncoded.add(value);
								}
			        		}
						}
						setRequestHeader(this.validazioneHeaderRFC2047, key, valuesEncoded, this.logger, propertiesTrasportoDebug);
					}
					else{
						setRequestHeader(this.validazioneHeaderRFC2047, key, values, this.logger, propertiesTrasportoDebug);
					}
				}
			}
			
			
			// Aggiunga del SoapAction Header in caso di richiesta SOAP
			// spostato sotto il forwardHeader per consentire alle trasformazioni di modificarla
			if(this.isSoap && !this.sbustamentoSoap){
				if(this.debug)
					this.logger.debug("Impostazione soap action...");
				boolean existsTransportProperties = false;
				if(TransportUtils.containsKey(this.propertiesTrasporto, Costanti.SOAP11_MANDATORY_HEADER_HTTP_SOAP_ACTION)){
					this.soapAction = TransportUtils.getFirstValue(this.propertiesTrasporto, Costanti.SOAP11_MANDATORY_HEADER_HTTP_SOAP_ACTION);
					existsTransportProperties = (this.soapAction!=null);
				}
				if(!existsTransportProperties) {
					this.soapAction = soapMessageRequest.getSoapAction();
				}
				if(this.soapAction==null){
					this.soapAction="\"OpenSPCoop\"";
				}
				if(MessageType.SOAP_11.equals(this.requestMsg.getMessageType()) && !existsTransportProperties){
					// NOTA non quotare la soap action, per mantenere la trasparenza della PdD
					setRequestHeader(Costanti.SOAP11_MANDATORY_HEADER_HTTP_SOAP_ACTION,this.soapAction, propertiesTrasportoDebug);
				}
				if(this.debug)
					this.logger.info("SOAP Action inviata ["+this.soapAction+"]",false);
			}
			
			
			
			// Impostazione Metodo
			if(this.debug)
				this.logger.info("Impostazione "+this.httpMethod+"...",false);
			HttpUtilities.setStream(this.httpConn, this.httpMethod, contentTypeRichiesta);
			HttpBodyParameters httpBody = new  HttpBodyParameters(this.httpMethod, contentTypeRichiesta);

			
			// Spedizione byte
			if(sendContent && !httpBody.isDoOutput()) {
				this.httpConn.setDoOutput(true);
			}
			if(sendContent){
				boolean consumeRequestMessage = true;
				if(this.followRedirects){
					consumeRequestMessage = false;
				}
				if(this.debug)
					this.logger.debug("Spedizione byte (consume-request-message:"+consumeRequestMessage+")...");
				// La firma AWS Signature V4 comprende l'hash del body: la richiesta viene bufferizzata come per il dump
				if(this.isDumpBinarioRichiesta() || this.isRequestSignedByTokenPolicy()) {
					DumpByteArrayOutputStream bout = new DumpByteArrayOutputStream(this.dumpBinarioSoglia, this.dumpBinarioRepositoryFile, this.idTransazione, 
							TipoMessaggio.RICHIESTA_USCITA_DUMP_BINARIO.getValue());
					try {
						if(this.isDumpBinarioRichiesta()) {
							this.emitDiagnosticStartDumpBinarioRichiestaUscita();
						}
						
						if(this.isSoap && this.sbustamentoSoap){
							this.logger.debug("Sbustamento...");
							TunnelSoapUtils.sbustamentoMessaggio(soapMessageRequest,bout);
						}else{
							this.requestMsg.writeTo(bout, consumeRequestMessage);
						}
						bout.flush();
						bout.close();

						// gli header della firma vanno impostati prima di aprire lo stream di uscita
						this.signBufferedRequestByTokenPolicy(this.httpMethod.name(), contentTypeRichiesta, bout, propertiesTrasportoDebug);
						
						OutputStream out = this.httpConn.getOutputStream();
						if(bout.isSerializedOnFileSystem()) {
							try(FileInputStream fin = new FileInputStream(bout.getSerializedFile())) {
								Utilities.copy(fin, out);
							}
						}
						else {
							out.write(bout.toByteArray());
						}
						
						out.flush();
						out.close();
						
						this.dataRichiestaInoltrata = DateManager.getDate();
						
						if(this.isDumpBinarioRichiesta()) {
							this.dumpBinarioRichiestaUscita(bout, requestMessageType, contentTypeRichiesta, this.location, propertiesTrasportoDebug);
						}
					}finally {
						try {
							bout.clearResources();
						}catch(Throwable t) {
							this.logger.error("Release resources failed: "+t.getMessage(),t);
						}
					}
				}else{
					OutputStream out = this.httpConn.getOutputStream();
					if(this.isSoap && this.sbustamentoSoap){
						if(this.debug)
							this.logger.debug("Sbustamento...");
						TunnelSoapUtils.sbustamentoMessaggio(soapMessageRequest,out);
					}else{
						this.requestMsg.writeTo(out, consumeRequestMessage);
					}
					
					try {
						out.flush();
						out.close();
					}catch(java.io.IOException io) {
						// Fix: wildfly
						if(io.getMessage()==null || !io.getMessage().equals("closed")) {
							throw io;
						}
					}
					
					this.dataRichiestaInoltrata = DateManager.getDate();
				}

			}
			else {
				if(this.isRequestSignedByTokenPolicy()) {
					// richiesta senza body: la firma AWS Signature V4 usa l'hash del body vuoto (Content-Type non inoltrato)
					this.signRequestByTokenPolicy(this.httpMethod.name(), null, null, propertiesTrasportoDebug);
				}
				this.emitDiagnosticContenutoRichiestaNonInoltrato(contentTypeRichiesta);
				if(this.isDumpBinarioRichiesta()) {
					// devo registrare almeno gli header HTTP
					this.emitDiagnosticStartDumpBinarioRichiestaUscita();
					this.dumpBinarioRichiestaUscita(null, null, null, this.location, propertiesTrasportoDebug);
				}
			}
			

			// Analisi MimeType e ContentLocation della risposta
			if(this.debug)
				this.logger.debug("Analisi risposta...");
			Map<String, List<String>> mapHeaderHttpResponse = this.httpConn.getHeaderFields();
			boolean protocolHttp10 = false;
			if(mapHeaderHttpResponse!=null && mapHeaderHttpResponse.size()>0){
				if(this.propertiesTrasportoRisposta==null){
					this.propertiesTrasportoRisposta = new HashMap<>();
				}
				Iterator<String> itHttpResponse = mapHeaderHttpResponse.keySet().iterator();
				while(itHttpResponse.hasNext()){
					String keyHttpResponse = itHttpResponse.next();
					List<String> valueHttpResponse = mapHeaderHttpResponse.get(keyHttpResponse);
					if(valueHttpResponse!=null) {
						for(int i=0;i<valueHttpResponse.size();i++){
							if(this.debug)
								this.logger.debug("HTTP risposta ["+keyHttpResponse+"] ["+valueHttpResponse.get(i)+"]...");
						}
					}
					if(keyHttpResponse==null){ // Check per evitare la coppia che ha come chiave null e come valore HTTP OK 200
						keyHttpResponse=HttpConstants.RETURN_CODE;
						// es. HTTP/1.1 200 OK
						if(valueHttpResponse!=null && valueHttpResponse.contains("/1.0")) {
							protocolHttp10 = true;
						}
					}
					this.propertiesTrasportoRisposta.put(keyHttpResponse, valueHttpResponse);
				}
			}
			
			// KeepAlive
			this.setKeepAlive(protocolHttp10, TransportUtils.getObjectAsString(mapHeaderHttpResponse, HttpConstants.CONNECTION));
			
			// TipoRisposta
			this.tipoRisposta = TransportUtils.getObjectAsString(mapHeaderHttpResponse, HttpConstants.CONTENT_TYPE);
			
			// ContentLength della risposta
			String contentLenghtString = TransportUtils.getObjectAsString(mapHeaderHttpResponse, HttpConstants.CONTENT_LENGTH);
			if(contentLenghtString!=null){
				this.contentLength = Integer.valueOf(contentLenghtString);
			}
			else{
				if(this.httpConn.getContentLength()>0){
					this.contentLength = this.httpConn.getContentLength();
				}
			}		
			
		
			// Parametri di imbustamento
			if(this.isSoap){
				this.imbustamentoConAttachment = false;
				if("true".equals(TransportUtils.getObjectAsString(mapHeaderHttpResponse, this.openspcoopProperties.getTunnelSOAPKeyWord_headerTrasporto()))){
					this.imbustamentoConAttachment = true;
				}
				this.mimeTypeAttachment = TransportUtils.getObjectAsString(mapHeaderHttpResponse, this.openspcoopProperties.getTunnelSOAPKeyWordMimeType_headerTrasporto());
				if(this.mimeTypeAttachment==null)
					this.mimeTypeAttachment = HttpConstants.CONTENT_TYPE_OPENSPCOOP2_TUNNEL_SOAP;
				/**System.out.println("IMB["+imbustamentoConAttachment+"] MIME["+mimeTypeAttachment+"]");*/
			}

			// Ricezione Risposta
			if(this.debug)
				this.logger.debug("Analisi risposta input stream e risultato http...");
			this.initConfigurationAcceptOnlyReturnCode202or200();
			
			// return code
			this.codice = this.httpConn.getResponseCode();
			this.resultHTTPMessage = this.httpConn.getResponseMessage();
			
			if(this.codice>=400){
				this.isResponse = this.httpConn.getErrorStream();
			}
			else{
				if(this.codice>299){
					
					String redirectLocation = TransportUtils.getObjectAsString(mapHeaderHttpResponse, HttpConstants.REDIRECT_LOCATION);
					
					// 3XX
					if(this.followRedirects){
								
						if(redirectLocation==null){
							throw new ConnettoreException("Non è stato rilevato l'header HTTP ["+HttpConstants.REDIRECT_LOCATION+"] necessario alla gestione del Redirect (code:"+this.codice+")"); 
						}
						
						TransportUtils.removeObject(request.getConnectorProperties(), CostantiConnettori.CONNETTORE_LOCATION);
						TransportUtils.removeObject(request.getConnectorProperties(), CostantiConnettori.CONNETTORE_HTTP_REDIRECT_NUMBER);
						TransportUtils.removeObject(request.getConnectorProperties(), CostantiConnettori.CONNETTORE_HTTP_REDIRECT_ROUTE);
						request.getConnectorProperties().put(CostantiConnettori.CONNETTORE_LOCATION, redirectLocation);
						request.getConnectorProperties().put(CostantiConnettori.CONNETTORE_HTTP_REDIRECT_NUMBER, (this.numberRedirect+1)+"" );
						if(this.routeRedirect!=null){
							request.getConnectorProperties().put(CostantiConnettori.CONNETTORE_HTTP_REDIRECT_ROUTE, this.routeRedirect+" -> "+redirectLocation );
						}else{
							request.getConnectorProperties().put(CostantiConnettori.CONNETTORE_HTTP_REDIRECT_ROUTE, redirectLocation );
						}
						if(this.originalAbsolutePrefixForRelativeRedirectLocation==null) {
							this.originalAbsolutePrefixForRelativeRedirectLocation = url.getProtocol()+"://"+url.getHost()+":"+url.getPort();
						}
						this.redirectLocation = redirectLocation; // per la prossima build()
						if(this.redirectLocation.startsWith("/")) {
							// relative
							this.redirectLocation = this.originalAbsolutePrefixForRelativeRedirectLocation + this.redirectLocation;
						}
						
						this.logger.warn("(hope:"+(this.numberRedirect+1)+") Redirect verso ["+redirectLocation+"] ...");
						
						if(this.numberRedirect==this.maxNumberRedirects){
							throw new ConnettoreException(ConnettoreUtils.getPrefixRedirect(this.codice, redirectLocation)+"non consentita ulteriormente, sono già stati gestiti "+this.maxNumberRedirects+" redirects: "+this.routeRedirect);
						}
						
						boolean acceptOnlyReturnCode307 = false;
						if(this.isSoap) {
							if(ConsegnaContenutiApplicativi.ID_MODULO.equals(this.idModulo)){
								acceptOnlyReturnCode307 = this.openspcoopProperties.isAcceptOnlyReturnCode_307_consegnaContenutiApplicativi();
							}
							else{
								// InoltroBuste e InoltroRisposte
								acceptOnlyReturnCode307 = this.openspcoopProperties.isAcceptOnlyReturnCode_307_inoltroBuste();
							}
						}
						if(acceptOnlyReturnCode307 &&
							this.codice!=307){
							throw new ConnettoreException("Return code ["+this.codice+"] (redirect "+HttpConstants.REDIRECT_LOCATION+":"+redirectLocation+") non consentito dal WS-I Basic Profile (http://www.ws-i.org/Profiles/BasicProfile-1.1-2004-08-24.html#HTTP_Redirect_Status_Codes)");
						}
						// Annullo precedente immagine
						this.clearRequestHeader();
						if(this.propertiesTrasportoRisposta!=null) {
							this.propertiesTrasportoRisposta.clear();
						}
						this.contentLength = -1;
						try {
							this.disconnect();
							return this.send(request); // caching ricorsivo non serve
						}finally {
							/**System.out.println("CHECK ["+redirectLocation+"]");
							if(this.responseMsg!=null) {
								System.out.println("MSG ["+this.responseMsg.getContentType()+"]");
								this.responseMsg.writeTo(System.out, false);
							}*/
						}
						
					}else{
						if(this.isSoap) {
							throw new ConnettoreException(ConnettoreUtils.getPrefixRedirect(this.codice, redirectLocation)+"non attiva");
						}
						else {
							this.logger.debug(ConnettoreUtils.getPrefixRedirect(this.codice, redirectLocation)+"non attiva");
							
							if(this.location!=null && redirectLocation!=null){
								this.location = this.location+" [redirect-location: "+redirectLocation+"]";
					    	}
							
							if(httpBody.isDoInput()){
								this.isResponse = this.httpConn.getInputStream();
								if(this.isResponse==null) {
									this.isResponse = this.httpConn.getErrorStream();
								}
							}
						}
					}
				}
				else{
					if(this.isSoap && this.acceptOnlyReturnCode202or200 &&
						this.codice!=200 && this.codice!=202){
						throw new ConnettoreException("Return code ["+this.codice+"] non consentito dal WS-I Basic Profile (http://www.ws-i.org/Profiles/BasicProfile-1.1-2004-08-24.html#HTTP_Success_Status_Codes)");
					}
					if(httpBody.isDoInput()){
						this.isResponse = this.httpConn.getInputStream();
					}
				}
			}
			

			
			/* ------------  PostOutRequestHandler ------------- */
			this.postOutRequest();
			
			
			
			
			/* ------------  PreInResponseHandler ------------- */
			this.preInResponse();
			
			// Lettura risposta parametri NotifierInputStream per la risposta
			this.notifierInputStreamParams = null;
			if(this.preInResponseContext!=null){
				this.notifierInputStreamParams = this.preInResponseContext.getNotifierInputStreamParams();
			}
			
			
			/* ------------  Gestione Risposta ------------- */

			// Decompressione opt-in PRIMA del dump cosi' il payload registrato e' in chiaro;
			// gli header originali (CE+CL) restano in propertiesTrasportoRisposta fino a dopo il dump.
			// Viene applicata anche prima dei limiti sullo stream (dimensione massima, timeout): la policy di dimensione
			// massima dei messaggi conta così i byte decompressi (protezione da zip bomb), come per la richiesta.
			boolean contentEncodingDecompressed = this.decodeResponseBodyContentEncoding();

			this.normalizeInputStreamResponse(readConnectionTimeout, readConnectionTimeoutConfigurazioneGlobale);

			this.initCheckContentTypeConfiguration();

			if(this.isDumpBinarioRisposta() &&
				!this.dumpResponse(this.propertiesTrasportoRisposta)) {
				return false;
			}

			// Cleanup degli header stale dopo il dump (e prima della consegna a doRest/doSoap)
			if(contentEncodingDecompressed) {
				this.cleanupResponseContentEncodingHeaders();
			}
			
			if(this.isRest){
							
				if(!this.doRestResponse()){
					return false;
				}
				
			}
			else{
			
				if(!this.doSoapResponse()){
					return false;
				}
				
			}

			if(this.debug)
				this.logger.info("Gestione invio/risposta http effettuata con successo",false);
			
			return true;

		}  catch(Exception e){ 
			this.eccezioneProcessamento = e;
			String msgErrore = this.readExceptionMessageFromException(e);
			if(this.generateErrorWithConnectorPrefix) {
				this.errore = "Errore avvenuto durante la consegna HTTP: "+msgErrore;
			}
			else {
				this.errore = msgErrore;
			}
			this.logger.error("Errore avvenuto durante la consegna HTTP: "+msgErrore,e);

			this.processConnectionTimeoutException(connectionTimeout, connectionTimeoutConfigurazioneGlobale, e, msgErrore);
			
			this.processReadTimeoutException(readConnectionTimeout, readConnectionTimeoutConfigurazioneGlobale, e, msgErrore);
			
			return false;
		} 
	}
	
    /**
     * Effettua la disconnessione 
     */
    @Override
	public void disconnect() throws ConnettoreException{
		List<Throwable> listExceptionChiusura = new ArrayList<>();
		try{
			// Gestione finale della connessione
	    	if(this.isResponse!=null){
	    		if(this.debug && this.logger!=null)
	    			this.logger.debug("Chiusura socket...");
	    		try {
	    			this.isResponse.close();
	    		}
	    		catch(Throwable t) {
	    			if(this.logger!=null) {
	    				this.logger.debug("Chiusura socket fallita: "+t.getMessage(),t);
	    			}
	    			listExceptionChiusura.add(t);
	    		}
			}
	
			// fine HTTP.
	    	if(this.httpConn!=null){
	    		if(this.debug && this.logger!=null) {
					this.logger.debug("Chiusura connessione...");
	    		}
	    		try {
	    			// FIX: https://docs.oracle.com/javase/8/docs/technotes/guides/net/http-keepalive.html
	    			/*
	    			 * Do not abandon a connection by ignoring the response body. Doing so may results in idle TCP connections. That needs to be garbage collected when they are no longer referenced. 
	    			 * If getInputStream() successfully returns, read the entire response body.
	    			 * When calling getInputStream() from HttpURLConnection, if an IOException occurs, catch the exception and call getErrorStream() to get the response body (if there is any).
	    			 * Reading the response body cleans up the connection even if you are not interested in the response content itself. But if the response body is long and you are not interested in the rest of it after seeing the beginning, you can close the InputStream. 
	    			 * But you need to be aware that more data could be on its way. Thus the connection may not be cleared for reuse.
	    			 * 
	    			 * (Quindi se keepAlive == true)
	    			 * If client called HttpURLConnection.getInputSteam().close(), 
	    			 *    the later call to HttpURLConnection.disconnect() will NOT close the Socket. i.e. The Socket is reused (cached)
	    			 * If client does not call close(), call disconnect() will close the InputStream and close the Socket.
	    			 * 
	    			 * !!! So in order to reuse the Socket, just call InputStream.close(). Do not call HttpURLConnection.disconnect().
	    			 * 
	    			 * */
	    			if(!this.keepAlive) {
	    				this.httpConn.disconnect();
	    			}
	    		}catch(Throwable t) {
	    			if(this.logger!=null) {
	    				this.logger.debug("Chiusura connessione fallita: "+t.getMessage(),t);
	    			}
	    			listExceptionChiusura.add(t);
	    		}
	    	}
	    	
	    	// super.disconnect (Per risorse base)
	    	try {
	    		super.disconnect();
	    	}catch(Throwable t) {
	    		if(this.logger!=null) {
	    			this.logger.debug("Chiusura risorse fallita: "+t.getMessage(),t);
	    		}
    			listExceptionChiusura.add(t);
    		}
			
    	}catch(Exception e){
    		throw new ConnettoreException("Chiusura connessione non riuscita: "+e.getMessage(),e);
    	}
		
		if(!listExceptionChiusura.isEmpty()) {
			org.openspcoop2.utils.UtilsMultiException multiException = new org.openspcoop2.utils.UtilsMultiException(listExceptionChiusura.toArray(new Throwable[1]));
			throw new ConnettoreException("Chiusura connessione non riuscita: "+multiException.getMessage(),multiException);
		}
    }

    
    private void setKeepAlive(boolean protocolHttp10, String connectionHeaderValue) {
    	/* https://tools.ietf.org/html/rfc7230#section-6.3 */
    	/*
    	A recipient determines whether a connection is persistent or not
    	   based on the most recently received message's protocol version and
    	   Connection header field (if any):

    	   -  If the "close" connection option is present, the connection will
    	      not persist after the current response; else,

    	   -  If the received protocol is HTTP/1.1 (or later), the connection
    	      will persist after the current response; else,

    	   -  If the received protocol is HTTP/1.0, the "keep-alive" connection
    	      option is present, the recipient is not a proxy, and the recipient
    	      wishes to honor the HTTP/1.0 "keep-alive" mechanism, the
    	      connection will persist after the current response; otherwise,

    	   -  The connection will close after the current response.
    	 */
    	
    	if(HttpConstants.CONNECTION_VALUE_CLOSE.equalsIgnoreCase(connectionHeaderValue)) {
    		this.keepAlive = false;
    	}
    	else if(!protocolHttp10) {
    		this.keepAlive = true;
    	}
    	else if(connectionHeaderValue!=null){
    		this.keepAlive = HttpConstants.CONNECTION_VALUE_KEEP_ALIVE.equalsIgnoreCase(connectionHeaderValue);
    	}
    	else {
    		this.keepAlive = false;
    	}
    }
    
	@Override
	protected String getTipoImplConnettore() {
		if(this.tipoConnettore!=null && StringUtils.isNotEmpty(this.tipoConnettore)) {
			return this.tipoConnettore;
		}
		else {
			return this.connettoreHttps ? ConnettoreHTTPS.ENDPOINT_TYPE : ConnettoreHTTP.ENDPOINT_TYPE;
		}
	}
    
    @Override
	protected void setRequestHeader(String key,List<String> values) throws ConnettoreException {
    	if(values!=null && !values.isEmpty()) {
    		for (String value : values) {
    			this.httpConn.addRequestProperty(key,value);		
			}
    	}
    }
	@Override
	protected void replaceRequestHeader(String key, String value) throws ConnettoreException {
		this.httpConn.setRequestProperty(key, value);
	}

}


/**
 * Fornisce le credenziali al solo proxy indicato, quando richieste (407) nel CONNECT che apre il tunnel verso un backend https.
 */
class HttpAuthenticator extends Authenticator{
	
	private final String proxyHostname;
	private final int proxyPort;
	private final String username;
	private final String password;
	
	HttpAuthenticator(String proxyHostname, int proxyPort, String u,String p){
		super();
		this.proxyHostname = proxyHostname;
		this.proxyPort = proxyPort;
		this.username = u;
		this.password = p;
	}
	
	@Override
	protected PasswordAuthentication getPasswordAuthentication(){
		if(RequestorType.PROXY.equals(getRequestorType()) && this.proxyPort==getRequestingPort() &&
				this.proxyHostname!=null && this.proxyHostname.equalsIgnoreCase(getRequestingHost())) {
			return new PasswordAuthentication(this.username, this.password.toCharArray());
		}
		return null;
	}
}

/**
 * Verifica se la JVM consente l'autenticazione 'Basic' verso un proxy nei tunnel https (CONNECT): per default è disabilitata
 * dalla proprietà 'jdk.http.auth.tunneling.disabledSchemes' (conf/net.properties), letta dalla JVM una sola volta.
 */
final class ProxyTunnelingAuthentication {
	
	static final String PROPERTY_DISABLED_SCHEMES = "jdk.http.auth.tunneling.disabledSchemes";
	private static final String BASIC = "basic";
	
	private ProxyTunnelingAuthentication() {}
	
	private static Boolean basicDisabled = null;
	static synchronized boolean isBasicDisabled() {
		if(basicDisabled==null) {
			String value = System.getProperty(PROPERTY_DISABLED_SCHEMES);
			if(value==null) {
				value = readNetProperties();
			}
			boolean disabled = false;
			for (String scheme : value.split(",")) {
				if(BASIC.equalsIgnoreCase(scheme.trim())) {
					disabled = true;
				}
			}
			basicDisabled = disabled;
		}
		return basicDisabled;
	}
	private static String readNetProperties() {
		java.nio.file.Path f = java.nio.file.Path.of(System.getProperty("java.home"), "conf", "net.properties");
		try(java.io.InputStream is = java.nio.file.Files.newInputStream(f)){
			java.util.Properties p = new java.util.Properties();
			p.load(is);
			String value = p.getProperty(PROPERTY_DISABLED_SCHEMES);
			return value==null ? "" : value;
		}catch(Exception e) {
			// non leggibile: si assume il default del JDK
			return BASIC;
		}
	}
}
