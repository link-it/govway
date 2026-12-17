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
 * TestAWSKmsClient: test TestNG del client AWS KMS: chiavi simmetriche, failover tra regioni, timeout e retry (vedi {@link org.openspcoop2.utils.security.aws.test.AWSKmsClientTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestAWSKmsClient {

	private static final String ID_TEST = "AWSKmsClient";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testSymmetric"})
	public void testSymmetric() throws Exception {
		run("testSymmetric", org.openspcoop2.utils.security.aws.test.AWSKmsClientTest::testSymmetric);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testFailover5xx"})
	public void testFailover5xx() throws Exception {
		run("testFailover5xx", org.openspcoop2.utils.security.aws.test.AWSKmsClientTest::testFailover5xx);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testFailoverCommunication"})
	public void testFailoverCommunication() throws Exception {
		run("testFailoverCommunication", org.openspcoop2.utils.security.aws.test.AWSKmsClientTest::testFailoverCommunication);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testNoFailover4xx"})
	public void testNoFailover4xx() throws Exception {
		run("testNoFailover4xx", org.openspcoop2.utils.security.aws.test.AWSKmsClientTest::testNoFailover4xx);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testFailoverAllDown"})
	public void testFailoverAllDown() throws Exception {
		run("testFailoverAllDown", org.openspcoop2.utils.security.aws.test.AWSKmsClientTest::testFailoverAllDown);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testTimeouts"})
	public void testTimeouts() throws Exception {
		run("testTimeouts", org.openspcoop2.utils.security.aws.test.AWSKmsClientTest::testTimeouts);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testRetryOptions"})
	public void testRetryOptions() throws Exception {
		run("testRetryOptions", org.openspcoop2.utils.security.aws.test.AWSKmsClientTest::testRetryOptions);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testConfigEndpoints"})
	public void testConfigEndpoints() throws Exception {
		run("testConfigEndpoints", org.openspcoop2.utils.security.aws.test.AWSKmsClientTest::testConfigEndpoints);
	}
}
