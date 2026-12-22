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

import org.junit.Assert;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * Verifica dei certificati (operazioni JMX utilizzate dalla console e dagli allarmi) del message security WSS con più configurazioni
 * di keystore nello stesso flusso: verifica della firma (soggetto1.jks, solo certificati) e decifratura (chiave privata 'erogatore'
 * di erogatore.jks) in ricezione, firma e cifratura in invio. Ogni keystore deve essere verificato con il proprio alias e la propria password.
 * Sono coperti anche i formati storici: separatore di default dei riferimenti, parametri senza riferimento (un solo keystore)
 * e keystore definiti in file properties esterni.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiFlussiMultipliTest extends ConfigLoader {

	private static final String KEYSTORE_INESISTENTE = "/etc/govway/keys/govway-testsuite-rd-inesistente-decrypt.jks";

	private static String verifica(String api) throws Exception {
		return checkCertificati(JMX_CONFIGURAZIONE_PDD, "checkCertificatiMessageSecurityErogazioneById", readIdServizio(api));
	}
	private static void verifyCheckErrore(String esito, String valoreAtteso) {
		Assert.assertTrue("Esito atteso ERROR: "+esito, esito!=null && esito.startsWith("ERROR"));
		Assert.assertTrue("Valore '"+valoreAtteso+"' non presente nell'esito: "+esito, esito.contains(valoreAtteso));
	}

	@Test
	public void firmaCifratura() throws Exception {
		verifyCheckOk(verifica("TestVerificaCertificatiMSRicezione"));
	}
	@Test
	public void firmaCifraturaKeystoreDecifraturaInesistente() throws Exception {
		// il keystore della decifratura, prima ignorato, viene verificato
		verifyCheckErrore(verifica("TestVerificaCertificatiMSRicezioneKo"), KEYSTORE_INESISTENTE);
	}
	@Test
	public void firmaCifraturaSeparatoreDefault() throws Exception {
		verifyCheckOk(verifica("TestVerificaCertificatiMSSeparatoreDefault"));
	}
	@Test
	public void storicoSenzaRiferimento() throws Exception {
		verifyCheckOk(verifica("TestVerificaCertificatiMSStorico"));
	}
	@Test
	public void storicoSenzaRiferimentoKeystoreInesistente() throws Exception {
		verifyCheckErrore(verifica("TestVerificaCertificatiMSStoricoKo"), KEYSTORE_INESISTENTE);
	}
	@Test
	public void storicoFileProperties() throws Exception {
		// keystore definiti in file properties esterni: non letti dalla verifica
		verifyCheckOk(verifica("TestVerificaCertificatiMSPropFile"));
	}

}
