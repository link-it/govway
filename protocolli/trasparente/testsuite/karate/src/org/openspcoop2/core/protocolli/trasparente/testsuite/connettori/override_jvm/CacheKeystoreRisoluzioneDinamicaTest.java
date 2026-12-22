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
package org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.override_jvm;

import static org.junit.Assert.assertEquals;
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
 * Configurazione dei keystore https dei connettori (connettori.httpsEndpoint.jvmConfigOverride.*) con il repository
 * o il nome del file di configurazione definiti tramite parti dinamiche: due richieste con due configurazioni diverse;
 * la cache dei keystore deve contenere i path risolti (file di configurazione e truststore indicato al suo interno), mai il template.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CacheKeystoreRisoluzioneDinamicaTest extends ConfigLoader {

	private static final String API = "TestHttpsOverrideJvmRisoluzioneDinamica";
	private static final String HDR_REPOSITORY = "govway-testsuite-https-repository";
	private static final String HDR_CONFIG = "govway-testsuite-https-config";
	private static final String TRUSTSTORE = "erogatore.jks";

	private final List<File> files = new ArrayList<>();

	@Before
	public void prepareTest() {
		Utils.resetCacheKeystore(logCore);
		Utils.resetCacheDatiRichieste(logCore);
	}
	@After
	public void cleanTest() {
		for (File f : this.files) {
			if(f.isDirectory()) {
				FileSystemUtilities.deleteDir(f);
			}
			else {
				FileSystemUtilities.deleteFile(f);
			}
		}
		this.files.clear();
	}

	@Test
	public void repository() throws Exception {
		File repoA = nuovoRepository();
		File repoB = nuovoRepository();
		invoke("repository", HDR_REPOSITORY, repoA.getAbsolutePath());
		invoke("repository", HDR_REPOSITORY, repoB.getAbsolutePath());
		Utils.verifyKeystoreCacheResolved(List.of(
				new File(repoA, "https.properties").getAbsolutePath(), new File(repoA, TRUSTSTORE).getAbsolutePath(),
				new File(repoB, "https.properties").getAbsolutePath(), new File(repoB, TRUSTSTORE).getAbsolutePath()));
	}

	@Test
	public void config() throws Exception {
		// file di configurazione nel repository fisso (/tmp), con un nome diverso per ogni richiesta
		File dirA = directory();
		File dirB = directory();
		File configA = config(new File("/tmp", "govway-testsuite-https-"+UUID.randomUUID().toString()+".properties"), dirA);
		File configB = config(new File("/tmp", "govway-testsuite-https-"+UUID.randomUUID().toString()+".properties"), dirB);
		invoke("config", HDR_CONFIG, configA.getName());
		invoke("config", HDR_CONFIG, configB.getName());
		Utils.verifyKeystoreCacheResolved(List.of(
				configA.getAbsolutePath(), new File(dirA, TRUSTSTORE).getAbsolutePath(),
				configB.getAbsolutePath(), new File(dirB, TRUSTSTORE).getAbsolutePath()));
	}

	/** Directory con la copia del truststore del server https */
	private File directory() throws Exception {
		File dir = Files.createTempDirectory("govway-testsuite-https-").toFile();
		this.files.add(dir);
		File truststore = new File(dir, TRUSTSTORE);
		Files.copy(new File(ConfigLoader.getGovwayCfgKeys(), TRUSTSTORE).toPath(), truststore.toPath(), StandardCopyOption.REPLACE_EXISTING);
		leggibile(truststore);
		if(!dir.setReadable(true, false) || !dir.setExecutable(true, false)) {
			logCore.warn("Impostazione dei permessi su "+dir.getAbsolutePath()+" non riuscita");
		}
		return dir;
	}
	/** Repository con il file di configurazione 'https.properties' che riferisce il truststore della stessa directory */
	private File nuovoRepository() throws Exception {
		File dir = directory();
		config(new File(dir, "https.properties"), dir);
		return dir;
	}
	private File config(File config, File dirTruststore) throws Exception {
		String content = "trustStoreLocation="+new File(dirTruststore, TRUSTSTORE).getAbsolutePath()+"\n"+
				"trustStorePassword=openspcoop\n"+
				"trustStoreType=jks\n"+
				"hostnameVerifier=false\n";
		FileSystemUtilities.writeFile(config, content.getBytes());
		leggibile(config);
		if(!this.files.contains(config) && !this.files.contains(config.getParentFile())) {
			this.files.add(config);
		}
		return config;
	}
	private void leggibile(File f) {
		if(!f.setReadable(true, false)) {
			logCore.warn("Impostazione dei permessi di lettura su "+f.getAbsolutePath()+" non riuscita");
		}
	}

	private void invoke(String azione, String header, String valore) throws Exception {
		HttpRequest request = new HttpRequest();
		request.setMethod(HttpRequestMethod.POST);
		request.setReadTimeout(120000);
		request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
		request.setContent(Bodies.getJson(Bodies.SMALL_SIZE).getBytes());
		request.addHeader(header, valore);
		request.setUrl(System.getProperty("govway_base_path") + "/SoggettoInternoTest/"+API+"/v1/"+azione);
		HttpResponse response = HttpUtilities.httpInvoke(request);
		String idTransazione = response.getHeaderFirstValue("GovWay-Transaction-ID");
		assertNotNull("GovWay-Transaction-ID", idTransazione);
		assertEquals("IdTransazione: "+idTransazione+" body: "+new String(response.getContent()), 200, response.getResultHTTPOperation());
	}

}
