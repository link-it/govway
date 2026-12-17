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

package org.openspcoop2.utils.certificate.byok;

import java.io.Serializable;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.security.auth.HttpAuthenticationConfig;
import org.openspcoop2.utils.security.aws.AWSRetryPolicy;
import org.openspcoop2.utils.transport.http.HttpLibrary;
import org.openspcoop2.utils.transport.http.HttpLibraryConnection;
import org.slf4j.Logger;

/**
 * BYOKRemoteConfig
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKRemoteConfig implements Serializable {

	/**
	 * 
	 */
	private static final long serialVersionUID = -3572589461109860459L;
			
	private final String httpEndpoint;
	private final String httpMethod;
	
	private Map<String,String> httpHeaders;
	
	private final String httpPayloadPath;
	private final String httpPayloadInLine;
	
	private final String httpUsername;
	private final String httpPassword;
	
	private final Integer httpConnectionTimeout;
	private final Integer httpReadTimeout;

	private final boolean httpRetry;
	private final int httpRetryWaitMs;
	private final int httpRetryThrottlingWaitMs;

	private boolean https = false;
	
	private boolean httpsHostnameVerifier = false;
	
	private boolean httpsServerAuth = false;
	private final String httpsServerAuthTrustStorePath;
	private final String httpsServerAuthTrustStoreType;
	private final String httpsServerAuthTrustStorePassword;
	private final String httpsServerAuthTrustStoreCrls;
	private final String httpsServerAuthTrustStoreOcspPolicy;
	
	private boolean httpsClientAuth = false;
	private final String httpsClientAuthKeyStorePath;
	private final String httpsClientAuthKeyStoreType;
	private final String httpsClientAuthKeyStorePassword;
	private final String httpsClientAuthKeyAlias;
	private final String httpsClientAuthKeyPassword;
	
	private final boolean httpResponseBase64Encoded;
	private final boolean httpResponseHexEncoded;
	private final String httpResponseJsonPath;
	private final boolean httpResponseJsonPathBase64Encoded;
	private final boolean httpResponseJsonPathHexEncoded;
	
	private HttpLibrary httpLibrary = HttpLibraryConnection.getDefaultLibrary();

	private HttpAuthenticationConfig httpAuthentication;
	
	protected BYOKRemoteConfig(String id, Properties p, Logger log, String byokPropertyPrefix) throws UtilsException {
				
		if(p==null || p.isEmpty()) {
			log.error("Properties is null");
			throw new UtilsException("Properties '"+byokPropertyPrefix+id+".*' undefined");
		}
		
		this.httpEndpoint = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_ENDPOINT, true, byokPropertyPrefix);
		this.httpMethod = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_METHOD, true, byokPropertyPrefix);
		
		initHttpHeader(p);
			
		this.httpPayloadPath = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_PAYLOAD_PATH, false, byokPropertyPrefix);	
		this.httpPayloadInLine = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_PAYLOAD_INLINE, false, byokPropertyPrefix);	
			
		this.httpUsername = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_USERNAME, false, byokPropertyPrefix);
		this.httpPassword = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_PASSWORD, false, byokPropertyPrefix);	
		
		this.httpConnectionTimeout = BYOKConfig.getIntegerProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_CONNECTION_TIMEOUT, false, byokPropertyPrefix);	
		this.httpReadTimeout = BYOKConfig.getIntegerProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_READ_TIMEOUT, false, byokPropertyPrefix);	

		this.httpRetry = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_RETRY, false, false, byokPropertyPrefix);
		this.httpRetryWaitMs = getWaitMs(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_RETRY_WAIT_MS, AWSRetryPolicy.DEFAULT_WAIT_MS, byokPropertyPrefix);
		this.httpRetryThrottlingWaitMs = getWaitMs(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_RETRY_THROTTLING_WAIT_MS, AWSRetryPolicy.DEFAULT_THROTTLING_WAIT_MS, byokPropertyPrefix);

		this.https = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS, false, false, byokPropertyPrefix);	
		
		this.httpsHostnameVerifier = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_VERIFICA_HOSTNAME, false, this.https, byokPropertyPrefix);
		
		this.httpsServerAuth = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER, false, this.https, byokPropertyPrefix);
		this.httpsServerAuthTrustStorePath = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_PATH, false, byokPropertyPrefix);
		this.httpsServerAuthTrustStoreType = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_TYPE, this.httpsServerAuth, byokPropertyPrefix);
		this.httpsServerAuthTrustStorePassword = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_PASSWORD, false, byokPropertyPrefix);
		this.httpsServerAuthTrustStoreCrls = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_CRLS, false, byokPropertyPrefix);
		this.httpsServerAuthTrustStoreOcspPolicy = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_OCSP_POLICY, false, byokPropertyPrefix);
		
		this.httpsClientAuth = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT, false, false, byokPropertyPrefix);
		this.httpsClientAuthKeyStorePath = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_PATH, false, byokPropertyPrefix);
		this.httpsClientAuthKeyStoreType = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_TYPE, this.httpsClientAuth, byokPropertyPrefix);
		this.httpsClientAuthKeyStorePassword = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_PASSWORD, false, byokPropertyPrefix);
		this.httpsClientAuthKeyAlias = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEY_ALIAS, false, byokPropertyPrefix);
		this.httpsClientAuthKeyPassword = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEY_PASSWORD, false, byokPropertyPrefix);
		
		this.httpResponseBase64Encoded = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_BASE64_ENCODED, false, false, byokPropertyPrefix);
		this.httpResponseHexEncoded = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_HEX_ENCODED, false, false, byokPropertyPrefix);
		this.httpResponseJsonPath = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH, false, byokPropertyPrefix);
		this.httpResponseJsonPathBase64Encoded = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH_BASE64_ENCODED, false, false, byokPropertyPrefix);
		this.httpResponseJsonPathHexEncoded = BYOKConfig.getBooleanProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH_HEX_ENCODED, false, false, byokPropertyPrefix);
	
		String httpLibrayProp = BYOKConfig.getProperty(id, p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_LIBRARY, false, byokPropertyPrefix);
		if (httpLibrayProp != null) {
			this.httpLibrary = HttpLibrary.fromName(httpLibrayProp);
		}

		initHttpAuthentication(id, p, byokPropertyPrefix);
	}

	/** Autenticazione 'http.auth' (alternativa a http.username/http.password). */
	private void initHttpAuthentication(String id, Properties p, String byokPropertyPrefix) throws UtilsException {
		if (!HttpAuthenticationConfig.isDefined(p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_AUTH)) {
			return;
		}
		if (this.httpUsername != null || this.httpPassword != null) {
			throw new UtilsException("Properties '" + byokPropertyPrefix + id + "." + BYOKCostanti.PROPERTY_SUFFIX_HTTP_USERNAME + "/" +
					BYOKCostanti.PROPERTY_SUFFIX_HTTP_PASSWORD + "' not allowed with '" + byokPropertyPrefix + id + "." +
					BYOKCostanti.PROPERTY_SUFFIX_HTTP_AUTH + "' (use '" + BYOKCostanti.PROPERTY_SUFFIX_HTTP_AUTH + "=basic')");
		}
		try {
			this.httpAuthentication = HttpAuthenticationConfig.read(p, BYOKCostanti.PROPERTY_SUFFIX_HTTP_AUTH);
		} catch (UtilsException e) {
			throw new UtilsException("Invalid authentication '" + byokPropertyPrefix + id + "." + BYOKCostanti.PROPERTY_SUFFIX_HTTP_AUTH + "': " + e.getMessage(), e);
		}
	}

	private void initHttpHeader(Properties p) {
		this.httpHeaders = new HashMap<>();
		Enumeration<?> enKeys = p.keys();
		while (enKeys.hasMoreElements()) {
			Object object = enKeys.nextElement();
			if(object instanceof String key && key.startsWith(BYOKCostanti.PROPERTY_SUFFIX_HTTP_HEADER) &&
					key.length()>BYOKCostanti.PROPERTY_SUFFIX_HTTP_HEADER.length()) {
				String name = key.substring(BYOKCostanti.PROPERTY_SUFFIX_HTTP_HEADER.length());
				String value = p.getProperty(key); 
				this.httpHeaders.put(name, value);
			}
		}
		
	}
	
	
	public String getHttpEndpoint() {
		return this.httpEndpoint;
	}
	public String getHttpMethod() {
		return this.httpMethod;
	}
	
	public Map<String, String> getHttpHeaders() {
		return this.httpHeaders;
	}

	public String getHttpPayloadInLine() {
		return this.httpPayloadInLine;
	}
	public String getHttpPayloadPath() {
		return this.httpPayloadPath;
	}

	public String getHttpUsername() {
		return this.httpUsername;
	}
	public String getHttpPassword() {
		return this.httpPassword;
	}

	public Integer getHttpConnectionTimeout() {
		return this.httpConnectionTimeout;
	}
	public Integer getHttpReadTimeout() {
		return this.httpReadTimeout;
	}

	private static int getWaitMs(String id, Properties p, String name, int defaultValue, String byokPropertyPrefix) throws UtilsException {
		Integer v = BYOKConfig.getIntegerProperty(id, p, name, false, byokPropertyPrefix);
		if(v==null) {
			return defaultValue;
		}
		if(v<0) {
			throw new UtilsException("Property '"+byokPropertyPrefix+id+"."+name+"' must be >= 0");
		}
		return v;
	}

	public boolean isHttpRetry() {
		return this.httpRetry;
	}
	public int getHttpRetryWaitMs() {
		return this.httpRetryWaitMs;
	}
	public int getHttpRetryThrottlingWaitMs() {
		return this.httpRetryThrottlingWaitMs;
	}

	public boolean isHttps() {
		return this.https;
	}
	public boolean isHttpsHostnameVerifier() {
		return this.httpsHostnameVerifier;
	}

	public boolean isHttpsServerAuth() {
		return this.httpsServerAuth;
	}
	public String getHttpsServerAuthTrustStorePath() {
		return this.httpsServerAuthTrustStorePath;
	}
	public String getHttpsServerAuthTrustStoreType() {
		return this.httpsServerAuthTrustStoreType;
	}
	public String getHttpsServerAuthTrustStorePassword() {
		return this.httpsServerAuthTrustStorePassword;
	}
	public String getHttpsServerAuthTrustStoreCrls() {
		return this.httpsServerAuthTrustStoreCrls;
	}
	public String getHttpsServerAuthTrustStoreOcspPolicy() {
		return this.httpsServerAuthTrustStoreOcspPolicy;
	}

	public boolean isHttpsClientAuth() {
		return this.httpsClientAuth;
	}
	public String getHttpsClientAuthKeyStorePath() {
		return this.httpsClientAuthKeyStorePath;
	}
	public String getHttpsClientAuthKeyStoreType() {
		return this.httpsClientAuthKeyStoreType;
	}
	public String getHttpsClientAuthKeyStorePassword() {
		return this.httpsClientAuthKeyStorePassword;
	}
	public String getHttpsClientAuthKeyAlias() {
		return this.httpsClientAuthKeyAlias;
	}
	public String getHttpsClientAuthKeyPassword() {
		return this.httpsClientAuthKeyPassword;
	}
	
	public boolean isHttpResponseBase64Encoded() {
		return this.httpResponseBase64Encoded;
	}
	public boolean isHttpResponseHexEncoded() {
		return this.httpResponseHexEncoded;
	}
	public String getHttpResponseJsonPath() {
		return this.httpResponseJsonPath;
	}
	public boolean isHttpResponseJsonPathBase64Encoded() {
		return this.httpResponseJsonPathBase64Encoded;
	}
	public boolean isHttpResponseJsonPathHexEncoded() {
		return this.httpResponseJsonPathHexEncoded;
	}

	public HttpLibrary getHttpLibrary() {
		return this.httpLibrary;
	}

	/** Autenticazione 'http.auth', null se non configurata. */
	public HttpAuthenticationConfig getHttpAuthentication() {
		return this.httpAuthentication;
	}
}
