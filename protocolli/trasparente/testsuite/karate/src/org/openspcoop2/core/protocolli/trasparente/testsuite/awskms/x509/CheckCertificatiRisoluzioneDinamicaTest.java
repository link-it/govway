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
import org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509.CheckCertificatiHsmEngine;

/**
 * Keystore su AWS KMS (simulatore): verifica dei certificati delle configurazioni statiche (esito OK) e connettore https con il tipo
 * del keystore definito tramite una parte dinamica (verifica non effettuabile; a runtime keystore risolto per ogni richiesta).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiRisoluzioneDinamicaTest extends AWSKmsTestEngine {

	@Test
	public void configurazioniStatiche() throws Exception {
		CheckCertificatiHsmEngine.verificaConfigurazioniStatiche("AWSKMS", "TestWSSecurityAWSKMS");
	}

	@Test
	public void tipoKeystoreDinamico() throws Exception {
		CheckCertificatiHsmEngine.verificaTipoDinamico();
	}

	@Test
	public void runtimeTipoKeystoreDinamico() throws Exception {
		CheckCertificatiHsmEngine.verificaRuntime("awskms-client1", "awskms-client2", "awskms-inesistente");
	}

}
