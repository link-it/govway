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
 * XmlSecurityTest: firma e decifratura XML con chiavi in AWS KMS (come pkcs11.x509.XmlSecurityTest).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class XmlSecurityTest extends AWSKmsTestEngine {

	private static final String API = "TestXmlSecurityAWSKMS";
	/** Firma ecdsa-sha256 con la chiave KMS EC (richiesta e risposta), verificata con awskms-es256-truststore.p12. */
	private static final String API_ES256 = "TestXmlSecurityAWSKMSES256";

	@Test
	public void signature() throws Exception {
		conKms(() -> Utils.testXml(logCore, API, "signature",
				Utils.DN_CLIENT1, Utils.DN_EROGATORE),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void signatureES256() throws Exception {
		conKms(() -> Utils.testXml(logCore, API_ES256, "signature",
				Utils.DN_ES256, Utils.DN_ES256),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void encrypt() throws Exception {
		// chiave di trasporto rsa-oaep-mgf1p (KMS non decifra rsa-1_5)
		conKms(() -> Utils.testXml(logCore, API, "encrypt",
				"xenc:EncryptedKey", "xenc:EncryptedKey"),
				AWSKmsTestsuiteMock.OP_DECRYPT);
	}

	@Test
	public void signatureChiaveDisabilitata() throws Exception {
		chiaveDisabilitata(AWSKmsTestsuiteMock.KEY_CLIENT1, API, "signature", org.openspcoop2.utils.transport.http.HttpConstants.CONTENT_TYPE_XML, true);
	}

}
