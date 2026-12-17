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
package org.openspcoop2.utils.security.aws.kms;

import java.net.URI;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.KeyUtils;
import org.openspcoop2.utils.io.Base64Utilities;
import org.openspcoop2.utils.json.JSONUtils;
import org.openspcoop2.utils.security.aws.AWSRetryPolicy;
import org.openspcoop2.utils.security.aws.AWSSecretMasker;
import org.openspcoop2.utils.security.aws.AWSSignatureV4;
import org.openspcoop2.utils.security.aws.IAWSCredentialsProvider;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;
import org.slf4j.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Client delle operazioni asimmetriche di AWS KMS usate dal provider JCA: Sign (in modalità DIGEST), GetPublicKey,
 * Decrypt (RSA-OAEP) e DeriveSharedSecret (ECDH).
 * <p>
 * Ogni chiamata è firmata con AWS Signature V4; un errore transitorio provoca un singolo nuovo tentativo con una nuova
 * firma (vedi {@link AWSRetryPolicy}): le operazioni non hanno effetti collaterali. Nei log e nei messaggi d'errore
 * non compaiono mai testo in chiaro, segreti condivisi né credenziali.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsClient {

	/** Opzioni di comunicazione. */
	public record Options(int connectTimeoutMs, int readTimeoutMs, boolean retry, int retryWaitMs, int retryThrottlingWaitMs) {
		public static Options defaults() {
			return new Options(AWSKmsCostanti.DEFAULT_CONNECT_TIMEOUT_MS, AWSKmsCostanti.DEFAULT_READ_TIMEOUT_MS, true,
					AWSRetryPolicy.DEFAULT_WAIT_MS, AWSRetryPolicy.DEFAULT_THROTTLING_WAIT_MS);
		}
	}

	/** Regione con il relativo endpoint di KMS. */
	public record Endpoint(String region, URI uri) {
		/** Endpoint della regione (null o vuoto: endpoint pubblico https://kms.&lt;regione&gt;.amazonaws.com/). */
		public static Endpoint of(String region, String endpoint) throws UtilsException {
			if (region == null || region.isBlank()) {
				throw new UtilsException("AWS region undefined");
			}
			String r = region.trim();
			String e = endpoint == null || endpoint.isBlank() ? "https://kms." + r + ".amazonaws.com/" : endpoint.trim();
			try {
				return new Endpoint(r, URI.create(e));
			} catch (IllegalArgumentException ex) {
				throw new UtilsException("Invalid AWS KMS endpoint '" + e + "': " + ex.getMessage(), ex);
			}
		}
	}

	/** Data key generata da KMS: in chiaro (da azzerare dopo l'uso con {@link #clear()}) e cifrata con la chiave KMS. */
	public static final class DataKey {
		private final byte[] plaintext;
		private final byte[] ciphertextBlob;
		DataKey(byte[] plaintext, byte[] ciphertextBlob) {
			this.plaintext = plaintext;
			this.ciphertextBlob = ciphertextBlob;
		}
		public byte[] getPlaintext() {
			return this.plaintext;
		}
		public byte[] getCiphertextBlob() {
			return this.ciphertextBlob;
		}
		public void clear() {
			Arrays.fill(this.plaintext, (byte) 0);
		}
	}

	private static final String KMS_KEY = "KMS key '";

	private final List<Endpoint> endpoints;
	private final IAWSCredentialsProvider credentialsProvider;
	private final Options options;
	private final Logger log;

	/**
	 * @param endpoint            endpoint di KMS (null: endpoint pubblico della regione)
	 * @param region              regione della firma SigV4
	 * @param credentialsProvider credenziali con cui firmare
	 * @param options             timeout e nuovo tentativo (null: valori di default)
	 * @param log                 logger (facoltativo)
	 */
	public AWSKmsClient(String endpoint, String region, IAWSCredentialsProvider credentialsProvider, Options options, Logger log) throws UtilsException {
		this(List.of(Endpoint.of(region, endpoint)), credentialsProvider, options, log);
	}

	/**
	 * @param endpoints           regioni in ordine di failover: le successive alla prima sono usate solo se la precedente
	 *                            non risponde (errore di comunicazione, timeout, HTTP 5xx), mai per gli errori della richiesta
	 * @param credentialsProvider credenziali con cui firmare
	 * @param options             timeout e nuovo tentativo (null: valori di default)
	 * @param log                 logger (facoltativo)
	 */
	public AWSKmsClient(List<Endpoint> endpoints, IAWSCredentialsProvider credentialsProvider, Options options, Logger log) throws UtilsException {
		if (endpoints == null || endpoints.isEmpty()) {
			throw new UtilsException("AWS region undefined");
		}
		if (credentialsProvider == null) {
			throw new UtilsException("AWS credentials provider undefined");
		}
		this.endpoints = List.copyOf(endpoints);
		this.credentialsProvider = credentialsProvider;
		this.options = options == null ? Options.defaults() : options;
		this.log = log;
	}

	/** Endpoint della prima regione. */
	public URI getEndpoint() {
		return this.endpoints.get(0).uri();
	}
	/** Prima regione. */
	public String getRegion() {
		return this.endpoints.get(0).region();
	}
	public List<Endpoint> getEndpoints() {
		return this.endpoints;
	}

	/* === Operazioni === */

	/** Firma del digest già calcolato ({@code MessageType=DIGEST}); restituisce la firma (DER per ECDSA). */
	public byte[] sign(String keyId, byte[] digest, String signingAlgorithm) throws UtilsException {
		ObjectNode body = JSONUtils.getInstance().newObjectNode();
		body.put(AWSKmsCostanti.JSON_KEY_ID, keyId);
		body.put(AWSKmsCostanti.JSON_MESSAGE, Base64Utilities.encodeAsString(digest));
		body.put(AWSKmsCostanti.JSON_MESSAGE_TYPE, AWSKmsCostanti.MESSAGE_TYPE_DIGEST);
		body.put(AWSKmsCostanti.JSON_SIGNING_ALGORITHM, signingAlgorithm);
		JsonNode r = invoke(AWSKmsCostanti.OPERATION_SIGN, keyId, body);
		return decodeField(r, AWSKmsCostanti.JSON_SIGNATURE, AWSKmsCostanti.OPERATION_SIGN);
	}

	/** Chiave pubblica e metadati della chiave. */
	public AWSKmsKeyInfo getPublicKey(String keyId) throws UtilsException {
		ObjectNode body = JSONUtils.getInstance().newObjectNode();
		body.put(AWSKmsCostanti.JSON_KEY_ID, keyId);
		JsonNode r = invoke(AWSKmsCostanti.OPERATION_GET_PUBLIC_KEY, keyId, body);
		byte[] der = decodeField(r, AWSKmsCostanti.JSON_PUBLIC_KEY, AWSKmsCostanti.OPERATION_GET_PUBLIC_KEY);
		String keySpec = r.path(AWSKmsCostanti.JSON_KEY_SPEC).asText(null);
		String keyUsage = r.path(AWSKmsCostanti.JSON_KEY_USAGE).asText(null);
		PublicKey publicKey = toPublicKey(keyId, keySpec, der);
		String algorithmsField = switch (keyUsage == null ? "" : keyUsage) {
		case AWSKmsCostanti.KEY_USAGE_SIGN_VERIFY -> AWSKmsCostanti.JSON_SIGNING_ALGORITHMS;
		case AWSKmsCostanti.KEY_USAGE_ENCRYPT_DECRYPT -> AWSKmsCostanti.JSON_ENCRYPTION_ALGORITHMS;
		case AWSKmsCostanti.KEY_USAGE_KEY_AGREEMENT -> AWSKmsCostanti.JSON_KEY_AGREEMENT_ALGORITHMS;
		default -> throw new UtilsException(KMS_KEY + keyId + "': unsupported key usage '" + keyUsage + "'");
		};
		List<String> algorithms = new ArrayList<>();
		r.path(algorithmsField).forEach(n -> algorithms.add(n.asText()));
		return new AWSKmsKeyInfo(keyId, r.path(AWSKmsCostanti.JSON_KEY_ID).asText(keyId), keySpec, keyUsage, publicKey, List.copyOf(algorithms));
	}

	/** Decifratura RSA-OAEP con la chiave privata KMS (uso ENCRYPT_DECRYPT). */
	public byte[] decrypt(String keyId, byte[] ciphertext, String encryptionAlgorithm) throws UtilsException {
		ObjectNode body = JSONUtils.getInstance().newObjectNode();
		body.put(AWSKmsCostanti.JSON_KEY_ID, keyId);
		body.put(AWSKmsCostanti.JSON_CIPHERTEXT_BLOB, Base64Utilities.encodeAsString(ciphertext));
		body.put(AWSKmsCostanti.JSON_ENCRYPTION_ALGORITHM, encryptionAlgorithm);
		JsonNode r = invoke(AWSKmsCostanti.OPERATION_DECRYPT, keyId, body);
		return decodeField(r, AWSKmsCostanti.JSON_PLAINTEXT, AWSKmsCostanti.OPERATION_DECRYPT);
	}

	/** Segreto condiviso ECDH tra la chiave privata KMS (uso KEY_AGREEMENT) e la chiave pubblica indicata (DER X.509). */
	public byte[] deriveSharedSecret(String keyId, byte[] peerPublicKeyDer) throws UtilsException {
		ObjectNode body = JSONUtils.getInstance().newObjectNode();
		body.put(AWSKmsCostanti.JSON_KEY_ID, keyId);
		body.put(AWSKmsCostanti.JSON_KEY_AGREEMENT_ALGORITHM, AWSKmsCostanti.KEY_AGREEMENT_ECDH);
		body.put(AWSKmsCostanti.JSON_PUBLIC_KEY, Base64Utilities.encodeAsString(peerPublicKeyDer));
		JsonNode r = invoke(AWSKmsCostanti.OPERATION_DERIVE_SHARED_SECRET, keyId, body);
		return decodeField(r, AWSKmsCostanti.JSON_SHARED_SECRET, AWSKmsCostanti.OPERATION_DERIVE_SHARED_SECRET);
	}

	/** Cifratura con una chiave simmetrica (al massimo {@value AWSKmsCostanti#MAX_ENCRYPT_PLAINTEXT_BYTES} byte). */
	public byte[] encrypt(String keyId, byte[] plaintext, Map<String, String> encryptionContext) throws UtilsException {
		ObjectNode body = JSONUtils.getInstance().newObjectNode();
		body.put(AWSKmsCostanti.JSON_KEY_ID, keyId);
		body.put(AWSKmsCostanti.JSON_PLAINTEXT, Base64Utilities.encodeAsString(plaintext));
		putContext(body, encryptionContext);
		JsonNode r = invoke(AWSKmsCostanti.OPERATION_ENCRYPT, keyId, body);
		return decodeField(r, AWSKmsCostanti.JSON_CIPHERTEXT_BLOB, AWSKmsCostanti.OPERATION_ENCRYPT);
	}

	/** Data key AES-256 in chiaro e cifrata con la chiave simmetrica (cifratura envelope). */
	public DataKey generateDataKey(String keyId, Map<String, String> encryptionContext) throws UtilsException {
		ObjectNode body = JSONUtils.getInstance().newObjectNode();
		body.put(AWSKmsCostanti.JSON_KEY_ID, keyId);
		body.put(AWSKmsCostanti.JSON_KEY_SPEC, AWSKmsCostanti.KEY_SPEC_AES_256);
		putContext(body, encryptionContext);
		JsonNode r = invoke(AWSKmsCostanti.OPERATION_GENERATE_DATA_KEY, keyId, body);
		return new DataKey(decodeField(r, AWSKmsCostanti.JSON_PLAINTEXT, AWSKmsCostanti.OPERATION_GENERATE_DATA_KEY),
				decodeField(r, AWSKmsCostanti.JSON_CIPHERTEXT_BLOB, AWSKmsCostanti.OPERATION_GENERATE_DATA_KEY));
	}

	/**
	 * Decifratura di un contenuto cifrato con una chiave simmetrica. {@code keyId} è facoltativo (la chiave è indicata
	 * nel testo cifrato): se fornito, KMS rifiuta un testo cifrato con un'altra chiave.
	 */
	public byte[] decryptData(String keyId, byte[] ciphertextBlob, Map<String, String> encryptionContext) throws UtilsException {
		ObjectNode body = JSONUtils.getInstance().newObjectNode();
		if (keyId != null) {
			body.put(AWSKmsCostanti.JSON_KEY_ID, keyId);
		}
		body.put(AWSKmsCostanti.JSON_CIPHERTEXT_BLOB, Base64Utilities.encodeAsString(ciphertextBlob));
		putContext(body, encryptionContext);
		JsonNode r = invoke(AWSKmsCostanti.OPERATION_DECRYPT, keyId, body);
		return decodeField(r, AWSKmsCostanti.JSON_PLAINTEXT, AWSKmsCostanti.OPERATION_DECRYPT);
	}

	private static void putContext(ObjectNode body, Map<String, String> encryptionContext) {
		if (encryptionContext != null && !encryptionContext.isEmpty()) {
			ObjectNode c = body.putObject(AWSKmsCostanti.JSON_ENCRYPTION_CONTEXT);
			encryptionContext.forEach(c::put);
		}
	}

	/* === Invocazione === */

	private JsonNode invoke(String operation, String keyId, ObjectNode body) throws UtilsException {
		byte[] content = JSONUtils.getInstance().toByteArray(body);
		long start = System.nanoTime();
		HttpResponse response = sendWithFailover(operation, keyId, content);
		if (this.log != null && this.log.isDebugEnabled()) {
			this.log.debug("KMS {} (key '{}'): HTTP {} in {} ms", operation, keyId, response.getResultHTTPOperation(), (System.nanoTime() - start) / 1_000_000);
		}
		if (response.getResultHTTPOperation() != 200) {
			throw toException(operation, keyId, response);
		}
		try {
			return JSONUtils.getInstance().getAsNode(response.getContent());
		} catch (UtilsException e) {
			throw new AWSKmsException(describe(operation, keyId) + ": invalid response: " + e.getMessage(), e);
		}
	}

	/**
	 * Invio alle regioni in ordine: si passa alla successiva solo se la regione non risponde (errore di comunicazione o
	 * timeout, anche dopo il nuovo tentativo) o risponde HTTP 5xx; mai sugli errori della richiesta (4xx, compresa la
	 * limitazione del traffico). Ogni chiamata riparte dalla prima regione.
	 */
	private HttpResponse sendWithFailover(String operation, String keyId, byte[] content) throws AWSKmsException {
		int last = this.endpoints.size() - 1;
		for (int i = 0; i < last; i++) {
			Endpoint e = this.endpoints.get(i);
			String cause;
			try {
				HttpResponse response = sendWithRetry(e, operation, keyId, content);
				if (response.getResultHTTPOperation() < 500) {
					return response;
				}
				cause = "HTTP " + response.getResultHTTPOperation();
			} catch (AWSKmsException ex) {
				if (ex.getStatus() != 0) {
					throw ex;
				}
				cause = ex.getMessage();
			}
			if (this.log != null) {
				this.log.warn("KMS {} (key '{}'): region '{}' unavailable ({}), failover to region '{}'", operation, keyId, e.region(), cause,
						this.endpoints.get(i + 1).region());
			}
		}
		return sendWithRetry(this.endpoints.get(last), operation, keyId, content);
	}

	/** Invio con un singolo nuovo tentativo sugli errori transitori (vedi {@link AWSRetryPolicy}). */
	private HttpResponse sendWithRetry(Endpoint endpoint, String operation, String keyId, byte[] content) throws AWSKmsException {
		HttpResponse response;
		try {
			response = send(endpoint, operation, content);
		} catch (UtilsException e) {
			AWSRetryPolicy.Reason reason = this.options.retry() ? AWSRetryPolicy.getRetryReason(e) : null;
			if (reason == null || !waitBeforeRetry(operation, keyId, reason, e.getMessage())) {
				throw communicationError(operation, keyId, e);
			}
			return sendOrFail(endpoint, operation, keyId, content);
		}
		if (response.getResultHTTPOperation() == 200 || !this.options.retry()) {
			return response;
		}
		AWSRetryPolicy.Reason reason = AWSRetryPolicy.getRetryReason(response.getResultHTTPOperation(), response.getContent());
		if (reason != null && waitBeforeRetry(operation, keyId, reason, "HTTP " + response.getResultHTTPOperation())) {
			return sendOrFail(endpoint, operation, keyId, content);
		}
		return response;
	}

	private HttpResponse sendOrFail(Endpoint endpoint, String operation, String keyId, byte[] content) throws AWSKmsException {
		try {
			return send(endpoint, operation, content);
		} catch (UtilsException e) {
			throw communicationError(operation, keyId, e);
		}
	}

	private static AWSKmsException communicationError(String operation, String keyId, UtilsException e) {
		return new AWSKmsException(describe(operation, keyId) + ": communication error: " + e.getMessage(), e);
	}

	/** Intestazione dei messaggi d'errore: operazione e chiave (indicata nel testo cifrato se non fornita). */
	private static String describe(String operation, String keyId) {
		return "KMS " + operation + (keyId == null ? " (key from the ciphertext)" : " (key '" + keyId + "')");
	}

	private HttpResponse send(Endpoint endpoint, String operation, byte[] content) throws UtilsException {
		String target = AWSKmsCostanti.TARGET_PREFIX + operation;
		Map<String, String> toSign = new LinkedHashMap<>();
		toSign.put(HttpConstants.CONTENT_TYPE, AWSKmsCostanti.CONTENT_TYPE);
		toSign.put(AWSKmsCostanti.HEADER_TARGET, target);
		// firma nuova a ogni invio: data e credenziali aggiornate anche nel nuovo tentativo
		Map<String, String> signed = new AWSSignatureV4(this.credentialsProvider, endpoint.region(), AWSKmsCostanti.SERVICE)
				.sign(HttpRequestMethod.POST.name(), endpoint.uri(), toSign, content);
		HttpRequest request = new HttpRequest();
		request.setUrl(endpoint.uri().toString());
		request.setMethod(HttpRequestMethod.POST);
		request.setContentType(AWSKmsCostanti.CONTENT_TYPE);
		request.setContent(content);
		request.setConnectTimeout(this.options.connectTimeoutMs());
		request.setReadTimeout(this.options.readTimeoutMs());
		request.addHeader(AWSKmsCostanti.HEADER_TARGET, target);
		for (Map.Entry<String, String> h : signed.entrySet()) {
			request.addHeader(h.getKey(), h.getValue());
		}
		return HttpUtilities.httpInvoke(request);
	}

	private boolean waitBeforeRetry(String operation, String keyId, AWSRetryPolicy.Reason reason, String detail) {
		long wait = AWSRetryPolicy.getWaitMillis(reason, this.options.retryWaitMs(), this.options.retryThrottlingWaitMs());
		if (this.log != null) {
			this.log.warn("KMS {} (key '{}'): transient error ({}, {}), retry in {} ms", operation, keyId, reason, detail, wait);
		}
		return AWSRetryPolicy.sleep(wait);
	}

	private static AWSKmsException toException(String operation, String keyId, HttpResponse response) {
		String errorType = null;
		String message = null;
		try {
			JsonNode json = response.getContent() == null || response.getContent().length == 0 ? null : JSONUtils.getInstance().getAsNode(response.getContent());
			if (json != null) {
				errorType = json.path(AWSKmsCostanti.JSON_ERROR_TYPE).asText(null);
				if (errorType != null && errorType.contains("#")) {
					errorType = errorType.substring(errorType.lastIndexOf('#') + 1);
				}
				message = json.has("message") ? json.path("message").asText() : json.path("Message").asText(null);
			}
		} catch (UtilsException e) {
			// corpo non JSON: resta lo stato HTTP
		}
		String requestId = response.getHeaderFirstValue(AWSKmsCostanti.HEADER_REQUEST_ID);
		StringBuilder sb = new StringBuilder(describe(operation, keyId)).append(" failed: HTTP ").append(response.getResultHTTPOperation());
		if (errorType != null) {
			sb.append(' ').append(errorType);
		}
		if (message != null) {
			// gli errori di firma riportano la richiesta canonica, con il session token: va mascherato
			sb.append(": ").append(AWSSecretMasker.maskTextSecrets(message));
		}
		if (requestId != null) {
			sb.append(" (requestId: ").append(requestId).append(')');
		}
		return new AWSKmsException(sb.toString(), response.getResultHTTPOperation(), errorType, requestId);
	}

	private static byte[] decodeField(JsonNode r, String field, String operation) throws UtilsException {
		String v = r.path(field).asText(null);
		if (v == null || v.isEmpty()) {
			throw new UtilsException("KMS " + operation + ": field '" + field + "' missing in the response");
		}
		return Base64Utilities.decode(v);
	}

	static PublicKey toPublicKey(String keyId, String keySpec, byte[] der) throws UtilsException {
		String algorithm = toKeyAlgorithm(keySpec);
		if (algorithm == null) {
			throw new UtilsException(KMS_KEY + keyId + "': unsupported key spec '" + keySpec + "'");
		}
		try {
			return KeyUtils.getInstance(algorithm).readPublicKeyDERFormat(der);
		} catch (UtilsException e) {
			throw new UtilsException(KMS_KEY + keyId + "': invalid public key: " + e.getMessage(), e);
		}
	}

	/** Algoritmo JCA della chiave ("RSA", "EC") per il tipo di chiave KMS; null se non supportato. */
	static String toKeyAlgorithm(String keySpec) {
		if (keySpec == null) {
			return null;
		}
		if (keySpec.startsWith("RSA_")) {
			return "RSA";
		}
		if (keySpec.startsWith("ECC_NIST_P")) {
			return "EC";
		}
		return null;
	}

}
