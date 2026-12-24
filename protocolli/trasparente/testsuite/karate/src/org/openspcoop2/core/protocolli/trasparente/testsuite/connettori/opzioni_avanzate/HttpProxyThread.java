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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.TimeUnit;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.CertificateUtils;
import org.openspcoop2.utils.resources.AbstractBaseThread;
import org.openspcoop2.utils.resources.Charset;
import org.openspcoop2.utils.resources.FileSystemUtilities;

/**
 * HttpProxyThread
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class HttpProxyThread extends AbstractBaseThread {

	private Process process;
	private File fAuth;	
	private File fAddRequestHeader;	
	private File fCert;	
	private File fScript;	
	private InputStream isDebug;
	private InputStream isError;
	private final int port;
	
	public HttpProxyThread(String command, int port, String username, String password) throws IOException, UtilsException {
		this(command, port, username, password, null);
	}
	/**
	 * @param addRequestHeader se valorizzato, il proxy aggiunge l'header indicato (valore 'true') a ogni richiesta inoltrata:
	 *                         consente al servizio di destinazione di verificare che la richiesta sia transitata dal proxy
	 */
	public HttpProxyThread(String command, int port, String username, String password, String addRequestHeader) throws IOException, UtilsException {

		this.port = port;
		String com = "mitmdump";
		if(command!=null) {
			com = command;
		}
		
		StringBuilder sb = new StringBuilder();
		sb.append("#!/bin/bash\n\n").append(com);
		sb.append(" --mode regular");
		sb.append(" --listen-port ").append(port+"");
		if(addRequestHeader!=null) {
			sb.append(" -w /tmp/mitmdump-log-").append(port+"").append(".mitm");
		}
		else {
			sb.append(" -w /tmp/mitmdump-log.mitm");
		}
		sb.append(" --set ssl_insecure=true");
		
		String keystore = ConfigLoader.getGovwayCfgKeys() + "/erogatore.jks";
		org.openspcoop2.utils.certificate.KeyStore k = new org.openspcoop2.utils.certificate.KeyStore(keystore, "openspcoop");
		String pemPublic = CertificateUtils.toPEM((java.security.cert.X509Certificate)k.getCertificate("erogatore"));
		String pemPrivate = CertificateUtils.toPEM(k.getPrivateKey("erogatore", "openspcoop"));
		String total = pemPrivate+pemPublic;
		/**System.out.println("CERTS ["+total+"]");*/
		this.fCert = File.createTempFile("mitmdumpAuth", ".cert");
		FileSystemUtilities.writeFile(this.fCert, total.getBytes());
		sb.append(" --certs ").append(this.fCert.getAbsolutePath());
		
		if(username!=null && StringUtils.isNotEmpty(username) && 
				password!=null && StringUtils.isNotEmpty(password)) {
			this.fAuth = File.createTempFile("mitmdumpAuth", ".py");
			FileSystemUtilities.writeFile(this.fAuth, getBasicAuth(username, password).getBytes());
			sb.append(" -s ").append(this.fAuth.getAbsolutePath());
		}
		
		if(addRequestHeader!=null && StringUtils.isNotEmpty(addRequestHeader)) {
			this.fAddRequestHeader = File.createTempFile("mitmdumpAddRequestHeader", ".py");
			FileSystemUtilities.writeFile(this.fAddRequestHeader, getAddRequestHeader(addRequestHeader).getBytes());
			sb.append(" -s ").append(this.fAddRequestHeader.getAbsolutePath());
		}
		
		
		this.fScript = File.createTempFile("startHttpProxy", ".sh");
		FileSystemUtilities.writeFile(this.fScript, sb.toString().getBytes());
		if(this.fScript.setExecutable(true)) {
			// nop
		}
	}
	
	private static String getBasicAuth(String username, String password) throws UtilsException {
		String basicAuthUSERNAME = "UTENTEGOVWAY";
		String basicAuthPASSWORD = "PASSWORDGOVWAY";
		String s = Utilities.getAsString(HttpProxyThread.class.getResourceAsStream("/org/openspcoop2/core/protocolli/trasparente/testsuite/connettori/opzioni_avanzate/HttpProxyBasicAuth.py"),Charset.UTF_8.getValue());
		s = s.replace(basicAuthUSERNAME, username);
		return s.replace(basicAuthPASSWORD, password);
	}
	
	private static String getAddRequestHeader(String headerName) {
		return "from mitmproxy import http\n\n"+
				"def request(flow: http.HTTPFlow) -> None:\n"+
				"    flow.request.headers[\""+headerName+"\"] = \"true\"\n";
	}
	
	@Override
	protected void process() {

		if(this.process == null) {
			try {
				String command = FileSystemUtilities.readFile(this.fScript);
				System.out.println("INVOKE from file '"+this.fScript.getAbsolutePath()+"':\n\t '"+command+"'");

				// Verifica esistenza comando mitmdump
				File mitmdumpFile = new File("/usr/local/bin/mitmdump");
				System.out.println("mitmdump exists: " + mitmdumpFile.exists() + ", executable: " + mitmdumpFile.canExecute());

				// Verifica esistenza keystore
				File keystoreFile = new File("/etc/govway/keys/erogatore.jks");
				System.out.println("keystore exists: " + keystoreFile.exists() + ", readable: " + keystoreFile.canRead());

				// Verifica esistenza certificato generato
				System.out.println("cert file exists: " + this.fCert.exists() + ", size: " + this.fCert.length());

				this.process = Runtime.getRuntime().exec(new String[] {this.fScript.getAbsolutePath()});
				System.out.println("PROCESS FINISH");
				//System.out.println("ESCE?");

				this.isDebug = this.process.getInputStream();
				this.isError = this.process.getErrorStream();

				// Attende un po' e prova a leggere subito gli errori
				try {
					Thread.sleep(500);
					if(this.isError.available() > 0) {
						byte[] errorBytes = new byte[this.isError.available()];
						this.isError.read(errorBytes);
						System.out.println("IMMEDIATE ERROR OUTPUT: " + new String(errorBytes));
					}
				} catch(Exception e) {
					// ignore
				}

			}catch(Throwable t) {
				System.out.println("INVOKE ERROR");
				t.printStackTrace(System.out);
				//new RuntimeException(t.getMessage(),t);
			}
		}
	}
	
	@Override
	public synchronized void close() {

		if(this.process!=null) {

			this.process.descendants().forEach(ph -> {
			    ph.destroyForcibly();
			});

			this.process.destroyForcibly();
			
			// attende la terminazione del processo senza intervalli fissi
			waitForProcessExit();
			
			debugMsg(true);
			
			this.process = null;
		}
		
		if(this.isDebug!=null) {
			try {
				this.isDebug.close();
			}catch(Throwable t) {}
			this.isDebug = null;
		}
		if(this.isError!=null) {
			try {
				this.isError.close();
			}catch(Throwable t) {}
			this.isError = null;
		}
		
		if(this.fAuth!=null) {
			this.fAuth.delete();
			this.fAuth = null;
		}
		if(this.fAddRequestHeader!=null) {
			this.fAddRequestHeader.delete();
			this.fAddRequestHeader = null;
		}
		if(this.fCert!=null) {
			this.fCert.delete();
			this.fCert = null;
		}
		if(this.fScript!=null) {
			this.fScript.delete();
			this.fScript = null;
		}
	}

	private void waitForProcessExit() {
		try {
			this.process.waitFor();
		}catch(InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
	
	/** @return true se il processo mitmdump è stato avviato ed è già terminato (es. porta già in uso) */
	private boolean isProcessTerminated() {
		Process p = this.process;
		return p!=null && !p.isAlive();
	}
	
	public boolean debugMsg(boolean waitStop) {
		if(this.process==null) {
			System.out.println("Process unitialized");
			return false;
		}
		boolean terminated = false;
		int exitValue = -1;
		if(waitStop) {
			waitForProcessExit();
			exitValue = this.process.exitValue();
			terminated = true;
		}
		else {
			try{
				exitValue = this.process.exitValue();
				terminated = true;
			}catch(java.lang.IllegalThreadStateException exit){}
		}
		
		if(!terminated) {
			System.out.println("Process running");
			return true;
		}
		else {
			// exit code 137 = 128 + 9 (SIGKILL) is expected when process is terminated via destroyForcibly()
			String exitCodeInfo = (exitValue == 137) ? " (expected: SIGKILL from destroyForcibly)" : "";
			System.out.println("Process terminated with code: "+exitValue+exitCodeInfo);
		}

		try(java.io.BufferedInputStream berror = new java.io.BufferedInputStream(this.isError);){

			StringBuilder stampaError = new StringBuilder();
			int read = 0;
			while((read = berror.read())!=-1){
				stampaError.append((char)read);
			}
			if(stampaError.length()>0) {
				System.out.println("ERROR stream: "+stampaError.toString());
			}
		}catch(Throwable t) {
			System.out.println("Reading error stream failed: "+t.getMessage());
			//t.printStackTrace(System.out);
		}
		
		try(java.io.BufferedInputStream bin = new java.io.BufferedInputStream(this.isDebug);){

			StringBuilder stampa = new StringBuilder();
			int read = 0;
			while((read = bin.read())!=-1){
				stampa.append((char)read);
			}
			if(stampa.length()>0){
				System.out.println("DEBUG stream: "+stampa.toString());
			}
		}catch(Throwable t) {
			System.out.println("Reading stream failed: "+t.getMessage());
			//t.printStackTrace(System.out);
		}
		
		return false;
	}
	
	
	
	public static final int PORT_NO_AUTH = 19900;
	public static final int PORT_AUTH = 19901;

	private static final int PORT_CHECK_INTERVAL_MS = 100;
	private static final int PORT_CHECK_TIMEOUT_MS = 30000;
	private static final int PORT_RELEASE_TIMEOUT_MS = 10000;
	/**
	 * Durata minima dell'arresto: superiore alla verifica delle connessioni inattive dei pool HttpCore BIO
	 * ('org.openspcoop2.pdd.connettori.syncClient.validateAfterInactivity', 2000ms per default). Una richiesta successiva più ravvicinata
	 * riutilizzerebbe senza verificarla la connessione verso il proxy appena fermato ("The target server failed to respond"),
	 * invece di tentare una nuova connessione ("Connection refused").
	 */
	private static final int STOP_MIN_DURATION_MS = 2500;

	private static boolean isPortListening(int port) {
		try(Socket socket = new Socket()) {
			socket.connect(new InetSocketAddress("127.0.0.1", port), 1000);
			return true;
		} catch(IOException e) {
			return false;
		}
	}

	/**
	 * Attende che la porta non sia più in ascolto (processo mitmdump precedente terminato), in modo che una porta in ascolto
	 * dopo l'avvio sia quella del nuovo processo.
	 */
	private static boolean waitForPortFree(int port, int maxWaitMs) {
		long start = System.currentTimeMillis();
		while(isPortListening(port)) {
			if((System.currentTimeMillis() - start) >= maxWaitMs) {
				System.out.println("Port " + port + " still in use after " + maxWaitMs + "ms");
				return false;
			}
			Utilities.sleep(PORT_CHECK_INTERVAL_MS);
		}
		return true;
	}

	/**
	 * Attende che il processo mitmdump sia in ascolto sulla porta, senza attese fisse.
	 * @return true se il processo è in ascolto, false se è terminato (es. porta già in uso) e l'avvio va ritentato
	 */
	private static boolean waitForStartup(HttpProxyThread httpProxyThread, int port, int maxWaitMs) throws Exception {
		long start = System.currentTimeMillis();
		while((System.currentTimeMillis() - start) < maxWaitMs) {
			if(httpProxyThread.isProcessTerminated()) {
				httpProxyThread.debugMsg(false);
				return false;
			}
			if(isPortListening(port)) {
				System.out.println("Port " + port + " ready (elapsed " + (System.currentTimeMillis() - start) + "ms)");
				return true;
			}
			Utilities.sleep(PORT_CHECK_INTERVAL_MS);
		}
		throw new Exception("mitmdump process alive but port " + port + " not accepting connections after " + maxWaitMs + "ms");
	}

	public static HttpProxyThread newHttpProxyThreadNoAuth(String command, int waitStartupServer) throws Exception {
		return newHttpProxyThreadNoAuth(command, waitStartupServer, PORT_NO_AUTH, null, null);
	}
	public static HttpProxyThread newHttpProxyThreadAuth(String command, int waitStartupServer, String username, String password) throws Exception {
		return newHttpProxyThreadNoAuth(command, waitStartupServer, PORT_AUTH, username, password);
	}
	private static HttpProxyThread newHttpProxyThreadNoAuth(String command, int waitStartupServer, int port, String username, String password) throws Exception {
		return newHttpProxyThread(command, waitStartupServer, port, username, password, null);
	}
	public static HttpProxyThread newHttpProxyThread(String command, int waitStartupServer, int port, String username, String password, String addRequestHeader) throws Exception {

		 boolean started = false;
		 int index = 0;
		 HttpProxyThread httpProxyThread = null;
		 int tentativi = 30; // quando succede l'errore di indirizzo già utilizzato è perchè impiega molto tempo a rilasciare la porta in ambiente jenkins
		 while(!started && index<tentativi) {

			 // un processo ancora in ascolto sulla porta verrebbe scambiato per quello appena avviato
			 waitForPortFree(port, PORT_RELEASE_TIMEOUT_MS);
			 httpProxyThread = new HttpProxyThread(command, port, username, password, addRequestHeader);
			 try {
				 httpProxyThread.start();
				 System.out.println("START ...");
				 // attesa massima pari a quella precedente (attesa fissa 'waitStartupServer' seguita dalla verifica della porta),
				 // ma terminata non appena il processo è in ascolto
				 started = waitForStartup(httpProxyThread, port, waitStartupServer + PORT_CHECK_TIMEOUT_MS);
			 }finally {
				 if(!started) {
					 index++;
					 System.out.println("NOT STARTED (iteration: "+index+")");
					 // rilascio risorse
					 httpProxyThread.setStop(true);
					 httpProxyThread.waitShutdown(200, 10000);
					 httpProxyThread.close();
				 }
			 }

		 }

		 if(!started) {
			 throw new Exception("mitmdump not started on port " + port + " after " + tentativi + " attempts");
		 }
		 System.out.println("STARTED");

		 return httpProxyThread;
	}
	
	public static void stopHttpProxyThread(HttpProxyThread httpProxyThread, int waitStopServer) throws Exception {
		// il thread, una volta fermato, non avvia più il processo: viene terminato subito senza attendere il ciclo del thread
		// (la close invocata poi dal thread non ha più nulla da rilasciare)
		long start = System.currentTimeMillis();
		httpProxyThread.setStop(true);
		httpProxyThread.close();
		
		// anche se il processo esce, il rilascio della porta può richiedere più tempo: si attende che non sia più in ascolto
		System.out.println("STOP ...");
		waitForPortFree(httpProxyThread.port, waitStopServer + PORT_RELEASE_TIMEOUT_MS);
		long remaining = STOP_MIN_DURATION_MS - (System.currentTimeMillis() - start);
		if(remaining>0) {
			Utilities.sleep(remaining);
		}
		System.out.println("STOP");
	}
}
