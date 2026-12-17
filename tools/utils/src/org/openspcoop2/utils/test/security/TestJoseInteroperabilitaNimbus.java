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

package org.openspcoop2.utils.test.security;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.test.Costanti;
import org.openspcoop2.utils.test.TestLogger;
import org.testng.annotations.Test;

/**
 * TestJoseInteroperabilitaNimbus
 *
 * Verifica che i JWE e i JWS prodotti da GovWay siano letti da Nimbus JOSE+JWT e viceversa, su tutte le combinazioni di algoritmi.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestJoseInteroperabilitaNimbus {

	private static final String ID_TEST = "JoseInteroperabilitaNimbus";

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".jwe"})
	public void testJwe() throws UtilsException {

		TestLogger.info("Run test '"+ID_TEST+".jwe' ...");
		org.openspcoop2.utils.security.test.JoseInteroperabilitaNimbusTest.testJwe();
		TestLogger.info("Run test '"+ID_TEST+".jwe' ok");

	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".jws"})
	public void testJws() throws UtilsException {

		TestLogger.info("Run test '"+ID_TEST+".jws' ...");
		org.openspcoop2.utils.security.test.JoseInteroperabilitaNimbusTest.testJws();
		TestLogger.info("Run test '"+ID_TEST+".jws' ok");

	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".ecdhes"})
	public void testEcdhEsDiretto() throws UtilsException {

		TestLogger.info("Run test '"+ID_TEST+".ecdhes' ...");
		org.openspcoop2.utils.security.test.JoseInteroperabilitaNimbusTest.testEcdhEsDiretto();
		TestLogger.info("Run test '"+ID_TEST+".ecdhes' ok");

	}

}
