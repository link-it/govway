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
package org.openspcoop2.utils.security.aws.test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Avvia {@link AWSKmsTestsuiteMock} in un processo Java 21 dedicato, per le testsuite che girano con una JVM che non
 * può caricarlo (es. la testsuite karate del profilo ModI, eseguita con Java 11). Oltre al simulatore KMS (porta
 * {@value AWSKmsTestsuiteMock#PORT}) espone su 127.0.0.1 un servizio HTTP di controllo:
 * <ul>
 * <li>GET /awskms/ping: 200 quando il simulatore è pronto;</li>
 * <li>GET /awskms/disable?keyId=..&amp;value=true|false: disabilita o riabilita la chiave KMS;</li>
 * <li>GET /awskms/reset: segna le richieste KMS ricevute finora;</li>
 * <li>GET /awskms/verify?ops=Sign[,Decrypt]: 200 se dall'ultimo reset GovWay ha chiamato KMS con firma SigV4
 * corretta e ultima operazione tra quelle indicate, 409 altrimenti (con il motivo);</li>
 * <li>GET /awskms/stop: arresta il processo.</li>
 * </ul>
 * Argomenti: cartella dei keystore di test e, facoltativa, porta del servizio di controllo (default {@value #CONTROL_PORT}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSKmsTestsuiteMockServer {

	/** Porta di default del servizio di controllo. */
	public static final int CONTROL_PORT = 8099;

	private static final String HOST = "127.0.0.1";
	private static final String CONTEXT = "/awskms/";

	private final AWSKmsTestsuiteMock mock;
	private final HttpServer control;
	private final CountDownLatch stop = new CountDownLatch(1);

	public AWSKmsTestsuiteMockServer(String keysDir, int controlPort) throws Exception {
		this.mock = new AWSKmsTestsuiteMock(keysDir);
		this.control = HttpServer.create(new InetSocketAddress(HOST, controlPort), 0);
		this.control.createContext(CONTEXT, this::handle);
		this.control.start();
	}

	private void handle(HttpExchange ex) throws IOException {
		String op = ex.getRequestURI().getPath().substring(CONTEXT.length());
		Map<String, String> q = query(ex.getRequestURI().getRawQuery());
		int status = 200;
		String body = "ok";
		try {
			switch (op) {
			case "ping" -> { /* pronto */ }
			case "disable" -> this.mock.setDisabled(required(q, "keyId"), Boolean.parseBoolean(required(q, "value")));
			case "reset" -> this.mock.reset();
			case "verify" -> this.mock.verificaChiamate(required(q, "ops").split(","));
			case "stop" -> { /* dopo la risposta */ }
			default -> {
				status = 404;
				body = "operation '" + op + "' unknown";
			}
			}
		} catch (AssertionError e) {
			status = 409;
			body = e.getMessage();
		} catch (RuntimeException e) {
			status = 400;
			body = e.getMessage();
		}
		byte[] b = (body == null ? "" : body).getBytes(StandardCharsets.UTF_8);
		ex.sendResponseHeaders(status, b.length);
		try (OutputStream os = ex.getResponseBody()) {
			os.write(b);
		}
		if ("stop".equals(op)) {
			this.stop.countDown();
		}
	}

	private static String required(Map<String, String> q, String name) {
		String v = q.get(name);
		if (v == null || v.isEmpty()) {
			throw new IllegalArgumentException("parameter '" + name + "' required");
		}
		return v;
	}

	private static Map<String, String> query(String raw) {
		Map<String, String> m = new HashMap<>();
		if (raw != null) {
			for (String p : raw.split("&")) {
				int i = p.indexOf('=');
				if (i > 0) {
					m.put(URLDecoder.decode(p.substring(0, i), StandardCharsets.UTF_8), URLDecoder.decode(p.substring(i + 1), StandardCharsets.UTF_8));
				}
			}
		}
		return m;
	}

	/** Attende la richiesta di arresto, poi chiude il simulatore e il servizio di controllo. */
	public void awaitStop() throws InterruptedException {
		try {
			this.stop.await();
		} finally {
			this.control.stop(0);
			this.mock.close();
		}
	}

	public static void main(String[] args) throws Exception {
		if (args.length < 1) {
			throw new IllegalArgumentException("Usage: " + AWSKmsTestsuiteMockServer.class.getName() + " <keysDir> [controlPort]");
		}
		int port = args.length > 1 ? Integer.parseInt(args[1]) : CONTROL_PORT;
		new AWSKmsTestsuiteMockServer(args[0], port).awaitStop();
	}

}
