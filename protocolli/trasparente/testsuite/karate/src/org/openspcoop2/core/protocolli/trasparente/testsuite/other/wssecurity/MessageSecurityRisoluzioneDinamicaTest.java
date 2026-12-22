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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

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
 * Message security (WS-Security, XML, JOSE) con i path dei keystore e dei truststore definiti tramite parti dinamiche.
 *
 * Ogni azione è una fruizione che invoca l'erogazione su GovWay: la fruizione firma/cifra la richiesta e verifica/decifra la risposta,
 * l'erogazione verifica/decifra la richiesta e firma/cifra la risposta. I keystore sono riferiti come '${header:govway-testsuite-ms-dir}/FILE':
 * la stessa azione viene invocata con due directory diverse e la cache dei keystore deve contenere i path risolti di entrambe,
 * mai il template.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class MessageSecurityRisoluzioneDinamicaTest extends ConfigLoader {

	private static final String HDR_DIR = "govway-testsuite-ms-dir";

	private static final String API_WSS = "TestMessageSecurityRisoluzioneDinamicaWSS";
	private static final String API_XML = "TestMessageSecurityRisoluzioneDinamicaXml";
	private static final String API_JOSE = "TestMessageSecurityRisoluzioneDinamicaJose";

	private static final List<String> WSS_KEYSTORE = List.of("soggetto1_noPassStore.jks", "soggetto1_noPassStore.p12", "soggetto1_noPassStore_noPassKey.jks", "soggetto1_noPassStore_noPassKey.p12");
	private static final List<String> SOGGETTO1_EROGATORE = List.of("erogatore.jks", "soggetto1.jks");

	private final List<File> dirs = new ArrayList<>();

	@Before
	public void prepareTest() {
		Utils.resetCacheKeystore(logCore);
		Utils.resetCacheDatiRichieste(logCore);
	}
	@After
	public void cleanTest() {
		for (File dir : this.dirs) {
			FileSystemUtilities.deleteDir(dir);
		}
		this.dirs.clear();
	}


	// *** WS-Security ***

	@Test
	public void wssSignature() throws Exception {
		test(API_WSS, "signature", WSS_KEYSTORE);
	}
	@Test
	public void wssEncrypt() throws Exception {
		test(API_WSS, "encrypt", WSS_KEYSTORE);
	}
	@Test
	public void wssSignatureEncrypt() throws Exception {
		test(API_WSS, "signature-encrypt", List.of("soggetto1_noPassStore.p12", "soggetto1_noPassStore_noPassKey.p12"));
	}
	@Test
	public void wssSamlBearer() throws Exception {
		test(API_WSS, "saml-bearer", WSS_KEYSTORE);
	}
	@Test
	public void wssSamlHolderOfKey() throws Exception {
		test(API_WSS, "saml-holder-of-key", WSS_KEYSTORE);
	}
	@Test
	public void wssSamlSenderVouches() throws Exception {
		test(API_WSS, "saml-sender-vouches", WSS_KEYSTORE);
	}


	// *** XML Signature e XML Encryption ***

	@Test
	public void xmlSignature() throws Exception {
		test(API_XML, "signature", SOGGETTO1_EROGATORE);
	}
	@Test
	public void xmlEncrypt() throws Exception {
		test(API_XML, "encrypt", SOGGETTO1_EROGATORE);
	}


	// *** JOSE ***

	@Test
	public void joseSignature() throws Exception {
		test(API_JOSE, "signature", SOGGETTO1_EROGATORE);
	}
	@Test
	public void joseEncrypt() throws Exception {
		test(API_JOSE, "encrypt", SOGGETTO1_EROGATORE);
	}
	@Test
	public void joseSignatureKeyPair() throws Exception {
		// le coppie di chiavi sono salvate in cache con il solo path della chiave privata (la chiave pubblica è determinata dalla privata)
		List<String> chiaviInCache = List.of("keyPair-test-rsa-pkcs1-encrypted.jwks", "keyPair-test-rsa.jwks",
				"keyPair-test.rsa.pkcs1.privateKey.pem", "keyPair-test.rsa.pkcs1_encrypted.privateKey.pem");
		List<String> keystore = new ArrayList<>(chiaviInCache);
		keystore.add("keyPair-test.rsa.pkcs1_encrypted.publicKey.pem");
		keystore.add("keyPair-test.rsa.publicKey.pem");
		test(API_JOSE, "signature-keypair", keystore, chiaviInCache);
	}


	private void test(String api, String azione, List<String> keystore) throws Exception {
		test(api, azione, keystore, keystore);
	}
	/** Stessa azione con due directory diverse: entrambe le richieste vanno a buon fine e la cache contiene i path risolti di entrambe */
	private void test(String api, String azione, List<String> keystore, List<String> chiaviInCache) throws Exception {
		File dirA = copia(keystore);
		File dirB = copia(keystore);
		invoke(api, azione, dirA);
		invoke(api, azione, dirB);
		List<String> paths = new ArrayList<>();
		for (String k : chiaviInCache) {
			paths.add(new File(dirA, k).getAbsolutePath());
			paths.add(new File(dirB, k).getAbsolutePath());
		}
		Utils.verifyKeystoreCacheResolved(paths);
	}

	/** Nuova directory con le copie dei keystore indicati */
	private File copia(List<String> keystore) throws Exception {
		File dir = Files.createTempDirectory("govway-testsuite-ms-").toFile();
		this.dirs.add(dir);
		for (String k : keystore) {
			File dest = new File(dir, k);
			Files.copy(new File(ConfigLoader.getGovwayCfgKeys(), k).toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
			if(!dest.setReadable(true, false)) {
				logCore.warn("Impostazione dei permessi di lettura su "+dest.getAbsolutePath()+" non riuscita");
			}
		}
		if(!dir.setReadable(true, false) || !dir.setExecutable(true, false)) {
			logCore.warn("Impostazione dei permessi su "+dir.getAbsolutePath()+" non riuscita");
		}
		return dir;
	}

	private void invoke(String api, String azione, File dir) throws Exception {
		HttpRequest request = new HttpRequest();
		request.setMethod(HttpRequestMethod.POST);
		request.setReadTimeout(120000);
		if(API_WSS.equals(api)) {
			request.setContentType(HttpConstants.CONTENT_TYPE_SOAP_1_1);
			request.addHeader(HttpConstants.SOAP11_MANDATORY_HEADER_HTTP_SOAP_ACTION, azione);
			request.setContent(Bodies.getSOAPEnvelope11(Bodies.SMALL_SIZE).getBytes());
		}
		else if(API_XML.equals(api)) {
			request.setContentType(HttpConstants.CONTENT_TYPE_XML);
			request.setContent(Bodies.getXML(Bodies.SMALL_SIZE).getBytes());
		}
		else {
			request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
			request.setContent(Bodies.getJson(Bodies.SMALL_SIZE).getBytes());
		}
		request.addHeader(HDR_DIR, dir.getAbsolutePath());
		request.setUrl(System.getProperty("govway_base_path") + "/out/SoggettoInternoTestFruitore/SoggettoInternoTest/"+api+"/v1/"+azione);
		HttpResponse response = HttpUtilities.httpInvoke(request);
		String idTransazione = response.getHeaderFirstValue("GovWay-Transaction-ID");
		assertNotNull("GovWay-Transaction-ID", idTransazione);
		assertEquals("IdTransazione: "+idTransazione+" body: "+new String(response.getContent()), 200, response.getResultHTTPOperation());
	}

}
