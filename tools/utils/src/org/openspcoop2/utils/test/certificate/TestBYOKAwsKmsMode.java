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
 * TestBYOKAwsKmsMode: test TestNG del BYOK in modalità 'aws-kms' (vedi {@link org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestBYOKAwsKmsMode {

	private static final String ID_TEST = "BYOKAwsKmsMode";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testWrapModeAuto"})
	public void testWrapModeAuto() throws Exception {
		run("testWrapModeAuto", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testWrapModeAuto);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testWrapModeDirect"})
	public void testWrapModeDirect() throws Exception {
		run("testWrapModeDirect", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testWrapModeDirect);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testWrapModeEnvelope"})
	public void testWrapModeEnvelope() throws Exception {
		run("testWrapModeEnvelope", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testWrapModeEnvelope);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testFormat"})
	public void testFormat() throws Exception {
		run("testFormat", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testFormat);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testTampering"})
	public void testTampering() throws Exception {
		run("testTampering", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testTampering);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testContext"})
	public void testContext() throws Exception {
		run("testContext", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testContext);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testExpectedContext"})
	public void testExpectedContext() throws Exception {
		run("testExpectedContext", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testExpectedContext);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testExpectedKeyId"})
	public void testExpectedKeyId() throws Exception {
		run("testExpectedKeyId", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testExpectedKeyId);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testKeyIdForms"})
	public void testKeyIdForms() throws Exception {
		run("testKeyIdForms", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testKeyIdForms);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testVariablesInProperties"})
	public void testVariablesInProperties() throws Exception {
		run("testVariablesInProperties", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testVariablesInProperties);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsSources"})
	public void testCredentialsSources() throws Exception {
		run("testCredentialsSources", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testCredentialsSources);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testRetry"})
	public void testRetry() throws Exception {
		run("testRetry", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testRetry);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testFailover"})
	public void testFailover() throws Exception {
		run("testFailover", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testFailover);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInvalidConfiguration"})
	public void testInvalidConfiguration() throws Exception {
		run("testInvalidConfiguration", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsModeTest::testInvalidConfiguration);
	}
}
