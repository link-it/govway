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
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.slf4j.Logger;

/**
 * Credenziali dell'instance profile dell'EC2 lette da IMDSv2:
 * <ol>
 *   <li>{@code PUT /latest/api/token} con {@code X-aws-ec2-metadata-token-ttl-seconds}: token di sessione;</li>
 *   <li>{@code GET /latest/meta-data/iam/security-credentials/}: nome del ruolo (se non configurato);</li>
 *   <li>{@code GET /latest/meta-data/iam/security-credentials/<ruolo>}: credenziali temporanee.</li>
 * </ol>
 * Solo IMDSv2: se il token non si ottiene la richiesta fallisce, senza ripiego su IMDSv1. Il token di
 * sessione è riusato fino a un minuto prima della sua scadenza e rinnovato se IMDS risponde 401.
 * Le credenziali non sono tenute in cache qui: vedi {@link AWSCachingCredentialsProvider}.
 * <p>
 * Endpoint: proprietà di configurazione, altrimenti variabile {@code AWS_EC2_METADATA_SERVICE_ENDPOINT},
 * altrimenti {@code http://169.254.169.254}. Un errore di connessione di solito indica un firewall locale
 * che non consente IMDS all'utente del processo, oppure l'hop limit dei metadati in un container.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSInstanceProfileCredentialsProvider implements IAWSCredentialsProvider {

	private static final long TOKEN_RENEW_MARGIN_MS = 60000L;
	private static final String SOURCE = AWSCredentialsSource.INSTANCE_PROFILE.getValue();

	private final String endpoint;
	private final String role;
	private final int tokenTtlSeconds;
	private final int connectTimeoutMs;
	private final int readTimeoutMs;
	private final Logger log;
	private final LongSupplier clock;
	private final boolean retry;

	private final ReentrantLock tokenLock = new ReentrantLock();
	private String token;
	private long tokenExpiresAtMs;

	public AWSInstanceProfileCredentialsProvider() {
		this(null, null, null, null);
	}

	/**
	 * @param config      configurazione: si usano i campi {@code instanceProfile*} (endpoint, ruolo, durata del
	 *                    token, timeout); null: tutti i default
	 * @param log         logger (facoltativo)
	 * @param environment lettura delle variabili d'ambiente (null: System.getenv)
	 * @param clock       orologio in millisecondi (null: {@link DateManager#getTimeMillis()})
	 */
	public AWSInstanceProfileCredentialsProvider(AWSCredentialsConfig config, Logger log, UnaryOperator<String> environment, LongSupplier clock) {
		AWSCredentialsConfig c = config == null ? new AWSCredentialsConfig() : config;
		UnaryOperator<String> env = environment == null ? System::getenv : environment;
		this.endpoint = resolveEndpoint(c.getInstanceProfileEndpoint(), env);
		this.role = isBlank(c.getInstanceProfileRole()) ? null : c.getInstanceProfileRole().trim();
		this.tokenTtlSeconds = checkTokenTtl(c.getInstanceProfileTokenTtlSeconds());
		this.connectTimeoutMs = positiveOrDefault(c.getInstanceProfileConnectTimeoutMs(), AWSCostanti.IMDS_CONNECT_TIMEOUT_MS_DEFAULT);
		this.readTimeoutMs = positiveOrDefault(c.getInstanceProfileReadTimeoutMs(), AWSCostanti.IMDS_READ_TIMEOUT_MS_DEFAULT);
		this.log = log;
		this.clock = clock == null ? DateManager::getTimeMillis : clock;
		this.retry = c.isRetry();
	}

	/** Endpoint da configurazione, altrimenti dalla variabile d'ambiente, altrimenti il default; senza '/' finale. */
	private static String resolveEndpoint(String configured, UnaryOperator<String> env) {
		String ep = isBlank(configured) ? env.apply(AWSCostanti.ENV_EC2_METADATA_SERVICE_ENDPOINT) : configured;
		ep = isBlank(ep) ? AWSCostanti.IMDS_DEFAULT_ENDPOINT : ep.trim();
		while (ep.endsWith("/")) {
			ep = ep.substring(0, ep.length() - 1);
		}
		if (!ep.startsWith("http://") && !ep.startsWith("https://")) {
			throw new IllegalArgumentException("Invalid IMDS endpoint '" + ep + "': http or https expected");
		}
		return ep;
	}

	private static int checkTokenTtl(int tokenTtlSeconds) {
		if (tokenTtlSeconds < 1 || tokenTtlSeconds > AWSCostanti.IMDS_TOKEN_TTL_SECONDS_DEFAULT) {
			throw new IllegalArgumentException("Invalid IMDS token TTL " + tokenTtlSeconds + ": range 1-" + AWSCostanti.IMDS_TOKEN_TTL_SECONDS_DEFAULT);
		}
		return tokenTtlSeconds;
	}

	private static int positiveOrDefault(int value, int defaultValue) {
		return value > 0 ? value : defaultValue;
	}

	private static boolean isBlank(String s) {
		return s == null || s.isBlank();
	}

	public String getEndpoint() {
		return this.endpoint;
	}

	@Override
	public String getDescription() {
		return "EC2 instance profile (IMDSv2 " + this.endpoint + (this.role == null ? "" : ", role " + this.role) + ")";
	}

	@Override
	public AWSCredentials getCredentials() throws UtilsException {
		AWSCredentials c = readCredentialsIfTokenAccepted(false);
		if (c == null) {
			// token scaduto o revocato lato IMDS: ne chiedo uno nuovo e riprovo una volta
			c = readCredentialsIfTokenAccepted(true);
			if (c == null) {
				throw new UtilsException("IMDSv2 rejected a fresh session token (HTTP 401) on " + this.endpoint);
			}
		}
		return c;
	}

	/** Credenziali lette da IMDS, oppure null se IMDS ha rifiutato il token di sessione (HTTP 401). */
	private AWSCredentials readCredentialsIfTokenAccepted(boolean forceNewToken) throws UtilsException {
		try {
			return readCredentials(forceNewToken);
		} catch (TokenRejectedException e) {
			return null;
		}
	}

	private AWSCredentials readCredentials(boolean forceNewToken) throws UtilsException, TokenRejectedException {
		String sessionToken = getToken(forceNewToken);
		String roleName = this.role == null ? readRoleName(sessionToken) : this.role;
		HttpResponse r = get(AWSCostanti.IMDS_PATH_SECURITY_CREDENTIALS + roleName, sessionToken);
		if (r.getResultHTTPOperation() == 404) {
			throw new UtilsException("IAM role '" + roleName + "' not found in instance metadata (" + this.endpoint + ")");
		}
		if (!AWSMetadataHttpClient.isOk(r)) {
			throw new UtilsException("IMDSv2 credentials request failed: HTTP " + r.getResultHTTPOperation());
		}
		AWSCredentials c = AWSCredentialsJsonParser.parse(AWSMetadataHttpClient.getBody(r), SOURCE);
		if (this.log != null && this.log.isDebugEnabled()) {
			this.log.debug("AWS credentials read from IMDSv2 (role {}): {}", roleName, c);
		}
		return c;
	}

	private String readRoleName(String sessionToken) throws UtilsException, TokenRejectedException {
		HttpResponse r = get(AWSCostanti.IMDS_PATH_SECURITY_CREDENTIALS, sessionToken);
		if (r.getResultHTTPOperation() == 404) {
			throw new UtilsException("No IAM role associated with the EC2 instance (" + this.endpoint + ")");
		}
		if (!AWSMetadataHttpClient.isOk(r)) {
			throw new UtilsException("IMDSv2 role name request failed: HTTP " + r.getResultHTTPOperation());
		}
		String body = AWSMetadataHttpClient.getBody(r).trim();
		int nl = body.indexOf('\n');
		String name = (nl >= 0 ? body.substring(0, nl) : body).trim();
		if (name.isEmpty() || name.contains("/")) {
			throw new UtilsException("Invalid IAM role name returned by IMDSv2: '" + name + "'");
		}
		return name;
	}

	private HttpResponse get(String path, String sessionToken) throws UtilsException, TokenRejectedException {
		Map<String, String> h = new HashMap<>();
		h.put(AWSCostanti.IMDS_HEADER_TOKEN, sessionToken);
		HttpResponse r = invoke("GET", path, h);
		if (r.getResultHTTPOperation() == 401) {
			invalidateToken();
			throw new TokenRejectedException();
		}
		return r;
	}

	private String getToken(boolean forceNew) throws UtilsException {
		this.tokenLock.lock();
		try {
			long now = this.clock.getAsLong();
			if (!forceNew && this.token != null && now < this.tokenExpiresAtMs - TOKEN_RENEW_MARGIN_MS) {
				return this.token;
			}
			Map<String, String> h = new HashMap<>();
			h.put(AWSCostanti.IMDS_HEADER_TOKEN_TTL, String.valueOf(this.tokenTtlSeconds));
			HttpResponse r = invoke("PUT", AWSCostanti.IMDS_PATH_TOKEN, h);
			String body = AWSMetadataHttpClient.getBody(r).trim();
			if (!AWSMetadataHttpClient.isOk(r) || body.isEmpty()) {
				int status = r.getResultHTTPOperation();
				throw new UtilsException("IMDSv2 session token request failed: HTTP " + status +
						(status == 403 ? " (IMDS disabled for the instance?)" : ""));
			}
			this.token = body;
			this.tokenExpiresAtMs = now + this.tokenTtlSeconds * 1000L;
			return this.token;
		} finally {
			this.tokenLock.unlock();
		}
	}

	private void invalidateToken() {
		this.tokenLock.lock();
		try {
			this.token = null;
			this.tokenExpiresAtMs = 0;
		} finally {
			this.tokenLock.unlock();
		}
	}

	/** Chiamata al servizio dei metadati; un errore di comunicazione diventa "servizio non raggiungibile". */
	private HttpResponse invoke(String method, String path, Map<String, String> headers) throws UtilsException {
		try {
			return AWSMetadataHttpClient.invoke(method, this.endpoint + path, headers, this.connectTimeoutMs, this.readTimeoutMs, this.retry, this.log);
		} catch (IOException e) {
			throw unreachable(e);
		}
	}

	private UtilsException unreachable(IOException e) {
		return new UtilsException("IMDS endpoint " + this.endpoint + " unreachable (local firewall on 169.254.169.254, " +
				"metadata hop limit or not running on EC2?): " + e.getMessage(), e);
	}

	/** Segnala un 401 di IMDS: il token di sessione va rinnovato. */
	private static class TokenRejectedException extends Exception {
		private static final long serialVersionUID = 1L;
	}

}
