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

import java.io.Serializable;
import java.util.Properties;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.resources.Loader;
import org.openspcoop2.utils.security.aws.AWSCredentialsConfig;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.openspcoop2.utils.security.aws.AWSSignatureV4;
import org.slf4j.Logger;

/**
 * Configurazione dell'autenticazione di una richiesta HTTP, letta dalle proprietà con una chiave scelta dal
 * chiamante (es. {@code http.auth}); vedi {@link HttpAuthenticationCostanti} per i nomi.
 * <p>
 * La lettura verifica la struttura (tipo e parametri obbligatori); i valori vengono risolti solo in
 * {@link #newAuthenticator(ValueResolver, Logger)}, così possono contenere variabili risolte a runtime
 * (es. {@code ${envj:read(...)}}).
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class HttpAuthenticationConfig implements Serializable {

	private static final String PROPERTY_MSG = "Property '";

	private static final long serialVersionUID = 1L;

	/** Risoluzione dei valori: riceve il nome completo della proprietà (per i messaggi d'errore) e il valore. */
	@FunctionalInterface
	public interface ValueResolver {
		String resolve(String propertyName, String value) throws UtilsException;
	}

	private final String key;
	private final HttpAuthenticationType type;
	/** Proprietà del tipo, senza il prefisso '&lt;key&gt;.&lt;tipo&gt;.'. */
	private final Properties typeProperties;

	private HttpAuthenticationConfig(String key, HttpAuthenticationType type, Properties typeProperties) {
		this.key = key;
		this.type = type;
		this.typeProperties = typeProperties;
	}

	/** Vero se le proprietà indicano un tipo di autenticazione con la chiave data. */
	public static boolean isDefined(Properties p, String key) {
		return p != null && p.getProperty(key) != null && !p.getProperty(key).isBlank();
	}

	/**
	 * Legge e verifica la configurazione.
	 * @param p   proprietà
	 * @param key chiave del tipo (es. {@code http.auth}); i parametri sono sotto {@code <key>.<tipo>.}
	 */
	public static HttpAuthenticationConfig read(Properties p, String key) throws UtilsException {
		if (!isDefined(p, key)) {
			throw new UtilsException(PROPERTY_MSG + key + "' undefined");
		}
		String value = p.getProperty(key).trim();
		HttpAuthenticationType type = HttpAuthenticationType.toEnumConstant(value);
		if (type == null) {
			throw new UtilsException(PROPERTY_MSG + key + "': unknown authentication type '" + value + "'");
		}
		String prefix = key + "." + type.getValue() + ".";
		Properties typeProperties = new Properties();
		for (String name : p.stringPropertyNames()) {
			if (name.startsWith(prefix)) {
				typeProperties.setProperty(name.substring(prefix.length()), p.getProperty(name).trim());
			}
		}
		HttpAuthenticationConfig c = new HttpAuthenticationConfig(key, type, typeProperties);
		c.validate();
		return c;
	}

	public HttpAuthenticationType getType() {
		return this.type;
	}

	public String getKey() {
		return this.key;
	}

	private String propertyName(String name) {
		return this.key + "." + this.type.getValue() + "." + name;
	}

	private void validate() throws UtilsException {
		switch (this.type) {
		case BASIC -> {
			require(this.typeProperties, HttpAuthenticationCostanti.PROPERTY_BASIC_USERNAME);
			require(this.typeProperties, HttpAuthenticationCostanti.PROPERTY_BASIC_PASSWORD);
		}
		case AWS_SIGV4 -> {
			require(this.typeProperties, HttpAuthenticationCostanti.PROPERTY_AWS_REGION);
			require(this.typeProperties, HttpAuthenticationCostanti.PROPERTY_AWS_SERVICE);
			readAwsCredentials(this.typeProperties);
		}
		case BEARER -> validateTokenSource();
		case HEADER -> {
			require(this.typeProperties, HttpAuthenticationCostanti.PROPERTY_HEADER_NAME);
			validateTokenSource();
		}
		case CUSTOM -> require(this.typeProperties, HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS);
		}
	}

	private void validateTokenSource() throws UtilsException {
		HttpTokenSourceType source = tokenSourceType(this.typeProperties);
		require(this.typeProperties, source == HttpTokenSourceType.STATIC ?
				HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE : HttpAuthenticationCostanti.PROPERTY_TOKEN_FILE_PATH);
	}

	private HttpTokenSourceType tokenSourceType(Properties p) throws UtilsException {
		String value = require(p, HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE);
		HttpTokenSourceType source = HttpTokenSourceType.toEnumConstant(value);
		if (source == null) {
			throw new UtilsException(PROPERTY_MSG + propertyName(HttpAuthenticationCostanti.PROPERTY_TOKEN_SOURCE) + "': unknown token source '" + value + "'");
		}
		return source;
	}

	private String require(Properties p, String name) throws UtilsException {
		String v = p.getProperty(name);
		if (v == null || v.isBlank()) {
			throw new UtilsException(PROPERTY_MSG + propertyName(name) + "' undefined");
		}
		return v;
	}

	private AWSCredentialsConfig readAwsCredentials(Properties p) throws UtilsException {
		try {
			return AWSCredentialsConfig.read(p, "");
		} catch (UtilsException e) {
			throw new UtilsException("Invalid AWS configuration '" + this.key + "." + this.type.getValue() + ".*': " + e.getMessage(), e);
		}
	}


	/**
	 * Nuovo autenticatore con i valori risolti da {@code resolver}.
	 * @param resolver risoluzione dei valori (null: valori usati così come sono)
	 * @param log      logger (facoltativo)
	 */
	public IHttpRequestAuthenticator newAuthenticator(ValueResolver resolver, Logger log) throws UtilsException {
		Properties p = resolve(resolver);
		return switch (this.type) {
		case BASIC -> new BasicHttpRequestAuthenticator(p.getProperty(HttpAuthenticationCostanti.PROPERTY_BASIC_USERNAME),
				p.getProperty(HttpAuthenticationCostanti.PROPERTY_BASIC_PASSWORD));
		case AWS_SIGV4 -> newAwsSigV4(p, log);
		case BEARER -> HeaderHttpRequestAuthenticator.newBearer(newTokenSource(p));
		case HEADER -> new HeaderHttpRequestAuthenticator(p.getProperty(HttpAuthenticationCostanti.PROPERTY_HEADER_NAME),
				p.getProperty(HttpAuthenticationCostanti.PROPERTY_HEADER_PREFIX), newTokenSource(p));
		case CUSTOM -> newCustom(p, log);
		};
	}

	private Properties resolve(ValueResolver resolver) throws UtilsException {
		Properties p = new Properties();
		for (String name : this.typeProperties.stringPropertyNames()) {
			String value = this.typeProperties.getProperty(name);
			p.setProperty(name, resolver == null ? value : resolver.resolve(propertyName(name), value));
		}
		return p;
	}

	private IHttpRequestAuthenticator newAwsSigV4(Properties p, Logger log) throws UtilsException {
		String region = p.getProperty(HttpAuthenticationCostanti.PROPERTY_AWS_REGION);
		AWSCredentialsConfig credentials = readAwsCredentials(p);
		try {
			return new AWSSigV4HttpRequestAuthenticator(new AWSSignatureV4(AWSCredentialsProviderFactory.getProvider(credentials, region, null, log),
					region, p.getProperty(HttpAuthenticationCostanti.PROPERTY_AWS_SERVICE)));
		} catch (IllegalArgumentException e) {
			throw new UtilsException("Invalid AWS configuration '" + this.key + "." + this.type.getValue() + ".*': " + e.getMessage(), e);
		}
	}

	/** Nuove sorgenti del token: vedi {@link HttpTokenSourceType}. */
	private IHttpTokenSource newTokenSource(Properties p) throws UtilsException {
		return tokenSourceType(p) == HttpTokenSourceType.STATIC ?
				new StaticHttpTokenSource(p.getProperty(HttpAuthenticationCostanti.PROPERTY_TOKEN_STATIC_VALUE)) :
				new FileHttpTokenSource(p.getProperty(HttpAuthenticationCostanti.PROPERTY_TOKEN_FILE_PATH));
	}

	private IHttpRequestAuthenticator newCustom(Properties p, Logger log) throws UtilsException {
		String className = p.getProperty(HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS);
		Object o;
		try {
			o = Loader.getInstance().newInstance(className);
		} catch (Exception e) {
			throw new UtilsException(PROPERTY_MSG + propertyName(HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS) +
					"': unable to instantiate class '" + className + "': " + e.getMessage(), e);
		}
		if (!(o instanceof IHttpRequestAuthenticator authenticator)) {
			throw new UtilsException(PROPERTY_MSG + propertyName(HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS) +
					"': class '" + className + "' does not implement " + IHttpRequestAuthenticator.class.getName());
		}
		Properties init = new Properties();
		init.putAll(p);
		init.remove(HttpAuthenticationCostanti.PROPERTY_CUSTOM_CLASS);
		authenticator.init(init, log);
		return authenticator;
	}

	@Override
	public String toString() {
		return "HttpAuthenticationConfig{" + this.key + "=" + this.type + "}";
	}

}
