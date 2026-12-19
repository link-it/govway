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

import java.util.HashSet;
import java.util.Set;

import org.openspcoop2.core.commons.ISearch;
import org.openspcoop2.core.id.IDSoggetto;
import org.openspcoop2.core.registry.driver.DriverRegistroServiziException;
import org.openspcoop2.web.ctrlstat.core.ControlStationCore;

/**
 * Descrive il criterio con cui viene calcolato l'insieme dei soggetti che possono essere indicati come erogatori
 * di una erogazione/fruizione, in modo da poter verificare la compatibilita' di un singolo soggetto tramite query puntuale
 * invece che cercandolo in una lista caricata in precedenza (soggetta al limite 'showAllResult' e quindi potenzialmente troncata).
 *
 * Il criterio e' composto da:
 * <ul>
 * <li>filtri di ricerca (protocollo, protocolli, dominio) per la lista {@link org.openspcoop2.core.commons.Liste#SOGGETTI}, gli stessi usati per costruire la select dei soggetti;</li>
 * <li>superuser, se la visibilita' degli oggetti e' locale (null altrimenti);</li>
 * <li>eventuali soggetti esclusi (es. il soggetto fruitore);</li>
 * <li>eventuale soggetto unico ammesso (es. soggetto selezionato in modalita' multitenant), che sostituisce la verifica sui filtri.</li>
 * </ul>
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class SoggettiErogatoriCompatibili {

	private final String superuser;
	private final ISearch filtri;
	private final Set<IDSoggetto> soggettiEsclusi = new HashSet<>();
	private IDSoggetto soggettoUnicoAmmesso;

	public SoggettiErogatoriCompatibili(String superuser, ISearch filtri) {
		this.superuser = superuser;
		this.filtri = filtri;
	}

	public SoggettiErogatoriCompatibili escludiSoggetto(IDSoggetto idSoggetto) {
		if(idSoggetto!=null) {
			this.soggettiEsclusi.add(normalizza(idSoggetto));
		}
		return this;
	}

	public SoggettiErogatoriCompatibili setSoggettoUnicoAmmesso(IDSoggetto idSoggetto) {
		this.soggettoUnicoAmmesso = idSoggetto!=null ? normalizza(idSoggetto) : null;
		return this;
	}

	public boolean isCompatibile(IDSoggetto idSoggetto, ControlStationCore core) throws DriverRegistroServiziException {
		if(idSoggetto==null || idSoggetto.getTipo()==null || idSoggetto.getNome()==null) {
			return false;
		}
		IDSoggetto id = normalizza(idSoggetto);
		if(this.soggettiEsclusi.contains(id)) {
			return false;
		}
		if(this.soggettoUnicoAmmesso!=null) {
			return this.soggettoUnicoAmmesso.equals(id);
		}
		return core.existsSoggettoRegistro(this.superuser, this.filtri, id);
	}
	
	private static IDSoggetto normalizza(IDSoggetto idSoggetto) {
		// IDSoggetto.equals verifica anche la classe concreta (es. IDSoggettoDB): si confrontano solamente tipo e nome
		return new IDSoggetto(idSoggetto.getTipo(), idSoggetto.getNome());
	}

}
