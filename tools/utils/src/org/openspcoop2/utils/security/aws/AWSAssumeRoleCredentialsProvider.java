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

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;
import org.openspcoop2.utils.xml.XMLUtils;
import org.slf4j.Logger;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Credenziali temporanee ottenute con {@code sts:AssumeRole}, firmando la chiamata a STS con le
 * credenziali di una sorgente qualsiasi (statiche, variabili d'ambiente, instance profile, container).
 * <p>
 * La richiesta è una {@code POST} form verso l'endpoint regionale di STS (default
 * {@code https://sts.<regione>.amazonaws.com/}) inviata con {@link HttpUtilities}: proxy, truststore e
 * altre opzioni si impostano con il configuratore passato al costruttore. Nessuna cache: vedi
 * {@link AWSCachingCredentialsProvider}.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSAssumeRoleCredentialsProvider implements IAWSCredentialsProvider {

	private static final String CONTENT_TYPE_FORM = "application/x-www-form-urlencoded; charset=utf-8";
	private static final String SOURCE_PREFIX = "assumeRole";

	private static final String XML_NS_STS = "https://sts.amazonaws.com/doc/" + AWSCostanti.STS_API_VERSION + "/";
	private static final String XML_CREDENTIALS = "Credentials";
	private static final String XML_ACCESS_KEY_ID = "AccessKeyId";
	private static final String XML_SECRET_ACCESS_KEY = "SecretAccessKey";
	private static final String XML_SESSION_TOKEN = "SessionToken";
	private static final String XML_EXPIRATION = "Expiration";
	private static final String XML_ERROR = "Error";
	private static final String XML_ERROR_CODE = "Code";
	private static final String XML_ERROR_MESSAGE = "Message";

	private final IAWSCredentialsProvider sourceProvider;
	private final String roleArn;
	private final String sessionName;
	private final int durationSeconds;
	private final String externalId;
	private final URI stsEndpoint;
	private final AWSSignatureV4 signer;
	private final int connectTimeoutMs;
	private final int readTimeoutMs;
	private final Consumer<HttpRequest> httpRequestConfigurer;
	private final Logger log;
	private final boolean retry;

	/**
	 * @param sourceProvider        credenziali con cui firmare la chiamata a STS
	 * @param config                configurazione: si usano i campi {@code assumeRole*} (ARN obbligatorio; sessione,
	 *                              durata, external id, regione ed endpoint di STS, timeout facoltativi)
	 * @param defaultRegion         regione di STS se la configurazione non ne indica una
	 * @param httpRequestConfigurer configurazione aggiuntiva della richiesta HTTP: proxy, TLS (facoltativo)
	 * @param log                   logger (facoltativo)
	 */
	public AWSAssumeRoleCredentialsProvider(IAWSCredentialsProvider sourceProvider, AWSCredentialsConfig config, String defaultRegion,
			Consumer<HttpRequest> httpRequestConfigurer, Logger log) {
		if (sourceProvider == null) {
			throw new IllegalArgumentException("AssumeRole: source credentials provider undefined");
		}
		if (config == null) {
			throw new IllegalArgumentException("AssumeRole: configuration undefined");
		}
		String region = resolveRegion(config.getAssumeRoleRegion(), defaultRegion);
		this.sourceProvider = sourceProvider;
		this.roleArn = checkRoleArn(config.getAssumeRoleArn());
		this.durationSeconds = checkDuration(config.getAssumeRoleDurationSeconds());
		this.stsEndpoint = resolveStsEndpoint(config.getAssumeRoleStsEndpoint(), region);
		this.sessionName = isBlank(config.getAssumeRoleSessionName()) ? AWSCostanti.STS_ASSUME_ROLE_SESSION_NAME_DEFAULT : config.getAssumeRoleSessionName().trim();
		this.externalId = isBlank(config.getAssumeRoleExternalId()) ? null : config.getAssumeRoleExternalId().trim();
		this.connectTimeoutMs = positiveOrDefault(config.getAssumeRoleConnectTimeoutMs(), AWSCostanti.STS_CONNECT_TIMEOUT_MS_DEFAULT);
		this.readTimeoutMs = positiveOrDefault(config.getAssumeRoleReadTimeoutMs(), AWSCostanti.STS_READ_TIMEOUT_MS_DEFAULT);
		this.signer = new AWSSignatureV4(sourceProvider, region, AWSCostanti.STS_SERVICE);
		this.signer.setAddContentSha256Header(false);
		this.httpRequestConfigurer = httpRequestConfigurer;
		this.log = log;
		this.retry = config.isRetry();
	}

	private static String resolveRegion(String configured, String defaultRegion) {
		String r = isBlank(configured) ? defaultRegion : configured;
		if (isBlank(r)) {
			throw new IllegalArgumentException("AssumeRole: region undefined");
		}
		return r.trim();
	}

	private static String checkRoleArn(String roleArn) {
		if (roleArn == null || !roleArn.trim().startsWith(AWSCostanti.IAM_ARN_PREFIX)) {
			throw new IllegalArgumentException("AssumeRole: role ARN must start with '" + AWSCostanti.IAM_ARN_PREFIX + "'");
		}
		return roleArn.trim();
	}

	private static int checkDuration(int durationSeconds) {
		int duration = positiveOrDefault(durationSeconds, AWSCostanti.STS_ASSUME_ROLE_DURATION_DEFAULT_SECONDS);
		if (duration < AWSCostanti.STS_ASSUME_ROLE_DURATION_MIN_SECONDS || duration > AWSCostanti.STS_ASSUME_ROLE_DURATION_MAX_SECONDS) {
			throw new IllegalArgumentException("AssumeRole: duration " + duration + " out of range " +
					AWSCostanti.STS_ASSUME_ROLE_DURATION_MIN_SECONDS + "-" + AWSCostanti.STS_ASSUME_ROLE_DURATION_MAX_SECONDS);
		}
		return duration;
	}

	private static URI resolveStsEndpoint(String configured, String region) {
		String ep = isBlank(configured) ? "https://sts." + region + ".amazonaws.com/" : configured.trim();
		try {
			return new URI(ep);
		} catch (Exception e) {
			throw new IllegalArgumentException("AssumeRole: invalid STS endpoint '" + ep + "'", e);
		}
	}

	private static int positiveOrDefault(int value, int defaultValue) {
		return value > 0 ? value : defaultValue;
	}

	private static boolean isBlank(String s) {
		return s == null || s.isBlank();
	}

	@Override
	public String getDescription() {
		return "AssumeRole " + this.roleArn + " via " + this.stsEndpoint + " (source: " + this.sourceProvider.getDescription() + ")";
	}

	/** Corpo form della richiesta AssumeRole (codifica RFC 3986, come AWS CLI). */
	public String buildFormBody() {
		Map<String, String> p = new LinkedHashMap<>();
		p.put("Action", "AssumeRole");
		p.put("Version", AWSCostanti.STS_API_VERSION);
		p.put("RoleArn", this.roleArn);
		p.put("RoleSessionName", this.sessionName);
		p.put("DurationSeconds", String.valueOf(this.durationSeconds));
		if (this.externalId != null) {
			p.put("ExternalId", this.externalId);
		}
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, String> e : p.entrySet()) {
			if (!sb.isEmpty()) {
				sb.append('&');
			}
			sb.append(AWSSignatureV4.uriEncode(e.getKey())).append('=').append(AWSSignatureV4.uriEncode(e.getValue()));
		}
		return sb.toString();
	}

	@Override
	public AWSCredentials getCredentials() throws UtilsException {
		byte[] body = buildFormBody().getBytes(StandardCharsets.UTF_8);
		HttpResponse res = invokeWithRetry(body);
		int status = res.getResultHTTPOperation();
		byte[] content = res.getContent() == null ? new byte[0] : res.getContent();
		if (status < 200 || status >= 300) {
			throw buildError(status, content);
		}
		AWSCredentials c = parseResponse(content, SOURCE_PREFIX + " " + this.roleArn);
		if (this.log != null && this.log.isDebugEnabled()) {
			this.log.debug("AWS credentials obtained with AssumeRole {}: {}", this.roleArn, c);
		}
		return c;
	}

	/**
	 * Invia la richiesta AssumeRole; un errore transitorio (vedi {@link AWSRetryPolicy}) provoca un singolo nuovo
	 * tentativo con una nuova firma. AssumeRole non ha effetti collaterali: ripeterla restituisce altre credenziali.
	 */
	private HttpResponse invokeWithRetry(byte[] body) throws UtilsException {
		HttpResponse res = null;
		AWSRetryPolicy.Reason reason;
		try {
			res = HttpUtilities.httpInvoke(buildSignedRequest(body));
			reason = AWSRetryPolicy.getRetryReason(res.getResultHTTPOperation(), res.getContent());
		} catch (UtilsException e) {
			reason = AWSRetryPolicy.getRetryReason(e);
			if (reason == null || !this.retry) {
				throw e;
			}
		}
		if (reason == null || !this.retry) {
			return res;
		}
		long wait = AWSRetryPolicy.getWaitMillis(reason, AWSRetryPolicy.DEFAULT_WAIT_MS, AWSRetryPolicy.DEFAULT_THROTTLING_WAIT_MS);
		if (this.log != null) {
			this.log.warn("STS AssumeRole {}: transient error ({}{}), retry in {} ms", this.roleArn, reason,
					res == null ? "" : ", HTTP " + res.getResultHTTPOperation(), wait);
		}
		if (!AWSRetryPolicy.sleep(wait)) {
			if (res != null) {
				return res;
			}
			throw new UtilsException("STS AssumeRole interrupted before retry");
		}
		return HttpUtilities.httpInvoke(buildSignedRequest(body));
	}

	private HttpRequest buildSignedRequest(byte[] body) throws UtilsException {
		Map<String, String> toSign = new LinkedHashMap<>();
		toSign.put(HttpConstants.CONTENT_TYPE, CONTENT_TYPE_FORM);
		Map<String, String> signed = this.signer.sign(HttpRequestMethod.POST.name(), this.stsEndpoint, toSign, body);

		HttpRequest req = new HttpRequest();
		req.setUrl(this.stsEndpoint.toString());
		req.setMethod(HttpRequestMethod.POST);
		req.setContentType(CONTENT_TYPE_FORM);
		req.setContent(body);
		req.setConnectTimeout(this.connectTimeoutMs);
		req.setReadTimeout(this.readTimeoutMs);
		req.setFollowRedirects(false);
		if (this.httpRequestConfigurer != null) {
			this.httpRequestConfigurer.accept(req);
		}
		for (Map.Entry<String, String> h : signed.entrySet()) {
			req.addHeader(h.getKey(), h.getValue());
		}
		return req;
	}

	static AWSCredentials parseResponse(byte[] content, String source) throws UtilsException {
		Document doc = parseXml(content);
		Element credentials = first(doc.getDocumentElement(), XML_CREDENTIALS);
		if (credentials == null) {
			throw new UtilsException("STS AssumeRole response without " + XML_CREDENTIALS + " element");
		}
		String accessKeyId = text(credentials, XML_ACCESS_KEY_ID);
		String secretAccessKey = text(credentials, XML_SECRET_ACCESS_KEY);
		String sessionToken = text(credentials, XML_SESSION_TOKEN);
		String expiration = text(credentials, XML_EXPIRATION);
		if (accessKeyId == null || secretAccessKey == null || sessionToken == null || expiration == null) {
			throw new UtilsException("Incomplete STS AssumeRole response: AccessKeyId, SecretAccessKey, SessionToken and Expiration required");
		}
		return new AWSCredentials(accessKeyId, secretAccessKey, sessionToken,
				AWSCredentialsJsonParser.parseTimestamp(expiration, source), source);
	}

	private static UtilsException buildError(int status, byte[] content) {
		String code = null;
		String message = null;
		try {
			Element error = first(parseXml(content).getDocumentElement(), XML_ERROR);
			if (error != null) {
				code = text(error, XML_ERROR_CODE);
				// gli errori di firma (SignatureDoesNotMatch) riportano la canonical request con il session token
				message = AWSSecretMasker.maskTextSecrets(text(error, XML_ERROR_MESSAGE));
			}
		} catch (Exception ignore) {
			// risposta non XML: si riporta solo lo stato
		}
		StringBuilder sb = new StringBuilder("STS AssumeRole failed: HTTP ").append(status);
		if (code != null || message != null) {
			sb.append(" [").append(code == null ? "" : code).append(message == null ? "" : ": " + message).append(']');
		}
		return new UtilsException(sb.toString());
	}

	/** Parsing con le protezioni XXE di {@link XMLUtils} (DOCTYPE vietato). */
	private static Document parseXml(byte[] content) throws UtilsException {
		try {
			return XMLUtils.getInstance().newDocument(content);
		} catch (Exception e) {
			throw new UtilsException("Invalid STS XML response: " + e.getMessage(), e);
		}
	}

	private static Element first(Element root, String localName) {
		if (root == null) {
			return null;
		}
		if (localName.equals(root.getLocalName())) {
			return root;
		}
		NodeList l = root.getElementsByTagNameNS(XML_NS_STS, localName);
		if (l.getLength() == 0) {
			l = root.getElementsByTagNameNS("*", localName);
		}
		return l.getLength() > 0 ? (Element) l.item(0) : null;
	}

	private static String text(Element parent, String localName) {
		Element e = first(parent, localName);
		if (e == null) {
			return null;
		}
		String s = e.getTextContent();
		return (s == null || s.isBlank()) ? null : s.trim();
	}

}
