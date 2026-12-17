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

import org.openspcoop2.utils.UtilsException;

/**
 * Token fisso, indicato in configurazione.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class StaticHttpTokenSource implements IHttpTokenSource {

	private final String token;

	public StaticHttpTokenSource(String token) throws UtilsException {
		this.token = HttpAuthenticationUtils.checkHeaderValue("static token", token);
	}

	@Override
	public String getToken() {
		return this.token;
	}

	@Override
	public String getDescription() {
		return HttpTokenSourceType.STATIC.getValue() + " token";
	}

}
