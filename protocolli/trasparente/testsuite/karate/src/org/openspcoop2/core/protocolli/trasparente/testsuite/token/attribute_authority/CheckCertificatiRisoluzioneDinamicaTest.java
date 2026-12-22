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
package org.openspcoop2.core.protocolli.trasparente.testsuite.token.attribute_authority;

import static org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.*;

import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * Verifica dei certificati e della connettività (operazioni JMX utilizzate dalla console e dagli allarmi) delle Attribute Authority:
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
		verifyCheckDinamico(check("checkCertificatiConnettoreHttpsAttributeAuthority", "RD-AA-Https"), "${header:govway-testsuite-rd-ssl-location}");
	}
	@Test
	public void connettivitaHttpsDinamica() throws Exception {
		verifyConnettivitaDinamica(invokeJmx(JMX_CONFIGURAZIONE_PDD, "checkConnettoreAttributeAuthority", "RD-AA-Https"),
				"${header:govway-testsuite-rd-ssl-location}");
	}

	@Test
	public void rispostaTruststoreDinamico() throws Exception {
		verifyCheckDinamico(check("checkCertificatiAttributeAuthorityJwtRisposta", "RD-AA-Keystore"), "${header:govway-testsuite-rd-keystore");
	}
	private static final String CHECK_RISPOSTA = "checkCertificatiAttributeAuthorityJwtRisposta";
	@Test
	public void rispostaCrlDinamica() throws Exception {
		// CRL della firma della risposta definita con parti dinamiche
		verifyCheckDinamico(check(CHECK_RISPOSTA, "RD-AA-Crl"), "${header:govway-testsuite-rd-crl}");
	}
	@Test
	public void rispostaCrlStatica() throws Exception {
		// CRL statica che non revoca il certificato indicato: la CRL viene verificata e il certificato è valido
		verifyCheckOk(check(CHECK_RISPOSTA, "RD-AA-Crl-Statica"));
	}
	@Test
	public void rispostaCrlRevocato() throws Exception {
		// certificato revocato dalla CRL della firma
		verifyCheckErrore(check(CHECK_RISPOSTA, "RD-AA-Crl-Revocato"), "exampleclientrevocato", "Certificato non valido");
	}
	@Test
	public void rispostaCrlInesistente() throws Exception {
		verifyCheckErrore(check(CHECK_RISPOSTA, "RD-AA-Crl-Inesistente"), "/etc/govway/keys/xca/govway-testsuite-rd-inesistente.crl", "not exists");
	}
	@Test
	public void rispostaOcspRevocato() throws Exception {
		// policy OCSP della firma (alternativeCrlCheck: CRL applicata tramite il motore OCSP)
		verifyCheckErrore(check(CHECK_RISPOSTA, "RD-AA-Ocsp-Revocato"), "exampleclientrevocato", "Certificato non valido");
	}

	@Test
	public void richiestaKeystoreStatico() throws Exception {
		// il keystore di firma della richiesta non ammette parti dinamiche
		verifyCheckOk(check("checkCertificatiAttributeAuthorityJwtRichiesta", "RD-AA-Richiesta-Statico"));
	}

}
