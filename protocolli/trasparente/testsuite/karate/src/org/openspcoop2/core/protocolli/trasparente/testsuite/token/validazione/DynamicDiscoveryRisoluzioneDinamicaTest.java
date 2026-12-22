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

import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import java.io.File;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * Dynamic Discovery con parti dinamiche:
 * - nell'endpoint del documento di discovery: realm diversi devono ottenere ciascuno il proprio documento
 *   (la chiave di cache deve considerare l'endpoint risolto, anche con 'dynamicDiscovery.keyCache.useToken=false', default);
 * - negli endpoint restituiti dal documento (jwks_uri, introspection_endpoint, userinfo_endpoint).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class DynamicDiscoveryRisoluzioneDinamicaTest extends ConfigLoader {

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}

	@Test
	public void endpointDiscovery() throws Exception {
		File discoveryA = discoveryDocument(echoUrl(jwks(EROGATORE)), "-", "-");
		File discoveryB = discoveryDocument(echoUrl(jwks(SOGGETTO1)), "-", "-");

		discovery(EROGATORE, discoveryA);
		discovery(SOGGETTO1, discoveryB);
		discovery(EROGATORE, discoveryA);
		resetCacheRisoluzioneDinamica();
		discovery(SOGGETTO1, discoveryB);
		discovery(EROGATORE, discoveryA);
		discovery(SOGGETTO1, discoveryB);
	}
	private void discovery(Chiave chiave, File discovery) throws Exception {
		verifyOk(invoke("discovery", bearer(headers(HDR_DISCOVERY, discovery.getAbsolutePath()), jws(chiave))), chiave.getSubject());
	}

	@Test
	public void jwksUriDinamico() throws Exception {
		// unico documento di discovery il cui jwks_uri contiene una parte dinamica
		File discovery = discoveryDocument(ECHO_HTTP+"?destFile=${header:"+HDR_KEYSTORE+"}&destFileContentType=application/json", "-", "-");
		File jwksA = jwks(EROGATORE);
		File jwksB = jwks(SOGGETTO1);

		jwksUri(EROGATORE, discovery, jwksA);
		jwksUri(SOGGETTO1, discovery, jwksB);
		jwksUri(EROGATORE, discovery, jwksA);
	}
	private void jwksUri(Chiave chiave, File discovery, File jwks) throws Exception {
		verifyOk(invoke("discovery", bearer(headers(HDR_DISCOVERY, discovery.getAbsolutePath(), HDR_KEYSTORE, jwks.getAbsolutePath()), jws(chiave))), chiave.getSubject());
	}

	@Test
	public void introspectionEndpointDinamico() throws Exception {
		File discovery = discoveryDocument("-",
				ECHO_HTTP+"?destFile=${header:"+HDR_INTROSPECTION+"}&destFileContentType=application/json&existsQueryParameters="+TOKEN_PARAM_ATTESO, "-");
		File rispostaA = introspectionResponse(EROGATORE.getSubject());
		File rispostaB = introspectionResponse(SOGGETTO1.getSubject());

		introspection(discovery, rispostaA, EROGATORE.getSubject());
		introspection(discovery, rispostaB, SOGGETTO1.getSubject());
		introspection(discovery, rispostaA, EROGATORE.getSubject());
	}
	private void introspection(File discovery, File risposta, String subject) throws Exception {
		verifyOk(invoke("discovery-introspection", bearer(headers(HDR_DISCOVERY, discovery.getAbsolutePath(),
				HDR_INTROSPECTION, risposta.getAbsolutePath()), opaco())), subject);
	}

	@Test
	public void userInfoEndpointDinamico() throws Exception {
		File discovery = discoveryDocument("-", "-",
				ECHO_HTTP+"?destFile=${header:"+HDR_USERINFO+"}&destFileContentType=application/json");
		File rispostaA = userInfoResponse(EROGATORE.getSubject());
		File rispostaB = userInfoResponse(SOGGETTO1.getSubject());

		userInfo(discovery, rispostaA, EROGATORE.getSubject());
		userInfo(discovery, rispostaB, SOGGETTO1.getSubject());
		userInfo(discovery, rispostaA, EROGATORE.getSubject());
	}
	private void userInfo(File discovery, File risposta, String subject) throws Exception {
		verifyOk(invoke("discovery-userinfo", bearer(headers(HDR_DISCOVERY, discovery.getAbsolutePath(),
				HDR_USERINFO, risposta.getAbsolutePath()), opaco())), subject);
	}

}
