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

import java.util.Map;

import org.openspcoop2.utils.UtilsException;

/**
 * Token in un header HTTP, letto dalla sorgente a ogni richiesta. Copre sia il tipo {@code bearer}
 * ({@code Authorization: Bearer <token>}) sia il tipo {@code header} (nome e prefisso a scelta, es.
 * {@code X-Vault-Token: <token>}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class HeaderHttpRequestAuthenticator implements IHttpRequestAuthenticator {

	private final String headerName;
	private final String prefix;
	private final IHttpTokenSource tokenSource;

	/**
	 * @param headerName  nome dell'header
	 * @param prefix      prefisso del valore (es. {@code Bearer}), separato dal token da uno spazio; null o vuoto se assente
	 * @param tokenSource sorgente del token
	 */
	public HeaderHttpRequestAuthenticator(String headerName, String prefix, IHttpTokenSource tokenSource) throws UtilsException {
		this.headerName = HttpAuthenticationUtils.checkHeaderName(headerName);
		this.prefix = prefix == null ? "" : HttpAuthenticationUtils.checkHeaderValuePart("header prefix", prefix.trim());
		if (tokenSource == null) {
			throw new UtilsException("Token source undefined");
		}
		this.tokenSource = tokenSource;
	}

	/** Autenticazione {@code Authorization: Bearer <token>}. */
	public static HeaderHttpRequestAuthenticator newBearer(IHttpTokenSource tokenSource) throws UtilsException {
		return new HeaderHttpRequestAuthenticator(HttpAuthenticationCostanti.HEADER_AUTHORIZATION, HttpAuthenticationCostanti.BEARER_PREFIX, tokenSource);
	}

	@Override
	public Map<String, String> buildHeaders(HttpAuthenticationRequest request) throws UtilsException {
		String token = this.tokenSource.getToken();
		return Map.of(this.headerName, this.prefix.isEmpty() ? token : this.prefix + " " + token);
	}

	@Override
	public String getDescription() {
		return "header " + this.headerName + " (" + this.tokenSource.getDescription() + ")";
	}

}
