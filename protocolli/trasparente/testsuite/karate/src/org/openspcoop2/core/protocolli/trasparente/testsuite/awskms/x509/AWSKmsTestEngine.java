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

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.utils.security.aws.test.AWSKmsTestsuiteMock;
import org.openspcoop2.utils.transport.http.HttpConstants;

/**
 * Base dei test 'awskms.x509': avvia il simulatore AWS KMS per la classe di test e offre le verifiche sulle chiamate
 * KMS e il caso negativo con la chiave disabilitata.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public abstract class AWSKmsTestEngine extends ConfigLoader {

	protected static AWSKmsTestsuiteMock mock;

	@BeforeClass
	public static void startMock() throws Exception {
		mock = new AWSKmsTestsuiteMock(ConfigLoader.getGovwayCfgKeys());
	}

	@AfterClass
	public static void stopMock() {
		if(mock!=null) {
			mock.close();
			mock = null;
		}
	}

	/** Esegue il test e verifica che GovWay abbia chiamato KMS, con ultima operazione tra quelle attese. */
	protected static void conKms(TestKms test, String... operazioniAttese) throws Exception {
		mock.reset();
		test.run();
		mock.verificaChiamate(operazioniAttese);
	}

	/**
	 * Caso negativo: con la chiave KMS disabilitata l'operazione fallisce e il diagnostico riporta l'errore KMS.
	 * @param erroreAtteso true se la richiesta deve terminare con un errore (false se GovWay prosegue, es. attribute authority)
	 */
	protected static void chiaveDisabilitata(String keyId, String api, String operazione, String contentType, boolean erroreAtteso) throws Exception {
		mock.setDisabled(keyId, true);
		try {
			Utils.testChiaveDisabilitata(logCore, api, operazione, contentType, erroreAtteso);
		}
		finally {
			mock.setDisabled(keyId, false);
		}
	}
	protected static void chiaveDisabilitata(String keyId, String api, String operazione) throws Exception {
		chiaveDisabilitata(keyId, api, operazione, HttpConstants.CONTENT_TYPE_JSON, true);
	}

	/** Invocazione verificata da {@link #conKms(TestKms, String...)}. */
	@FunctionalInterface
	protected interface TestKms {
		void run() throws Exception;
	}

}
