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
package org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.opzioni_avanzate;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Proxy HTTP minimale che gestisce solamente i tunnel https (CONNECT) e si comporta come alcuni proxy reali (es. mitmproxy 5.x):
 * a un CONNECT privo di credenziali valide risponde 407 e chiude subito la connessione, senza segnalarlo con 'Connection: close'.
 * Un client che attende il 407 per fornire le credenziali ripete il CONNECT su una connessione ormai chiusa e fallisce;
 * le credenziali devono quindi essere inviate già nel primo CONNECT.
 *
 * @author Andrea Poli (poli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class HttpProxyTunnelServer implements Closeable {

	private static final String PROXY_AUTHORIZATION = "proxy-authorization:";
	private static final int MAX_HEADER_SIZE = 65536;

	private final ServerSocket serverSocket;
	private final String expectedAuthorization;
	private final List<Socket> sockets = new CopyOnWriteArrayList<>();
	private final AtomicInteger connectSenzaCredenziali = new AtomicInteger();
	private final AtomicInteger connectCredenzialiErrate = new AtomicInteger();
	private final AtomicInteger connectAutenticati = new AtomicInteger();
	private volatile boolean stop = false;

	public HttpProxyTunnelServer(int port, String username, String ps) throws IOException {
		this.expectedAuthorization = "Basic " + Base64.getEncoder().encodeToString((username + ":" + ps).getBytes(StandardCharsets.UTF_8));
		this.serverSocket = new ServerSocket();
		this.serverSocket.setReuseAddress(true);
		this.serverSocket.bind(new InetSocketAddress("localhost", port));
		Thread t = new Thread(this::accept, "HttpProxyTunnelServer-" + port);
		t.setDaemon(true);
		t.start();
	}

	public int getConnectSenzaCredenziali() {
		return this.connectSenzaCredenziali.get();
	}
	public int getConnectCredenzialiErrate() {
		return this.connectCredenzialiErrate.get();
	}
	public int getConnectAutenticati() {
		return this.connectAutenticati.get();
	}

	private void accept() {
		while (!this.stop) {
			try {
				Socket client = this.serverSocket.accept();
				this.sockets.add(client);
				Thread t = new Thread(() -> handle(client), "HttpProxyTunnelServer-client");
				t.setDaemon(true);
				t.start();
			} catch (IOException e) {
				// server chiuso
			}
		}
	}

	private void handle(Socket client) {
		try {
			String head = readHead(client.getInputStream());
			String[] lines = head.split("\r\n");
			String[] requestLine = lines[0].split(" ");
			if (requestLine.length < 2 || !"CONNECT".equalsIgnoreCase(requestLine[0])) {
				writeAndClose(client, "HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\n\r\n");
				return;
			}
			String authorization = getProxyAuthorization(lines);
			if (authorization == null) {
				this.connectSenzaCredenziali.incrementAndGet();
				writeAndClose(client, "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"proxy\"\r\nContent-Length: 0\r\n\r\n");
				return;
			}
			if (!this.expectedAuthorization.equals(authorization)) {
				this.connectCredenzialiErrate.incrementAndGet();
				writeAndClose(client, "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"proxy\"\r\nContent-Length: 0\r\n\r\n");
				return;
			}
			this.connectAutenticati.incrementAndGet();
			tunnel(client, requestLine[1]);
		} catch (Exception e) {
			closeQuietly(client);
		}
	}

	private static String getProxyAuthorization(String[] lines) {
		for (int i = 1; i < lines.length; i++) {
			if (lines[i].toLowerCase(Locale.ROOT).startsWith(PROXY_AUTHORIZATION)) {
				return lines[i].substring(PROXY_AUTHORIZATION.length()).trim();
			}
		}
		return null;
	}

	private void tunnel(Socket client, String target) throws IOException {
		int separator = target.lastIndexOf(':');
		Socket backend = new Socket(target.substring(0, separator), Integer.parseInt(target.substring(separator + 1)));
		this.sockets.add(backend);
		OutputStream clientOut = client.getOutputStream();
		clientOut.write("HTTP/1.1 200 Connection established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
		clientOut.flush();
		Thread t = new Thread(() -> pipe(backend, client), "HttpProxyTunnelServer-pipe");
		t.setDaemon(true);
		t.start();
		pipe(client, backend);
	}

	private static void pipe(Socket from, Socket to) {
		try {
			InputStream in = from.getInputStream();
			OutputStream out = to.getOutputStream();
			byte[] buffer = new byte[8192];
			int read;
			while ((read = in.read(buffer)) != -1) {
				out.write(buffer, 0, read);
				out.flush();
			}
		} catch (IOException e) {
			// connessione chiusa
		} finally {
			closeQuietly(from);
			closeQuietly(to);
		}
	}

	private static String readHead(InputStream in) throws IOException {
		ByteArrayOutputStream bout = new ByteArrayOutputStream();
		int b;
		int match = 0;
		byte[] end = { '\r', '\n', '\r', '\n' };
		while ((b = in.read()) != -1) {
			bout.write(b);
			match = (b == end[match]) ? match + 1 : (b == end[0] ? 1 : 0);
			if (match == end.length) {
				break;
			}
			if (bout.size() > MAX_HEADER_SIZE) {
				throw new IOException("Header troppo grandi");
			}
		}
		return bout.toString(StandardCharsets.US_ASCII);
	}

	private static void writeAndClose(Socket client, String response) throws IOException {
		// la connessione viene chiusa senza 'Connection: close', come fanno alcuni proxy dopo un 407
		OutputStream out = client.getOutputStream();
		out.write(response.getBytes(StandardCharsets.US_ASCII));
		out.flush();
		client.close();
	}

	private static void closeQuietly(Closeable c) {
		try {
			c.close();
		} catch (IOException e) {
			// ignore
		}
	}

	@Override
	public void close() throws IOException {
		this.stop = true;
		this.serverSocket.close();
		for (Socket s : this.sockets) {
			closeQuietly(s);
		}
	}
}
