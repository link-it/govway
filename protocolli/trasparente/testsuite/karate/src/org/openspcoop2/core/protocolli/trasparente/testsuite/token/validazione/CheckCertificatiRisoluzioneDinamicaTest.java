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
package org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione;

import static org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.*;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.fileFisso;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.jwksContent;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.deleteFiles;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.EROGATORE;

import org.junit.After;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * Verifica dei certificati e della connettività (operazioni JMX utilizzate dalla console e dagli allarmi) delle token policy di validazione:
 * i keystore con valori definiti tramite parti dinamiche non sono verificabili e vengono segnalati come warning,
 * quelli statici continuano ad essere verificati.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiRisoluzioneDinamicaTest extends ConfigLoader {

	@After
	public void cleanTest() {
		deleteFiles();
	}

	private static String check(String metodo, String policy) throws Exception {
		return checkCertificati(JMX_CONFIGURAZIONE_PDD, metodo, policy);
	}

	// *** Connettore https (introspection, userinfo, dynamic discovery) ***

	private static final String CHECK_HTTPS = "checkCertificatiConnettoreHttpsTokenPolicyValidazione";

	@Test
	public void connettoreHttpsTruststoreDinamico() throws Exception {
		verifyCheckDinamico(check(CHECK_HTTPS, "RD-Introspection-Https"), "${header:govway-testsuite-rd-ssl-location}");
	}
	@Test
	public void connettoreHttpsCrlDinamica() throws Exception {
		verifyCheckDinamico(check(CHECK_HTTPS, "RD-Introspection-Https-Crl"), "${header:govway-testsuite-rd-ssl-crl}");
	}
	@Test
	public void connettoreHttpsKeystoreClientDinamico() throws Exception {
		verifyCheckDinamico(check(CHECK_HTTPS, "RD-Introspection-HttpsClient"), "${header:govway-testsuite-rd-client-");
	}
	@Test
	public void connettoreHttpsStatico() throws Exception {
		// path statici: il solo algoritmo del trust manager è dinamico e non riguarda la verifica dei certificati
		verifyCheckOk(check(CHECK_HTTPS, "RD-Introspection-Https-Algoritmo"));
	}
	@Test
	public void connettivitaHttpsDinamica() throws Exception {
		verifyConnettivitaDinamica(invokeJmx(JMX_CONFIGURAZIONE_PDD, "checkConnettoreTokenPolicyValidazione", "RD-Introspection-Https"),
				"${header:govway-testsuite-rd-ssl-location}");
		verifyConnettivitaDinamica(invokeJmx(JMX_CONFIGURAZIONE_PDD, "checkConnettoreTokenPolicyValidazione", "RD-Introspection-Https-Algoritmo"),
				"${header:govway-testsuite-rd-ssl-algorithm}");
	}


	// *** Validazione JWT ***

	private static final String CHECK_JWT = "checkCertificatiValidazioneJwtTokenPolicyValidazione";

	@Test
	public void validazioneJwtTruststoreDinamico() throws Exception {
		verifyCheckDinamico(check(CHECK_JWT, "RD-JWS-Keystore-File"), "${header:govway-testsuite-rd-keystore");
	}
	@Test
	public void validazioneJweKeystoreDinamico() throws Exception {
		verifyCheckDinamico(check(CHECK_JWT, "RD-JWE-Keystore-File"), "${header:govway-testsuite-rd-keystore");
	}
	@Test
	public void validazioneJwtCrlDinamica() throws Exception {
		// la CRL utilizzata per la verifica del certificato di firma non fa parte della verifica dei certificati della validazione JWT
		// (neanche se statica): il truststore, statico, viene verificato
		verifyCheckOk(check(CHECK_JWT, "RD-JWS-Crl"));
	}
	@Test
	public void validazioneJwtTipoDinamico() throws Exception {
		// path statico, tipo del keystore dinamico
		verifyCheckDinamico(check(CHECK_JWT, "RD-Tipo-Dinamico"), "${header:govway-testsuite-rd-keystore-type}");
	}
	@Test
	public void validazioneJwtStatico() throws Exception {
		fileFisso("statico-jws", "jwks", jwksContent(EROGATORE));
		verifyCheckOk(check(CHECK_JWT, "RD-Statico-JWS"));
	}


	// *** Inoltro delle informazioni raccolte (il keystore non ammette parti dinamiche) ***

	@Test
	public void forwardStatico() throws Exception {
		verifyCheckOk(check("checkCertificatiForwardToJwtTokenPolicyValidazione", "RD-Forward-Statico"));
	}

}
