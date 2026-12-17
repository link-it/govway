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
import java.util.Properties;

import org.openspcoop2.utils.UtilsException;
import org.slf4j.Logger;

/**
 * Autenticazione di una richiesta HTTP verso un servizio esterno: restituisce gli header da aggiungere, calcolati
 * al momento dell'invio (firma con data e hash del corpo, token con scadenza, ...).
 * <p>
 * Le implementazioni personalizzate (tipo {@code custom}) devono avere un costruttore pubblico senza parametri;
 * la configurazione arriva con {@link #init(Properties, Logger)}.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public interface IHttpRequestAuthenticator {

	/**
	 * Header da aggiungere alla richiesta (sostituiscono eventuali header con lo stesso nome).
	 * @param request richiesta da autenticare
	 * @return header, mai null
	 */
	Map<String, String> buildHeaders(HttpAuthenticationRequest request) throws UtilsException;

	/** Vero se il calcolo degli header richiede il corpo della richiesta (es. firma con hash del payload). */
	default boolean requiresBody() {
		return false;
	}

	/**
	 * Inizializzazione delle implementazioni personalizzate con le proprietà del proprio spazio di nomi
	 * (es. {@code http.auth.custom.*} senza prefisso), già risolte.
	 */
	default void init(Properties properties, Logger log) throws UtilsException {
		// nessuna configurazione per le implementazioni predefinite
	}

	/** Descrizione per i messaggi diagnostici, senza segreti. */
	String getDescription();

}
