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
package org.openspcoop2.core.protocolli.trasparente.testsuite.pkcs11.x509;

import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * Keystore su HSM PKCS11: verifica dei certificati delle configurazioni statiche (esito OK) e connettore https con il tipo
 * del keystore definito tramite una parte dinamica (verifica non effettuabile; a runtime keystore HSM risolto per ogni richiesta).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiRisoluzioneDinamicaTest extends ConfigLoader {

	@Test
	public void configurazioniStatiche() throws Exception {
		CheckCertificatiHsmEngine.verificaConfigurazioniStatiche("PKCS11", "TestWSSecurity");
	}

	@Test
	public void tipoKeystoreDinamico() throws Exception {
		CheckCertificatiHsmEngine.verificaTipoDinamico();
	}

	@Test
	public void runtimeTipoKeystoreDinamico() throws Exception {
		CheckCertificatiHsmEngine.verificaRuntime("pkcs11-client1", "pkcs11-client2", "pkcs11-inesistente");
	}

}
