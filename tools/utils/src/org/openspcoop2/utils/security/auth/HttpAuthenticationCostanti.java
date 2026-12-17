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

/**
 * Costanti dell'autenticazione delle richieste HTTP.
 * <p>
 * Configurazione, con {@code <key>} scelto dal chiamante (es. {@code http.auth} nel BYOK):
 * </p>
 * <pre>
 * &lt;key&gt;=basic|aws-sigv4|bearer|header|custom
 * &lt;key&gt;.basic.username / &lt;key&gt;.basic.password
 * &lt;key&gt;.aws-sigv4.region / &lt;key&gt;.aws-sigv4.service / &lt;key&gt;.aws-sigv4.credentials.*   (vedi AWSCredentialsConfig)
 * &lt;key&gt;.bearer.token.source=static|file / ...token.static.value / ...token.file.path
 * &lt;key&gt;.header.name / &lt;key&gt;.header.prefix (facoltativo, separato dal token da uno spazio) / &lt;key&gt;.header.token.*  (come bearer)
 * &lt;key&gt;.custom.class=&lt;classe che implementa IHttpRequestAuthenticator&gt; / &lt;key&gt;.custom.* (passate a init)
 * </pre>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class HttpAuthenticationCostanti {

	private HttpAuthenticationCostanti() {
		// costanti
	}

	public static final String HEADER_AUTHORIZATION = "Authorization";
	/** Prefisso del tipo bearer; tra prefisso e token viene sempre inserito uno spazio. */
	public static final String BEARER_PREFIX = "Bearer";

	/* Proprietà relative allo spazio di nomi del tipo ('<key>.<tipo>.') */

	public static final String PROPERTY_BASIC_USERNAME = "username";
	public static final String PROPERTY_BASIC_PASSWORD = "password";

	public static final String PROPERTY_AWS_REGION = "region";
	public static final String PROPERTY_AWS_SERVICE = "service";

	public static final String PROPERTY_HEADER_NAME = "name";
	public static final String PROPERTY_HEADER_PREFIX = "prefix";

	public static final String PROPERTY_TOKEN_SOURCE = "token.source";
	public static final String PROPERTY_TOKEN_STATIC_VALUE = "token.static.value";
	public static final String PROPERTY_TOKEN_FILE_PATH = "token.file.path";

	public static final String PROPERTY_CUSTOM_CLASS = "class";

}
