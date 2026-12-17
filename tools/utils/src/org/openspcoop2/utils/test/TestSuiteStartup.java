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

package org.openspcoop2.utils.test;

import org.openspcoop2.utils.json.test.JsonPathTestStartup;
import org.testng.annotations.BeforeSuite;

/**
 * Inizializzazioni globali eseguite prima di qualsiasi test della suite, come all'avvio di GovWay (OpenSPCoop2Startup).
 *
 * Le classi di test condividono la stessa JVM: le impostazioni che GovWay applica una sola volta all'avvio
 * vanno applicate qui, prima che un test qualsiasi le renda immodificabili.
 * 'alwaysRun' garantisce l'esecuzione anche quando la suite è filtrata per gruppi.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestSuiteStartup {

	@BeforeSuite(alwaysRun = true)
	public void startup() {
		// Cache JsonPath disabilitata (OpenSPCoop2Startup): va impostata prima della prima valutazione di un'espressione
		JsonPathTestStartup.init();
	}

}
