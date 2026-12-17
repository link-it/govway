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

import java.io.Serializable;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.security.auth.HttpAuthenticationConfig;
import org.openspcoop2.utils.security.aws.AWSCredentialsConfig;
import org.openspcoop2.utils.security.aws.kms.AWSKmsClient;
import org.openspcoop2.utils.security.aws.kms.AWSKmsConfig;
import org.openspcoop2.utils.security.aws.kms.AWSKmsCostanti;

/**
 * Configurazione di un KMS in modalità 'aws-kms': cifratura e decifratura con una chiave simmetrica di AWS KMS nel
 * formato {@link BYOKAwsKmsContent} ('govway-kms'). Le proprietà 'aws.*' hanno gli stessi nomi del provider JCA AWS KMS
 * (regioni con failover, endpoint, credenziali, timeout e retry) e accettano le variabili dei KMS (es. ${kms:keyId},
 * ${envj:read(...)}), risolte a ogni istanza.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKAwsKmsConfig implements Serializable {

	private static final long serialVersionUID = 1L;

	/** Modalità di cifratura. */
	public enum WrapMode { AUTO, DIRECT, ENVELOPE }

	/** Configurazione con i valori risolti. */
	public record Resolved(List<AWSKmsClient.Endpoint> endpoints, AWSCredentialsConfig credentials, AWSKmsClient.Options options, String keyId,
			WrapMode wrapMode, Map<String, String> context, Map<String, String> expectedContext) {}

	/** Variabili ammesse nel context atteso: non dipendono dalla richiesta (il keystore decifrato resta in cache). */
	private static final Set<String> EXPECTED_CONTEXT_ALLOWED_VARIABLES = Set.of("env", "system", "java", "envj", "kms", "ksm");
	private static final Pattern VARIABLE = Pattern.compile("[$?]\\{([A-Za-z]+)[:}]");
	private static final String PROPERTY_MSG = "Property '";

	private final String prefix;
	/** Proprietà 'aws.*' così come configurate. */
	private final Properties properties = new Properties();

	protected BYOKAwsKmsConfig(String id, Properties p, BYOKMode mode, String byokPropertyPrefix) throws UtilsException {
		this.prefix = byokPropertyPrefix + id + ".";
		for (String name : p.stringPropertyNames()) {
			if (name.startsWith(BYOKCostanti.PROPERTY_PREFIX_AWS)) {
				String v = p.getProperty(name).trim();
				if (v.contains("${kms-key") || v.contains("${ksm-key")) {
					throw new UtilsException(PROPERTY_MSG + this.prefix + name + "': the content to be encrypted cannot be used in the configuration");
				}
				this.properties.setProperty(name, v);
			}
		}
		require(AWSKmsCostanti.PROPERTY_REGION);
		if (BYOKMode.WRAP.equals(mode)) {
			require(BYOKCostanti.PROPERTY_AWS_KMS_KEY_ID);
		}
		String wm = this.properties.getProperty(BYOKCostanti.PROPERTY_AWS_KMS_WRAP_MODE);
		if (wm != null && !isVariable(wm)) {
			toWrapMode(BYOKCostanti.PROPERTY_AWS_KMS_WRAP_MODE, wm);
		}
		for (String name : this.properties.stringPropertyNames()) {
			if (name.startsWith(BYOKCostanti.PROPERTY_PREFIX_AWS_EXPECTED_CONTEXT)) {
				checkExpectedContextValue(name, this.properties.getProperty(name));
			}
		}
	}

	private void require(String name) throws UtilsException {
		String v = this.properties.getProperty(name);
		if (v == null || v.isEmpty()) {
			throw new UtilsException(PROPERTY_MSG + this.prefix + name + "' undefined");
		}
	}

	private static boolean isVariable(String v) {
		return v.contains("${") || v.contains("?{");
	}

	private void checkExpectedContextValue(String name, String value) throws UtilsException {
		Matcher m = VARIABLE.matcher(value);
		while (m.find()) {
			if (!EXPECTED_CONTEXT_ALLOWED_VARIABLES.contains(m.group(1))) {
				throw new UtilsException(PROPERTY_MSG + this.prefix + name + "': variable '" + m.group(1)
						+ "' not allowed (the decrypted keystore is cached: only fixed values or ${env:..}, ${system:..}, ${java:..}, ${envj:..}, ${kms:..})");
			}
		}
	}

	private WrapMode toWrapMode(String name, String value) throws UtilsException {
		return switch (value.trim().toLowerCase()) {
		case BYOKCostanti.AWS_KMS_WRAP_MODE_AUTO -> WrapMode.AUTO;
		case BYOKCostanti.AWS_KMS_WRAP_MODE_DIRECT -> WrapMode.DIRECT;
		case BYOKCostanti.AWS_KMS_WRAP_MODE_ENVELOPE -> WrapMode.ENVELOPE;
		default -> throw new UtilsException(PROPERTY_MSG + this.prefix + name + "': '" + BYOKCostanti.AWS_KMS_WRAP_MODE_AUTO + "', '"
				+ BYOKCostanti.AWS_KMS_WRAP_MODE_DIRECT + "' or '" + BYOKCostanti.AWS_KMS_WRAP_MODE_ENVELOPE + "' expected, found '" + value + "'");
		};
	}

	/** Proprietà 'aws.*' configurate (senza il prefisso del KMS). */
	public Properties getProperties() {
		Properties p = new Properties();
		p.putAll(this.properties);
		return p;
	}

	/** Configurazione con i valori risolti da {@code resolver} (null: valori usati così come sono). */
	public Resolved resolve(HttpAuthenticationConfig.ValueResolver resolver) throws UtilsException {
		Properties p = new Properties();
		for (String name : this.properties.stringPropertyNames()) {
			String v = this.properties.getProperty(name);
			p.setProperty(name, resolver == null ? v : resolver.resolve(this.prefix + name, v));
		}
		try {
			String wm = p.getProperty(BYOKCostanti.PROPERTY_AWS_KMS_WRAP_MODE);
			String keyId = p.getProperty(BYOKCostanti.PROPERTY_AWS_KMS_KEY_ID);
			return new Resolved(AWSKmsConfig.readEndpoints(p), AWSCredentialsConfig.read(p, BYOKCostanti.PROPERTY_PREFIX_AWS), AWSKmsConfig.readOptions(p),
					keyId == null || keyId.isBlank() ? null : keyId.trim(),
					wm == null || wm.isBlank() ? WrapMode.AUTO : toWrapMode(BYOKCostanti.PROPERTY_AWS_KMS_WRAP_MODE, wm),
					map(p, BYOKCostanti.PROPERTY_PREFIX_AWS_CONTEXT), map(p, BYOKCostanti.PROPERTY_PREFIX_AWS_EXPECTED_CONTEXT));
		} catch (UtilsException e) {
			throw new UtilsException("Invalid AWS KMS configuration '" + this.prefix + "aws.*': " + e.getMessage(), e);
		}
	}

	private static Map<String, String> map(Properties p, String prefix) {
		Map<String, String> m = new TreeMap<>();
		for (String name : p.stringPropertyNames()) {
			if (name.startsWith(prefix) && name.length() > prefix.length()) {
				m.put(name.substring(prefix.length()), p.getProperty(name));
			}
		}
		return Collections.unmodifiableMap(m);
	}

}
