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
package org.openspcoop2.web.ctrlstat.servlet.aps;

import java.util.List;

import org.openspcoop2.core.id.IDAccordo;
import org.openspcoop2.core.registry.driver.DriverRegistroServiziNotFound;
import org.openspcoop2.core.registry.driver.db.IDAccordoDB;
import org.openspcoop2.web.ctrlstat.servlet.apc.AccordiServizioParteComuneCore;

/**
 * Descrive le API (accordi di servizio parte comune) che possono essere associate ad una erogazione/fruizione.
 *
 * Contiene la lista mostrata nella select (soggetta al limite 'showAllResult' e quindi potenzialmente troncata)
 * e la modalita' con cui ricalcolare la stessa lista (stessi filtri) ristretta alle API con un determinato nome:
 * se l'API indicata non e' presente nella lista, la sua compatibilita' viene verificata tramite la ricerca per nome,
 * che restituisce pochi elementi e non e' quindi influenzata dal limite.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AccordiCompatibili {

	@FunctionalInterface
	public interface RicercaAccordiPerNome {
		/** Restituisce le API compatibili (stessi filtri della lista mostrata) il cui nome contiene quello indicato */
		List<IDAccordoDB> cerca(String nomeAccordo) throws Exception;
	}

	private final String[] accordiList;
	private final RicercaAccordiPerNome ricercaPerNome;

	public AccordiCompatibili(String[] accordiList, RicercaAccordiPerNome ricercaPerNome) {
		this.accordiList = accordiList;
		this.ricercaPerNome = ricercaPerNome;
	}

	public boolean isCompatibile(String idAccordo, AccordiServizioParteComuneCore apcCore) throws Exception {
		if(idAccordo==null || "".equals(idAccordo)) {
			return false;
		}

		// lista mostrata
		if(this.accordiList!=null) {
			for (String tmpAcc : this.accordiList) {
				if(idAccordo.equals(tmpAcc)) {
					return true;
				}
			}
		}

		// la lista potrebbe essere stata troncata: si ricalcola la stessa lista ristretta al nome dell'API indicata
		if(this.ricercaPerNome==null) {
			return false;
		}
		long id = -1;
		try {
			id = Long.parseLong(idAccordo);
		}catch(NumberFormatException e) {
			return false;
		}
		IDAccordo idAccordoObject = null;
		try {
			idAccordoObject = apcCore.getIdAccordoServizio(id);
		}catch(DriverRegistroServiziNotFound notFound) {
			return false;
		}
		List<IDAccordoDB> l = this.ricercaPerNome.cerca(idAccordoObject.getNome());
		if(l!=null) {
			for (IDAccordoDB idAccordoDB : l) {
				if(idAccordoDB.getId()!=null && idAccordoDB.getId().longValue()==id) {
					return true;
				}
			}
		}
		return false;
	}

}
