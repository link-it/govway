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
package org.openspcoop2.utils.security.aws;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.io.HexBinaryUtilities;
import org.openspcoop2.utils.transport.TransportUtils;
import org.openspcoop2.utils.digest.DigestEncoding;
import org.openspcoop2.utils.digest.DigestUtils;
import org.openspcoop2.utils.digest.MessageDigestFactory;

/**
 * Firma <a href="https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv.html">AWS Signature
 * Version 4</a> di una richiesta HTTP. Restituisce gli header da aggiungere alla richiesta:
 * <ul>
 *   <li>{@code Authorization: AWS4-HMAC-SHA256 Credential=..., SignedHeaders=..., Signature=...}</li>
 *   <li>{@code X-Amz-Date}: istante della firma</li>
 *   <li>{@code X-Amz-Content-Sha256}: SHA-256 del corpo (inviato ma non firmato; disattivabile)</li>
 *   <li>{@code X-Amz-Security-Token}: solo con credenziali temporanee (firmato)</li>
 * </ul>
 * <p>
 * Le credenziali sono richieste al {@link IAWSCredentialsProvider} a ogni firma, e l'istante è quello corrente
 * al momento della firma, letto da {@link DateManager}: un'istanza può quindi essere riusata a lungo (AWS
 * accetta firme entro ±5 minuti dalla propria ora) e segue il rinnovo delle credenziali temporanee.
 * </p>
 * <p>
 * Implementazione pura JDK (HMAC-SHA256, SHA-256), senza AWS SDK. Copre i servizi non S3 (KMS, STS,
 * Bedrock, Lambda, ...): per questi il path della canonical request è codificato due volte. S3 richiede una
 * sola codifica e non è supportato. Istanza thread-safe.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSSignatureV4 {

	public static final String ALGORITHM = "AWS4-HMAC-SHA256";

	public static final String HEADER_AUTHORIZATION = "Authorization";
	public static final String HEADER_X_AMZ_DATE = "X-Amz-Date";
	public static final String HEADER_X_AMZ_CONTENT_SHA256 = "X-Amz-Content-Sha256";
	public static final String HEADER_X_AMZ_SECURITY_TOKEN = "X-Amz-Security-Token";

	private static final String HMAC_ALG = "HmacSHA256";
	private static final String SHA256_ALG = "SHA-256";
	private static final String REQUEST_TYPE_TERMINATOR = "aws4_request";
	private static final String SECRET_PREFIX = "AWS4";

	private static final String HEADER_HOST_LC = "host";
	private static final String HEADER_AUTHORIZATION_LC = HEADER_AUTHORIZATION.toLowerCase(Locale.ROOT);
	private static final String HEADER_X_AMZ_DATE_LC = HEADER_X_AMZ_DATE.toLowerCase(Locale.ROOT);
	private static final String HEADER_X_AMZ_CONTENT_SHA256_LC = HEADER_X_AMZ_CONTENT_SHA256.toLowerCase(Locale.ROOT);
	private static final String HEADER_X_AMZ_SECURITY_TOKEN_LC = HEADER_X_AMZ_SECURITY_TOKEN.toLowerCase(Locale.ROOT);

	private static final String SCHEME_HTTPS = "https";
	private static final String SCHEME_HTTP = "http";
	private static final int PORT_HTTPS_DEFAULT = 443;
	private static final int PORT_HTTP_DEFAULT = 80;

	/** SHA-256 del corpo vuoto. */
	public static final String EMPTY_PAYLOAD_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

	/** Formato di {@code X-Amz-Date} (UTC); immutabile e thread-safe. */
	public static final DateTimeFormatter AMZ_DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);
	/** Formato della data nel credential scope (UTC). */
	public static final DateTimeFormatter AMZ_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT).withZone(ZoneOffset.UTC);

	private static final char[] HEX_UPPER = "0123456789ABCDEF".toCharArray();
	/** Caratteri non riservati RFC 3986, lasciati in chiaro da SigV4. */
	private static final String UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.~";

	private final IAWSCredentialsProvider credentialsProvider;
	private final String region;
	private final String service;
	private boolean addContentSha256Header = true;

	/**
	 * @param credentialsProvider sorgente delle credenziali, interrogata a ogni firma
	 * @param region              regione AWS (es. {@code eu-west-1})
	 * @param service             nome del servizio nella firma (es. {@code kms}, {@code sts})
	 */
	public AWSSignatureV4(IAWSCredentialsProvider credentialsProvider, String region, String service) {
		if (credentialsProvider == null) {
			throw new IllegalArgumentException("AWS credentials provider undefined");
		}
		if (region == null || region.isBlank()) {
			throw new IllegalArgumentException("AWS region undefined");
		}
		if (service == null || service.isBlank()) {
			throw new IllegalArgumentException("AWS service undefined");
		}
		this.credentialsProvider = credentialsProvider;
		this.region = region.trim();
		this.service = service.trim();
	}

	public AWSSignatureV4(AWSCredentials credentials, String region, String service) {
		this(new AWSStaticCredentialsProvider(credentials), region, service);
	}

	public AWSSignatureV4(String accessKeyId, String secretAccessKey, String region, String service) {
		this(new AWSCredentials(accessKeyId, secretAccessKey), region, service);
	}

	public AWSSignatureV4(String accessKeyId, String secretAccessKey, String region, String service, String sessionToken) {
		this(new AWSCredentials(accessKeyId, secretAccessKey, sessionToken, null, null), region, service);
	}

	public String getRegion() {
		return this.region;
	}

	public String getService() {
		return this.service;
	}

	public IAWSCredentialsProvider getCredentialsProvider() {
		return this.credentialsProvider;
	}

	/**
	 * Indica se aggiungere l'header {@code X-Amz-Content-Sha256} (default true). Per i servizi non S3 è
	 * facoltativo: AWS CLI non lo invia verso KMS e STS.
	 */
	public void setAddContentSha256Header(boolean addContentSha256Header) {
		this.addContentSha256Header = addContentSha256Header;
	}

	public boolean isAddContentSha256Header() {
		return this.addContentSha256Header;
	}

	/**
	 * Firma la richiesta all'istante corrente.
	 * @param httpMethod     metodo HTTP
	 * @param requestUri     URI completa (host, path, query)
	 * @param requestHeaders header da firmare oltre a {@code host}, {@code x-amz-date} ed eventuale
	 *                       {@code x-amz-security-token} (tipicamente {@code Content-Type} e, per KMS,
	 *                       {@code X-Amz-Target}); devono essere inviati con lo stesso valore
	 * @param body           corpo della richiesta (null = vuoto)
	 * @return header da aggiungere alla richiesta, in ordine di inserimento
	 */
	public Map<String, String> sign(String httpMethod, URI requestUri, Map<String, String> requestHeaders, byte[] body) throws UtilsException {
		return sign(httpMethod, requestUri, requestHeaders, body, now(), null);
	}

	/**
	 * Come {@link #sign(String, URI, Map, byte[])} con il corpo letto da stream (anche grande, ad esempio
	 * serializzato su file): lo stream viene letto per intero e chiuso.
	 */
	public Map<String, String> sign(String httpMethod, URI requestUri, Map<String, String> requestHeaders, InputStream body) throws UtilsException {
		return sign(httpMethod, requestUri, requestHeaders, body, now(), null);
	}

	/**
	 * Variante con istante di firma esplicito (test con vettori noti) e traccia facoltativa.
	 */
	public Map<String, String> sign(String httpMethod, URI requestUri, Map<String, String> requestHeaders, byte[] body,
			Instant signingInstant, AWSSignatureV4Trace trace) throws UtilsException {
		InputStream is = new ByteArrayInputStream(body == null ? new byte[0] : body);
		return sign(httpMethod, requestUri, requestHeaders, is, signingInstant, trace);
	}

	/**
	 * Variante completa: corpo da stream, istante di firma esplicito, traccia facoltativa.
	 */
	public Map<String, String> sign(String httpMethod, URI requestUri, Map<String, String> requestHeaders, InputStream body,
			Instant signingInstant, AWSSignatureV4Trace trace) throws UtilsException {
		checkRequest(httpMethod, requestUri, signingInstant);
		AWSCredentials credentials = this.credentialsProvider.getCredentials();
		if (credentials == null) {
			throw new UtilsException("No AWS credentials returned by " + this.credentialsProvider.getDescription());
		}

		String amzDate = formatAmzDate(signingInstant);
		String dateStamp = formatDate(signingInstant);
		String payloadHash = body == null ? EMPTY_PAYLOAD_SHA256 : sha256HexFromStream(body);

		Map<String, String> canonicalHeaders = collectCanonicalHeaders(requestUri, requestHeaders, amzDate, credentials.sessionToken());
		String signedHeaders = String.join(";", canonicalHeaders.keySet());
		String canonicalRequest = buildCanonicalRequest(httpMethod, requestUri, canonicalHeaders, signedHeaders, payloadHash);

		String credentialScope = dateStamp + "/" + this.region + "/" + this.service + "/" + REQUEST_TYPE_TERMINATOR;
		String stringToSign = ALGORITHM + "\n" + amzDate + "\n" + credentialScope + "\n" +
				sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

		String signature = computeSignature(credentials.secretAccessKey(), dateStamp, stringToSign);

		String authorization = ALGORITHM + " Credential=" + credentials.accessKeyId() + "/" + credentialScope +
				", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

		Map<String, String> out = new LinkedHashMap<>();
		out.put(HEADER_AUTHORIZATION, authorization);
		out.put(HEADER_X_AMZ_DATE, amzDate);
		if (this.addContentSha256Header) {
			out.put(HEADER_X_AMZ_CONTENT_SHA256, payloadHash);
		}
		if (credentials.sessionToken() != null) {
			out.put(HEADER_X_AMZ_SECURITY_TOKEN, credentials.sessionToken());
		}

		if (trace != null) {
			trace.setAccessKeyId(credentials.accessKeyId());
			trace.setCredentialsSource(credentials.source());
			trace.setAmzDate(amzDate);
			trace.setCredentialScope(credentialScope);
			trace.setPayloadHash(payloadHash);
			trace.setSignedHeaders(signedHeaders);
			trace.setStringToSign(stringToSign);
			trace.setSignature(signature);
			trace.setAuthorization(authorization);
			setTraceCanonicalRequest(trace, canonicalRequest, credentials.sessionToken());
		}
		return out;
	}


	private static void checkRequest(String httpMethod, URI requestUri, Instant signingInstant) throws UtilsException {
		if (httpMethod == null || httpMethod.isBlank()) {
			throw new UtilsException("HTTP method undefined");
		}
		if (requestUri == null) {
			throw new UtilsException("Request URI undefined");
		}
		if (requestUri.getHost() == null) {
			throw new UtilsException("Request URI without host: " + requestUri);
		}
		if (signingInstant == null) {
			throw new UtilsException("Signing instant undefined");
		}
	}

	private String computeSignature(String secretAccessKey, String dateStamp, String stringToSign) throws UtilsException {
		try {
			byte[] signingKey = deriveSigningKey(secretAccessKey, dateStamp, this.region, this.service);
			return HexBinaryUtilities.encodeAsString(hmacSha256(signingKey, stringToSign.getBytes(StandardCharsets.UTF_8)));
		} catch (GeneralSecurityException e) {
			throw new UtilsException("AWS SigV4 signature computation failed: " + e.getMessage(), e);
		}
	}

	/** Nella traccia il session token compare solo mascherato, anche dentro la canonical request. */
	private static void setTraceCanonicalRequest(AWSSignatureV4Trace trace, String canonicalRequest, String sessionToken) {
		if (sessionToken == null) {
			trace.setCanonicalRequest(canonicalRequest);
		} else {
			String masked = AWSSecretMasker.mask(sessionToken);
			trace.setSessionTokenMasked(masked);
			trace.setCanonicalRequest(canonicalRequest.replace(sessionToken, masked));
		}
	}


	/* === Canonical request === */

	/**
	 * Header firmati, con nomi in minuscolo e ordinati: quelli del chiamante più {@code host},
	 * {@code x-amz-date} e, con credenziali temporanee, {@code x-amz-security-token}. Gli header gestiti dal
	 * firmatario, se passati dal chiamante, sono ignorati.
	 */
	private static Map<String, String> collectCanonicalHeaders(URI uri, Map<String, String> userHeaders, String amzDate, String sessionToken) {
		Map<String, String> map = new TreeMap<>();
		if (userHeaders != null) {
			for (Map.Entry<String, String> e : userHeaders.entrySet()) {
				String name = e.getKey() == null ? "" : e.getKey().trim().toLowerCase(Locale.ROOT);
				if (e.getValue() != null && !name.isEmpty() && !isReservedHeader(name)) {
					map.put(name, collapseSpaces(e.getValue()));
				}
			}
		}
		map.put(HEADER_HOST_LC, buildHostHeader(uri));
		map.put(HEADER_X_AMZ_DATE_LC, amzDate);
		if (sessionToken != null) {
			map.put(HEADER_X_AMZ_SECURITY_TOKEN_LC, sessionToken);
		}
		return map;
	}

	private static boolean isReservedHeader(String lowercaseName) {
		return HEADER_HOST_LC.equals(lowercaseName)
				|| HEADER_AUTHORIZATION_LC.equals(lowercaseName)
				|| HEADER_X_AMZ_DATE_LC.equals(lowercaseName)
				|| HEADER_X_AMZ_CONTENT_SHA256_LC.equals(lowercaseName)
				|| HEADER_X_AMZ_SECURITY_TOKEN_LC.equals(lowercaseName);
	}

	private static String buildHostHeader(URI uri) {
		String host = uri.getHost().toLowerCase(Locale.ROOT);
		int port = uri.getPort();
		if (port < 0
				|| (SCHEME_HTTPS.equalsIgnoreCase(uri.getScheme()) && port == PORT_HTTPS_DEFAULT)
				|| (SCHEME_HTTP.equalsIgnoreCase(uri.getScheme()) && port == PORT_HTTP_DEFAULT)) {
			return host;
		}
		return host + ":" + port;
	}

	private static String buildCanonicalRequest(String httpMethod, URI uri, Map<String, String> headers, String signedHeaders, String payloadHash) {
		StringBuilder sb = new StringBuilder();
		sb.append(httpMethod.trim().toUpperCase(Locale.ROOT)).append('\n');
		sb.append(canonicalUri(uri.getRawPath())).append('\n');
		sb.append(canonicalQueryString(uri.getRawQuery())).append('\n');
		for (Map.Entry<String, String> h : headers.entrySet()) {
			sb.append(h.getKey()).append(':').append(h.getValue()).append('\n');
		}
		sb.append('\n');
		sb.append(signedHeaders).append('\n');
		sb.append(payloadHash);
		return sb.toString();
	}

	/**
	 * Path canonico per i servizi non S3: ogni segmento è decodificato e poi codificato due volte (AWS
	 * ricodifica il path ricevuto prima di verificare la firma). Esempio Bedrock: path inviato
	 * {@code /model/a.b-v1%3A0/converse}, path canonico {@code /model/a.b-v1%253A0/converse}. Il decode
	 * iniziale rende indifferente passare il path già codificato o no.
	 */
	static String canonicalUri(String rawPath) {
		if (rawPath == null || rawPath.isEmpty()) {
			return "/";
		}
		String[] segments = rawPath.split("/", -1);
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < segments.length; i++) {
			if (i > 0) {
				sb.append('/');
			}
			String segment = segments[i];
			if (!segment.isEmpty()) {
				String decoded = TransportUtils.urlDecodePath(segment, StandardCharsets.UTF_8.name());
				sb.append(uriEncode(uriEncode(decoded)));
			}
		}
		return sb.toString();
	}

	/**
	 * Query string canonica: nomi e valori decodificati e ricodificati secondo RFC 3986 (solo i caratteri
	 * non riservati restano in chiaro, spazio = {@code %20}), ordinati per nome e poi per valore.
	 */
	static String canonicalQueryString(String rawQuery) {
		if (rawQuery == null || rawQuery.isEmpty()) {
			return "";
		}
		List<String[]> params = new ArrayList<>();
		for (String pair : rawQuery.split("&")) {
			if (!pair.isEmpty()) {
				params.add(canonicalQueryParameter(pair));
			}
		}
		params.sort(Comparator.<String[], String>comparing(p -> p[0]).thenComparing(p -> p[1]));
		List<String> parts = new ArrayList<>(params.size());
		for (String[] p : params) {
			parts.add(p[0] + "=" + p[1]);
		}
		return String.join("&", parts);
	}

	/** Coppia nome/valore di un parametro, decodificata e ricodificata RFC 3986. */
	private static String[] canonicalQueryParameter(String pair) {
		int eq = pair.indexOf('=');
		String key = eq < 0 ? pair : pair.substring(0, eq);
		String value = eq < 0 ? "" : pair.substring(eq + 1);
		return new String[] {
				uriEncode(TransportUtils.urlDecodePath(key, StandardCharsets.UTF_8.name())),
				uriEncode(TransportUtils.urlDecodePath(value, StandardCharsets.UTF_8.name()))
		};
	}

	/** Codifica RFC 3986 richiesta da SigV4: in chiaro solo {@code A-Z a-z 0-9 - _ . ~}, esadecimale maiuscolo. */
	static String uriEncode(String value) {
		byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
		StringBuilder sb = new StringBuilder(bytes.length * 2);
		for (byte b : bytes) {
			int c = b & 0xFF;
			if (UNRESERVED.indexOf(c) >= 0) {
				sb.append((char) c);
			} else {
				sb.append('%').append(HEX_UPPER[c >> 4]).append(HEX_UPPER[c & 0x0F]);
			}
		}
		return sb.toString();
	}

	/** Spazi iniziali e finali rimossi, spazi interni consecutivi ridotti a uno (regola SigV4 sui valori). */
	private static String collapseSpaces(String value) {
		return value.trim().replaceAll("\\s+", " ");
	}


	/* === Primitive crittografiche === */

	/**
	 * Deriva la chiave di firma valida per giorno, regione e servizio: quattro HMAC-SHA256 in catena a
	 * partire da {@code "AWS4" + secret}.
	 */
	public static byte[] deriveSigningKey(String secretAccessKey, String dateStamp, String region, String service) throws GeneralSecurityException {
		byte[] kSecret = (SECRET_PREFIX + secretAccessKey).getBytes(StandardCharsets.UTF_8);
		byte[] kDate = hmacSha256(kSecret, dateStamp.getBytes(StandardCharsets.UTF_8));
		byte[] kRegion = hmacSha256(kDate, region.getBytes(StandardCharsets.UTF_8));
		byte[] kService = hmacSha256(kRegion, service.getBytes(StandardCharsets.UTF_8));
		return hmacSha256(kService, REQUEST_TYPE_TERMINATOR.getBytes(StandardCharsets.UTF_8));
	}

	public static byte[] hmacSha256(byte[] key, byte[] data) throws GeneralSecurityException {
		Mac mac = Mac.getInstance(HMAC_ALG);
		mac.init(new SecretKeySpec(key, HMAC_ALG));
		return mac.doFinal(data);
	}

	/** SHA-256 in esadecimale minuscolo. */
	public static String sha256Hex(byte[] data) throws UtilsException {
		return DigestUtils.getDigestValue(data, SHA256_ALG, DigestEncoding.HEX);
	}

	/** SHA-256 in esadecimale minuscolo calcolato leggendo lo stream a blocchi; lo stream viene chiuso. */
	public static String sha256HexFromStream(InputStream data) throws UtilsException {
		try (InputStream is = data) {
			MessageDigest md = MessageDigestFactory.getMessageDigest(SHA256_ALG);
			byte[] buf = new byte[8192];
			int n;
			while ((n = is.read(buf)) != -1) {
				md.update(buf, 0, n);
			}
			return HexBinaryUtilities.encodeAsString(md.digest());
		} catch (GeneralSecurityException | IOException e) {
			throw new UtilsException("SHA-256 computation on stream failed: " + e.getMessage(), e);
		}
	}


	/* === Date === */

	/** Istante corrente secondo {@link DateManager}. */
	private static Instant now() {
		return Instant.ofEpochMilli(DateManager.getTimeMillis());
	}

	/** Istante nel formato di {@code X-Amz-Date} (es. {@code 20261207T103000Z}). */
	public static String formatAmzDate(Instant instant) {
		return AMZ_DATE_TIME_FORMATTER.format(instant);
	}

	/** Data del credential scope (es. {@code 20261207}). */
	public static String formatDate(Instant instant) {
		return AMZ_DATE_FORMATTER.format(instant);
	}

	/** Lettura di un valore nel formato di {@code X-Amz-Date}. */
	public static Instant parseAmzDate(String value) throws UtilsException {
		try {
			return Instant.from(AMZ_DATE_TIME_FORMATTER.parse(value));
		} catch (DateTimeParseException e) {
			throw new UtilsException("Invalid X-Amz-Date '" + value + "'", e);
		}
	}

}
