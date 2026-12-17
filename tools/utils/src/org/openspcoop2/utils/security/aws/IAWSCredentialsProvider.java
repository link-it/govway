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
package org.openspcoop2.utils.security.aws;

import org.openspcoop2.utils.UtilsException;

/**
 * Sorgente di credenziali AWS.
 * <p>
 * Le implementazioni che contattano servizi remoti (IMDS, endpoint dei container, STS) non mantengono
 * cache: la cache e il rinnovo prima della scadenza sono compito di {@link AWSCachingCredentialsProvider}.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public interface IAWSCredentialsProvider {

	/**
	 * Restituisce credenziali valide.
	 * @return credenziali, mai null
	 * @throws UtilsException se le credenziali non sono disponibili
	 */
	AWSCredentials getCredentials() throws UtilsException;

	/**
	 * Descrizione della sorgente per i messaggi diagnostici (senza segreti).
	 */
	String getDescription();

}
