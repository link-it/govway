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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Bodies;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Utils;
import org.openspcoop2.utils.resources.FileSystemUtilities;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;

/**
 * Connettori https con il path del truststore e del keystore client definiti tramite parti dinamiche:
 * ogni richiesta utilizza il proprio path risolto (path corretti: richiesta inoltrata; path inesistente: errore di consegna)
 * e la cache dei keystore contiene i path risolti, mai il template.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ConnettoreHttpsRisoluzioneDinamicaTest extends ConfigLoader {

	private static final String API = "TestConnettoreHttpsRisoluzioneDinamica";
	private static final String API_FRUIZIONE = "TestConnettoreHttpsRisoluzioneDinamicaFruizione";
	private static final String HDR_SSL_LOCATION = "govway-testsuite-rd-ssl-location";
	private static final String HDR_CLIENT_LOCATION = "govway-testsuite-rd-client-location";
	/** truststore del server https (porte 8445 e 8444) */
	private static final String TRUSTSTORE = "erogatore.jks";
	/** keystore client accettato dal server https con autenticazione client (porta 8444) */
	private static final String KEYSTORE_CLIENT = "soggetto1.jks";

	private final List<File> files = new ArrayList<>();

	@Before
	public void prepareTest() {
		Utils.resetCacheKeystore(logCore);
		Utils.resetCacheDatiRichieste(logCore);
	}
	@After
	public void cleanTest() {
		for (File f : this.files) {
			FileSystemUtilities.deleteFile(f);
		}
		this.files.clear();
	}

	@Test
	public void erogazioneTruststore() throws Exception {
		sequenza(erogazione("truststore"), HDR_SSL_LOCATION, TRUSTSTORE);
	}

	@Test
	public void erogazioneKeystoreClient() throws Exception {
		sequenza(erogazione("keystore"), HDR_CLIENT_LOCATION, KEYSTORE_CLIENT);
	}

	@Test
	public void fruizioneTruststore() throws Exception {
		sequenza(System.getProperty("govway_base_path") + "/out/SoggettoInternoTestFruitore/SoggettoInternoTest/"+API_FRUIZIONE+"/v1/truststore",
				HDR_SSL_LOCATION, TRUSTSTORE);
	}

	private static String erogazione(String azione) {
		return System.getProperty("govway_base_path") + "/SoggettoInternoTest/"+API+"/v1/"+azione;
	}

	/** Copia A (inoltrata), copia B (inoltrata), path inesistente (errore); la cache contiene i path risolti delle due copie */
	private void sequenza(String url, String header, String keystore) throws Exception {
		File a = copia(keystore);
		File b = copia(keystore);
		assertEquals(200, invoke(url, header, a.getAbsolutePath()));
		assertEquals(200, invoke(url, header, b.getAbsolutePath()));
		assertNotEquals(200, invoke(url, header, "/tmp/govway-testsuite-rd-inesistente-"+UUID.randomUUID().toString()+".jks"));
		Utils.verifyKeystoreCacheResolved(List.of(a.getAbsolutePath(), b.getAbsolutePath()));
	}

	private File copia(String keystore) throws Exception {
		File f = File.createTempFile("govway-testsuite-rd-", ".jks");
		this.files.add(f);
		Files.copy(new File(ConfigLoader.getGovwayCfgKeys(), keystore).toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
		if(!f.setReadable(true, false)) {
			logCore.warn("Impostazione dei permessi di lettura su "+f.getAbsolutePath()+" non riuscita");
		}
		return f;
	}

	private static int invoke(String url, String header, String valore) throws Exception {
		HttpRequest request = new HttpRequest();
		request.setMethod(HttpRequestMethod.POST);
		request.setReadTimeout(120000);
		request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
		request.setContent(Bodies.getJson(Bodies.SMALL_SIZE).getBytes());
		request.addHeader(header, valore);
		request.setUrl(url);
		HttpResponse response = HttpUtilities.httpInvoke(request);
		assertNotNull("GovWay-Transaction-ID", response.getHeaderFirstValue("GovWay-Transaction-ID"));
		return response.getResultHTTPOperation();
	}

}
