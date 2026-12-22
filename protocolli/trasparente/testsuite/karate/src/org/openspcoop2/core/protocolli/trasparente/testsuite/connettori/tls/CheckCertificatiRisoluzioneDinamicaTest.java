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
package org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.tls;

import static org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.*;

import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * Verifica dei certificati e della connettività (operazioni JMX utilizzate dalla console e dagli allarmi) dei connettori https
 * di erogazioni e fruizioni: i keystore con valori definiti tramite parti dinamiche non sono verificabili e vengono segnalati,
 * quelli statici continuano ad essere verificati.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiRisoluzioneDinamicaTest extends ConfigLoader {

	private static final String APPLICATIVO = "__gw_SoggettoInternoTest/gw_TestConnettoreHttpsRisoluzioneDinamica/v1__Specific";
	private static final String CHECK_HTTPS = "checkCertificatiConnettoreHttpsById";
	private static final String CHECK_CONNETTIVITA = "checkConnettoreById";

	/** connettore dell'applicativo dell'azione indicata (Specific1=truststore, Specific2=keystore, Specific6=truststore-statico) */
	private static String connettore(int specific) {
		return readIdConnettoreApplicativo(APPLICATIVO+specific);
	}

	// *** Erogazione ***

	@Test
	public void erogazioneTruststoreDinamico() throws Exception {
		verifyCheckDinamico(checkCertificati(JMX_CONFIGURAZIONE_PDD, CHECK_HTTPS, connettore(1)), "${header:govway-testsuite-rd-ssl-location}");
		verifyConnettivitaDinamica(invokeJmx(JMX_CONFIGURAZIONE_PDD, CHECK_CONNETTIVITA, connettore(1)), "${header:govway-testsuite-rd-ssl-location}");
	}

	@Test
	public void erogazioneKeystoreClientDinamico() throws Exception {
		verifyCheckDinamico(checkCertificati(JMX_CONFIGURAZIONE_PDD, CHECK_HTTPS, connettore(2)), "${header:govway-testsuite-rd-client-location}");
		verifyConnettivitaDinamica(invokeJmx(JMX_CONFIGURAZIONE_PDD, CHECK_CONNETTIVITA, connettore(2)), "${header:govway-testsuite-rd-client-location}");
	}

	@Test
	public void erogazioneStatico() throws Exception {
		verifyCheckOk(checkCertificati(JMX_CONFIGURAZIONE_PDD, CHECK_HTTPS, connettore(6)));
		verifyConnettivitaOk(invokeJmx(JMX_CONFIGURAZIONE_PDD, CHECK_CONNETTIVITA, connettore(6)));
	}

	// *** Fruizione (connettore del fruitore nel registro) ***

	@Test
	public void fruizioneTruststoreDinamico() throws Exception {
		String id = readIdConnettoreFruitore("TestConnettoreHttpsRisoluzioneDinamicaFruizione");
		verifyCheckDinamico(checkCertificati(JMX_ACCESSO_REGISTRO_SERVIZI, CHECK_HTTPS, id), "${header:govway-testsuite-rd-ssl-location}");
		verifyConnettivitaDinamica(invokeJmx(JMX_ACCESSO_REGISTRO_SERVIZI, CHECK_CONNETTIVITA, id), "${header:govway-testsuite-rd-ssl-location}");
	}

}
