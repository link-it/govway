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
package org.openspcoop2.core.protocolli.modipa.testsuite;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Simulatore AWS KMS (porta 8098) dei test ModI con chiavi in AWS KMS. Il simulatore e il client KMS sono codice
 * Java 21, mentre la testsuite ModI gira con Java 11: il simulatore viene quindi avviato in un processo Java 21
 * dedicato (org.openspcoop2.utils.security.aws.test.AWSKmsTestsuiteMockServer) e comandato tramite il suo servizio
 * HTTP di controllo. Lo avviano e lo fermano i runner '*AWSKmsTest'; i feature lo usano (Java.type) per disabilitare
 * le chiavi e verificare le chiamate KMS.
 * <p>
 * Proprietà in testsuite.properties:
 * <ul>
 * <li>awskms_mock_java: JDK 21 (cartella o eseguibile 'java') con cui avviare il simulatore (obbligatoria);</li>
 * <li>awskms_mock_govway_home: sorgenti di GovWay compilati, con i jar in core/dist/ (quelli usati anche dalla
 * testsuite) e lib/ (default: tre livelli sopra la cartella della testsuite);</li>
 * <li>awskms_mock_keys_dir: cartella dei keystore di test (default /etc/govway/keys);</li>
 * <li>awskms_mock_control_port: porta del servizio di controllo (default 8099).</li>
 * </ul>
 * Le chiavi sono quelle dei keystore 'awskms-*' installati come descritto nella testsuite karate del profilo
 * trasparente (protocolli/trasparente/testsuite/karate/awskms).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSKmsMock {

	private AWSKmsMock() {}

	public static final String KEY_CLIENT1 = "alias/govway-test-client1";
	public static final String KEY_EROGATORE = "alias/govway-test-erogatore";
	public static final String KEY_ES256 = "alias/govway-test-es256";

	private static final String MAIN_CLASS = "org.openspcoop2.utils.security.aws.test.AWSKmsTestsuiteMockServer";
	private static final String LOG_FILE = "log/awskms-mock.log";
	private static final long START_TIMEOUT_MS = 60000;
	private static final int OK = 200;

	private static Process process;
	private static String controlUrl;

	private static String property(String name, String defaultValue) {
		String v = ConfigLoader.prop.getProperty(name);
		if (v == null || v.trim().isEmpty()) {
			return defaultValue;
		}
		return v.trim();
	}

	private static String java() {
		String v = property("awskms_mock_java", null);
		if (v == null) {
			throw new IllegalStateException("Proprietà 'awskms_mock_java' (JDK 21 per il simulatore AWS KMS) non indicata in testsuite.properties");
		}
		File f = new File(v);
		if (f.isDirectory()) {
			f = new File(f, "bin" + File.separator + "java");
		}
		if (!f.canExecute()) {
			throw new IllegalStateException("Proprietà 'awskms_mock_java': '" + f.getAbsolutePath() + "' non è un eseguibile java");
		}
		return f.getAbsolutePath();
	}

	private static String classpath() throws IOException {
		File home = new File(property("awskms_mock_govway_home", new File(System.getProperty("user.dir"), "../../..").getPath()));
		File dist = new File(home, "core" + File.separator + "dist");
		File lib = new File(home, "lib");
		if (!dist.isDirectory() || !lib.isDirectory()) {
			throw new IllegalStateException("Proprietà 'awskms_mock_govway_home': '" + home.getCanonicalPath() + "' non contiene le cartelle core/dist e lib");
		}
		List<String> jars = new ArrayList<>();
		// in core/dist solo i jar di primo livello: le sottocartelle contengono gli stessi moduli suddivisi
		jars.addAll(jar(dist, 1));
		jars.addAll(jar(lib, Integer.MAX_VALUE));
		return String.join(File.pathSeparator, jars);
	}

	private static List<String> jar(File dir, int profondita) throws IOException {
		try (Stream<Path> s = Files.walk(dir.toPath(), profondita)) {
			return s.filter(p -> p.toString().endsWith(".jar")).map(Path::toString).sorted().collect(Collectors.toList());
		}
	}

	public static synchronized void start() throws Exception {
		if (process != null) {
			return;
		}
		String port = property("awskms_mock_control_port", "8099");
		controlUrl = "http://127.0.0.1:" + port + "/awskms/";
		ProcessBuilder pb = new ProcessBuilder(java(), "-cp", classpath(), MAIN_CLASS, property("awskms_mock_keys_dir", "/etc/govway/keys"), port);
		File log = new File(LOG_FILE);
		pb.redirectErrorStream(true);
		pb.redirectOutput(ProcessBuilder.Redirect.to(log));
		process = pb.start();
		long limite = System.currentTimeMillis() + START_TIMEOUT_MS;
		while (System.currentTimeMillis() < limite) {
			if (!process.isAlive()) {
				process = null;
				throw new IllegalStateException("Simulatore AWS KMS terminato all'avvio, vedi " + log.getAbsolutePath());
			}
			if (invoke("ping") == OK) {
				return;
			}
			Thread.sleep(500);
		}
		stop();
		throw new IllegalStateException("Simulatore AWS KMS non pronto entro " + START_TIMEOUT_MS + " ms, vedi " + log.getAbsolutePath());
	}

	public static synchronized void stop() {
		if (process == null) {
			return;
		}
		try {
			invoke("stop");
			if (!process.waitFor(10, TimeUnit.SECONDS)) {
				process.destroyForcibly();
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			process.destroyForcibly();
		} finally {
			process = null;
		}
	}

	/** Disabilita (true) o riabilita (false) la chiave KMS indicata. */
	public static synchronized void setChiaveDisabilitata(String keyId, boolean disabilitata) {
		check("disable?keyId=" + URLEncoder.encode(keyId, StandardCharsets.UTF_8) + "&value=" + disabilitata);
	}

	/** Segna le richieste KMS ricevute finora. */
	public static synchronized void reset() {
		check("reset");
	}

	/** Verifica che dall'ultimo {@link #reset()} GovWay abbia chiamato KMS con ultima operazione 'Sign' (firma SigV4 corretta). */
	public static synchronized void verificaFirma() {
		check("verify?ops=Sign");
	}

	private static void check(String op) {
		StringBuilder msg = new StringBuilder();
		int code = invoke(op, msg);
		if (code != OK) {
			throw new AssertionError("Simulatore AWS KMS, operazione '" + op + "': " + code + " " + msg);
		}
	}

	private static int invoke(String op) {
		return invoke(op, new StringBuilder());
	}

	private static int invoke(String op, StringBuilder msg) {
		try {
			HttpURLConnection c = (HttpURLConnection) URI.create(controlUrl + op).toURL().openConnection();
			c.setConnectTimeout(2000);
			c.setReadTimeout(10000);
			int code = c.getResponseCode();
			try (InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream()) {
				if (is != null) {
					msg.append(new String(is.readAllBytes(), StandardCharsets.UTF_8));
				}
			}
			return code;
		} catch (IOException e) {
			msg.append(e.getMessage());
			return -1;
		}
	}

}
