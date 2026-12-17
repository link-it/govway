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
 * TestAWSCredentialsProvider: test TestNG dei provider di credenziali AWS (vedi {@link org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestAWSCredentialsProvider {

	private static final String ID_TEST = "AWSCredentialsProvider";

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

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testStatic"})
	public void testStatic() throws Exception {
		run("testStatic", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testStatic);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testEnvironment"})
	public void testEnvironment() throws Exception {
		run("testEnvironment", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testEnvironment);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInstanceProfile"})
	public void testInstanceProfile() throws Exception {
		run("testInstanceProfile", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testInstanceProfile);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInstanceProfileConfiguredRole"})
	public void testInstanceProfileConfiguredRole() throws Exception {
		run("testInstanceProfileConfiguredRole", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testInstanceProfileConfiguredRole);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInstanceProfileTokenRenewedOn401"})
	public void testInstanceProfileTokenRenewedOn401() throws Exception {
		run("testInstanceProfileTokenRenewedOn401", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testInstanceProfileTokenRenewedOn401);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInstanceProfileTokenRefused"})
	public void testInstanceProfileTokenRefused() throws Exception {
		run("testInstanceProfileTokenRefused", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testInstanceProfileTokenRefused);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInstanceProfileUnreachable"})
	public void testInstanceProfileUnreachable() throws Exception {
		run("testInstanceProfileUnreachable", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testInstanceProfileUnreachable);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testInstanceProfileEndpointFromEnvironment"})
	public void testInstanceProfileEndpointFromEnvironment() throws Exception {
		run("testInstanceProfileEndpointFromEnvironment", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testInstanceProfileEndpointFromEnvironment);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testContainer"})
	public void testContainer() throws Exception {
		run("testContainer", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testContainer);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testContainerHostNotAllowed"})
	public void testContainerHostNotAllowed() throws Exception {
		run("testContainerHostNotAllowed", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testContainerHostNotAllowed);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testDefaultChain"})
	public void testDefaultChain() throws Exception {
		run("testDefaultChain", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testDefaultChain);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testAssumeRole"})
	public void testAssumeRole() throws Exception {
		run("testAssumeRole", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testAssumeRole);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testAssumeRoleOverInstanceProfile"})
	public void testAssumeRoleOverInstanceProfile() throws Exception {
		run("testAssumeRoleOverInstanceProfile", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testAssumeRoleOverInstanceProfile);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testRetryStsAndImds"})
	public void testRetryStsAndImds() throws Exception {
		run("testRetryStsAndImds", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testRetryStsAndImds);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testAssumeRoleDenied"})
	public void testAssumeRoleDenied() throws Exception {
		run("testAssumeRoleDenied", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testAssumeRoleDenied);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCaching"})
	public void testCaching() throws Exception {
		run("testCaching", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testCaching);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCachingConcurrentRefresh"})
	public void testCachingConcurrentRefresh() throws Exception {
		run("testCachingConcurrentRefresh", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testCachingConcurrentRefresh);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testCachingRefreshMargin"})
	public void testCachingRefreshMargin() throws Exception {
		run("testCachingRefreshMargin", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testCachingRefreshMargin);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".testConfigAndFactory"})
	public void testConfigAndFactory() throws Exception {
		run("testConfigAndFactory", org.openspcoop2.utils.security.aws.test.AWSCredentialsProviderTest::testConfigAndFactory);
	}
}
