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
package org.openspcoop2.utils.json.test;

import java.util.concurrent.atomic.AtomicBoolean;

import org.openspcoop2.utils.json.JsonPathExpressionEngine;

/**
 * Inizializzazione dell'engine JsonPath per i test, come all'avvio di GovWay (cache disabilitata).
 *
 * La cache di Jayway JsonPath è unica per la JVM e può essere impostata una sola volta, prima di qualsiasi
 * valutazione: la disabilitazione viene quindi eseguita solo alla prima invocazione, sia dall'avvio della
 * testsuite (TestSuiteStartup) sia dai test eseguiti singolarmente (es. JsonPathTest).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class JsonPathTestStartup {

	private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

	private JsonPathTestStartup() {}

	public static void init() {
		if(INITIALIZED.compareAndSet(false, true)) {
			JsonPathExpressionEngine.disableCacheJsonPathEngine();
		}
	}

}
