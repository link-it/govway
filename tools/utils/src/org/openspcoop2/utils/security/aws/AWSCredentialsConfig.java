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

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.digest.DigestEncoding;
import org.openspcoop2.utils.digest.DigestUtils;

/**
 * Configurazione delle credenziali AWS: sorgente ed eventuale AssumeRole sopra la sorgente.
 * <p>
 * Si può leggere da proprietà con {@link #read(Properties, String)}; i nomi (relativi al prefisso) sono in
 * {@link AWSCostanti}, ad esempio con prefisso {@code http.aws.}:
 * </p>
 * <pre>
 * http.aws.credentials.source=instanceProfile          # static | env | instanceProfile | container | default
 * http.aws.credentials.accessKeyId=...                 # solo static
 * http.aws.credentials.secretAccessKey=...             # solo static
 * http.aws.credentials.instanceProfile.role=...        # facoltativo
 * http.aws.credentials.assumeRole.roleArn=arn:aws:iam::123456789012:role/r   # facoltativo
 * http.aws.credentials.assumeRole.sessionName=govway
 * http.aws.credentials.refreshMarginSeconds=300
 * </pre>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSCredentialsConfig implements Serializable {

	private static final long serialVersionUID = 1L;

	private static final String PROPERTY_PREFIX_MSG = "Property '";

	private AWSCredentialsSource source;
	private String accessKeyId;
	private String secretAccessKey;
	private String sessionToken;

	private String instanceProfileEndpoint;
	private String instanceProfileRole;
	private int instanceProfileTokenTtlSeconds = AWSCostanti.IMDS_TOKEN_TTL_SECONDS_DEFAULT;
	private int instanceProfileConnectTimeoutMs = AWSCostanti.IMDS_CONNECT_TIMEOUT_MS_DEFAULT;
	private int instanceProfileReadTimeoutMs = AWSCostanti.IMDS_READ_TIMEOUT_MS_DEFAULT;

	private String assumeRoleArn;
	private String assumeRoleSessionName;
	private int assumeRoleDurationSeconds = AWSCostanti.STS_ASSUME_ROLE_DURATION_DEFAULT_SECONDS;
	private String assumeRoleExternalId;
	private String assumeRoleRegion;
	private String assumeRoleStsEndpoint;
	private int assumeRoleConnectTimeoutMs = AWSCostanti.STS_CONNECT_TIMEOUT_MS_DEFAULT;
	private int assumeRoleReadTimeoutMs = AWSCostanti.STS_READ_TIMEOUT_MS_DEFAULT;

	private int refreshMarginSeconds = AWSCostanti.CREDENTIALS_REFRESH_MARGIN_SECONDS_DEFAULT;
	private boolean retry = true;

	/**
	 * Legge la configurazione dalle proprietà con il prefisso indicato (null o vuoto: nessun prefisso).
	 * @throws UtilsException se la sorgente manca o è sconosciuta, o un valore numerico non è valido
	 */
	public static AWSCredentialsConfig read(Properties p, String prefix) throws UtilsException {
		if (p == null) {
			throw new UtilsException("AWS credentials configuration undefined");
		}
		String pre = prefix == null ? "" : prefix;
		AWSCredentialsConfig c = new AWSCredentialsConfig();
		String src = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_SOURCE);
		if (src == null) {
			throw new UtilsException(PROPERTY_PREFIX_MSG + pre + AWSCostanti.PROPERTY_CREDENTIALS_SOURCE + "' undefined");
		}
		c.source = AWSCredentialsSource.toEnumConstant(src);
		if (c.source == null) {
			throw new UtilsException(PROPERTY_PREFIX_MSG + pre + AWSCostanti.PROPERTY_CREDENTIALS_SOURCE + "': unknown value '" + src + "'");
		}
		c.accessKeyId = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ACCESS_KEY_ID);
		c.secretAccessKey = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_SECRET_ACCESS_KEY);
		c.sessionToken = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_SESSION_TOKEN);

		c.instanceProfileEndpoint = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_IMDS_ENDPOINT);
		c.instanceProfileRole = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_IMDS_ROLE);
		c.instanceProfileTokenTtlSeconds = getInt(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_IMDS_TOKEN_TTL, c.instanceProfileTokenTtlSeconds);
		c.instanceProfileConnectTimeoutMs = getInt(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_IMDS_CONNECT_TIMEOUT, c.instanceProfileConnectTimeoutMs);
		c.instanceProfileReadTimeoutMs = getInt(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_IMDS_READ_TIMEOUT, c.instanceProfileReadTimeoutMs);

		c.assumeRoleArn = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_ARN);
		c.assumeRoleSessionName = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_SESSION_NAME);
		c.assumeRoleDurationSeconds = getInt(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_DURATION, c.assumeRoleDurationSeconds);
		c.assumeRoleExternalId = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_EXTERNAL_ID);
		c.assumeRoleRegion = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_REGION);
		c.assumeRoleStsEndpoint = get(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_STS_ENDPOINT);
		c.assumeRoleConnectTimeoutMs = getInt(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_CONNECT_TIMEOUT, c.assumeRoleConnectTimeoutMs);
		c.assumeRoleReadTimeoutMs = getInt(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_ASSUME_ROLE_READ_TIMEOUT, c.assumeRoleReadTimeoutMs);

		c.refreshMarginSeconds = getInt(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_REFRESH_MARGIN, c.refreshMarginSeconds);
		c.retry = getBoolean(p, pre, AWSCostanti.PROPERTY_CREDENTIALS_RETRY, c.retry);
		c.validate();
		return c;
	}

	/** Verifica la coerenza della configurazione. */
	public void validate() throws UtilsException {
		if (this.source == null) {
			throw new UtilsException("AWS credentials source undefined");
		}
		if (AWSCredentialsSource.STATIC.equals(this.source) && (isEmpty(this.accessKeyId) || isEmpty(this.secretAccessKey))) {
			throw new UtilsException("AWS static credentials: accessKeyId and secretAccessKey required");
		}
		if (!isEmpty(this.assumeRoleArn)) {
			if (!this.assumeRoleArn.trim().startsWith(AWSCostanti.IAM_ARN_PREFIX)) {
				throw new UtilsException("AssumeRole: role ARN must start with '" + AWSCostanti.IAM_ARN_PREFIX + "'");
			}
			if (this.assumeRoleDurationSeconds < AWSCostanti.STS_ASSUME_ROLE_DURATION_MIN_SECONDS
					|| this.assumeRoleDurationSeconds > AWSCostanti.STS_ASSUME_ROLE_DURATION_MAX_SECONDS) {
				throw new UtilsException("AssumeRole: duration " + this.assumeRoleDurationSeconds + " out of range " +
						AWSCostanti.STS_ASSUME_ROLE_DURATION_MIN_SECONDS + "-" + AWSCostanti.STS_ASSUME_ROLE_DURATION_MAX_SECONDS);
			}
		}
		if (this.refreshMarginSeconds < 0) {
			throw new UtilsException("Invalid AWS credentials refresh margin " + this.refreshMarginSeconds);
		}
	}

	public boolean isAssumeRole() {
		return !isEmpty(this.assumeRoleArn);
	}

	/**
	 * Chiave che identifica la configurazione (per riusare lo stesso provider e la stessa cache). Contiene
	 * solo l'hash SHA-256 dei campi, quindi nessun segreto in chiaro.
	 */
	public String toCacheKey() throws UtilsException {
		StringBuilder sb = new StringBuilder();
		append(sb, this.source == null ? null : this.source.getValue());
		append(sb, this.accessKeyId);
		append(sb, this.secretAccessKey);
		append(sb, this.sessionToken);
		append(sb, this.instanceProfileEndpoint);
		append(sb, this.instanceProfileRole);
		append(sb, String.valueOf(this.instanceProfileTokenTtlSeconds));
		append(sb, String.valueOf(this.instanceProfileConnectTimeoutMs));
		append(sb, String.valueOf(this.instanceProfileReadTimeoutMs));
		append(sb, this.assumeRoleArn);
		append(sb, this.assumeRoleSessionName);
		append(sb, String.valueOf(this.assumeRoleDurationSeconds));
		append(sb, this.assumeRoleExternalId);
		append(sb, this.assumeRoleRegion);
		append(sb, this.assumeRoleStsEndpoint);
		append(sb, String.valueOf(this.assumeRoleConnectTimeoutMs));
		append(sb, String.valueOf(this.assumeRoleReadTimeoutMs));
		append(sb, String.valueOf(this.refreshMarginSeconds));
		append(sb, String.valueOf(this.retry));
		return DigestUtils.getDigestValue(sb.toString().getBytes(StandardCharsets.UTF_8), "SHA-256", DigestEncoding.HEX);
	}

	private static void append(StringBuilder sb, String v) {
		// lunghezza come prefisso: evita collisioni tra concatenazioni diverse
		if (v == null) {
			sb.append("-1:");
		} else {
			sb.append(v.length()).append(':').append(v);
		}
	}

	private static String get(Properties p, String prefix, String name) {
		String v = p.getProperty(prefix + name);
		return (v == null || v.isBlank()) ? null : v.trim();
	}

	private static boolean getBoolean(Properties p, String prefix, String name, boolean defaultValue) throws UtilsException {
		String v = get(p, prefix, name);
		if (v == null) {
			return defaultValue;
		}
		if (!"true".equalsIgnoreCase(v) && !"false".equalsIgnoreCase(v)) {
			throw new UtilsException(PROPERTY_PREFIX_MSG + prefix + name + "': true or false expected, found '" + v + "'");
		}
		return Boolean.parseBoolean(v);
	}

	private static int getInt(Properties p, String prefix, String name, int defaultValue) throws UtilsException {
		String v = get(p, prefix, name);
		if (v == null) {
			return defaultValue;
		}
		try {
			return Integer.parseInt(v);
		} catch (NumberFormatException e) {
			throw new UtilsException(PROPERTY_PREFIX_MSG + prefix + name + "': integer expected, found '" + v + "'", e);
		}
	}

	private static boolean isEmpty(String s) {
		return s == null || s.isBlank();
	}

	@Override
	public String toString() {
		StringBuilder sb = new StringBuilder("AWSCredentialsConfig{source=").append(this.source);
		appendIfPresent(sb, "accessKeyId", this.accessKeyId);
		appendIfPresent(sb, "secretAccessKey", AWSSecretMasker.mask(this.secretAccessKey));
		appendIfPresent(sb, "sessionToken", AWSSecretMasker.mask(this.sessionToken));
		appendIfPresent(sb, "instanceProfileRole", this.instanceProfileRole);
		appendIfPresent(sb, "assumeRoleArn", this.assumeRoleArn);
		return sb.append('}').toString();
	}

	private static void appendIfPresent(StringBuilder sb, String name, String value) {
		if (value != null) {
			sb.append(", ").append(name).append('=').append(value);
		}
	}

	public AWSCredentialsSource getSource() {
		return this.source;
	}
	public void setSource(AWSCredentialsSource source) {
		this.source = source;
	}
	public String getAccessKeyId() {
		return this.accessKeyId;
	}
	public void setAccessKeyId(String accessKeyId) {
		this.accessKeyId = accessKeyId;
	}
	public String getSecretAccessKey() {
		return this.secretAccessKey;
	}
	public void setSecretAccessKey(String secretAccessKey) {
		this.secretAccessKey = secretAccessKey;
	}
	public String getSessionToken() {
		return this.sessionToken;
	}
	public void setSessionToken(String sessionToken) {
		this.sessionToken = sessionToken;
	}
	public String getInstanceProfileEndpoint() {
		return this.instanceProfileEndpoint;
	}
	public void setInstanceProfileEndpoint(String instanceProfileEndpoint) {
		this.instanceProfileEndpoint = instanceProfileEndpoint;
	}
	public String getInstanceProfileRole() {
		return this.instanceProfileRole;
	}
	public void setInstanceProfileRole(String instanceProfileRole) {
		this.instanceProfileRole = instanceProfileRole;
	}
	public int getInstanceProfileTokenTtlSeconds() {
		return this.instanceProfileTokenTtlSeconds;
	}
	public void setInstanceProfileTokenTtlSeconds(int instanceProfileTokenTtlSeconds) {
		this.instanceProfileTokenTtlSeconds = instanceProfileTokenTtlSeconds;
	}
	public int getInstanceProfileConnectTimeoutMs() {
		return this.instanceProfileConnectTimeoutMs;
	}
	public void setInstanceProfileConnectTimeoutMs(int instanceProfileConnectTimeoutMs) {
		this.instanceProfileConnectTimeoutMs = instanceProfileConnectTimeoutMs;
	}
	public int getInstanceProfileReadTimeoutMs() {
		return this.instanceProfileReadTimeoutMs;
	}
	public void setInstanceProfileReadTimeoutMs(int instanceProfileReadTimeoutMs) {
		this.instanceProfileReadTimeoutMs = instanceProfileReadTimeoutMs;
	}
	public String getAssumeRoleArn() {
		return this.assumeRoleArn;
	}
	public void setAssumeRoleArn(String assumeRoleArn) {
		this.assumeRoleArn = assumeRoleArn;
	}
	public String getAssumeRoleSessionName() {
		return this.assumeRoleSessionName;
	}
	public void setAssumeRoleSessionName(String assumeRoleSessionName) {
		this.assumeRoleSessionName = assumeRoleSessionName;
	}
	public int getAssumeRoleDurationSeconds() {
		return this.assumeRoleDurationSeconds;
	}
	public void setAssumeRoleDurationSeconds(int assumeRoleDurationSeconds) {
		this.assumeRoleDurationSeconds = assumeRoleDurationSeconds;
	}
	public String getAssumeRoleExternalId() {
		return this.assumeRoleExternalId;
	}
	public void setAssumeRoleExternalId(String assumeRoleExternalId) {
		this.assumeRoleExternalId = assumeRoleExternalId;
	}
	public String getAssumeRoleRegion() {
		return this.assumeRoleRegion;
	}
	public void setAssumeRoleRegion(String assumeRoleRegion) {
		this.assumeRoleRegion = assumeRoleRegion;
	}
	public String getAssumeRoleStsEndpoint() {
		return this.assumeRoleStsEndpoint;
	}
	public void setAssumeRoleStsEndpoint(String assumeRoleStsEndpoint) {
		this.assumeRoleStsEndpoint = assumeRoleStsEndpoint;
	}
	public int getAssumeRoleConnectTimeoutMs() {
		return this.assumeRoleConnectTimeoutMs;
	}
	public void setAssumeRoleConnectTimeoutMs(int assumeRoleConnectTimeoutMs) {
		this.assumeRoleConnectTimeoutMs = assumeRoleConnectTimeoutMs;
	}
	public int getAssumeRoleReadTimeoutMs() {
		return this.assumeRoleReadTimeoutMs;
	}
	public void setAssumeRoleReadTimeoutMs(int assumeRoleReadTimeoutMs) {
		this.assumeRoleReadTimeoutMs = assumeRoleReadTimeoutMs;
	}
	public int getRefreshMarginSeconds() {
		return this.refreshMarginSeconds;
	}
	public void setRefreshMarginSeconds(int refreshMarginSeconds) {
		this.refreshMarginSeconds = refreshMarginSeconds;
	}
	/** Singolo nuovo tentativo sugli errori transitori di STS, IMDS e dell'endpoint dei container (default: true). */
	public boolean isRetry() {
		return this.retry;
	}
	public void setRetry(boolean retry) {
		this.retry = retry;
	}

}
