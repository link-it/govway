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
 * TestAWSRetryPolicy: test TestNG degli errori AWS da ripetere (vedi {@link org.openspcoop2.utils.security.aws.test.AWSRetryPolicyTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestAWSRetryPolicy {

	private static final String ID_TEST = "AWSRetryPolicy";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testRetryReason"})
	public void testRetryReason() throws Exception {
		run("testRetryReason", org.openspcoop2.utils.security.aws.test.AWSRetryPolicyTest::testRetryReason);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testNetworkAndWait"})
	public void testNetworkAndWait() throws Exception {
		run("testNetworkAndWait", org.openspcoop2.utils.security.aws.test.AWSRetryPolicyTest::testNetworkAndWait);
	}
}
