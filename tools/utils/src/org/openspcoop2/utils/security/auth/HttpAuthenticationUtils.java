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
package org.openspcoop2.utils.security.auth;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;

/**
 * Utility dell'autenticazione delle richieste HTTP.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class HttpAuthenticationUtils {

	/** Caratteri ammessi nel nome di un header (token RFC 9110). */
	private static final String HEADER_NAME_CHARS = "!#$%&'*+-.^_`|~0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

	private HttpAuthenticationUtils() {
		// utility class
	}

	/**
	 * Autentica una {@link HttpRequest} di utils al momento dell'invio: gli header restituiti dall'autenticatore
	 * sostituiscono quelli con lo stesso nome (un secondo invio non li duplica).
	 */
	public static void apply(IHttpRequestAuthenticator authenticator, HttpRequest request) throws UtilsException {
		if (authenticator == null || request == null) {
			throw new UtilsException("Authenticator or request undefined");
		}
		if (request.getUrl() == null) {
			throw new UtilsException("Request URL undefined");
		}
		URI uri;
		try {
			uri = URI.create(request.getUrl());
		} catch (IllegalArgumentException e) {
			throw new UtilsException("Invalid request URL '" + request.getUrl() + "': " + e.getMessage(), e);
		}
		String method = request.getMethod() == null ? null : request.getMethod().name();
		byte[] content = request.getContent();
		HttpAuthenticationRequest authRequest = new HttpAuthenticationRequest(method, uri, sentHeaders(request),
				authenticator.requiresBody() ? new ByteArrayInputStream(content == null ? new byte[0] : content) : null);
		for (Map.Entry<String, String> h : authenticator.buildHeaders(authRequest).entrySet()) {
			request.removeHeader(h.getKey());
			request.addHeader(h.getKey(), h.getValue());
		}
	}

	/**
	 * Header che verranno inviati: quelli della richiesta (valori multipli separati da virgola) e il Content-Type,
	 * che il client prende dalla richiesta se impostato, altrimenti dall'header.
	 */
	private static Map<String, String> sentHeaders(HttpRequest request) {
		Map<String, String> headers = new LinkedHashMap<>();
		Map<String, List<String>> values = request.getHeadersValues();
		if (values != null) {
			values.forEach((name, list) -> {
				if (list != null && !list.isEmpty()) {
					headers.put(name, String.join(",", list));
				}
			});
		}
		if (request.getContentType() != null) {
			headers.keySet().removeIf(HttpConstants.CONTENT_TYPE::equalsIgnoreCase);
			headers.put(HttpConstants.CONTENT_TYPE, request.getContentType());
		}
		return headers;
	}

	/** Verifica il nome di un header (token RFC 9110). */
	public static String checkHeaderName(String name) throws UtilsException {
		if (name == null || name.isBlank()) {
			throw new UtilsException("Header name undefined");
		}
		String n = name.trim();
		for (int i = 0; i < n.length(); i++) {
			if (HEADER_NAME_CHARS.indexOf(n.charAt(i)) < 0) {
				throw new UtilsException("Invalid header name '" + n + "'");
			}
		}
		return n;
	}

	/** Verifica un valore di header non vuoto: niente caratteri di controllo (evita l'iniezione di header). */
	public static String checkHeaderValue(String label, String value) throws UtilsException {
		if (value == null || value.isBlank()) {
			throw new UtilsException(label + ": empty value");
		}
		return checkHeaderValuePart(label, value);
	}

	/** Come {@link #checkHeaderValue(String, String)}, ammettendo il valore vuoto (es. un prefisso). */
	public static String checkHeaderValuePart(String label, String value) throws UtilsException {
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if ((c < 0x20 && c != '\t') || c == 0x7f) {
				throw new UtilsException(label + ": control characters not allowed");
			}
		}
		return value;
	}

}
