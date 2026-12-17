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
 * TestAWSKmsProvider: test TestNG del provider JCA per AWS KMS (vedi {@link org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestAWSKmsProvider {

	private static final String ID_TEST = "AWSKmsProvider";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testKeyStore"})
	public void testKeyStore() throws Exception {
		run("testKeyStore", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testKeyStore);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testSignature"})
	public void testSignature() throws Exception {
		run("testSignature", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testSignature);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testDecrypt"})
	public void testDecrypt() throws Exception {
		run("testDecrypt", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testDecrypt);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testKeyAgreement"})
	public void testKeyAgreement() throws Exception {
		run("testKeyAgreement", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testKeyAgreement);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testJose"})
	public void testJose() throws Exception {
		run("testJose", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testJose);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testXml"})
	public void testXml() throws Exception {
		run("testXml", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testXml);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testTls"})
	public void testTls() throws Exception {
		run("testTls", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testTls);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testErrors"})
	public void testErrors() throws Exception {
		run("testErrors", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testErrors);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testKeysLoadLazy"})
	public void testKeysLoadLazy() throws Exception {
		run("testKeysLoadLazy", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testKeysLoadLazy);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testKeysLoadEager"})
	public void testKeysLoadEager() throws Exception {
		run("testKeysLoadEager", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testKeysLoadEager);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCertificateOptions"})
	public void testCertificateOptions() throws Exception {
		run("testCertificateOptions", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testCertificateOptions);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testHsm"})
	public void testHsm() throws Exception {
		run("testHsm", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testHsm);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInlineConfig"})
	public void testInlineConfig() throws Exception {
		run("testInlineConfig", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testInlineConfig);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCertificateChain"})
	public void testCertificateChain() throws Exception {
		run("testCertificateChain", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testCertificateChain);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testKeyIdForms"})
	public void testKeyIdForms() throws Exception {
		run("testKeyIdForms", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testKeyIdForms);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testKeyAgreementCurves"})
	public void testKeyAgreementCurves() throws Exception {
		run("testKeyAgreementCurves", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testKeyAgreementCurves);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testFailover"})
	public void testFailover() throws Exception {
		run("testFailover", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testFailover);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCredentialsSources"})
	public void testCredentialsSources() throws Exception {
		run("testCredentialsSources", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testCredentialsSources);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testErrorDetail"})
	public void testErrorDetail() throws Exception {
		run("testErrorDetail", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testErrorDetail);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testLimitations"})
	public void testLimitations() throws Exception {
		run("testLimitations", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testLimitations);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testSignatureAlgorithms"})
	public void testSignatureAlgorithms() throws Exception {
		run("testSignatureAlgorithms", org.openspcoop2.utils.security.aws.test.AWSKmsProviderTest::testSignatureAlgorithms);
	}
}
