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

import org.openspcoop2.utils.test.Costanti;
import org.openspcoop2.utils.test.TestLogger;
import org.testng.annotations.Test;

/**
 * TestHttpAuthentication: test TestNG dell'autenticazione delle richieste HTTP (vedi {@link org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestHttpAuthentication {

	private static final String ID_TEST = "HttpAuthentication";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testBasic"})
	public void testBasic() throws Exception {
		run("testBasic", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testBasic);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testBearerStatic"})
	public void testBearerStatic() throws Exception {
		run("testBearerStatic", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testBearerStatic);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testHeaderWithPrefix"})
	public void testHeaderWithPrefix() throws Exception {
		run("testHeaderWithPrefix", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testHeaderWithPrefix);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testFileToken"})
	public void testFileToken() throws Exception {
		run("testFileToken", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testFileToken);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testHeaderInjection"})
	public void testHeaderInjection() throws Exception {
		run("testHeaderInjection", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testHeaderInjection);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testAwsSigV4"})
	public void testAwsSigV4() throws Exception {
		run("testAwsSigV4", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testAwsSigV4);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCustom"})
	public void testCustom() throws Exception {
		run("testCustom", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testCustom);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testApplyRequest"})
	public void testApplyRequest() throws Exception {
		run("testApplyRequest", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testApplyRequest);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testResolver"})
	public void testResolver() throws Exception {
		run("testResolver", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testResolver);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInvalidConfiguration"})
	public void testInvalidConfiguration() throws Exception {
		run("testInvalidConfiguration", org.openspcoop2.utils.security.auth.test.HttpAuthenticationTest::testInvalidConfiguration);
	}

}
