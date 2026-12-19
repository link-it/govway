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


package org.openspcoop2.web.ctrlstat.core;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

import org.openspcoop2.utils.sql.ISQLQueryObject;

/**
 * Oggetto che si occupa di memorizzare i valori di ricerca per le liste
 *
 *
 * @author Andrea Poli (apoli@link.it)
 * @author Stefano Corallo (corallo@link.it)
 * @author Sandra Giangrandi (sandra@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 *
 */
public class ConsoleSearch extends org.openspcoop2.core.commons.Search implements Serializable {

	private static final long serialVersionUID = 1L;

	/**
	 * Numero massimo di elementi restituiti dalle ricerche che richiedono tutti i risultati (showAllResult),
	 * ad es. le liste usate per popolare le select list della console (soggetti, applicativi, API ...).
	 * Il valore e' configurabile tramite la proprieta' 'console.search.showAllResult.limit' del file console.properties.
	 */
	private static int showAllResultLimit = ISQLQueryObject.LIMIT_DEFAULT_VALUE;
	public static int getShowAllResultLimit() {
		return showAllResultLimit;
	}
	public static void setShowAllResultLimit(int limit) {
		if(limit>0) {
			showAllResultLimit = limit;
		}
	}

	private Map<String, String> currentParentScope = null;

	public ConsoleSearch() {
		super();
	}
	public ConsoleSearch(boolean showAllResult, int initialLimit) {
		super(showAllResult, initialLimit);
	}
	public ConsoleSearch(boolean showAllResult) {
		super(showAllResult, showAllResultLimit);
	}

	public String getCurrentParentScope(String scopeName) {
		if (this.currentParentScope == null) {
			return null;
		}
		return this.currentParentScope.get(scopeName);
	}

	public void setCurrentParentScope(String scopeName, String parentId) {
		if (this.currentParentScope == null) {
			this.currentParentScope = new HashMap<>();
		}
		if (parentId == null) {
			this.currentParentScope.remove(scopeName);
		} else {
			this.currentParentScope.put(scopeName, parentId);
		}
	}

	public void clearCurrentParentScope() {
		if (this.currentParentScope != null) {
			this.currentParentScope.clear();
		}
	}
}
