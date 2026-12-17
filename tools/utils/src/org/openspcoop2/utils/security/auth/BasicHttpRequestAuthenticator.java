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

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.io.Base64Utilities;

/**
 * Autenticazione HTTP Basic.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BasicHttpRequestAuthenticator implements IHttpRequestAuthenticator {

	private final String username;
	private final String headerValue;

	public BasicHttpRequestAuthenticator(String username, String password) throws UtilsException {
		if (username == null || username.isEmpty() || username.indexOf(':') >= 0) {
			throw new UtilsException("Basic authentication: invalid or undefined username");
		}
		if (password == null) {
			throw new UtilsException("Basic authentication: password undefined");
		}
		this.username = username;
		this.headerValue = "Basic " + Base64Utilities.encodeAsString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
	}

	@Override
	public Map<String, String> buildHeaders(HttpAuthenticationRequest request) {
		return Map.of(HttpAuthenticationCostanti.HEADER_AUTHORIZATION, this.headerValue);
	}

	@Override
	public String getDescription() {
		return HttpAuthenticationType.BASIC.getValue() + " (username " + this.username + ")";
	}

}
