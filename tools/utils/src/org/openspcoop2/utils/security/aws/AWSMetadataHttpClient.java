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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.openspcoop2.utils.transport.http.HttpResponse;
import org.slf4j.Logger;

/**
 * Client HTTP minimale per i servizi di metadati locali (IMDS, endpoint delle credenziali dei container).
 * <p>
 * Non usa {@code HttpUtilities} perché questi servizi vanno raggiunti sempre in modo diretto: la
 * connessione è aperta con {@link Proxy#NO_PROXY} (ignora {@code http.proxyHost}) e senza redirect, e la
 * risposta è limitata a {@value #MAX_RESPONSE_BYTES} byte.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
final class AWSMetadataHttpClient {

	static final int MAX_RESPONSE_BYTES = 65536;

	private AWSMetadataHttpClient() {
		// utility class
	}

	/** Vero se lo stato HTTP è 2xx. */
	static boolean isOk(HttpResponse response) {
		int status = response.getResultHTTPOperation();
		return status >= 200 && status < 300;
	}

	/** Corpo della risposta come testo UTF-8 (stringa vuota se assente). */
	static String getBody(HttpResponse response) {
		byte[] content = response.getContent();
		return content == null ? "" : new String(content, StandardCharsets.UTF_8);
	}

	/**
	 * Invoca l'URL indicata.
	 * @return risposta con stato HTTP e corpo (letto anche per gli stati di errore)
	 */
	static HttpResponse invoke(String method, String url, Map<String, String> headers, int connectTimeoutMs, int readTimeoutMs) throws IOException {
		return invoke(method, url, headers, connectTimeoutMs, readTimeoutMs, true, null);
	}

	/**
	 * Come {@link #invoke(String, String, Map, int, int)}; con {@code retry} false nessun nuovo tentativo.
	 *
	 * @param log logger su cui segnalare il nuovo tentativo (può essere null)
	 */
	static HttpResponse invoke(String method, String url, Map<String, String> headers, int connectTimeoutMs, int readTimeoutMs,
			boolean retry, Logger log) throws IOException {
		if (!retry) {
			return invokeOnce(method, url, headers, connectTimeoutMs, readTimeoutMs);
		}
		// un errore transitorio del servizio (5xx) o della comunicazione dopo la connessione provoca un singolo nuovo
		// tentativo (le letture dei metadati e la richiesta del token non hanno effetti collaterali). Un servizio non
		// raggiungibile (connessione rifiutata o scaduta: macchina non EC2, firewall) non viene ripetuto, così da non
		// rallentare la catena di default.
		HttpResponse r;
		try {
			r = invokeOnce(method, url, headers, connectTimeoutMs, readTimeoutMs);
		} catch (IOException e) {
			if (isConnectFailure(e) || !waitBeforeRetry(log, method, url, AWSRetryPolicy.Reason.NETWORK, e.getMessage())) {
				throw e;
			}
			return invokeOnce(method, url, headers, connectTimeoutMs, readTimeoutMs);
		}
		AWSRetryPolicy.Reason reason = r.getResultHTTPOperation() >= 500 ? AWSRetryPolicy.Reason.TRANSIENT
				: AWSRetryPolicy.getRetryReason(r.getResultHTTPOperation(), r.getContent());
		if (reason == null || !waitBeforeRetry(log, method, url, reason, "HTTP " + r.getResultHTTPOperation())) {
			return r;
		}
		return invokeOnce(method, url, headers, connectTimeoutMs, readTimeoutMs);
	}

	/** Segnala il nuovo tentativo e attende; false se il thread è stato interrotto. */
	private static boolean waitBeforeRetry(Logger log, String method, String url, AWSRetryPolicy.Reason reason, String detail) {
		long wait = AWSRetryPolicy.getWaitMillis(reason, AWSRetryPolicy.DEFAULT_WAIT_MS, AWSRetryPolicy.DEFAULT_THROTTLING_WAIT_MS);
		if (log != null) {
			// l'URL dei metadati non contiene segreti (il token di sessione IMDS e quello del container viaggiano negli header)
			log.warn("AWS metadata {} {}: transient error ({}, {}), retry in {} ms", method, url, reason, detail, wait);
		}
		return AWSRetryPolicy.sleep(wait);
	}

	private static boolean isConnectFailure(IOException e) {
		return e instanceof java.net.ConnectException || e instanceof java.net.NoRouteToHostException ||
				e instanceof java.net.UnknownHostException ||
				(e instanceof java.net.SocketTimeoutException && e.getMessage() != null && e.getMessage().toLowerCase(java.util.Locale.ROOT).contains("connect"));
	}

	private static HttpResponse invokeOnce(String method, String url, Map<String, String> headers, int connectTimeoutMs, int readTimeoutMs) throws IOException {
		// lo schema http/https, verificato da toHttpUri, garantisce una HttpURLConnection
		HttpURLConnection conn = (HttpURLConnection) toHttpUri(url).toURL().openConnection(Proxy.NO_PROXY);
		try {
			configure(conn, method, headers, connectTimeoutMs, readTimeoutMs);
			if ("PUT".equals(method) || "POST".equals(method)) {
				conn.setDoOutput(true);
				conn.setFixedLengthStreamingMode(0);
				conn.getOutputStream().close();
			}
			return readResponse(conn);
		} finally {
			conn.disconnect();
		}
	}

	private static URI toHttpUri(String url) throws IOException {
		URI uri;
		try {
			uri = URI.create(url);
		} catch (IllegalArgumentException e) {
			throw new IOException("Invalid URL '" + url + "': " + e.getMessage(), e);
		}
		String scheme = uri.getScheme();
		if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
			throw new IOException("Unsupported URL scheme: " + url);
		}
		return uri;
	}

	private static void configure(HttpURLConnection conn, String method, Map<String, String> headers, int connectTimeoutMs, int readTimeoutMs) throws IOException {
		conn.setInstanceFollowRedirects(false);
		conn.setUseCaches(false);
		conn.setConnectTimeout(connectTimeoutMs);
		conn.setReadTimeout(readTimeoutMs);
		conn.setRequestMethod(method);
		if (headers != null) {
			headers.forEach(conn::setRequestProperty);
		}
	}

	private static HttpResponse readResponse(HttpURLConnection conn) throws IOException {
		int status = conn.getResponseCode();
		InputStream is = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
		HttpResponse response = new HttpResponse();
		response.setResultHTTPOperation(status);
		response.setContent(is == null ? new byte[0] : readLimited(is));
		return response;
	}

	private static byte[] readLimited(InputStream is) throws IOException {
		try (InputStream in = is) {
			ByteArrayOutputStream bout = new ByteArrayOutputStream();
			byte[] buf = new byte[4096];
			int n;
			while ((n = in.read(buf)) != -1) {
				if (bout.size() + n > MAX_RESPONSE_BYTES) {
					throw new IOException("Response exceeds " + MAX_RESPONSE_BYTES + " bytes");
				}
				bout.write(buf, 0, n);
			}
			return bout.toByteArray();
		}
	}

}
