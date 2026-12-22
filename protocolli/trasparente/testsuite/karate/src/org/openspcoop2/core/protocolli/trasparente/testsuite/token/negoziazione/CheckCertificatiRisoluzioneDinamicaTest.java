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
package org.openspcoop2.core.protocolli.trasparente.testsuite.token.negoziazione;

import static org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.*;

import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * Verifica dei certificati e della connettività (operazioni JMX utilizzate dalla console e dagli allarmi) delle token policy di negoziazione:
 * i keystore con valori definiti tramite parti dinamiche non sono verificabili e vengono segnalati come warning,
 * quelli statici continuano ad essere verificati.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiRisoluzioneDinamicaTest extends ConfigLoader {

	private static String check(String metodo, String policy) throws Exception {
		return checkCertificati(JMX_CONFIGURAZIONE_PDD, metodo, policy);
	}

	@Test
	public void connettoreHttpsTruststoreDinamico() throws Exception {
		verifyCheckDinamico(check("checkCertificatiConnettoreHttpsTokenPolicyNegoziazione", "RD-Negoziazione-Https"), "${header:govway-testsuite-rd-ssl-location}");
	}
	@Test
	public void connettivitaHttpsDinamica() throws Exception {
		verifyConnettivitaDinamica(invokeJmx(JMX_CONFIGURAZIONE_PDD, "checkConnettoreTokenPolicyNegoziazione", "RD-Negoziazione-Https"),
				"${header:govway-testsuite-rd-ssl-location}");
	}

	@Test
	public void signedJwtKeystoreDinamico() throws Exception {
		verifyCheckDinamico(check("checkCertificatiSignedJwtTokenPolicyNegoziazione", "RD-Negoziazione-Firma"), "${header:govway-testsuite-rd-negoziazione-keystore}");
	}
	@Test
	public void signedJwtKeystoreStatico() throws Exception {
		verifyCheckOk(check("checkCertificatiSignedJwtTokenPolicyNegoziazione", "RD-Negoziazione-Https"));
	}

	@Test
	public void dpopKeystoreDinamico() throws Exception {
		verifyCheckDinamico(check("checkCertificatiDpopJwtTokenPolicyNegoziazione", "RD-Negoziazione-DPoP"), "${header:govway-testsuite-rd-dpop-keystore}");
	}

}
