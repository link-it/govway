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
 * Tipi di autenticazione delle richieste HTTP.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public enum HttpAuthenticationType {

	/** HTTP Basic (username e password). */
	BASIC("basic"),
	/** Firma AWS Signature Version 4 (AWS KMS e altri servizi AWS). */
	AWS_SIGV4("aws-sigv4"),
	/** Header Authorization: Bearer con token da una sorgente configurabile. */
	BEARER("bearer"),
	/** Header a scelta (es. X-Vault-Token) con token da una sorgente configurabile. */
	HEADER("header"),
	/** Classe che implementa {@link IHttpRequestAuthenticator}. */
	CUSTOM("custom");

	private final String value;

	HttpAuthenticationType(String value) {
		this.value = value;
	}

	public String getValue() {
		return this.value;
	}

	@Override
	public String toString() {
		return this.value;
	}

	public static HttpAuthenticationType toEnumConstant(String value) {
		if (value == null) {
			return null;
		}
		for (HttpAuthenticationType t : values()) {
			if (t.value.equalsIgnoreCase(value.trim())) {
				return t;
			}
		}
		return null;
	}

}
