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
package org.openspcoop2.core.protocolli.trasparente.testsuite.awskms.x509;

import org.junit.Test;
import org.openspcoop2.utils.security.aws.test.AWSKmsTestsuiteMock;

/**
 * JoseSecurityTest: firma JWS e decifratura JWE con chiavi in AWS KMS (come pkcs11.x509.JoseSecurityTest).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class JoseSecurityTest extends AWSKmsTestEngine {

	public static final String API = "TestJoseSecurityAWSKMS";
	/** Firma ES256 con la chiave KMS EC (richiesta e risposta), verificata con awskms-es256-truststore.p12. */
	public static final String API_ES256 = "TestJoseSecurityAWSKMSES256";

	@Test
	public void signature() throws Exception {
		// richiesta firmata da client1, risposta firmata da erogatore
		conKms(() -> Utils.testJson(logCore, API, "signature",
				null, null,
				null, "\"signatures\"", null),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void encrypt() throws Exception {
		// richiesta decifrata con la chiave di client2, risposta decifrata con quella di soggetto2 (RSA-OAEP-256)
		conKms(() -> Utils.testJson(logCore, API, "encrypt",
				null, null,
				null, "\"recipients\"", null),
				AWSKmsTestsuiteMock.OP_DECRYPT);
	}

	@Test
	public void signatureES256() throws Exception {
		conKms(() -> Utils.testJson(logCore, API_ES256, "signature",
				null, null,
				null, "\"signatures\"", null),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void signatureES256ChiaveDisabilitata() throws Exception {
		chiaveDisabilitata(AWSKmsTestsuiteMock.KEY_ES256, API_ES256, "signature");
	}

	@Test
	public void signatureChiaveDisabilitata() throws Exception {
		chiaveDisabilitata(AWSKmsTestsuiteMock.KEY_CLIENT1, API, "signature");
	}

}
