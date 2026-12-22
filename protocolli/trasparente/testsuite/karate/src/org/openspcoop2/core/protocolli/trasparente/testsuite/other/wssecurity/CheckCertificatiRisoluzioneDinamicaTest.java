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
package org.openspcoop2.core.protocolli.trasparente.testsuite.other.wssecurity;

import static org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.*;

import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * Verifica dei certificati (operazioni JMX utilizzate dalla console e dagli allarmi) del message security di erogazioni e fruizioni
 * con i keystore riferiti tramite parti dinamiche (${header:govway-testsuite-ms-dir}/FILE): non verificabili, segnalati come warning.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiRisoluzioneDinamicaTest extends ConfigLoader {

	private static final String DIR = "${header:govway-testsuite-ms-dir}/";

	private static void verifica(String api) throws Exception {
		verifyCheckDinamico(checkCertificati(JMX_CONFIGURAZIONE_PDD, "checkCertificatiMessageSecurityErogazioneById", readIdServizio(api)), DIR);
		verifyCheckDinamico(checkCertificati(JMX_CONFIGURAZIONE_PDD, "checkCertificatiMessageSecurityFruizioneById", readIdFruitore(api)), DIR);
	}

	@Test
	public void wss() throws Exception {
		verifica("TestMessageSecurityRisoluzioneDinamicaWSS");
	}
	@Test
	public void xml() throws Exception {
		verifica("TestMessageSecurityRisoluzioneDinamicaXml");
	}
	@Test
	public void jose() throws Exception {
		verifica("TestMessageSecurityRisoluzioneDinamicaJose");
	}

}
