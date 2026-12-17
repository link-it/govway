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

import java.util.ArrayList;
import java.util.List;

import org.openspcoop2.utils.Costanti;

/**
 * BYOKCostanti
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKCostanti {
	
	private BYOKCostanti() {}

	public static final String SECURITY_PROPERTY_PREFIX = "security.";
	
	public static final String SECURITY_PROPERTY_SUFFIX_WRAP_KMS = "kms.wrap";
	public static final String SECURITY_PROPERTY_SUFFIX_WRAP_KSM_DEPRECATED = "ksm.wrap";
	
	public static final String SECURITY_PROPERTY_SUFFIX_UNWRAP_KMS = "kms.unwrap";
	public static final String SECURITY_PROPERTY_SUFFIX_UNWRAP_KSM_DEPRECATED = "ksm.unwrap";
	
	public static final String SECURITY_PROPERTY_SUFFIX_INPUT_KMS = "kms.param.";
	public static final String SECURITY_PROPERTY_SUFFIX_INPUT_KSM_DEPRECATED = "ksm.param.";
	
	
	
	public static final String PROPERTY_PREFIX_KMS = "kms.";
	public static final String PROPERTY_PREFIX_KSM_DEPRECATED = "ksm.";
	
	public static final String PROPERTY_SUFFIX_LABEL = "label";
	public static final String PROPERTY_SUFFIX_TYPE = "type";
	
	public static final String PROPERTY_SUFFIX_MODE = "mode";
	public static final String PROPERTY_MODE_WRAP = "wrap";
	public static final String PROPERTY_MODE_UNWRAP = "unwrap";
	
	public static final String PROPERTY_SUFFIX_ENCRYPTION_MODE = "encryptionMode";
	public static final String PROPERTY_ENCRYPTION_MODE_LOCAL = "local";
	public static final String PROPERTY_ENCRYPTION_MODE_REMOTE = "remote";
	public static final String PROPERTY_ENCRYPTION_MODE_AWS_KMS = "aws-kms";

	/* Modalità 'aws-kms': proprietà 'aws.*' (stessi nomi del provider JCA AWS KMS per regione, endpoint, credenziali, retry) */
	public static final String PROPERTY_PREFIX_AWS = "aws.";
	/** Chiave KMS simmetrica (alias, id o ARN): obbligatoria in cifratura, facoltativa in decifratura (chiave attesa). */
	public static final String PROPERTY_AWS_KMS_KEY_ID = "aws.kms.keyId";
	/** Modalità di cifratura: 'auto' (default), 'direct', 'envelope'. */
	public static final String PROPERTY_AWS_KMS_WRAP_MODE = "aws.kms.wrapMode";
	public static final String AWS_KMS_WRAP_MODE_AUTO = "auto";
	public static final String AWS_KMS_WRAP_MODE_DIRECT = "direct";
	public static final String AWS_KMS_WRAP_MODE_ENVELOPE = "envelope";
	/** Encryption context usato in cifratura: 'aws.context.&lt;chiave&gt;'. */
	public static final String PROPERTY_PREFIX_AWS_CONTEXT = "aws.context.";
	/** Encryption context atteso in decifratura: 'aws.expectedContext.&lt;chiave&gt;' (valori fissi o variabili di sistema). */
	public static final String PROPERTY_PREFIX_AWS_EXPECTED_CONTEXT = "aws.expectedContext.";
	
	public static final String PROPERTY_SUFFIX_INPUT = "input.";
	public static final String PROPERTY_SUFFIX_INPUT_NAME = ".name";
	public static final String PROPERTY_SUFFIX_INPUT_LABEL = ".label";
	
	
	public static final String PROPERTY_SUFFIX_HTTP_ENDPOINT = "http.endpoint";
	public static final String PROPERTY_SUFFIX_HTTP_METHOD = "http.method";
	public static final String PROPERTY_SUFFIX_HTTP_HEADER = "http.header.";
	public static final String PROPERTY_SUFFIX_HTTP_PAYLOAD_INLINE = "http.payload.inline";
	public static final String PROPERTY_SUFFIX_HTTP_PAYLOAD_PATH = "http.payload.path";
	
	public static final String PROPERTY_SUFFIX_HTTP_USERNAME = "http.username";
	public static final String PROPERTY_SUFFIX_HTTP_PASSWORD = "http.password";
	
	public static final String PROPERTY_SUFFIX_HTTP_CONNECTION_TIMEOUT = "http.connectionTimeout";
	public static final String PROPERTY_SUFFIX_HTTP_READ_TIMEOUT = "http.readTimeout";

	/** Singolo nuovo tentativo, con nuova firma, in caso di errore transitorio (default: false). */
	public static final String PROPERTY_SUFFIX_HTTP_RETRY = "http.retry";
	/** Attesa massima (millisecondi) prima del nuovo tentativo dopo un errore transitorio (default: 100). */
	public static final String PROPERTY_SUFFIX_HTTP_RETRY_WAIT_MS = "http.retry.waitMs";
	/** Attesa massima (millisecondi) prima del nuovo tentativo dopo una limitazione del traffico (default: 500). */
	public static final String PROPERTY_SUFFIX_HTTP_RETRY_THROTTLING_WAIT_MS = "http.retry.throttling.waitMs";

	public static final String PROPERTY_SUFFIX_HTTPS = "https";
	
	public static final String PROPERTY_SUFFIX_HTTPS_VERIFICA_HOSTNAME = "https.hostnameVerifier";
	
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER = "https.serverAuth";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_PATH = "https.serverAuth.trustStore.path";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_TYPE = "https.serverAuth.trustStore.type";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_TRUSTSTORE_PASSWORD = "https.serverAuth.trustStore.password";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_CRLS = "https.serverAuth.trustStore.crls";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_SERVER_OCSP_POLICY = "https.serverAuth.trustStore.ocspPolicy";
	
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT = "https.clientAuth";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_PATH = "https.clientAuth.keyStore.path";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_TYPE = "https.clientAuth.keyStore.type";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEYSTORE_PASSWORD = "https.clientAuth.keyStore.password";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEY_ALIAS = "https.clientAuth.key.alias";
	public static final String PROPERTY_SUFFIX_HTTPS_AUTENTICAZIONE_CLIENT_KEY_PASSWORD = "https.clientAuth.key.password";

	public static final String PROPERTY_SUFFIX_HTTP_RESPONSE_BASE64_ENCODED = "http.response.base64Encoded";
	public static final String PROPERTY_SUFFIX_HTTP_RESPONSE_HEX_ENCODED = "http.response.hexEncoded";
	public static final String PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH = "http.response.jsonPath";
	public static final String PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH_BASE64_ENCODED = "http.response.jsonPath.base64Encoded";
	public static final String PROPERTY_SUFFIX_HTTP_RESPONSE_JSON_PATH_HEX_ENCODED = "http.response.jsonPath.hexEncoded";
	
	public static final String PROPERTY_SUFFIX_HTTP_LIBRARY = "http.httpLibrary";

	/**
	 * Autenticazione della richiesta remota, calcolata al momento dell'invio: {@code basic}, {@code aws-sigv4}
	 * (es. AWS KMS), {@code bearer}, {@code header}, {@code custom}. I parametri sono sotto
	 * {@code http.auth.<tipo>.*} (vedi {@link org.openspcoop2.utils.security.auth.HttpAuthenticationCostanti}).
	 * Le proprietà {@link #PROPERTY_SUFFIX_HTTP_USERNAME} e {@link #PROPERTY_SUFFIX_HTTP_PASSWORD} restano
	 * valide per l'autenticazione basic, ma non insieme a questa proprietà.
	 */
	public static final String PROPERTY_SUFFIX_HTTP_AUTH = "http.auth";

	
	
	public static final String PROPERTY_LOCAL_ENCRYPTION_ENGINE_JAVA = "java";
	public static final String PROPERTY_LOCAL_ENCRYPTION_ENGINE_JOSE = "jose";
	public static final String PROPERTY_LOCAL_ENCRYPTION_ENGINE_OPENSSL = "openssl";
	
	public static final String PROPERTY_LOCAL_ENCODING_BASE64 = "base64";
	public static final String PROPERTY_LOCAL_ENCODING_HEX = "hex";
		
	public static final String PROPERTY_SUFFIX_LOCAL_IMPL = "local.impl";
	
	public static final String PROPERTY_SUFFIX_LOCAL_KEYSTORE_TYPE = "local.keystore.type";
	public static final String PROPERTY_SUFFIX_LOCAL_KEYSTORE_PATH = "local.keystore.path";
	public static final String PROPERTY_SUFFIX_LOCAL_KEYSTORE_PASSWORD = "local.keystore.password";
	
	public static final String PROPERTY_SUFFIX_LOCAL_KEY_PATH = "local.key.path";
	public static final String PROPERTY_SUFFIX_LOCAL_KEY_INLINE = "local.key.inline";
	public static final String PROPERTY_SUFFIX_LOCAL_KEY_ENCODING = "local.key.encoding";
	public static final String PROPERTY_SUFFIX_LOCAL_KEY_ALGORITHM = "local.key.algorithm";
	public static final String PROPERTY_SUFFIX_LOCAL_KEY_ALIAS = "local.key.alias";
	public static final String PROPERTY_SUFFIX_LOCAL_KEY_PASSWORD = "local.key.password";
	public static final String PROPERTY_SUFFIX_LOCAL_KEY_ID = "local.key.id";
	public static final String PROPERTY_SUFFIX_LOCAL_KEY_WRAP = "local.key.wrap";
	
	public static final String PROPERTY_SUFFIX_LOCAL_PUBLIC_KEY_PATH = "local.publicKey.path";
	public static final String PROPERTY_SUFFIX_LOCAL_PUBLIC_KEY_INLINE = "local.publicKey.inline";
	public static final String PROPERTY_SUFFIX_LOCAL_PUBLIC_KEY_ENCODING = "local.publicKey.encoding";
	
	public static final String PROPERTY_SUFFIX_LOCAL_PW = "local.password";
	public static final String PROPERTY_SUFFIX_LOCAL_PW_TYPE = "local.password.type";
	/**public static final String PROPERTY_LOCAL_PW_TYPE_OPENSSL_AES_128_CBC = Costanti.OPENSSL_AES_128_CBC;
	public static final String PROPERTY_LOCAL_PW_TYPE_OPENSSL_AES_192_CBC = Costanti.OPENSSL_AES_192_CBC;*/
	public static final String PROPERTY_LOCAL_PW_TYPE_OPENSSL_AES_256_CBC = Costanti.OPENSSL_AES_256_CBC;
	public static final String PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_128_CBC = Costanti.OPENSSL_PBKDF2_AES_128_CBC;
	public static final String PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_192_CBC = Costanti.OPENSSL_PBKDF2_AES_192_CBC;
	public static final String PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_256_CBC = Costanti.OPENSSL_PBKDF2_AES_256_CBC;
	private static final List<String> localPwdTypes = new ArrayList<>();
	static {
		/**localPwdTypes.add(PROPERTY_LOCAL_PW_TYPE_OPENSSL_AES_128_CBC);
		localPwdTypes.add(PROPERTY_LOCAL_PW_TYPE_OPENSSL_AES_192_CBC);*/
		localPwdTypes.add(PROPERTY_LOCAL_PW_TYPE_OPENSSL_AES_256_CBC);
		localPwdTypes.add(PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_128_CBC);
		localPwdTypes.add(PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_192_CBC);
		localPwdTypes.add(PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_256_CBC);
	}
	public static List<String> getLocalPasswordTypes() {
		return localPwdTypes;
	}
	public static boolean isOpenSSLPasswordDerivationKeyMode(String mode) {
		return PROPERTY_LOCAL_PW_TYPE_OPENSSL_AES_256_CBC.equals(mode) ||
				PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_128_CBC.equals(mode) ||
				PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_192_CBC.equals(mode) ||
				PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_256_CBC.equals(mode);
	}
	public static boolean isOpenSSLPBKDF2PasswordDerivationKeyMode(String mode) {
		return PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_128_CBC.equals(mode) ||
				PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_192_CBC.equals(mode) ||
				PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_256_CBC.equals(mode);
	}
	public static final String PROPERTY_LOCAL_PW_TYPE_DEFAULT = PROPERTY_LOCAL_PW_TYPE_OPENSSL_PBKDF2_AES_256_CBC;
	public static final String PROPERTY_SUFFIX_LOCAL_PWD_ITERATION = "local.password.iter";
		
	public static final String PROPERTY_SUFFIX_LOCAL_CONTENT_ALGORITHM = "local.algorithm";
	
	public static final String PROPERTY_SUFFIX_LOCAL_ENCODING = "local.encoding";

	public static final String PROPERTY_SUFFIX_LOCAL_JOSE_INCLUDE_CERT = "local.include.cert";
	public static final String PROPERTY_SUFFIX_LOCAL_JOSE_INCLUDE_PUBLIC_KEY = "local.include.public.key";
	public static final String PROPERTY_SUFFIX_LOCAL_JOSE_INCLUDE_KEY_ID = "local.include.key.id";
	public static final String PROPERTY_SUFFIX_LOCAL_JOSE_INCLUDE_CERT_SHA1 = "local.include.cert.sha1";
	public static final String PROPERTY_SUFFIX_LOCAL_JOSE_INCLUDE_CERT_SHA256 = "local.include.cert.sha256";
	
	
	
	
	public static final String VARIABILE_KMS_KEY = "${kms-key}";
	public static final String VARIABILE_KMS_KEY_URL_ENCODED = "${kms-urlencoded-key}";
	public static final String VARIABILE_KMS_KEY_BASE64 = "${kms-base64-key}";
	public static final String VARIABILE_KMS_KEY_BASE64_URL_ENCODED = "${kms-base64-urlencoded-key}";
	public static final String VARIABILE_KMS_KEY_HEX = "${kms-hex-key}";
	public static final String VARIABILE_KMS_KEY_HEX_URL_ENCODED = "${kms-hex-urlencoded-key}";
	// deprecated
	public static final String VARIABILE_KSM_KEY_DEPRECATED = "${ksm-key}";
	public static final String VARIABILE_KSM_KEY_URL_ENCODED_DEPRECATED = "${ksm-urlencoded-key}";
	public static final String VARIABILE_KSM_KEY_BASE64_DEPRECATED = "${ksm-base64-key}";
	public static final String VARIABILE_KSM_KEY_BASE64_URL_ENCODED_DEPRECATED = "${ksm-base64-urlencoded-key}";
	public static final String VARIABILE_KSM_KEY_HEX_DEPRECATED = "${ksm-hex-key}";
	public static final String VARIABILE_KSM_KEY_HEX_URL_ENCODED_DEPRECATED = "${ksm-hex-urlencoded-key}";
	
	
	public static final String VARIABILE_KMS = "kms";
	public static final String VARIABILE_KMS_KEY_PREFIX = "${kms:";
	// deprecated
	public static final String VARIABILE_KSM_DEPRECATED = "ksm";
	public static final String VARIABILE_KSM_KEY_PREFIX_DEPRECATED = "${ksm:";
	
	
	
	public static final String GOVWAY_RUNTIME_CONTEXT="govway-runtime";
	public static final String GOVWAY_RUNTIME_ENDPOINT_WRAP="endpoint-wrap";
	public static final String GOVWAY_RUNTIME_ENDPOINT_UNWRAP="endpoint-unwrap";
	public static final String GOVWAY_RUNTIME_USERNAME="username";
	public static final String GOVWAY_RUNTIME_PASSWORD="password";
	
	
	public static final String PROPERTY_GOVWAY_SECURITY = "govway.security";
	public static final String PROPERTY_GOVWAY_SECURITY_RUNTIME = "govway.security.runtime";
}
