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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.*;

import java.util.List;

import org.openspcoop2.core.protocolli.trasparente.testsuite.Bodies;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Utils;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;

/**
 * Verifiche comuni ai keystore su HSM (PKCS11 e AWS KMS):
 * - verifica dei certificati (operazioni JMX utilizzate dalla console e dagli allarmi) delle configurazioni statiche su HSM: esito OK;
 *   il path convenzionale 'HSM-&lt;tipo&gt;' non deve essere confuso con un path dinamico;
 * - connettore https con il tipo del keystore (e quindi il path 'HSM-&lt;tipo&gt;') definito tramite una parte dinamica:
 *   verifica non effettuabile (warning) e, a runtime, keystore HSM risolto per ogni richiesta.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiHsmEngine {

	private CheckCertificatiHsmEngine() {}

	private static final String API = "TestConnettoreHttpsRisoluzioneDinamica";
	private static final String APPLICATIVO_HSM = "__gw_SoggettoInternoTest/gw_"+API+"/v1__Specific7";
	private static final String HDR_HSM = "govway-testsuite-rd-hsm";

	private static String check(String metodo, String policy) throws Exception {
		return checkCertificati(JMX_CONFIGURAZIONE_PDD, metodo, policy);
	}

	/** Configurazioni statiche su HSM (prefisso delle policy 'PKCS11' o 'AWSKMS' e API di message security): la verifica continua ad essere effettuata */
	public static void verificaConfigurazioniStatiche(String prefisso, String apiMessageSecurity) throws Exception {
		verifyCheckOk(check("checkCertificatiConnettoreHttpsTokenPolicyValidazione", prefisso+"-TLS-Trust-ServerAlias"));
		verifyCheckOk(check("checkCertificatiValidazioneJwtTokenPolicyValidazione", prefisso+"-ValidazioneJWS"));
		verifyCheckOk(check("checkCertificatiValidazioneJwtTokenPolicyValidazione", prefisso+"-ValidazioneJWE"));
		verifyCheckOk(check("checkCertificatiForwardToJwtTokenPolicyValidazione", prefisso+"-ForwardJWS"));
		verifyCheckOk(check("checkCertificatiConnettoreHttpsTokenPolicyNegoziazione", prefisso+"-TLS-Trust-ServerAlias"));
		verifyCheckOk(check("checkCertificatiSignedJwtTokenPolicyNegoziazione", prefisso+"-NegoziazioneSignedJWT"));
		verifyCheckOk(check("checkCertificatiDpopJwtTokenPolicyNegoziazione", prefisso+"-NegoziazioneDPoP"));
		verifyCheckOk(check("checkCertificatiConnettoreHttpsAttributeAuthority", prefisso+"-TLS-Trust-ServerAlias"));
		// keystore client HSM senza alias, che contiene anche chiavi segrete: vengono considerate solamente le coppie di chiavi
		verifyCheckOk(check("checkCertificatiConnettoreHttpsTokenPolicyValidazione", prefisso+"-TLS-TrustAll-ClientNoAlias"));
		verifyCheckOk(check("checkCertificatiConnettoreHttpsTokenPolicyNegoziazione", prefisso+"-TLS-TrustAll-ClientNoAlias"));
		verifyCheckOk(check("checkCertificatiConnettoreHttpsAttributeAuthority", prefisso+"-TLS-TrustAll-ClientNoAlias"));
		verifyCheckOk(check("checkCertificatiAttributeAuthorityJwtRichiesta", prefisso+"-JwsRequest"));
		verifyCheckOk(check("checkCertificatiAttributeAuthorityJwtRisposta", prefisso+"-JwsResponse"));
		// message security di tutte le azioni dell'API (firma, cifratura, firma e cifratura, SAML): nei flussi con più configurazioni
		// (es. verifica della firma con erogatore.jks e decifratura con l'HSM) ogni keystore viene verificato con il proprio alias
		verifyCheckOk(checkCertificati(JMX_CONFIGURAZIONE_PDD, "checkCertificatiMessageSecurityErogazioneById", readIdServizio(apiMessageSecurity)));
		verifyCheckOk(checkCertificati(JMX_CONFIGURAZIONE_PDD, "checkCertificatiMessageSecurityFruizioneById", readIdFruitore(apiMessageSecurity)));
	}

	/** Connettore https con il tipo del keystore HSM dinamico: verifica dei certificati e della connettività non effettuabili */
	public static void verificaTipoDinamico() throws Exception {
		String id = readIdConnettoreApplicativo(APPLICATIVO_HSM);
		verifyCheckDinamico(checkCertificati(JMX_CONFIGURAZIONE_PDD, "checkCertificatiConnettoreHttpsById", id), "${header:"+HDR_HSM+"}");
		verifyConnettivitaDinamica(invokeJmx(JMX_CONFIGURAZIONE_PDD, "checkConnettoreById", id), "${header:"+HDR_HSM+"}");
	}

	/**
	 * A runtime il keystore client HSM viene risolto per ogni richiesta: due keystore HSM (tipoA e tipoB) inoltrati,
	 * un tipo inesistente rifiutato; la cache dei keystore contiene i path risolti 'HSM-tipoA' e 'HSM-tipoB'.
	 */
	public static void verificaRuntime(String tipoA, String tipoB, String tipoInesistente) throws Exception {
		Utils.resetCacheKeystore(org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader.getLoggerCore());
		Utils.resetCacheDatiRichieste(org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader.getLoggerCore());
		assertEquals(200, invoke(tipoA));
		assertEquals(200, invoke(tipoB));
		assertNotEquals(200, invoke(tipoInesistente));
		Utils.verifyKeystoreCacheResolved(List.of("HSM-"+tipoA, "HSM-"+tipoB));
	}
	private static int invoke(String tipo) throws Exception {
		HttpRequest request = new HttpRequest();
		request.setMethod(HttpRequestMethod.POST);
		request.setReadTimeout(120000);
		request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
		request.setContent(Bodies.getJson(Bodies.SMALL_SIZE).getBytes());
		request.addHeader(HDR_HSM, tipo);
		request.setUrl(System.getProperty("govway_base_path") + "/SoggettoInternoTest/"+API+"/v1/hsm-tipo-dinamico");
		HttpResponse response = HttpUtilities.httpInvoke(request);
		assertNotNull("GovWay-Transaction-ID", response.getHeaderFirstValue("GovWay-Transaction-ID"));
		return response.getResultHTTPOperation();
	}

}
