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
 * Sorgenti del token per le autenticazioni {@code bearer} e {@code header}.
 * <p>
 * Predisposto per nuove sorgenti: una sorgente che ottiene il token da un endpoint (es. OAuth2 client credentials,
 * managed identity di Azure, server di metadati di Google Cloud) si aggiunge con un nuovo valore di questo enum,
 * un'implementazione di {@link IHttpTokenSource} (con cache del token fino alla scadenza) e i relativi parametri
 * {@code token.<sorgente>.*}, letti in {@link HttpAuthenticationConfig}.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public enum HttpTokenSourceType {

	/** Valore indicato in configurazione (anche tramite variabili, es. {@code ${envj:read(...)}}). */
	STATIC("static"),
	/** File riletto a ogni richiesta: segue i token che ruotano (es. Vault Agent, token proiettati di Kubernetes). */
	FILE("file");

	private final String value;

	HttpTokenSourceType(String value) {
		this.value = value;
	}

	public String getValue() {
		return this.value;
	}

	@Override
	public String toString() {
		return this.value;
	}

	public static HttpTokenSourceType toEnumConstant(String value) {
		if (value == null) {
			return null;
		}
		for (HttpTokenSourceType t : values()) {
			if (t.value.equalsIgnoreCase(value.trim())) {
				return t;
			}
		}
		return null;
	}

}
