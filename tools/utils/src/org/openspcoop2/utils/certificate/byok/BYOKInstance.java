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

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.utils.DynamicStringReplace;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.digest.DigestEncoding;
import org.openspcoop2.utils.digest.DigestUtils;
import org.openspcoop2.utils.io.Base64Utilities;
import org.openspcoop2.utils.io.HexBinaryUtilities;
import org.openspcoop2.utils.resources.Charset;
import org.openspcoop2.utils.resources.FileSystemUtilities;
import org.openspcoop2.utils.security.auth.IHttpRequestAuthenticator;
import org.openspcoop2.utils.transport.TransportUtils;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.slf4j.Logger;

/**
 * BYOKInstance
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKInstance {

	private final BYOKConfig config;
	
	private final HttpRequest httpRequest;
	/** Autenticazione 'http.auth', applicata al momento dell'invio (fuori dalla chiave di cache). */
	private final IHttpRequestAuthenticator authenticator;
	
	/** Contenuto da cifrare o decifrare (modalità 'local' e 'aws-kms'). */
	private final byte [] localKey;
	private final BYOKLocalConfig localConfigResolved;
	
	private final BYOKAwsKmsConfig.Resolved awsKmsConfigResolved;
	
	private final String keyCache;
	
	public BYOKInstance(BYOKConfig config, HttpRequest httpRequest, String keyCache) {
		this(config, httpRequest, null, keyCache);
	}
	public BYOKInstance(BYOKConfig config, HttpRequest httpRequest, IHttpRequestAuthenticator authenticator, String keyCache) {
		this.config = config;
		this.httpRequest = httpRequest;
		this.authenticator = authenticator;
		this.localConfigResolved = null;
		this.localKey = null;
		this.awsKmsConfigResolved = null;
		this.keyCache = keyCache;
	}
	public BYOKInstance(BYOKConfig config, BYOKLocalConfig localConfigResolved, byte[] key, String keyCache) {
		this.config = config;
		this.localConfigResolved = localConfigResolved;
		this.localKey = key;
		this.httpRequest = null;
		this.authenticator = null;
		this.awsKmsConfigResolved = null;
		this.keyCache = keyCache;
	}
	public BYOKInstance(BYOKConfig config, BYOKAwsKmsConfig.Resolved awsKmsConfigResolved, byte[] key, String keyCache) {
		this.config = config;
		this.awsKmsConfigResolved = awsKmsConfigResolved;
		this.localKey = key;
		this.localConfigResolved = null;
		this.httpRequest = null;
		this.authenticator = null;
		this.keyCache = keyCache;
	}
	
	public BYOKConfig getConfig() {
		return this.config;
	}
	
	public BYOKLocalConfig getLocalConfigResolved() {
		return this.localConfigResolved;
	}
	public byte[] getLocalKey() {
		return this.localKey;
	}
	
	public BYOKAwsKmsConfig.Resolved getAwsKmsConfigResolved() {
		return this.awsKmsConfigResolved;
	}
	
	public HttpRequest getHttpRequest() {
		return this.httpRequest;
	}

	public IHttpRequestAuthenticator getAuthenticator() {
		return this.authenticator;
	}
	
	public String getKeyCache() {
		return this.keyCache;
	}
	
	private static final String SHA_256 = "SHA-256";
	private static final String BYOK_REQUEST_PARAMS_UNDEFINED = "BYOKRequestParams undefined";
	private static final String BYOK_REQUEST_PARAMS_CONFIG_UNDEFINED = "BYOKRequestParams config undefined";

	public static BYOKInstance newInstance(Logger log, BYOKRequestParams requestParams, byte[] key) throws UtilsException {
		if(requestParams==null) {
			throw new UtilsException(BYOK_REQUEST_PARAMS_UNDEFINED);
		}
		if(requestParams.getConfig()==null) {
			throw new UtilsException(BYOK_REQUEST_PARAMS_CONFIG_UNDEFINED);
		}
		if(BYOKEncryptionMode.LOCAL.equals(requestParams.getConfig().getEncryptionMode())) {
			return BYOKInstance.newLocalInstance(log, requestParams, key);
		}
		else if(BYOKEncryptionMode.AWS_KMS.equals(requestParams.getConfig().getEncryptionMode())) {
			return BYOKInstance.newAwsKmsInstance(requestParams.getDynamicMap(), requestParams.getConfig(), requestParams.getInputMap(), key);
		}
		else {
			return BYOKInstance.newRemoteInstance(log, requestParams, key);
		}
	}
	public static BYOKInstance newInstance(Logger log, Map<String,Object> dynamicMap, BYOKConfig config, Map<String,String> inputMap, String keyCache, byte[] key) throws UtilsException {
		if(config==null) {
			throw new UtilsException(BYOK_REQUEST_PARAMS_CONFIG_UNDEFINED);
		}
		if(BYOKEncryptionMode.LOCAL.equals(config.getEncryptionMode())) {
			return BYOKInstance.newLocalInstance(log, dynamicMap, config, inputMap, keyCache, key);
		}
		else if(BYOKEncryptionMode.AWS_KMS.equals(config.getEncryptionMode())) {
			return BYOKInstance.newAwsKmsInstance(dynamicMap, config, inputMap, key);
		}
		else {
			return BYOKInstance.newRemoteInstance(log, dynamicMap, config, inputMap, key);
		}
	}
	
	public static BYOKInstance newRemoteInstance(Logger log, BYOKRequestParams requestParams, byte[] key) throws UtilsException {
		if(requestParams==null) {
			throw new UtilsException(BYOK_REQUEST_PARAMS_UNDEFINED);
		}
		return newRemoteInstance(log, requestParams.getDynamicMap(), requestParams.getConfig(), requestParams.getInputMap(), key);
	}
	public static BYOKInstance newRemoteInstance(Logger log, Map<String,Object> dynamicMap, BYOKConfig config, Map<String,String> inputMap, byte[] key) throws UtilsException {
		HttpRequest httpRequest = buildHttpRequest(log, config, dynamicMap, inputMap, key);
		String keyCache = buildKeyCache(httpRequest);
		IHttpRequestAuthenticator authenticator = buildAuthenticator(log, config, dynamicMap, inputMap, key);
		return new BYOKInstance(config, httpRequest, authenticator, keyCache);
	}

	/**
	 * Autenticatore della richiesta se la configurazione remota lo prevede ('http.auth'), altrimenti null.
	 * I parametri accettano le stesse variabili degli altri (es. {@code ${envj:read(AWS_SECRET_ACCESS_KEY)}} o
	 * {@code ${kms:<param>}}); per AWS il provider delle credenziali è condiviso tra le richieste con la stessa
	 * configurazione, così le credenziali temporanee (IMDS, STS) restano in cache.
	 */
	private static IHttpRequestAuthenticator buildAuthenticator(Logger log, BYOKConfig configParam, Map<String,Object> dynamicMap, Map<String,String> inputMap, byte[] key) throws UtilsException {
		BYOKRemoteConfig config = configParam.getRemoteConfig();
		if(config==null || config.getHttpAuthentication()==null) {
			return null;
		}
		List<BYOKConfigParameter> inputParameters = configParam.getInputParameters();
		return config.getHttpAuthentication().newAuthenticator((name, value) ->
				resolveKmsConstants(dynamicMap, inputParameters, inputMap, key, name, value), log);
	}
	
	/**
	 * Istanza 'aws-kms': le proprietà 'aws.*' sono risolte con le stesse variabili degli altri KMS (il contenuto non è
	 * mai usato nella configurazione). La chiave di cache dipende dal KMS, dal contenuto e dai valori risolti, tramite
	 * digest (nessun segreto in chiaro).
	 */
	public static BYOKInstance newAwsKmsInstance(Map<String,Object> dynamicMap, BYOKConfig config, Map<String,String> inputMap, byte[] key) throws UtilsException {
		if(config==null || config.getAwsKmsConfig()==null) {
			throw new UtilsException(BYOK_REQUEST_PARAMS_CONFIG_UNDEFINED);
		}
		List<BYOKConfigParameter> inputParameters = config.getInputParameters();
		Map<String,Object> dm = dynamicMap==null ? new HashMap<>() : dynamicMap;
		StringBuilder resolved = new StringBuilder();
		BYOKAwsKmsConfig.Resolved r = config.getAwsKmsConfig().resolve((name, value) -> {
			String v = resolveKmsConstants(dm, inputParameters, inputMap, null, name, value);
			resolved.append(name).append('=').append(v).append('\n');
			return v;
		});
		String keyCache = config.getId()+"|"+DigestUtils.getDigestValue(key==null ? new byte[0] : key, SHA_256, DigestEncoding.HEX)+
				"|"+DigestUtils.getDigestValue(resolved.toString().getBytes(StandardCharsets.UTF_8), SHA_256, DigestEncoding.HEX);
		return new BYOKInstance(config, r, key, keyCache);
	}
	public static BYOKInstance newLocalInstance(Logger log, BYOKRequestParams requestParams, byte[] key) throws UtilsException {
		if(requestParams==null) {
			throw new UtilsException(BYOK_REQUEST_PARAMS_UNDEFINED);
		}
		if(requestParams.getKeyIdentity()==null) {
			throw new UtilsException("BYOKRequestParams key identity undefined");
		}
		return newLocalInstance(log, requestParams.getDynamicMap(), requestParams.getConfig(), requestParams.getInputMap(), requestParams.getKeyIdentity(), key);
	}
	public static BYOKInstance newLocalInstance(Logger log, Map<String,Object> dynamicMap, BYOKConfig config, Map<String,String> inputMap, String keyCache, byte[] key) throws UtilsException {
		if(log!=null) {
			 // nop
		}
		BYOKLocalConfig localConfig = buildBYOKLocalConfig(config, dynamicMap, inputMap, null);
		return new BYOKInstance(config, localConfig, key, keyCache);
	}
	
	private static BYOKLocalConfig buildBYOKLocalConfig(BYOKConfig config, Map<String,Object> dynamicMap, Map<String,String> inputMap, byte[] key) throws UtilsException {
		
		BYOKLocalConfig localConfig = new BYOKLocalConfig();
		
		List<BYOKConfigParameter> inputParameters = config.getInputParameters();
		
		localConfig.encryptionEngine = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_IMPL, config.getLocalConfig().encryptionEngine);
		
		localConfig.keystoreType = config.getLocalConfig().keystoreType;
		localConfig.keystoreHsmType = config.getLocalConfig().keystoreHsmType;
		localConfig.keystorePath = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEYSTORE_PATH, config.getLocalConfig().keystorePath);
		localConfig.keystorePassword = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEYSTORE_PASSWORD, config.getLocalConfig().keystorePassword);
		
		localConfig.keyPath = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_PATH, config.getLocalConfig().keyPath);
		localConfig.keyInline = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_INLINE, config.getLocalConfig().keyInline);
		localConfig.keyEncoding = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_ENCODING, config.getLocalConfig().keyEncoding);
		localConfig.keyAlgorithm = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_ALGORITHM, config.getLocalConfig().keyAlgorithm);
		localConfig.keyAlias = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_ALIAS, config.getLocalConfig().keyAlias);
		localConfig.keyPassword = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_PASSWORD, config.getLocalConfig().keyPassword);
		localConfig.keyId = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_ID, config.getLocalConfig().keyId);
		localConfig.keyWrap = config.getLocalConfig().keyWrap;
		
		localConfig.publicKeyPath = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_PUBLIC_KEY_PATH, config.getLocalConfig().publicKeyPath);
		localConfig.publicKeyInline = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_PUBLIC_KEY_INLINE, config.getLocalConfig().publicKeyInline);
		localConfig.publicKeyEncoding = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_PUBLIC_KEY_ENCODING, config.getLocalConfig().publicKeyEncoding);
		
		localConfig.pw = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_PW, config.getLocalConfig().pw);
		localConfig.pwType = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_PW_TYPE, config.getLocalConfig().pwType);
		localConfig.pwIteration = config.getLocalConfig().pwIteration;
		
		localConfig.contentAlgorithm = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_CONTENT_ALGORITHM, config.getLocalConfig().contentAlgorithm);
		
		localConfig.encoding = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
				BYOKCostanti.PROPERTY_SUFFIX_LOCAL_ENCODING, config.getLocalConfig().encoding);

		localConfig.joseIncludeCert = config.getLocalConfig().joseIncludeCert;
		localConfig.joseIncludePublicKey = config.getLocalConfig().joseIncludePublicKey;
		localConfig.joseIncludeKeyId = config.getLocalConfig().joseIncludeKeyId;
		localConfig.joseIncludeCertSha1 = config.getLocalConfig().joseIncludeCertSha1;
		localConfig.joseIncludeCertSha256 = config.getLocalConfig().joseIncludeCertSha256;
		
		return localConfig;
	}
	
	private static HttpRequest buildHttpRequest(Logger log, BYOKConfig configParam, Map<String,Object> dynamicMap, Map<String,String> inputMap, byte[] key) throws UtilsException {
		
		HttpRequest http = new HttpRequest();
		
		BYOKRemoteConfig config = configParam.getRemoteConfig();
		List<BYOKConfigParameter> inputParameters = configParam.getInputParameters();
		
		http.setUrl(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
			BYOKCostanti.PROPERTY_SUFFIX_HTTP_ENDPOINT, config.getHttpEndpoint()));
		String m = null;
		try {
			m = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
					BYOKCostanti.PROPERTY_SUFFIX_HTTP_METHOD, config.getHttpMethod());
			if(m==null) {
				throw new UtilsException("Undefined");
			}
			http.setMethod(HttpRequestMethod.valueOf(m.toUpperCase()));
		}catch(Exception e) {
			throw new UtilsException("Invalid request http method ("+config.getHttpEndpoint()+"; resolved:"+m+"): "+e.getMessage(),e);
		}
		
		if(config.getHttpConnectionTimeout()!=null) {
			http.setConnectTimeout(config.getHttpConnectionTimeout());
		}
		if(config.getHttpReadTimeout()!=null) {
			http.setReadTimeout(config.getHttpReadTimeout());
		}
		
		setHttpHeader(config, dynamicMap, 
				inputParameters, inputMap, key, http);
		
		setPayload(config, dynamicMap, 
				inputParameters, inputMap, key, http);
		
		setHttps(log, config, dynamicMap,
				inputParameters, inputMap, key, http);
		
		http.setHttpLibrary(config.getHttpLibrary());
		
		return http;
	}
	private static void setHttpHeader(BYOKRemoteConfig config, Map<String,Object> dynamicMap, 
			List<BYOKConfigParameter> inputParameters, Map<String,String> inputMap, byte[] key,
			HttpRequest http) throws UtilsException {
		if(config.getHttpHeaders()!=null && !config.getHttpHeaders().isEmpty()) {
			for(Map.Entry<String,String> entry : config.getHttpHeaders().entrySet()) {
				String nome = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTP_HEADER+"<name>", entry.getKey());
				String valore = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTP_HEADER+entry.getKey(), entry.getValue());
				if(nome!=null && valore!=null) {
					http.addHeader(nome, valore);
				}
			}
		}
		if(config.getHttpUsername()!=null) {
			http.setUsername(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTP_USERNAME, config.getHttpUsername()));
		}
		if(config.getHttpPassword()!=null) {
			http.setPassword(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTP_PASSWORD, config.getHttpPassword()));
		}
	}
	private static void setPayload(BYOKRemoteConfig config, Map<String,Object> dynamicMap, 
			List<BYOKConfigParameter> inputParameters, Map<String,String> inputMap, byte[] key,
			HttpRequest http) throws UtilsException {
		if(config.getHttpPayloadInLine()!=null) {
			String content = resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
					BYOKCostanti.PROPERTY_SUFFIX_HTTP_PAYLOAD_INLINE, config.getHttpPayloadInLine());
			if(content!=null) {
				http.setContent(content.getBytes());
			}
		}
		else if(config.getHttpPayloadPath()!=null) {
			byte[]fileContent = null;
			try {
				fileContent = FileSystemUtilities.readBytesFromFile(config.getHttpPayloadPath());
			}catch(Exception e) {
				throw new UtilsException("Invalid request payload file ("+config.getHttpPayloadPath()+"): "+e.getMessage(),e);
			}
			http.setContent(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
					BYOKCostanti.PROPERTY_SUFFIX_HTTP_PAYLOAD_PATH, fileContent));
		}
		
		if(http.getContent()!=null) {
			String ct = http.getHeaderFirstValue(HttpConstants.CONTENT_TYPE);
			if(ct==null || StringUtils.isEmpty(ct)) {
				http.setContentType(HttpConstants.CONTENT_TYPE_APPLICATION_OCTET_STREAM);
			}
		}
	}
	
	private static void setHttps(Logger log, BYOKRemoteConfig config, Map<String,Object> dynamicMap, 
			List<BYOKConfigParameter> inputParameters, Map<String,String> inputMap, byte[] key,
			HttpRequest http) throws UtilsException {
		
		if(log!=null) {
			// nop
		}
		
		if(config.isHttps()) {
			
			http.setHostnameVerifier(config.isHttpsHostnameVerifier());
			
			setHttpsServer(config, dynamicMap, inputParameters, inputMap, key, http);
			
			setHttpsClient(config, dynamicMap, inputParameters, inputMap, key, http);
			
		}
		
	}
	private static void setHttpsServer(BYOKRemoteConfig config, Map<String,Object> dynamicMap, 
			List<BYOKConfigParameter> inputParameters, Map<String,String> inputMap, byte[] key,
			HttpRequest http) throws UtilsException {
		if(config.isHttpsServerAuth()) {
			
			if(config.getHttpsServerAuthTrustStorePath()!=null) {
				http.setTrustStorePath(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_PATH, config.getHttpsServerAuthTrustStorePath()));
			}
			if(config.getHttpsServerAuthTrustStoreType()!=null) {
				http.setTrustStoreType(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_TYPE, config.getHttpsServerAuthTrustStoreType()));
			}
			if(config.getHttpsServerAuthTrustStorePassword()!=null) {
				http.setTrustStorePassword(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_PASSWORD, config.getHttpsServerAuthTrustStorePassword()));
			}
			if(config.getHttpsServerAuthTrustStoreCrls()!=null) {
				http.setCrlPath(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_CRLS, config.getHttpsServerAuthTrustStoreCrls()));
			}
			if(config.getHttpsServerAuthTrustStoreOcspPolicy()!=null) {
				http.setOcspPolicy(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_OCSP_POLICY, config.getHttpsServerAuthTrustStoreOcspPolicy()));
			}
			
		}
		else {
			http.setTrustAllCerts(true);
		}
	}
	private static void setHttpsClient(BYOKRemoteConfig config, Map<String,Object> dynamicMap, 
			List<BYOKConfigParameter> inputParameters, Map<String,String> inputMap, byte[] key,
			HttpRequest http) throws UtilsException {
		if(config.isHttpsClientAuth()) {
			
			if(config.getHttpsClientAuthKeyStorePath()!=null) {
				http.setKeyStorePath(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_PATH, config.getHttpsClientAuthKeyStorePath()));
			}
			if(config.getHttpsClientAuthKeyStoreType()!=null) {
				http.setKeyStoreType(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_TYPE, config.getHttpsClientAuthKeyStoreType()));
			}
			if(config.getHttpsClientAuthKeyStorePassword()!=null) {
				http.setKeyStorePassword(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_PASSWORD, config.getHttpsClientAuthKeyStorePassword()));
			}
			
			
			if(config.getHttpsClientAuthKeyAlias()!=null) {
				http.setKeyAlias(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEY_ALIAS, config.getHttpsClientAuthKeyAlias()));
			}
			if(config.getHttpsClientAuthKeyPassword()!=null) {
				http.setKeyPassword(resolveKmsConstants(dynamicMap, inputParameters, inputMap, key,
						BYOKCostanti.PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEY_PASSWORD, config.getHttpsClientAuthKeyPassword()));
			}
		}
	}
	
	private static String buildKeyCache(HttpRequest httpRequest) throws UtilsException {
		StringBuilder sb = new StringBuilder();
		if(httpRequest!=null) {
			
			sb.append(httpRequest.getMethod()).append("_").append(httpRequest.getUrl());
		
			addKeyCacheHttpHeader(httpRequest, sb);
			
			if(httpRequest.getContent()!=null && httpRequest.getContent().length>0) {
				String digestAlgorithm = "SHA256";
				String digestAuditValue = org.openspcoop2.utils.digest.DigestUtils.getDigestValue(httpRequest.getContent(), digestAlgorithm, DigestEncoding.HEX, 
						true); // se rfc3230 true aggiunge prefisso algoritmo=
				sb.append("_");
				sb.append(digestAuditValue);
			}
		}
		return sb.toString();
	}
	private static void addKeyCacheHttpHeader(HttpRequest httpRequest, StringBuilder sb) {
		if(httpRequest.getHeadersValues()!=null && !httpRequest.getHeadersValues().isEmpty()) {
			for(String name : httpRequest.getHeadersValues().keySet()) {
				List<String> values = httpRequest.getHeadersValues().get(name);
				if(values!=null && !values.isEmpty()) {
					for (String v : values) {
						sb.append("_");
						sb.append(name).append(":").append(v);
					}
				}
			}
		}
	}
	
	private static byte[] resolveKmsConstants(Map<String,Object> dynamicMap, List<BYOKConfigParameter> inputParameters,
			Map<String,String> inputMap, byte[] key,
			String name, byte[] value) throws UtilsException {
		byte[] returnArray = null;
		if(value!=null) {
			String v = new String(value);
			if(BYOKCostanti.VARIABILE_KMS_KEY.equals(v) || BYOKCostanti.VARIABILE_KSM_KEY_DEPRECATED.equals(v)) {
				returnArray = key;
			}
			else if(BYOKCostanti.VARIABILE_KMS_KEY_URL_ENCODED.equals(v) || BYOKCostanti.VARIABILE_KSM_KEY_URL_ENCODED_DEPRECATED.equals(v)) {
				returnArray = TransportUtils.urlEncodeParam(v, Charset.UTF_8.getValue()).getBytes();
			}
			else if(BYOKCostanti.VARIABILE_KMS_KEY_BASE64.equals(v) || BYOKCostanti.VARIABILE_KSM_KEY_BASE64_DEPRECATED.equals(v)) {
				returnArray = Base64Utilities.encode(key);
			}
			else if(BYOKCostanti.VARIABILE_KMS_KEY_BASE64_URL_ENCODED.equals(v) || BYOKCostanti.VARIABILE_KSM_KEY_BASE64_URL_ENCODED_DEPRECATED.equals(v)) {
				String base64 = Base64Utilities.encodeAsString(key);
				returnArray = TransportUtils.urlEncodeParam(base64, Charset.UTF_8.getValue()).getBytes();
			}
			else if(BYOKCostanti.VARIABILE_KMS_KEY_HEX.equals(v) || BYOKCostanti.VARIABILE_KSM_KEY_HEX_DEPRECATED.equals(v)) {
				returnArray = HexBinaryUtilities.encodeAsString(key).getBytes();
			}
			else if(BYOKCostanti.VARIABILE_KMS_KEY_HEX_URL_ENCODED.equals(v) || BYOKCostanti.VARIABILE_KSM_KEY_HEX_URL_ENCODED_DEPRECATED.equals(v)) {
				String hex =  HexBinaryUtilities.encodeAsString(key);
				returnArray = TransportUtils.urlEncodeParam(hex, Charset.UTF_8.getValue()).getBytes();
			}
			else {
				returnArray = resolveKmsConstants(dynamicMap, inputParameters, 
						inputMap, key,
						name, v).getBytes();
			}
		}
		return returnArray;
	}
	private static String resolveKmsConstants(Map<String,Object> dynamicMap, List<BYOKConfigParameter> inputParameters,
			Map<String,String> inputMap, byte[] key,
			String name, String value) throws UtilsException {
		
		if(value==null) {
			return value;
		}
		
		String newValue = resolveKmsConstant(value, BYOKCostanti.VARIABILE_KMS_KEY, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KSM_KEY_DEPRECATED, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KMS_KEY_URL_ENCODED, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KSM_KEY_URL_ENCODED_DEPRECATED, key);
		
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KMS_KEY_BASE64, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KSM_KEY_BASE64_DEPRECATED, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KMS_KEY_BASE64_URL_ENCODED, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KSM_KEY_BASE64_URL_ENCODED_DEPRECATED, key);
		
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KMS_KEY_HEX, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KSM_KEY_HEX_DEPRECATED, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KMS_KEY_HEX_URL_ENCODED, key);
		newValue = resolveKmsConstant(newValue, BYOKCostanti.VARIABILE_KSM_KEY_HEX_URL_ENCODED_DEPRECATED, key);
		
		String kmsMapId = null;
		if(newValue.contains(BYOKCostanti.VARIABILE_KMS_KEY_PREFIX) && !dynamicMap.containsKey(BYOKCostanti.VARIABILE_KMS)) {
			kmsMapId = BYOKCostanti.VARIABILE_KMS;
		}
		else if(newValue.contains(BYOKCostanti.VARIABILE_KSM_KEY_PREFIX_DEPRECATED) && !dynamicMap.containsKey(BYOKCostanti.VARIABILE_KSM_DEPRECATED)) {
			kmsMapId = BYOKCostanti.VARIABILE_KSM_DEPRECATED;
		}
		if(kmsMapId!=null) {
			Map<String, String> k = new HashMap<>();
			for (BYOKConfigParameter parameter: inputParameters) {
				if(inputMap!=null && inputMap.containsKey(parameter.getName())) {
					String paramValue = inputMap.get(parameter.getName());
					String valueResolved = resolve(parameter.getName(), paramValue, dynamicMap); // potrebbe essere a sua volta dinamico
					k.put(parameter.getName(), valueResolved);
				}
			} 
			dynamicMap.put(kmsMapId, k);
		}
		
		return resolve(name, newValue, dynamicMap);
	}
	private static String resolveKmsConstant(String value, String constant, byte[] key) throws UtilsException {
		if(value!=null && value.contains(constant)){
			
			String replaceValue = null;
			if(BYOKCostanti.VARIABILE_KMS_KEY.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_DEPRECATED.equals(constant) ||
					BYOKCostanti.VARIABILE_KMS_KEY_URL_ENCODED.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_URL_ENCODED_DEPRECATED.equals(constant)) {
				replaceValue = new String(key);
			}
			else if(BYOKCostanti.VARIABILE_KMS_KEY_BASE64.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_BASE64_DEPRECATED.equals(constant) ||
					BYOKCostanti.VARIABILE_KMS_KEY_BASE64_URL_ENCODED.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_BASE64_URL_ENCODED_DEPRECATED.equals(constant)) {
				replaceValue = Base64Utilities.encodeAsString(key);
			}
			else if(BYOKCostanti.VARIABILE_KMS_KEY_HEX.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_HEX_DEPRECATED.equals(constant) ||
					BYOKCostanti.VARIABILE_KMS_KEY_HEX_URL_ENCODED.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_HEX_URL_ENCODED_DEPRECATED.equals(constant)) {
				replaceValue = HexBinaryUtilities.encodeAsString(key);
			}
			
			if(BYOKCostanti.VARIABILE_KMS_KEY_URL_ENCODED.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_URL_ENCODED_DEPRECATED.equals(constant) ||  
					BYOKCostanti.VARIABILE_KMS_KEY_BASE64_URL_ENCODED.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_BASE64_URL_ENCODED_DEPRECATED.equals(constant) || 
					BYOKCostanti.VARIABILE_KMS_KEY_HEX_URL_ENCODED.equals(constant) || BYOKCostanti.VARIABILE_KSM_KEY_HEX_URL_ENCODED_DEPRECATED.equals(constant)) {
				replaceValue = TransportUtils.urlEncodeParam(replaceValue,Charset.UTF_8.getValue());
			}
			
			while(value.contains(constant)){
				value = value.replace(constant, replaceValue);
			}
		}
		return value;
	}
	
	private static String resolve(String name, String value, Map<String,Object> dynamicMap) throws UtilsException {
		try{
			// forma breve ${env:NOME}, ${java:NOME}, ${envj:NOME}, ${system:NOME} tradotta in ${...:read(NOME)}
			return DynamicStringReplace.replace(BYOKShortFormVariables.translate(value, dynamicMap), dynamicMap, true);
		}catch(Exception e){
			String prefix = "["+name+"] contiene un valore non corretto: ";
			throw new UtilsException(prefix+e.getMessage(),e);
		}
	}
}
