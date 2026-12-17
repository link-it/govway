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
 * TestAWSSecretMasker: test TestNG del mascheramento dei segreti AWS (vedi {@link org.openspcoop2.utils.security.aws.test.AWSSecretMaskerTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestAWSSecretMasker {

	private static final String ID_TEST = "AWSSecretMasker";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testMask"})
	public void testMask() throws Exception {
		run("testMask", org.openspcoop2.utils.security.aws.test.AWSSecretMaskerTest::testMask);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testMaskXml"})
	public void testMaskXml() throws Exception {
		run("testMaskXml", org.openspcoop2.utils.security.aws.test.AWSSecretMaskerTest::testMaskXml);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testMaskJson"})
	public void testMaskJson() throws Exception {
		run("testMaskJson", org.openspcoop2.utils.security.aws.test.AWSSecretMaskerTest::testMaskJson);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testMaskText"})
	public void testMaskText() throws Exception {
		run("testMaskText", org.openspcoop2.utils.security.aws.test.AWSSecretMaskerTest::testMaskText);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsToString"})
	public void testCredentialsToString() throws Exception {
		run("testCredentialsToString", org.openspcoop2.utils.security.aws.test.AWSSecretMaskerTest::testCredentialsToString);
	}
}
