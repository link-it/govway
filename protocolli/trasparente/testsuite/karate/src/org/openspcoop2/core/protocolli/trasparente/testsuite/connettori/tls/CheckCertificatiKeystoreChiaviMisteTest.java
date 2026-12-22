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
import static org.junit.Assert.assertNotNull;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.Key;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;

import javax.crypto.KeyGenerator;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Bodies;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;

/**
 * Connettore https con keystore client senza alias che contiene, oltre alla coppia di chiavi, una chiave segreta (PKCS12 generato dal test):
 * a runtime viene utilizzata la coppia di chiavi e la verifica dei certificati deve ignorare le chiavi segrete, invece di segnalare un errore.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiKeystoreChiaviMisteTest extends ConfigLoader {

	private static final String KEYSTORE = "/tmp/govway-testsuite-keystore-chiavi-miste.p12";
	private static final String PS = "openspcoop";
	private static final String APPLICATIVO = "__gw_SoggettoInternoTest/gw_TestConnettoreHttpsRisoluzioneDinamica/v1__Specific8";
	private static final String AZIONE = "keystore-chiavi-miste";

	@BeforeClass
	public static void creaKeystore() throws Exception {
		KeyStore sorgente = KeyStore.getInstance("JKS");
		try(FileInputStream fin = new FileInputStream("/etc/govway/keys/soggetto1.jks")){
			sorgente.load(fin, "openspcoopjks".toCharArray());
		}
		Key key = sorgente.getKey("soggetto1", PS.toCharArray());
		Certificate[] chain = sorgente.getCertificateChain("soggetto1");

		KeyStore ks = KeyStore.getInstance("PKCS12");
		ks.load(null, null);
		// la chiave segreta precede la coppia di chiavi
		KeyGenerator kg = KeyGenerator.getInstance("AES");
		kg.init(256);
		ks.setEntry("chiave-segreta", new KeyStore.SecretKeyEntry(kg.generateKey()), new KeyStore.PasswordProtection(PS.toCharArray()));
		ks.setKeyEntry("soggetto1", (PrivateKey) key, PS.toCharArray(), chain);
		File f = new File(KEYSTORE);
		try(FileOutputStream fout = new FileOutputStream(f)){
			ks.store(fout, PS.toCharArray());
		}
		// GovWay potrebbe essere eseguito con un utente diverso da quello della testsuite
		boolean readable = f.setReadable(true, false);
		assertEquals(true, readable);
		resetCacheKeystore(getLoggerCore());
	}
	@AfterClass
	public static void eliminaKeystore() throws Exception {
		java.nio.file.Files.deleteIfExists(new File(KEYSTORE).toPath());
	}

	@Test
	public void verificaCertificati() throws Exception {
		verifyCheckOk(checkCertificati(JMX_CONFIGURAZIONE_PDD, "checkCertificatiConnettoreHttpsById", readIdConnettoreApplicativo(APPLICATIVO)));
	}

	@Test
	public void verificaConnettivita() throws Exception {
		verifyConnettivitaOk(invokeJmx(JMX_CONFIGURAZIONE_PDD, "checkConnettoreById", readIdConnettoreApplicativo(APPLICATIVO)));
	}

	@Test
	public void runtime() throws Exception {
		HttpRequest request = new HttpRequest();
		request.setMethod(HttpRequestMethod.POST);
		request.setReadTimeout(120000);
		request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
		request.setContent(Bodies.getJson(Bodies.SMALL_SIZE).getBytes());
		request.setUrl(System.getProperty("govway_base_path") + "/SoggettoInternoTest/TestConnettoreHttpsRisoluzioneDinamica/v1/"+AZIONE);
		HttpResponse response = HttpUtilities.httpInvoke(request);
		assertNotNull("GovWay-Transaction-ID", response.getHeaderFirstValue("GovWay-Transaction-ID"));
		assertEquals(200, response.getResultHTTPOperation());
	}

}
