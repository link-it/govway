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
 * AuthorizationServerValidazioneTest: validazione dei token con client TLS verso introspection e userinfo, token JWE
 * decifrato e token inoltrato firmato tramite AWS KMS (come pkcs11.x509.AuthorizationServerValidazioneTest).
 * Le operazioni sono quelle dell'API TestValidazioneAuthorizationServer (nomi 'PKCS11-*').
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AuthorizationServerValidazioneTest extends AWSKmsTestEngine {

	public static final String API = "TestValidazioneAuthorizationServerAWSKMS";

	public static final String VALIDAZIONE_JWS_NONE = "PKCS11-ValidazioneJWS-none";
	public static final String VALIDAZIONE_JWS = "PKCS11-ValidazioneJWS";
	public static final String VALIDAZIONE_JWE = "PKCS11-ValidazioneJWE";

	public static final String FORWARD_GOVWAY_JWS = "PKCS11-ForwardGovWayJWS";
	public static final String FORWARD_JWS = "PKCS11-ForwardJWS";
	public static final String FORWARD_JWE = "PKCS11-ForwardJWE";

	@Test
	public void introspection_trustAll_noAlias() throws Exception {
		Utils.testJson(logCore, API, "TLS-TrustAll-ClientNoAliasIntrospection",
				null, null,
				"AWSKMSClient1", null, null);
	}
	@Test
	public void userinfo_trustAll_noAlias() throws Exception {
		Utils.testJson(logCore, API, "TLS-TrustAll-ClientNoAliasUserInfo",
				null, null,
				"AWSKMSClient1", null, null);
	}

	@Test
	public void introspection_trust_alias() throws Exception {
		Utils.testJson(logCore, API, "TLS-Trust-ServerAliasIntrospection",
				null, null,
				"AWSKMSServer2", null, null);
	}
	@Test
	public void userinfo_trust_alias() throws Exception {
		Utils.testJson(logCore, API, "TLS-Trust-ServerAliasUserInfo",
				null, null,
				"AWSKMSServer2", null, null);
	}

	@Test
	public void validazione_jws() throws Exception {
		// token firmato dal client di test con la chiave di erogatore, verificato con erogatore.jks: nessuna chiamata KMS
		Utils.testJson(logCore, API, VALIDAZIONE_JWS,
				null, null,
				null, null, null);
	}
	@Test
	public void validazione_jws_none() throws Exception {
		Utils.testJson(logCore, API, VALIDAZIONE_JWS_NONE,
				"Token non valido", null,
				null, null, null);
	}

	@Test
	public void validazione_jwe() throws Exception {
		// token cifrato per client2 e decifrato con la chiave KMS di client2
		conKms(() -> Utils.testJson(logCore, API, VALIDAZIONE_JWE,
				null, null,
				null, null, null),
				AWSKmsTestsuiteMock.OP_DECRYPT);
	}

	@Test
	public void forward_govway_jws() throws Exception {
		// token inoltrato firmato con la chiave KMS di soggetto2
		conKms(() -> Utils.testJson(logCore, API, FORWARD_GOVWAY_JWS,
				null, null,
				null, null, null),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void forward_jws() throws Exception {
		// token inoltrato firmato con la chiave KMS di erogatore
		conKms(() -> Utils.testJson(logCore, API, FORWARD_JWS,
				null, null,
				null, null, null),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void forward_jwe() throws Exception {
		// token inoltrato cifrato per client2 e decifrato dall'erogazione con la chiave KMS di client2
		conKms(() -> Utils.testJson(logCore, API, FORWARD_JWE,
				null, null,
				null, null, null),
				AWSKmsTestsuiteMock.OP_DECRYPT);
	}

	@Test
	public void validazioneJweChiaveDisabilitata() throws Exception {
		chiaveDisabilitata(AWSKmsTestsuiteMock.KEY_CLIENT2_DECRYPT, API, VALIDAZIONE_JWE);
	}
}
