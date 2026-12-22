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
package org.openspcoop2.pdd.core.token.test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Properties;

import org.openspcoop2.security.SecurityException;
import org.openspcoop2.security.message.jose.JOSECostanti;
import org.openspcoop2.security.message.jose.JOSEUtils;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.slf4j.Logger;

/**
 * Verifica che {@link JOSEUtils#readHttpStore} scarichi il keystore tramite il proxy indicato nelle proprietà
 * (tipo, hostname, porta, credenziali).
 *
 * Il keystore è esposto su una porta locale non in ascolto: è raggiungibile solamente tramite il proxy di test,
 * che registra la richiesta ricevuta e le credenziali fornite.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class JOSEUtilsHttpStoreProxyTest {

	public static final String TEST_PROXY = "proxy";
	public static final String TEST_PROXY_TIPO_HTTPS = "proxyTipoHttps";
	public static final String TEST_PROXY_AUTENTICAZIONE = "proxyAutenticazione";
	public static final String TEST_PROXY_AUTENTICAZIONE_CREDENZIALI_ERRATE = "proxyAutenticazioneCredenzialiErrate";

	private static final String CONTENUTO = "{\"keys\":[{\"kty\":\"oct\",\"kid\":\"test-proxy\",\"k\":\"dGVzdA\"}]}";
	private static final String USERNAME = "utente-proxy";
	private static final String PS = "ps-proxy-123456";
	private static final String PS_ERRATA = "ps-errata";
	private static final String HOST = "127.0.0.1";

	public static void main(String[] args) throws Exception {
		test(args[0]);
	}

	public static void test(String tipo) throws Exception {

		Logger log = LoggerWrapperFactory.getLogger(JOSEUtilsHttpStoreProxyTest.class);

		boolean autenticazione = TEST_PROXY_AUTENTICAZIONE.equals(tipo) || TEST_PROXY_AUTENTICAZIONE_CREDENZIALI_ERRATE.equals(tipo);

		String url = "http://"+HOST+":"+getPortaNonInAscolto()+"/test/jwks.json";

		try(ProxyServer proxy = new ProxyServer(autenticazione ? USERNAME : null, PS)){

			Properties p = new Properties();
			p.put(JOSECostanti.ID_PROXY_TYPE, TEST_PROXY_TIPO_HTTPS.equals(tipo) ? "https" : "http");
			p.put(JOSECostanti.ID_PROXY_HOSTNAME, HOST);
			p.put(JOSECostanti.ID_PROXY_PORT, proxy.getPort()+"");
			if(autenticazione) {
				p.put(JOSECostanti.ID_PROXY_USERNAME, USERNAME);
				p.put(JOSECostanti.ID_PROXY_PASSWORD, TEST_PROXY_AUTENTICAZIONE_CREDENZIALI_ERRATE.equals(tipo) ? PS_ERRATA : PS);
			}
			p.put(JOSECostanti.ID_TRUSTSTORE_SSL_KEYSTORE_CONNECTION_TIMEOUT, "5000");
			p.put(JOSECostanti.ID_TRUSTSTORE_SSL_KEYSTORE_READ_TIMEOUT, "5000");

			if(TEST_PROXY_AUTENTICAZIONE_CREDENZIALI_ERRATE.equals(tipo)) {
				verificaCredenzialiErrate(log, p, url, proxy);
			}
			else {
				byte[] content = JOSEUtils.readHttpStore(p, null, url, log, true, true);
				if(content==null || !CONTENUTO.equals(new String(content, StandardCharsets.UTF_8))) {
					throw new TestException("Contenuto ricevuto non atteso: "+(content!=null ? new String(content, StandardCharsets.UTF_8) : null));
				}
				verificaRichiestaProxy(url, proxy);
				if(autenticazione) {
					verificaCredenziali(proxy, USERNAME+":"+PS);
				}
			}
		}
	}

	private static void verificaCredenzialiErrate(Logger log, Properties p, String url, ProxyServer proxy) throws Exception {
		try {
			JOSEUtils.readHttpStore(p, null, url, log, true, true);
			throw new TestException("Atteso errore di autenticazione verso il proxy");
		}catch(SecurityException e) {
			if(e.getMessage()==null || !e.getMessage().contains("returnCode:407")) {
				throw new TestException("Atteso errore di autenticazione verso il proxy (407), ottenuto: "+e.getMessage(), e);
			}
		}
		verificaRichiestaProxy(url, proxy);
		verificaCredenziali(proxy, USERNAME+":"+PS_ERRATA);
	}

	private static void verificaRichiestaProxy(String url, ProxyServer proxy) throws TestException {
		String requestLine = proxy.getRequestLine();
		if(requestLine==null || !requestLine.startsWith("GET "+url+" ")) {
			throw new TestException("Il proxy non ha ricevuto la richiesta del keystore '"+url+"' (request line: "+requestLine+")");
		}
	}
	private static void verificaCredenziali(ProxyServer proxy, String attese) throws TestException {
		String ricevute = proxy.getCredenziali();
		if(!attese.equals(ricevute)) {
			throw new TestException("Credenziali ricevute dal proxy '"+ricevute+"' diverse da quelle attese '"+attese+"'");
		}
	}

	private static int getPortaNonInAscolto() throws IOException {
		try(ServerSocket s = new ServerSocket(0, 1, InetAddress.getByName(HOST))){
			return s.getLocalPort();
		}
	}


	/** Proxy http minimale: risponde a ogni richiesta con il contenuto del keystore, o con 407 se le credenziali non sono quelle attese */
	private static class ProxyServer implements AutoCloseable {

		private final ServerSocket serverSocket;
		private final Thread thread;
		private final String authorizationAttesa;
		private volatile String requestLine;
		private volatile String credenziali;

		ProxyServer(String username, String ps) throws IOException {
			this.serverSocket = new ServerSocket(0, 10, InetAddress.getByName(HOST));
			this.authorizationAttesa = username!=null ? "Basic "+Base64.getEncoder().encodeToString((username+":"+ps).getBytes(StandardCharsets.UTF_8)) : null;
			this.thread = new Thread(this::serve, "JOSEUtilsHttpStoreProxyTest-proxy");
			this.thread.setDaemon(true);
			this.thread.start();
		}

		int getPort() {
			return this.serverSocket.getLocalPort();
		}
		String getRequestLine() {
			return this.requestLine;
		}
		String getCredenziali() {
			return this.credenziali;
		}

		private void serve() {
			while(!this.serverSocket.isClosed()) {
				try(Socket socket = this.serverSocket.accept()){
					socket.setSoTimeout(5000);
					gestisci(socket);
				}catch(IOException e) {
					// socket chiuso al termine del test
				}
			}
		}

		private void gestisci(Socket socket) throws IOException {
			BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.ISO_8859_1));
			this.requestLine = reader.readLine();
			String authorization = null;
			String line = reader.readLine();
			while(line!=null && !line.isEmpty()) {
				int index = line.indexOf(':');
				if(index>0 && "proxy-authorization".equalsIgnoreCase(line.substring(0, index).trim())) {
					authorization = line.substring(index+1).trim();
				}
				line = reader.readLine();
			}
			if(authorization!=null && authorization.startsWith("Basic ")) {
				this.credenziali = new String(Base64.getDecoder().decode(authorization.substring("Basic ".length())), StandardCharsets.UTF_8);
			}

			OutputStream out = socket.getOutputStream();
			if(this.authorizationAttesa!=null && !this.authorizationAttesa.equals(authorization)) {
				scrivi(out, "407 Proxy Authentication Required", "Proxy-Authenticate: Basic realm=\"test\"\r\n", "Proxy Authentication Required");
			}
			else {
				scrivi(out, "200 OK", "", CONTENUTO);
			}
		}

		private static void scrivi(OutputStream out, String status, String headers, String body) throws IOException {
			byte[] b = body.getBytes(StandardCharsets.UTF_8);
			String risposta = "HTTP/1.1 "+status+"\r\n"+headers+
					"Content-Type: application/json\r\n"+
					"Content-Length: "+b.length+"\r\n"+
					"Connection: close\r\n\r\n";
			out.write(risposta.getBytes(StandardCharsets.ISO_8859_1));
			out.write(b);
			out.flush();
		}

		@Override
		public void close() throws IOException {
			this.serverSocket.close();
		}
	}

	private static class TestException extends Exception {
		private static final long serialVersionUID = 1L;
		TestException(String msg){
			super(msg);
		}
		TestException(String msg, Throwable t){
			super(msg, t);
		}
	}
}
