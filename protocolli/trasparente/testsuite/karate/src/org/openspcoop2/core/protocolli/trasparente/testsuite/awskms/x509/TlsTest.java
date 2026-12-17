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

/**
 * TlsTest: autenticazione client TLS con chiavi in AWS KMS (come pkcs11.x509.TlsTest); l'erogazione identifica
 * l'applicativo dal certificato client.
 * Le chiamate KMS non si verificano per singolo test e manca il caso con la chiave disabilitata: con la ripresa della
 * sessione TLS l'handshake può non richiedere una nuova firma.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class TlsTest extends AWSKmsTestEngine {

	public static final String API = "TestTLSAWSKMS";
	public static final String TRUST_NO_KEY_ALIAS = "Trust-NoKeyAlias";

	@Test
	public void trustAll_keyServerAlias() throws Exception {
		Utils.testJson(logCore, API, "TrustAll-KeyServerAlias",
				null, null,
				"AWSKMSServer", null, null);
	}
	@Test
	public void trustAll_keyServerAlias2() throws Exception {
		Utils.testJson(logCore, API, "TrustAll-KeyServer2Alias",
				null, null,
				"AWSKMSServer2", null, null);
	}

	@Test
	public void trust_keyServerAlias() throws Exception {
		Utils.testJson(logCore, API, "Trust-KeyServerAlias",
				null, null,
				"AWSKMSServer", null, null);
	}
	@Test
	public void trust_keyServerAlias2() throws Exception {
		Utils.testJson(logCore, API, "Trust-KeyServer2Alias",
				null, null,
				"AWSKMSServer2", null, null);
	}

	@Test
	public void trustAll_noKeyAlias() throws Exception {
		Utils.testJson(logCore, API, "TrustAll-NoKeyAlias",
				null, null,
				"AWSKMSClient1", null, null);
	}
	@Test
	public void trust_noKeyAlias() throws Exception {
		Utils.testJson(logCore, API, TRUST_NO_KEY_ALIAS,
				null, "L'applicativo AWSKMSClient2 (soggetto gw/SoggettoInternoTestFruitore) non è autorizzato ad invocare il servizio gw/"+API+" (versione:1) erogato da gw/SoggettoInternoTest",
				"AWSKMSClient2", null, null);
	}

	@Test
	public void keyAliasUpperCase() throws Exception {
		// alias 'CLIENT1': GovWay usa l'alias del keystore senza distinguere maiuscole e minuscole
		Utils.testJson(logCore, API, "KeyAliasUpperCase",
				null, null,
				"AWSKMSClient1", null, null);
	}

}
