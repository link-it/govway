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
package org.openspcoop2.utils.certificate.remote;

import java.io.ByteArrayOutputStream;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.ArchiveLoader;
import org.openspcoop2.utils.certificate.Certificate;
import org.openspcoop2.utils.certificate.JWK;
import org.openspcoop2.utils.certificate.KeyUtils;
import org.openspcoop2.utils.json.JsonPathExpressionEngine;
import org.openspcoop2.utils.resources.Charset;
import org.openspcoop2.utils.transport.TransportUtils;
import org.openspcoop2.utils.transport.http.ExternalResourceUtils;
import org.openspcoop2.utils.transport.http.HttpResponse;

import com.nimbusds.jose.jwk.AsymmetricJWK;

/**
 * RemoteStoreUtils
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class RemoteStoreUtils {

	private RemoteStoreUtils() {}

	public static JWK readJWK(String keyId, RemoteStoreConfig remoteConfig) throws UtilsException {
		return (JWK) readResource(keyId, remoteConfig, RemoteKeyType.JWK, null);
	}
	public static JWK readJWK(String keyId, RemoteStoreConfig remoteConfig, ByteArrayOutputStream bout) throws UtilsException {
		return (JWK) readResource(keyId, remoteConfig, RemoteKeyType.JWK, bout);
	}
	public static Certificate readX509(String keyId, RemoteStoreConfig remoteConfig) throws UtilsException {
		return (Certificate) readResource(keyId, remoteConfig, RemoteKeyType.X509, null);
	}
	public static Certificate readX509(String keyId, RemoteStoreConfig remoteConfig, ByteArrayOutputStream bout) throws UtilsException {
		return (Certificate) readResource(keyId, remoteConfig, RemoteKeyType.X509, bout);
	}
	public static PublicKey readPublicKey(String keyId, RemoteStoreConfig remoteConfig) throws UtilsException {
		return (PublicKey) readResource(keyId, remoteConfig, RemoteKeyType.PUBLIC_KEY, null);
	}
	public static PublicKey readPublicKey(String keyId, RemoteStoreConfig remoteConfig, ByteArrayOutputStream bout) throws UtilsException {
		return (PublicKey) readResource(keyId, remoteConfig, RemoteKeyType.PUBLIC_KEY, bout);
	}
	private static Object readResource(String keyId, RemoteStoreConfig remoteConfig, RemoteKeyType keyType, ByteArrayOutputStream bout) throws UtilsException {
		try {

			checkParams(keyId, remoteConfig, keyType);
			
			StringBuilder jsonPathResponseHolder = new StringBuilder();
			byte [] resource = invoke(remoteConfig, keyId, jsonPathResponseHolder);
			
			if(jsonPathResponseHolder.length()>0) {
				resource = extractResourceByJsonPath(resource, jsonPathResponseHolder.toString());
			}
			
			if(bout!=null) {
				bout.write(resource);
			}
			
			switch (keyType) {
			case JWK:
				JWK jwk = new JWK(new String(resource));
				// la chiave viene verificata prima di essere restituita (e quindi salvata nella cache delle chiavi)
				checkJWK(jwk);
				return jwk;
			case X509:
				return ArchiveLoader.load(resource);
			case PUBLIC_KEY:
				if(remoteConfig.getKeyAlgorithm()==null) {
					throw new UtilsException("Key algorithm undefined");
				}
				return KeyUtils.getInstance(remoteConfig.getKeyAlgorithm()).getPublicKey(resource);
			}
			
			throw new UtilsException("Key unknown");
			
		}catch(Exception t) {
			throw new UtilsException("Retrieve remote key '"+keyId+"' failed: "+t.getMessage(),t);
		}
	}
	
	/**
	 * Verifica che la JWK contenga una chiave pubblica utilizzabile (es. 'kty', 'n' ed 'e' per una chiave RSA).
	 * Una risorsa diversa (es. l'intera risposta della PDND v2/v3 '{"clientId":...,"jwk":{...}}' o una JWK incompleta)
	 * altrimenti verrebbe accettata e la validazione della firma fallirebbe senza indicarne il motivo.
	 */
	public static void checkJWK(JWK jwk) throws UtilsException {
		PublicKey publicKey = null;
		try {
			com.nimbusds.jose.jwk.JWK nimbusJwk = jwk.getJWK();
			if(nimbusJwk instanceof AsymmetricJWK) {
				publicKey = ((AsymmetricJWK)nimbusJwk).toPublicKey();
			}
		}catch(Exception e) {
			throw new UtilsException("The retrieved resource is not a valid JWK: "+e.getMessage(),e);
		}
		if(publicKey==null) {
			throw new UtilsException("The retrieved JWK does not contain a public key");
		}
	}
	
	private static byte[] invoke(RemoteStoreConfig remoteConfig, String keyId, StringBuilder jsonPathResponseHolder) throws UtilsException {
		String jsonPathResponse = null;
		byte [] resource = null;
		boolean invokeFaultUrl = false;
		String errorBaseUrl = null; // esito della prima invocazione, riportato se fallisce anche quella sulla url alternativa
		try {
			List<Integer> returnCodeHolder = new ArrayList<>();
			resource = invoke(remoteConfig, remoteConfig.getBaseUrl(), keyId, returnCodeHolder);
			jsonPathResponse = remoteConfig.getResponseJsonPath();
			// se presente un faultCheck
			if(remoteConfig.getBaseUrlFaultCheck()!=null && !returnCodeHolder.isEmpty() && returnCodeHolder.get(0)!=null &&
					(returnCodeHolder.get(0).intValue()<200 || returnCodeHolder.get(0).intValue()>299)
				) {
				invokeFaultUrl = true;
				errorBaseUrl = "Retrieve external resource '"+remoteConfig.getBaseUrl()+"' failed: (http code: "+returnCodeHolder.get(0)+")";
			}
		}catch(Exception e) {
			if(remoteConfig.getBaseUrlFaultCheck()!=null) {
				invokeFaultUrl = true;
				errorBaseUrl = e.getMessage();
			}
			else {
				throw e;
			}
		}

		if(invokeFaultUrl) {
			try {
				resource = invoke(remoteConfig, remoteConfig.getBaseUrlFaultCheck(), keyId, null);
				jsonPathResponse = remoteConfig.getResponseJsonPathFaultCheck();
			}catch(Exception eFaultCheck) {
				// vengono riportati gli esiti di entrambe le invocazioni: altrimenti il motivo per cui la chiave non è stata trovata sulla url principale andrebbe perso
				throw new UtilsException(errorBaseUrl+"; fault check: "+eFaultCheck.getMessage(),eFaultCheck);
			}
		}
		
		if(jsonPathResponse!=null) {
			jsonPathResponseHolder.append(jsonPathResponse);
		}
		return resource;
	}
	private static byte[] invoke(RemoteStoreConfig remoteConfig, String url, String keyId, List<Integer> returnCodeHolder) throws UtilsException {
		switch (remoteConfig.getIdMode()) {
		case URL_SUFFIX:
			if(!remoteConfig.getBaseUrl().endsWith("/")) {
				url = url + "/";
			}
			url = url + TransportUtils.urlEncodePath(keyId, Charset.UTF_8.getValue());
			break;
		case URL_PARAMETER:
			remoteConfig.setQueryParameters(new HashMap<>());
			remoteConfig.getQueryParameters().put(remoteConfig.getParameterName(), 
					TransportUtils.urlEncodeParam(keyId, Charset.UTF_8.getValue()));
			break;
		case HEADER:
			remoteConfig.setHeaders(new HashMap<>());
			remoteConfig.getHeaders().put(remoteConfig.getParameterName(), keyId);
			break;
		default:
			break;
		}
		
		HttpResponse response = ExternalResourceUtils.readResourceReturnHttpResponse(url, remoteConfig);
		if(response==null) {
			throw new UtilsException("Empty response?");
		}
		byte [] resource = response.getContent();
		
		if(resource==null || resource.length<=0) {
			throw new UtilsException("Retrieved empty key?");
		}
		
		if(returnCodeHolder!=null) {
			returnCodeHolder.add(response.getResultHTTPOperation());
		}
		
		return resource;
	}
	
	private static byte[] extractResourceByJsonPath(byte [] resource, String jsonPath) throws UtilsException {
		String s = new String(resource);
		try {
			return JsonPathExpressionEngine.extractAndConvertResultAsString(s, jsonPath, LoggerWrapperFactory.getLogger(RemoteStoreUtils.class)).getBytes();
		}catch(Exception e) {
			throw new UtilsException("Estrazione tramite pattern '"+jsonPath+"' dalla risorsa '"+s+"' non riuscita: "+e.getMessage(),e);
		}
	}
	
	private static void checkParams(String keyId, RemoteStoreConfig remoteConfig, RemoteKeyType keyType) throws UtilsException {
		if(keyId==null) {
			throw new UtilsException("KeyId undefined");
		}
		if(remoteConfig==null) {
			throw new UtilsException("Config undefined");
		}
		if(keyType==null) {
			throw new UtilsException("KeyType undefined");
		}
		
		if(remoteConfig.getBaseUrl()==null || StringUtils.isEmpty(remoteConfig.getBaseUrl())) {
			throw new UtilsException("BaseUrl undefined");
		}

		if(remoteConfig.getIdMode()==null) {
			throw new UtilsException("KeyId mode undefined");
		}
	}
	
}
