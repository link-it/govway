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
 * AuthorizationServerNegoziazioneTest: negoziazione del token con client TLS, JWT firmato e DPoP tramite AWS KMS
 * (come pkcs11.x509.AuthorizationServerNegoziazioneTest).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AuthorizationServerNegoziazioneTest extends AWSKmsTestEngine {

	public static final String API = "TestNegoziazioneAuthorizationServerAWSKMS";

	public static final String OP_DPOP = "NegoziazioneDPoP";
	public static final String OP_SIGNED_JWT = "NegoziazioneSignedJWT";

	@Test
	public void trustAll_noAlias() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheToken(logCore);
		Utils.testJson(logCore, API, "TLS-TrustAll-ClientNoAlias",
				null, null,
				"AWSKMSClient1", null, null);
	}

	@Test
	public void trust_alias() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheToken(logCore);
		Utils.testJson(logCore, API, "TLS-Trust-ServerAlias",
				null, null,
				"AWSKMSServer2", null, null);
	}

	@Test
	public void signedJWT() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheToken(logCore);
		// client assertion firmata con la chiave KMS di erogatore
		conKms(() -> Utils.testJson(logCore, API, OP_SIGNED_JWT,
				null, null,
				null, null, null),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void dpop() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheToken(logCore);
		// client assertion firmata con la chiave KMS di erogatore, prova DPoP con quella di client2
		conKms(() -> Utils.testJson(logCore, API, OP_DPOP,
				null, null,
				null, null, null),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void signedJWTChiaveDisabilitata() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheToken(logCore);
		try {
			chiaveDisabilitata(AWSKmsTestsuiteMock.KEY_EROGATORE, API, OP_SIGNED_JWT);
		}
		finally {
			org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheToken(logCore);
		}
	}

}
