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
package org.openspcoop2.utils.test.transport;

import org.openspcoop2.utils.test.Costanti;
import org.openspcoop2.utils.test.TestLogger;
import org.openspcoop2.utils.transport.http.test.ContentEncodingTest;
import org.testng.annotations.Test;

/**
 * TestContentEncoding
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TestContentEncoding {

	private static final String ID_TEST = "ContentEncoding";

	@FunctionalInterface
	private interface TestMethod {
		void run() throws Exception;
	}

	private static void run(String nome, TestMethod metodo) throws Exception {
		String id = ID_TEST+"."+nome;
		TestLogger.info("Run test '"+id+"' ...");
		metodo.run();
		TestLogger.info("Run test '"+id+"' ok");
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".classify"})
	public void testClassify() throws Exception {
		run("classify", ContentEncodingTest::testClassify);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".charset"})
	public void testCharset() throws Exception {
		run("charset", ContentEncodingTest::testCharset);
	}

	@Test(groups={Costanti.GRUPPO_UTILS,Costanti.GRUPPO_UTILS+"."+ID_TEST,Costanti.GRUPPO_UTILS+"."+ID_TEST+".initEncodings"})
	public void testInitEncodings() throws Exception {
		run("initEncodings", ContentEncodingTest::testInitEncodings);
	}
}
