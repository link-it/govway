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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import java.io.File;
import java.util.List;
import java.util.UUID;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Bodies;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Utils;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;

/**
 * Policy di negoziazione con il path del keystore di firma del JWT, del keystore DPoP e del truststore dell'endpoint https
 * definiti tramite parti dinamiche. Le richieste hanno gli stessi claim (stesso token in cache): ogni richiesta deve comunque
 * utilizzare il proprio keystore risolto (path corretti: token negoziato; path inesistente: errore) e la cache dei keystore
 * deve contenere i path risolti, mai il template.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class NegoziazioneRisoluzioneDinamicaTest extends ConfigLoader {

	private static final String API = "TestConnettoreHttpsRisoluzioneDinamica";

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
		// risposte dell'endpoint di negoziazione (TestService/echo): token salvati nei file riportati nelle policy
		fileFisso("negoziazione-token", "json", token("Bearer"));
		fileFisso("negoziazione-token-dpop", "json", token("DPoP"));
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}

	private static String token(String tipo) {
		return "{\"access_token\":\"rd-access-token-"+UUID.randomUUID().toString()+"\",\"token_type\":\""+tipo+"\",\"expires_in\":3600}";
	}

	@Test
	public void keystoreFirma() throws Exception {
		sequenza("negoziazione-firma", "govway-testsuite-rd-negoziazione-keystore", copy(SOGGETTO1.getFile()), copy(SOGGETTO1.getFile()));
	}

	@Test
	public void keystoreDPoP() throws Exception {
		sequenza("negoziazione-dpop", "govway-testsuite-rd-dpop-keystore", copy(EROGATORE.getFile()), copy(EROGATORE.getFile()));
	}

	@Test
	public void truststoreHttps() throws Exception {
		// il truststore dell'endpoint non concorre alla chiave della cache dei token (non cambia il token ottenuto):
		// la cache dei token viene svuotata prima di ogni richiesta, che quindi negozia sempre un nuovo token
		sequenza("negoziazione-https", "govway-testsuite-rd-ssl-location", copy(TRUSTSTORE_SSL), copy(TRUSTSTORE_SSL), true);
	}

	private static void sequenza(String azione, String header, File a, File b) throws Exception {
		sequenza(azione, header, a, b, false);
	}
	/**
	 * Copia A (token negoziato), copia B (token negoziato), path inesistente (errore); la cache contiene i path risolti delle due copie.
	 * Senza svuotare la cache dei token, il path risolto deve concorrere alla chiave: altrimenti la seconda e la terza richiesta
	 * otterrebbero il token negoziato dalla prima, senza utilizzare il proprio keystore.
	 */
	private static void sequenza(String azione, String header, File a, File b, boolean resetCacheToken) throws Exception {
		resetCacheToken(resetCacheToken);
		assertEquals(200, invoke(azione, header, a.getAbsolutePath()));
		resetCacheToken(resetCacheToken);
		assertEquals(200, invoke(azione, header, b.getAbsolutePath()));
		resetCacheToken(resetCacheToken);
		assertNotEquals(200, invoke(azione, header, pathInesistente(".jks")));
		Utils.verifyKeystoreCacheResolved(List.of(a.getAbsolutePath(), b.getAbsolutePath()));
	}
	private static void resetCacheToken(boolean reset) {
		if(reset) {
			Utils.resetCacheToken(logCore);
		}
	}

	private static int invoke(String azione, String header, String valore) throws Exception {
		HttpRequest request = new HttpRequest();
		request.setMethod(HttpRequestMethod.POST);
		request.setReadTimeout(120000);
		request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
		request.setContent(Bodies.getJson(Bodies.SMALL_SIZE).getBytes());
		request.addHeader(header, valore);
		request.setUrl(System.getProperty("govway_base_path") + "/SoggettoInternoTest/"+API+"/v1/"+azione);
		HttpResponse response = HttpUtilities.httpInvoke(request);
		assertNotNull("GovWay-Transaction-ID", response.getHeaderFirstValue("GovWay-Transaction-ID"));
		return response.getResultHTTPOperation();
	}

}
