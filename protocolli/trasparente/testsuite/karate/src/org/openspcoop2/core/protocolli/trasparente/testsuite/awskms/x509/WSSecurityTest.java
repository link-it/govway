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
import org.openspcoop2.utils.transport.http.HttpConstants;

/**
 * WSSecurityTest: firma e decifratura WS-Security con chiavi in AWS KMS (come pkcs11.x509.WSSecurityTest).
 * La cifratura usa la chiave di trasporto rsa-oaep-mgf1p (KMS non decifra rsa-1_5).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class WSSecurityTest extends AWSKmsTestEngine {

	private static final String API = "TestWSSecurityAWSKMS";
	/** Firma ecdsa-sha256 con la chiave KMS EC (richiesta e risposta), verificata con awskms-es256-truststore.p12. */
	private static final String API_ES256 = "TestWSSecurityAWSKMSES256";

	private static final String SAML_ASSERTION = "saml2:Assertion";

	@Test
	public void signature_soap11() throws Exception {
		conKms(() -> Utils.testSoap11(logCore, API, "signature", Utils.DN_CLIENT1, Utils.DN_SOGGETTO2), AWSKmsTestsuiteMock.OP_SIGN);
	}
	@Test
	public void signature_soap12() throws Exception {
		conKms(() -> Utils.testSoap12(logCore, API, "signature", Utils.DN_CLIENT1, Utils.DN_SOGGETTO2), AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void signatureES256_soap11() throws Exception {
		conKms(() -> Utils.testSoap11(logCore, API_ES256, "signature", Utils.DN_ES256, Utils.DN_ES256), AWSKmsTestsuiteMock.OP_SIGN);
	}
	@Test
	public void signatureES256_soap12() throws Exception {
		conKms(() -> Utils.testSoap12(logCore, API_ES256, "signature", Utils.DN_ES256, Utils.DN_ES256), AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void encrypt_soap11() throws Exception {
		conKms(() -> Utils.testSoap11(logCore, API, "encrypt", Utils.DN_CLIENT2, Utils.DN_EROGATORE), AWSKmsTestsuiteMock.OP_DECRYPT);
	}
	@Test
	public void encrypt_soap12() throws Exception {
		conKms(() -> Utils.testSoap12(logCore, API, "encrypt", Utils.DN_CLIENT2, Utils.DN_EROGATORE), AWSKmsTestsuiteMock.OP_DECRYPT);
	}

	/*
	 * Firma e cifratura nella stessa configurazione ('Cifratura >> Firma' con 'Decifra solo Firmati'):
	 * richiesta firmata da client1 e cifrata per client2 (decifrata con la chiave KMS di client2),
	 * risposta firmata da soggetto2 e cifrata per erogatore (decifrata con la chiave KMS di erogatore).
	 */
	@Test
	public void signature_encrypt_soap11() throws Exception {
		conKms(() -> Utils.testSoap11(logCore, API, "signature-encrypt", Utils.DN_CLIENT1, Utils.DN_SOGGETTO2), AWSKmsTestsuiteMock.OP_SIGN, AWSKmsTestsuiteMock.OP_DECRYPT);
	}
	@Test
	public void signature_encrypt_soap12() throws Exception {
		conKms(() -> Utils.testSoap12(logCore, API, "signature-encrypt", Utils.DN_CLIENT1, Utils.DN_SOGGETTO2), AWSKmsTestsuiteMock.OP_SIGN, AWSKmsTestsuiteMock.OP_DECRYPT);
	}

	@Test
	public void saml_bearer_soap11() throws Exception {
		conKms(() -> Utils.testSoap11(logCore, API, "saml-bearer", SAML_ASSERTION, Utils.DN_SOGGETTO2), AWSKmsTestsuiteMock.OP_SIGN);
	}
	@Test
	public void saml_bearer_soap12() throws Exception {
		conKms(() -> Utils.testSoap12(logCore, API, "saml-bearer", SAML_ASSERTION, Utils.DN_SOGGETTO2), AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void saml_holder_of_key_soap11() throws Exception {
		conKms(() -> Utils.testSoap11(logCore, API, "saml-holder-of-key", Utils.DN_CLIENT2, Utils.DN_EROGATORE), AWSKmsTestsuiteMock.OP_SIGN);
	}
	@Test
	public void saml_holder_of_key_soap12() throws Exception {
		conKms(() -> Utils.testSoap12(logCore, API, "saml-holder-of-key", Utils.DN_CLIENT2, Utils.DN_EROGATORE), AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void saml_sender_vouches_soap11() throws Exception {
		conKms(() -> Utils.testSoap11(logCore, API, "saml-sender-vouches", Utils.DN_CLIENT2, Utils.DN_EROGATORE), AWSKmsTestsuiteMock.OP_SIGN);
	}
	@Test
	public void saml_sender_vouches_soap12() throws Exception {
		conKms(() -> Utils.testSoap12(logCore, API, "saml-sender-vouches", Utils.DN_CLIENT2, Utils.DN_EROGATORE), AWSKmsTestsuiteMock.OP_SIGN);
	}

	/*
	 * Caso negativo sulla firma della richiesta (chiave KMS di client1 disabilitata): l'errore KMS arriva nel diagnostico.
	 * Sulla decifratura non si può verificare allo stesso modo: come contromisura agli attacchi 'Bleichenbacher' WSS4J
	 * non propaga l'errore di decifratura della chiave di sessione e prosegue con una chiave casuale, quindi il
	 * diagnostico riporta solo l'errore di padding del contenuto.
	 */
	@Test
	public void signatureChiaveDisabilitata() throws Exception {
		chiaveDisabilitata(AWSKmsTestsuiteMock.KEY_CLIENT1, API, "signature", HttpConstants.CONTENT_TYPE_SOAP_1_1, true);
	}
}
