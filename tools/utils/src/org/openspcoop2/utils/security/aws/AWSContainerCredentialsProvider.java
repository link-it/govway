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

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.slf4j.Logger;
import org.openspcoop2.utils.resources.FileSystemUtilities;
import java.io.File;
import java.io.FileNotFoundException;

/**
 * Credenziali dei container, lette dall'endpoint indicato dalle variabili d'ambiente impostate da ECS
 * ed EKS Pod Identity:
 * <ul>
 *   <li>{@code AWS_CONTAINER_CREDENTIALS_RELATIVE_URI}: path su {@code http://169.254.170.2} (ECS);</li>
 *   <li>{@code AWS_CONTAINER_CREDENTIALS_FULL_URI}: URL completa (EKS Pod Identity), con token in
 *       {@code AWS_CONTAINER_AUTHORIZATION_TOKEN_FILE} (riletto a ogni richiesta, perché ruota) o in
 *       {@code AWS_CONTAINER_AUTHORIZATION_TOKEN}, inviato nell'header {@code Authorization}.</li>
 * </ul>
 * Come negli SDK AWS, un'URL completa in http è accettata solo verso loopback o gli indirizzi
 * link-local di ECS/EKS, per non inviare il token a un host qualsiasi.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSContainerCredentialsProvider implements IAWSCredentialsProvider {

	private static final String SOURCE = AWSCredentialsSource.CONTAINER.getValue();
	private static final String HEADER_AUTHORIZATION = "Authorization";

	private final UnaryOperator<String> environment;
	private final int connectTimeoutMs;
	private final int readTimeoutMs;
	private final Logger log;
	private boolean retry = true;

	public AWSContainerCredentialsProvider() {
		this(null, AWSCostanti.CONTAINER_CONNECT_TIMEOUT_MS_DEFAULT, AWSCostanti.CONTAINER_READ_TIMEOUT_MS_DEFAULT, null);
	}

	public AWSContainerCredentialsProvider(UnaryOperator<String> environment, int connectTimeoutMs, int readTimeoutMs, Logger log) {
		this.environment = environment == null ? System::getenv : environment;
		this.connectTimeoutMs = connectTimeoutMs > 0 ? connectTimeoutMs : AWSCostanti.CONTAINER_CONNECT_TIMEOUT_MS_DEFAULT;
		this.readTimeoutMs = readTimeoutMs > 0 ? readTimeoutMs : AWSCostanti.CONTAINER_READ_TIMEOUT_MS_DEFAULT;
		this.log = log;
	}

	/** Singolo nuovo tentativo sugli errori transitori dell'endpoint (default: true). */
	public void setRetry(boolean retry) {
		this.retry = retry;
	}

	/** Vero se è valorizzata una delle due variabili che indicano l'endpoint. */
	public boolean isAvailable() {
		return !isEmpty(this.environment.apply(AWSCostanti.ENV_CONTAINER_CREDENTIALS_RELATIVE_URI))
				|| !isEmpty(this.environment.apply(AWSCostanti.ENV_CONTAINER_CREDENTIALS_FULL_URI));
	}

	@Override
	public String getDescription() {
		return "container credentials endpoint";
	}

	@Override
	public AWSCredentials getCredentials() throws UtilsException {
		String url = resolveUrl();
		Map<String, String> headers = new HashMap<>();
		String authToken = readAuthorizationToken();
		if (authToken != null) {
			headers.put(HEADER_AUTHORIZATION, authToken);
		}
		HttpResponse r;
		try {
			r = AWSMetadataHttpClient.invoke("GET", url, headers, this.connectTimeoutMs, this.readTimeoutMs, this.retry, this.log);
		} catch (IOException e) {
			throw new UtilsException("Container credentials endpoint " + url + " unreachable: " + e.getMessage(), e);
		}
		if (!AWSMetadataHttpClient.isOk(r)) {
			throw new UtilsException("Container credentials request to " + url + " failed: HTTP " + r.getResultHTTPOperation());
		}
		AWSCredentials c = AWSCredentialsJsonParser.parse(AWSMetadataHttpClient.getBody(r), SOURCE);
		if (this.log != null && this.log.isDebugEnabled()) {
			this.log.debug("AWS credentials read from container endpoint: {}", c);
		}
		return c;
	}

	String resolveUrl() throws UtilsException {
		String relative = this.environment.apply(AWSCostanti.ENV_CONTAINER_CREDENTIALS_RELATIVE_URI);
		if (!isEmpty(relative)) {
			String rel = relative.trim();
			return AWSCostanti.CONTAINER_ECS_ENDPOINT + (rel.startsWith("/") ? rel : "/" + rel);
		}
		String full = this.environment.apply(AWSCostanti.ENV_CONTAINER_CREDENTIALS_FULL_URI);
		if (isEmpty(full)) {
			throw new UtilsException("Container credentials not configured: neither " +
					AWSCostanti.ENV_CONTAINER_CREDENTIALS_RELATIVE_URI + " nor " + AWSCostanti.ENV_CONTAINER_CREDENTIALS_FULL_URI + " is set");
		}
		String f = full.trim();
		URI uri;
		try {
			uri = new URI(f);
		} catch (Exception e) {
			throw new UtilsException("Invalid " + AWSCostanti.ENV_CONTAINER_CREDENTIALS_FULL_URI + " '" + f + "'", e);
		}
		String scheme = uri.getScheme();
		if ("https".equalsIgnoreCase(scheme)) {
			return f;
		}
		if (!"http".equalsIgnoreCase(scheme) || !isAllowedHttpHost(uri.getHost())) {
			throw new UtilsException(AWSCostanti.ENV_CONTAINER_CREDENTIALS_FULL_URI + " '" + f +
					"' not allowed: http is accepted only towards loopback or the ECS/EKS link-local addresses");
		}
		return f;
	}

	private static boolean isAllowedHttpHost(String host) {
		if (host == null) {
			return false;
		}
		if (AWSCostanti.CONTAINER_ECS_HOST.equals(host) || AWSCostanti.CONTAINER_EKS_HOST_IPV4.equals(host)
				|| AWSCostanti.CONTAINER_EKS_HOST_IPV6.equalsIgnoreCase(host)) {
			return true;
		}
		try {
			for (InetAddress a : InetAddress.getAllByName(host)) {
				if (!a.isLoopbackAddress()) {
					return false;
				}
			}
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	private String readAuthorizationToken() throws UtilsException {
		String file = this.environment.apply(AWSCostanti.ENV_CONTAINER_AUTHORIZATION_TOKEN_FILE);
		String token;
		if (isEmpty(file)) {
			token = this.environment.apply(AWSCostanti.ENV_CONTAINER_AUTHORIZATION_TOKEN);
		} else {
			try {
				token = FileSystemUtilities.readFile(new File(file.trim()), StandardCharsets.UTF_8).trim();
			} catch (FileNotFoundException e) {
				throw new UtilsException("Unable to read container authorization token file '" + file.trim() + "': " + e.getMessage(), e);
			}
		}
		if (isEmpty(token)) {
			return null;
		}
		token = token.trim();
		if (token.indexOf('\r') >= 0 || token.indexOf('\n') >= 0) {
			throw new UtilsException("Invalid container authorization token: line breaks not allowed");
		}
		return token;
	}

	private static boolean isEmpty(String s) {
		return s == null || s.isBlank();
	}

}
