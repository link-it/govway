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
 * AttributeAuthorityTest: attribute authority con client TLS e richiesta firmata tramite AWS KMS
 * (come pkcs11.x509.AttributeAuthorityTest).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AttributeAuthorityTest extends AWSKmsTestEngine {

	public static final String API = "TestAttributeAuthorityAWSKMS";

	private static final String ATTRIBUTI = "\"attributes\": [\"role1\",\"attrRole2\"]";
	private static final String OP_JWS_REQUEST = "JWSRequest";

	@Test
	public void trustAll_noAlias() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheTokenEAttributeAuthority(logCore);
		Utils.testJson(logCore, API, "TLS-TrustAll-ClientNoAlias",
				null, null,
				"AWSKMSClient1", ATTRIBUTI, null);
	}

	@Test
	public void trust_alias() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheTokenEAttributeAuthority(logCore);
		Utils.testJson(logCore, API, "TLS-Trust-ServerAlias",
				null, null,
				"AWSKMSServer2", ATTRIBUTI, null);
	}

	@Test
	public void jwsRequest() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheTokenEAttributeAuthority(logCore);
		// richiesta all'attribute authority firmata con la chiave KMS di erogatore
		conKms(() -> Utils.testJson(logCore, API, OP_JWS_REQUEST,
				null, null,
				null, null, null),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void jwsResponse() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheTokenEAttributeAuthority(logCore);
		// risposta dell'attribute authority (simulata da GovWay) firmata con la chiave KMS di soggetto2
		conKms(() -> Utils.testJson(logCore, API, "JWSResponse",
				null, null,
				null, null, null),
				AWSKmsTestsuiteMock.OP_SIGN);
	}

	@Test
	public void jwsRequestChiaveDisabilitata() throws Exception {
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheTokenEAttributeAuthority(logCore);
		try {
			// l'errore dell'attribute authority non interrompe la richiesta: si verifica il diagnostico
			chiaveDisabilitata(AWSKmsTestsuiteMock.KEY_EROGATORE, API, OP_JWS_REQUEST, HttpConstants.CONTENT_TYPE_JSON, false);
		}
		finally {
			org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheTokenEAttributeAuthority(logCore);
		}
	}
}
