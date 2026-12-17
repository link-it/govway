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
package org.openspcoop2.utils.security.auth.test;

import java.io.IOException;
import java.util.Map;
import java.util.Properties;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.security.auth.HttpAuthenticationRequest;
import org.openspcoop2.utils.security.auth.IHttpRequestAuthenticator;
import org.slf4j.Logger;

/**
 * Autenticatore personalizzato usato dai test del tipo {@code custom}: aggiunge l'header indicato nelle proprietà
 * di inizializzazione e registra l'ultima richiesta ricevuta.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CapturingHttpRequestAuthenticator implements IHttpRequestAuthenticator {

	public static final String PROPERTY_HEADER = "header";
	public static final String PROPERTY_VALUE = "value";
	public static final String PROPERTY_REQUIRES_BODY = "requiresBody";

	private String header = "X-Custom";
	private String value = "custom";
	private boolean body = false;
	private Properties initProperties;
	private HttpAuthenticationRequest lastRequest;
	private byte[] lastBody;

	@Override
	public void init(Properties properties, Logger log) {
		this.initProperties = properties;
		this.header = properties.getProperty(PROPERTY_HEADER, this.header);
		this.value = properties.getProperty(PROPERTY_VALUE, this.value);
		this.body = Boolean.parseBoolean(properties.getProperty(PROPERTY_REQUIRES_BODY, "false"));
	}

	@Override
	public Map<String, String> buildHeaders(HttpAuthenticationRequest request) throws UtilsException {
		this.lastRequest = request;
		try {
			this.lastBody = request.body() == null ? null : request.body().readAllBytes();
		} catch (IOException e) {
			throw new UtilsException(e.getMessage(), e);
		}
		return Map.of(this.header, this.value);
	}

	@Override
	public boolean requiresBody() {
		return this.body;
	}

	@Override
	public String getDescription() {
		return "capturing";
	}

	public Properties getInitProperties() {
		return this.initProperties;
	}
	public HttpAuthenticationRequest getLastRequest() {
		return this.lastRequest;
	}
	public byte[] getLastBody() {
		return this.lastBody;
	}

}
