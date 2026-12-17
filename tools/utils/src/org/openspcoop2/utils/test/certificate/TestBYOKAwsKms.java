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
 * TestBYOKAwsKms: test TestNG del BYOK remoto verso AWS KMS con firma SigV4 (vedi {@link org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestBYOKAwsKms {

	private static final String ID_TEST = "BYOKAwsKms";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testWrapUnwrap"})
	public void testWrapUnwrap() throws Exception {
		run("testWrapUnwrap", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testWrapUnwrap);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testWrongContext"})
	public void testWrongContext() throws Exception {
		run("testWrongContext", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testWrongContext);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testPlaintextTooLarge"})
	public void testPlaintextTooLarge() throws Exception {
		run("testPlaintextTooLarge", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testPlaintextTooLarge);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testWrongSignatureSessionTokenMasked"})
	public void testWrongSignatureSessionTokenMasked() throws Exception {
		run("testWrongSignatureSessionTokenMasked", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testWrongSignatureSessionTokenMasked);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testRetryTransientErrors"})
	public void testRetryTransientErrors() throws Exception {
		run("testRetryTransientErrors", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testRetryTransientErrors);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testRetryOnlyOnce"})
	public void testRetryOnlyOnce() throws Exception {
		run("testRetryOnlyOnce", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testRetryOnlyOnce);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testNoRetry"})
	public void testNoRetry() throws Exception {
		run("testNoRetry", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testNoRetry);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testWrongCredentials"})
	public void testWrongCredentials() throws Exception {
		run("testWrongCredentials", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testWrongCredentials);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testSignatureAtSend"})
	public void testSignatureAtSend() throws Exception {
		run("testSignatureAtSend", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testSignatureAtSend);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsFromParameters"})
	public void testCredentialsFromParameters() throws Exception {
		run("testCredentialsFromParameters", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testCredentialsFromParameters);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testBearerFromFile"})
	public void testBearerFromFile() throws Exception {
		run("testBearerFromFile", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testBearerFromFile);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testHeaderStatic"})
	public void testHeaderStatic() throws Exception {
		run("testHeaderStatic", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testHeaderStatic);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInvalidConfiguration"})
	public void testInvalidConfiguration() throws Exception {
		run("testInvalidConfiguration", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testInvalidConfiguration);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsInstanceProfile"})
	public void testCredentialsInstanceProfile() throws Exception {
		run("testCredentialsInstanceProfile", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testCredentialsInstanceProfile);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsInstanceProfileTimeouts"})
	public void testCredentialsInstanceProfileTimeouts() throws Exception {
		run("testCredentialsInstanceProfileTimeouts", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testCredentialsInstanceProfileTimeouts);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsAssumeRole"})
	public void testCredentialsAssumeRole() throws Exception {
		run("testCredentialsAssumeRole", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testCredentialsAssumeRole);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsRetry"})
	public void testCredentialsRetry() throws Exception {
		run("testCredentialsRetry", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testCredentialsRetry);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsEnvironmentSources"})
	public void testCredentialsEnvironmentSources() throws Exception {
		run("testCredentialsEnvironmentSources", org.openspcoop2.utils.certificate.byok.test.BYOKAwsKmsTest::testCredentialsEnvironmentSources);
	}

}
