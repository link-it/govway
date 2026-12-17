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

package org.openspcoop2.utils.test.certificate;

import org.openspcoop2.utils.test.Costanti;
import org.openspcoop2.utils.test.TestLogger;
import org.testng.annotations.Test;

/**
 * TestBYOKLocalConfig: test TestNG della validazione dei KMS locali (vedi {@link org.openspcoop2.utils.certificate.byok.test.BYOKLocalConfigTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestBYOKLocalConfig {

	private static final String ID_TEST = "BYOKLocalConfig";

	@FunctionalInterface
	private interface TestBody {
		void run() throws Exception;
	}

	private static void run(String test, TestBody body) throws Exception {
		String name = "'" + ID_TEST + "." + test + "'";
		TestLogger.info("Run test " + name + " ...");
		body.run();
		TestLogger.info("Run test " + name + " ok");
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testOpensslPassword"})
	public void testOpensslPassword() throws Exception {
		run("testOpensslPassword", org.openspcoop2.utils.certificate.byok.test.BYOKLocalConfigTest::testOpensslPassword);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testOpensslKeystoreRejected"})
	public void testOpensslKeystoreRejected() throws Exception {
		run("testOpensslKeystoreRejected", org.openspcoop2.utils.certificate.byok.test.BYOKLocalConfigTest::testOpensslKeystoreRejected);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testOpensslKeyRejected"})
	public void testOpensslKeyRejected() throws Exception {
		run("testOpensslKeyRejected", org.openspcoop2.utils.certificate.byok.test.BYOKLocalConfigTest::testOpensslKeyRejected);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testJavaKeystore"})
	public void testJavaKeystore() throws Exception {
		run("testJavaKeystore", org.openspcoop2.utils.certificate.byok.test.BYOKLocalConfigTest::testJavaKeystore);
	}

}
