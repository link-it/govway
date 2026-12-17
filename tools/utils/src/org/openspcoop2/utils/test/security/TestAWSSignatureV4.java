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
 * TestAWSSignatureV4: test TestNG della firma AWS Signature V4 (vedi {@link org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestAWSSignatureV4 {

	private static final String ID_TEST = "AWSSignatureV4";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testSigningKeyDerivation"})
	public void testSigningKeyDerivation() throws Exception {
		run("testSigningKeyDerivation", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testSigningKeyDerivation);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testOfficialIamListUsers"})
	public void testOfficialIamListUsers() throws Exception {
		run("testOfficialIamListUsers", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testOfficialIamListUsers);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testBotocoreVectors"})
	public void testBotocoreVectors() throws Exception {
		run("testBotocoreVectors", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testBotocoreVectors);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testAssumeRoleFormBody"})
	public void testAssumeRoleFormBody() throws Exception {
		run("testAssumeRoleFormBody", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testAssumeRoleFormBody);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testStreamMatchesByteArray"})
	public void testStreamMatchesByteArray() throws Exception {
		run("testStreamMatchesByteArray", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testStreamMatchesByteArray);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testTraceMasksSessionToken"})
	public void testTraceMasksSessionToken() throws Exception {
		run("testTraceMasksSessionToken", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testTraceMasksSessionToken);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsReadAtSignTime"})
	public void testCredentialsReadAtSignTime() throws Exception {
		run("testCredentialsReadAtSignTime", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testCredentialsReadAtSignTime);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testReservedHeadersIgnored"})
	public void testReservedHeadersIgnored() throws Exception {
		run("testReservedHeadersIgnored", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testReservedHeadersIgnored);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testContentSha256Header"})
	public void testContentSha256Header() throws Exception {
		run("testContentSha256Header", org.openspcoop2.utils.security.aws.test.AWSSignatureV4Test::testContentSha256Header);
	}
}
