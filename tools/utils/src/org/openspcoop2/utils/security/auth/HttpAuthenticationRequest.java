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

import java.io.InputStream;
import java.net.URI;
import java.util.Map;

/**
 * Richiesta HTTP da autenticare, descritta in modo indipendente dal client usato per inviarla (HttpRequest di
 * utils, connettori di GovWay, ...).
 *
 * @param method  metodo HTTP
 * @param uri     URI completa (host, path, query)
 * @param headers header che verranno inviati (es. Content-Type); possono entrare nella firma
 * @param body    corpo della richiesta; valorizzato solo se l'autenticatore lo richiede
 *                ({@link IHttpRequestAuthenticator#requiresBody()}), null per corpo vuoto
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public record HttpAuthenticationRequest(String method, URI uri, Map<String, String> headers, InputStream body) {
}
