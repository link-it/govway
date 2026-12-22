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
package org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.security.KeyStore;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import org.openspcoop2.core.protocolli.trasparente.testsuite.Bodies;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.opzioni_avanzate.HttpProxyThread;
import org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.opzioni_avanzate.HttpProxyUtils;
import org.openspcoop2.core.transazioni.utils.TipoCredenzialeMittente;
import org.openspcoop2.protocol.sdk.constants.EsitoTransazioneName;
import org.openspcoop2.protocol.utils.EsitiProperties;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.certificate.JWKPublicKeyConverter;
import org.openspcoop2.utils.resources.FileSystemUtilities;
import org.openspcoop2.utils.security.JOSESerialization;
import org.openspcoop2.utils.security.JWEOptions;
import org.openspcoop2.utils.security.JWSOptions;
import org.openspcoop2.utils.security.JsonEncrypt;
import org.openspcoop2.utils.security.JsonSignature;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;
import org.slf4j.Logger;

/**
 * Funzionalità comuni ai test che verificano che i campi delle token policy e delle attribute authority
 * definiti tramite parti dinamiche (es. ${header:...}) vengano risolti ad ogni richiesta.
 *
 * Le richieste di un test vengono inviate sempre sulla stessa URL (stessa azione), in modo da condividere
 * la configurazione della richiesta salvata nella cache 'GestoreRichieste' (chiave: metodo http + URL senza parametri)
 * e quindi la stessa istanza della policy: due richieste consecutive con valori diversi delle parti dinamiche
 * devono utilizzare ciascuna il proprio valore risolto.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class RisoluzioneDinamicaUtils {

	private RisoluzioneDinamicaUtils() {}

	public static final String API = "TestValidazioneTokenRisoluzioneDinamica";

	private static final String PREFIX = "govway-testsuite-rd-";

	public static final String HDR_KEYSTORE = PREFIX+"keystore";
	public static final String HDR_KEYSTORE_ALIAS = PREFIX+"keystore-alias";
	public static final String HDR_KEYSTORE_PS = PREFIX+"keystore-password";
	public static final String HDR_KEYSTORE_TYPE = PREFIX+"keystore-type";
	public static final String HDR_KEY_PS = PREFIX+"key-password";
	public static final String HDR_CRL = PREFIX+"crl";

	public static final String HDR_SSL_LOCATION = PREFIX+"ssl-location";
	public static final String HDR_SSL_PS = PREFIX+"ssl-password";
	public static final String HDR_SSL_TYPE = PREFIX+"ssl-type";
	public static final String HDR_SSL_CRL = PREFIX+"ssl-crl";
	public static final String HDR_SSL_ALGORITHM = PREFIX+"ssl-algorithm";
	public static final String HDR_CLIENT_ALGORITHM = PREFIX+"client-algorithm";

	public static final String HDR_CLIENT_LOCATION = PREFIX+"client-location";
	public static final String HDR_CLIENT_PS = PREFIX+"client-password";
	public static final String HDR_CLIENT_TYPE = PREFIX+"client-type";
	public static final String HDR_CLIENT_ALIAS = PREFIX+"client-alias";
	public static final String HDR_CLIENT_KEY_PS = PREFIX+"client-key-password";

	public static final String HDR_READ_TIMEOUT = PREFIX+"read-timeout";
	public static final String HDR_CONNECTION_TIMEOUT = PREFIX+"connection-timeout";
	public static final String HDR_SLEEP = PREFIX+"sleep";
	public static final String HDR_URL = PREFIX+"url";

	public static final String HDR_PROXY_HOST = PREFIX+"proxy-host";
	public static final String HDR_PROXY_PORT = PREFIX+"proxy-port";
	public static final String HDR_PROXY_USERNAME = PREFIX+"proxy-username";
	public static final String HDR_PROXY_PS = PREFIX+"proxy-password";

	public static final String HDR_DISCOVERY = PREFIX+"discovery";
	public static final String HDR_INTROSPECTION = PREFIX+"introspection";
	public static final String HDR_USERINFO = PREFIX+"userinfo";
	public static final String HDR_TOKEN_PARAM = PREFIX+"token-param";
	public static final String HDR_TOKEN_HEADER = PREFIX+"token-header";
	public static final String HDR_CONTENT_TYPE = PREFIX+"content-type";
	public static final String HDR_BASIC_USERNAME = PREFIX+"basic-username";
	public static final String HDR_BASIC_PS = PREFIX+"basic-password";
	public static final String HDR_BEARER = PREFIX+"bearer";
	public static final String HDR_AA_RESPONSE = PREFIX+"aa-response";

	/** Header aggiunto dal proxy di test (mitmdump) ad ogni richiesta inoltrata; i servizi raggiungibili solo tramite proxy ne verificano la presenza */
	public static final String HDR_VIA_PROXY = PREFIX+"via-proxy";

	public static final String ECHO_HTTP = "http://127.0.0.1:8080/TestService/echo";

	/** Indirizzo non raggiungibile: richiede la regola iptables DROP su 127.0.2.2:7777 descritta nel RUN.README */
	public static final String URL_BLACKHOLE = "http://127.0.2.2:7777/rd";

	public static final String PS_ERRATA = "password-errata";

	/** Valori attesi dal servizio di introspection, la cui URL è fissa (riportati nelle policy della configurazione di test) */
	public static final String TOKEN_PARAM_ATTESO = "rd_token_ok";
	public static final String TOKEN_HEADER_ATTESO = "rd-token-ok";
	public static final String CONTENT_TYPE_ATTESO = "application/json";
	public static final String BASIC_USERNAME_ATTESO = "rd-utente-ok";
	public static final String BASIC_PS_ATTESA = "rd-ps-ok";
	public static final String BEARER_ATTESO = "rd-bearer-ok";
	/** Attesa del servizio di introspection usato per il read timeout */
	public static final int SLEEP_READ_TIMEOUT = 2000;

	public static final String JKS = "jks";
	public static final String JWK = "jwk";

	public static final String TRUSTSTORE_SSL = ConfigLoader.getGovwayCfgKeys() + "/erogatore.jks";
	public static final String TRUSTSTORE_SSL_PS = "openspcoop";
	public static final String CRL_VALIDA = ConfigLoader.getGovwayCfgKeys() + "/xca/ExampleCA.crl";

	/** Certificati emessi dalla CA di esempio (xca); la CRL 'ExampleCA.crl' revoca il certificato 'ExampleClientRevocato' */
	public static final String XCA_CLIENT = ConfigLoader.getGovwayCfgKeys() + "/xca/ExampleClient1.p12";
	public static final String XCA_CLIENT_ALIAS = "exampleclient1";
	public static final String XCA_REVOCATO = ConfigLoader.getGovwayCfgKeys() + "/xca/ExampleClientRevocato.p12";
	public static final String XCA_REVOCATO_ALIAS = "exampleclientrevocato";
	public static final String XCA_PS = "123456";
	public static final String XCA_SUBJECT = "rd-subject-xca";

	/** Keystore JCEKS con la chiave segreta 'openspcoop' (HS256) */
	public static final String JCEKS = ConfigLoader.getGovwayCfgKeys() + "/jose_example.jceks";
	public static final String JCEKS_KEY_PS = "key123456";

	/** Algoritmi di default delle connessioni https */
	public static final String ALGORITMO_TRUST_MANAGER = "PKIX";
	public static final String ALGORITMO_KEY_MANAGER = "SunX509";
	public static final String ALGORITMO_INESISTENTE = "rd-algoritmo-inesistente";

	/** Chiave utilizzata per firmare/cifrare i token e le risposte di test */
	public static class Chiave {
		private final String file;
		private final String ps;
		private final String alias;
		private final String keyPs;
		private final String subject;
		Chiave(String file, String ps, String alias, String keyPs, String subject){
			this.file = file;
			this.ps = ps;
			this.alias = alias;
			this.keyPs = keyPs;
			this.subject = subject;
		}
		public String getFile() {
			return this.file;
		}
		public String getPs() {
			return this.ps;
		}
		public String getAlias() {
			return this.alias;
		}
		public String getKeyPs() {
			return this.keyPs;
		}
		public String getSubject() {
			return this.subject;
		}
	}

	public static final Chiave EROGATORE = new Chiave(ConfigLoader.getGovwayCfgKeys() + "/erogatore.jks", "openspcoop", "erogatore", "openspcoop", "rd-subject-erogatore");
	public static final Chiave SOGGETTO1 = new Chiave(ConfigLoader.getGovwayCfgKeys() + "/soggetto1.jks", "openspcoopjks", "soggetto1", "openspcoop", "rd-subject-soggetto1");
	/** Certificato emesso dalla CA di esempio (PKCS12), utilizzato per le firme verificate tramite x5c e CRL */
	public static final Chiave XCA = new Chiave(ConfigLoader.getGovwayCfgKeys() + "/xca/ExampleClient1.p12", "123456", "exampleclient1", "123456", "rd-subject-xca");
	/** Restituisce l'altra chiave di test */
	public static Chiave altra(Chiave chiave) {
		return chiave==EROGATORE ? SOGGETTO1 : EROGATORE;
	}



	// ***** Cache *****

	public static void resetCacheRisoluzioneDinamica() throws Exception {
		Logger log = ConfigLoader.getLoggerCore();
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheDatiRichieste(log);
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheKeystore(log);
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheTokenEAttributeAuthority(log);
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheAutorizzazione(log);
		// il documento di dynamic discovery viene salvato nella cache della configurazione
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.resetCacheConfigurazione(log);
	}



	/** Chiavi presenti nella cache della gestione dei token (operazione JMX 'listKeysCache') */
	public static List<String> chiaviCacheToken() throws Exception {
		Map<String,String> queryParams = Map.of(
				"resourceName", "GestioneToken",
				"methodName", "listKeysCache");
		String jmxUrl = org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.buildUrl(queryParams, System.getProperty("govway_base_path") + "/check");
		String resp = new String(HttpUtilities.getHTTPResponse(jmxUrl, System.getProperty("jmx_username"), System.getProperty("jmx_password")).getContent());
		// formato: Cache[N]=[chiave] su una o più righe
		List<String> chiavi = new ArrayList<>();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("Cache\\[\\d+\\]=\\[(.*?)\\](?=\\r?\\nCache\\[\\d+\\]=|\\s*$)", java.util.regex.Pattern.DOTALL).matcher(resp);
		while(m.find()) {
			chiavi.add(m.group(1));
		}
		return chiavi;
	}



	// ***** File temporanei (letti dal TestService o direttamente da GovWay) *****

	private static final List<File> files = new ArrayList<>();

	public static synchronized File newFile(String suffix, byte[] content) throws Exception {
		File f = File.createTempFile("govway-testsuite-rd-", suffix);
		FileSystemUtilities.writeFile(f, content);
		files.add(f);
		return f;
	}
	public static File newFile(String suffix, String content) throws Exception {
		return newFile(suffix, content.getBytes());
	}
	/** Copia del file con un nuovo path: i keystore vengono salvati in cache per path */
	public static File copy(String file) throws Exception {
		String suffix = file.substring(file.lastIndexOf('.'));
		return newFile(suffix, FileSystemUtilities.readBytesFromFile(file));
	}
	/** Path di un file non esistente */
	public static String pathInesistente(String suffix) {
		return "/tmp/govway-testsuite-rd-inesistente-"+UUID.randomUUID().toString()+suffix;
	}
	public static synchronized void deleteFiles() {
		for (File f : files) {
			FileSystemUtilities.deleteFile(f);
		}
		files.clear();
	}



	// ***** Chiavi *****

	public static PublicKey publicKey(Chiave chiave) throws Exception {
		KeyStore ks = load(chiave.file, chiave.ps);
		return ks.getCertificate(chiave.alias).getPublicKey();
	}
	private static KeyStore load(String file, String ps) throws Exception {
		KeyStore ks = KeyStore.getInstance(JKS);
		try(java.io.InputStream is = new java.io.FileInputStream(file)){
			ks.load(is, ps.toCharArray());
		}
		return ks;
	}

	/** JWKSet contenente la chiave pubblica, con kid uguale all'alias */
	public static File jwks(Chiave chiave) throws Exception {
		return newFile(".jwks", jwksContent(chiave));
	}
	public static String jwksContent(Chiave chiave) throws Exception {
		return JWKPublicKeyConverter.convert(publicKey(chiave), chiave.alias, true, false);
	}
	/** JWKSet contenente le chiavi pubbliche indicate, ognuna con kid uguale all'alias */
	public static File jwks(Chiave ... chiavi) throws Exception {
		StringBuilder sb = new StringBuilder("{\"keys\":[");
		for (int i = 0; i < chiavi.length; i++) {
			if(i>0) {
				sb.append(",");
			}
			sb.append(JWKPublicKeyConverter.convert(publicKey(chiavi[i]), chiavi[i].alias, false, false));
		}
		sb.append("]}");
		return newFile(".jwks", sb.toString());
	}

	/** Truststore JKS contenente il certificato della chiave indicata, registrato con l'alias indicato */
	public static File truststore(Chiave chiave, String alias, String ps) throws Exception {
		Certificate cert = load(chiave.file, chiave.ps).getCertificate(chiave.alias);
		KeyStore ks = KeyStore.getInstance(JKS);
		ks.load(null, null);
		ks.setCertificateEntry(alias, cert);
		try(ByteArrayOutputStream bout = new ByteArrayOutputStream()){
			ks.store(bout, ps.toCharArray());
			bout.flush();
			return newFile(".jks", bout.toByteArray());
		}
	}

	public static String echoUrl(File destFile) {
		return echoUrl(destFile, null);
	}
	public static String echoUrl(File destFile, String extraQuery) {
		String url = ECHO_HTTP+"?destFile="+destFile.getAbsolutePath()+"&destFileContentType="+HttpConstants.CONTENT_TYPE_JSON;
		if(extraQuery!=null) {
			url = url + "&" + extraQuery;
		}
		return url;
	}
	public static String viaProxyQuery() {
		return "existsHttpHeaders="+HDR_VIA_PROXY;
	}



	// ***** Token *****

	public static String claims(String subject) {
		long now = System.currentTimeMillis()/1000;
		return "{\"iss\":\"rd-issuer\",\"sub\":\""+subject+"\",\"aud\":\"rd-audience\",\"azp\":\"rd-client\",\"client_id\":\"rd-client\","+
				"\"iat\":"+now+",\"exp\":"+(now+3600)+",\"jti\":\""+UUID.randomUUID().toString()+"\"}";
	}

	/** JWS firmato con la chiave indicata (kid = alias); ogni token è diverso (jti) e quindi non viene trovato in cache */
	public static String jws(Chiave chiave) throws Exception {
		return jws(chiave, claims(chiave.subject));
	}
	public static String jws(Chiave chiave, String payload) throws Exception {
		Properties props = new Properties();
		props.put("rs.security.keystore.type", JKS);
		props.put("rs.security.keystore.file", chiave.file);
		props.put("rs.security.keystore.alias", chiave.alias);
		props.put("rs.security.keystore.password", chiave.ps);
		props.put("rs.security.key.password", chiave.keyPs);
		props.put("rs.security.signature.algorithm", "RS256");
		props.put("rs.security.signature.include.cert", "false");
		props.put("rs.security.signature.include.key.id", "true");
		props.put("rs.security.signature.include.public.key", "false");
		props.put("rs.security.signature.include.cert.sha1", "false");
		props.put("rs.security.signature.include.cert.sha256", "false");
		JsonSignature jsonSignature = new JsonSignature(props, new JWSOptions(JOSESerialization.COMPACT));
		return jsonSignature.sign(payload);
	}

	/** JWS firmato con il certificato indicato (PKCS12), inserito nell'header (x5c) per la verifica tramite la CA e la CRL */
	public static String jwsX5c(String p12, String alias, String payload) throws Exception {
		Properties props = new Properties();
		props.put("rs.security.keystore.type", "pkcs12");
		props.put("rs.security.keystore.file", p12);
		props.put("rs.security.keystore.alias", alias);
		props.put("rs.security.keystore.password", XCA_PS);
		props.put("rs.security.key.password", XCA_PS);
		props.put("rs.security.signature.algorithm", "RS256");
		props.put("rs.security.signature.include.cert", "true");
		props.put("rs.security.signature.include.key.id", "false");
		props.put("rs.security.signature.include.public.key", "false");
		props.put("rs.security.signature.include.cert.sha1", "false");
		props.put("rs.security.signature.include.cert.sha256", "false");
		JsonSignature jsonSignature = new JsonSignature(props, new JWSOptions(JOSESerialization.COMPACT));
		return jsonSignature.sign(payload);
	}
	public static String jwsX5c(String p12, String alias) throws Exception {
		return jwsX5c(p12, alias, claims(XCA_SUBJECT));
	}

	/** JWS firmato con la chiave segreta del keystore JCEKS (HS256) */
	public static String jwsHmac(String payload) throws Exception {
		Properties props = new Properties();
		props.put("rs.security.keystore.type", "jceks");
		props.put("rs.security.keystore.file", JCEKS);
		props.put("rs.security.keystore.alias", "openspcoop");
		props.put("rs.security.keystore.password", "123456");
		props.put("rs.security.key.password", JCEKS_KEY_PS);
		props.put("rs.security.signature.algorithm", "HS256");
		JsonSignature jsonSignature = new JsonSignature(props, new JWSOptions(JOSESerialization.COMPACT));
		return jsonSignature.sign(payload);
	}

	/** JWE cifrato con il certificato della chiave indicata (decifrabile solo con la relativa chiave privata) */
	public static String jwe(Chiave chiave) throws Exception {
		Properties props = new Properties();
		props.put("rs.security.keystore.type", JKS);
		// erogatore.jks contiene sia il certificato 'erogatore' che il certificato 'soggetto1'
		props.put("rs.security.keystore.file", EROGATORE.file);
		props.put("rs.security.keystore.password", EROGATORE.ps);
		props.put("rs.security.keystore.alias", chiave.alias);
		props.put("rs.security.encryption.key.algorithm", "RSA-OAEP-256");
		props.put("rs.security.encryption.content.algorithm", "A256GCM");
		props.put("rs.security.encryption.include.cert", "false");
		props.put("rs.security.encryption.include.key.id", "false");
		props.put("rs.security.encryption.include.public.key", "false");
		props.put("rs.security.encryption.include.cert.sha1", "false");
		props.put("rs.security.encryption.include.cert.sha256", "false");
		JsonEncrypt jsonEncrypt = new JsonEncrypt(props, new JWEOptions(JOSESerialization.COMPACT));
		return jsonEncrypt.encrypt(claims(chiave.subject));
	}

	/** Token opaco (introspection/userinfo); ogni token è diverso e quindi non viene trovato in cache */
	public static String opaco() {
		return "rd-token-"+UUID.randomUUID().toString();
	}

	/** Risposta del servizio di introspection (RFC 7662) */
	public static File introspectionResponse(String subject) throws Exception {
		long now = System.currentTimeMillis()/1000;
		return newFile(".json", "{\"active\":true,\"sub\":\""+subject+"\",\"client_id\":\"rd-client\",\"iss\":\"rd-issuer\",\"iat\":"+now+",\"exp\":"+(now+3600)+"}");
	}
	/** Risposta del servizio di userinfo (OIDC) */
	/** Risposta del servizio di introspection con URL fissa: il file indicato nella policy viene riscritto ad ogni richiesta */
	public static void introspectionResponseFissa(String azione, String subject) throws Exception {
		long now = System.currentTimeMillis()/1000;
		fileFisso(azione, "json", "{\"active\":true,\"sub\":\""+subject+"\",\"client_id\":\"rd-client\",\"iss\":\"rd-issuer\",\"iat\":"+now+",\"exp\":"+(now+3600)+"}");
	}
	/** Risposta del servizio di userinfo con URL fissa */
	public static void userInfoResponseFissa(String azione, String subject) throws Exception {
		fileFisso(azione, "json", "{\"sub\":\""+subject+"\",\"name\":\"RD "+subject+"\"}");
	}
	/** File con un path fisso, riportato nelle policy della configurazione di test (/tmp/govway-testsuite-rd-AZIONE.ESTENSIONE) */
	public static synchronized File fileFisso(String azione, String estensione, String content) throws Exception {
		File f = new File("/tmp/govway-testsuite-rd-"+azione+"."+estensione);
		FileSystemUtilities.writeFile(f, content.getBytes());
		// il file viene letto dal TestService, che può essere eseguito con un utente diverso
		if(!f.setReadable(true, false)) {
			ConfigLoader.getLoggerCore().warn("Impostazione dei permessi di lettura su "+f.getAbsolutePath()+" non riuscita");
		}
		if(!files.contains(f)) {
			files.add(f);
		}
		return f;
	}
	/** Header di una richiesta con un token (o una risposta) firmato con la chiave indicata e con nuovi file (nuovi path, non presenti in cache) */
	@FunctionalInterface
	public interface RichiestaChiave {
		Map<String, String> headers(Chiave chiave) throws Exception;
	}
	/** Esito atteso per le richieste con il valore errato */
	public static final class Ko {
		private final int code;
		private final EsitoTransazioneName esito;
		private final long maxElapsedMs;
		private final boolean verificaSubject;
		private final String diagnostico;
		private Ko(int code, EsitoTransazioneName esito, long maxElapsedMs, boolean verificaSubject, String diagnostico) {
			this.code = code;
			this.esito = esito;
			this.maxElapsedMs = maxElapsedMs;
			this.verificaSubject = verificaSubject;
			this.diagnostico = diagnostico;
		}
		public static Ko token() {
			return new Ko(401, EsitoTransazioneName.ERRORE_TOKEN, 0, true, null);
		}
		/** I timeout hanno un esito specifico; le richieste devono terminare entro il tempo indicato (se maggiore di zero) */
		public static Ko timeout(EsitoTransazioneName esito, long maxElapsedMs) {
			return new Ko(401, esito, maxElapsedMs, true, null);
		}
		/** Senza gli attributi l'autorizzazione per contenuti della porta rifiuta la richiesta */
		public static Ko attributeAuthority() {
			return new Ko(403, EsitoTransazioneName.ERRORE_AUTORIZZAZIONE, 0, false, "Recupero attributi dall'Authority");
		}
	}
	/**
	 * Valore corretto (chiave A), valore errato (chiave A), valore corretto (chiave B); svuotata la cache, valore errato (chiave B), valore corretto (chiave A).
	 *
	 * La richiesta con il valore errato utilizza la stessa chiave della richiesta precedente, andata a buon fine, ma nuovi file:
	 * se venissero riutilizzati il keystore o la configurazione della richiesta precedente verrebbe accettata,
	 * mentre con il proprio valore deve essere rifiutata.
	 */
	public static void sequenzaChiave(String azione, Chiave chiaveA, Chiave chiaveB, RichiestaChiave corretta, RichiestaChiave errata, Ko ko) throws Exception {
		verifyOkChiave(azione, chiaveA, corretta, ko);
		verifyKoChiave(azione, chiaveA, errata, ko);
		verifyOkChiave(azione, chiaveB, corretta, ko);
		resetCacheRisoluzioneDinamica();
		verifyKoChiave(azione, chiaveB, errata, ko);
		verifyOkChiave(azione, chiaveA, corretta, ko);
	}
	private static void verifyOkChiave(String azione, Chiave chiave, RichiestaChiave richiesta, Ko ko) throws Exception {
		verifyOk(invoke(azione, richiesta.headers(chiave)), ko.verificaSubject ? chiave.subject : null);
	}
	private static void verifyKoChiave(String azione, Chiave chiave, RichiestaChiave richiesta, Ko ko) throws Exception {
		Map<String, String> headers = richiesta.headers(chiave);
		long start = System.currentTimeMillis();
		HttpResponse response = invoke(azione, headers);
		long elapsed = System.currentTimeMillis() - start;
		if(ko.diagnostico!=null) {
			verifyKo(response, ko.code, ko.esito, ko.diagnostico);
		}
		else {
			verifyKo(response, ko.code, ko.esito);
		}
		if(ko.maxElapsedMs>0) {
			assertTrue("Tempo di risposta "+elapsed+"ms superiore a "+ko.maxElapsedMs+"ms: timeout risolto per la richiesta non applicato", elapsed < ko.maxElapsedMs);
		}
	}
	
	/** Header di una richiesta, costruiti ad ogni invocazione (con un token diverso, non presente nella cache delle risposte) */
	@FunctionalInterface
	public interface Richiesta {
		Map<String, String> headers() throws Exception;
	}
	/**
	 * Sulla stessa azione (e quindi sulla stessa policy) vengono alternati il valore atteso dal servizio e un valore diverso:
	 * atteso, diverso, atteso; svuotata la cache, diverso, atteso.
	 * Ogni richiesta deve essere gestita con il proprio valore risolto, indipendentemente da quello della richiesta precedente.
	 */
	public static void sequenzaIntrospection(String azione, Richiesta attesa, Richiesta diversa) throws Exception {
		sequenzaIntrospection(azione, attesa, diversa, EsitoTransazioneName.ERRORE_TOKEN);
	}
	/** Come sopra, con l'esito atteso per le richieste con il valore diverso (es. timeout) */
	public static void sequenzaIntrospection(String azione, Richiesta attesa, Richiesta diversa, EsitoTransazioneName esitoDiversa) throws Exception {
		introspectionResponseFissa(azione, EROGATORE.getSubject());
		verifyOk(invoke(azione, attesa.headers()), EROGATORE.getSubject());
		verifyKo(invoke(azione, diversa.headers()), 401, esitoDiversa);
		verifyOk(invoke(azione, attesa.headers()), EROGATORE.getSubject());
		resetCacheRisoluzioneDinamica();
		verifyKo(invoke(azione, diversa.headers()), 401, esitoDiversa);
		verifyOk(invoke(azione, attesa.headers()), EROGATORE.getSubject());
	}
	public static File userInfoResponse(String subject) throws Exception {
		return newFile(".json", "{\"sub\":\""+subject+"\",\"name\":\"RD "+subject+"\"}");
	}
	/** Documento di dynamic discovery (OIDC) */
	public static File discoveryDocument(String jwksUri, String introspectionEndpoint, String userInfoEndpoint) throws Exception {
		return newFile(".json", "{\"issuer\":\"rd-issuer\",\"jwks_uri\":\""+jwksUri+"\",\"introspection_endpoint\":\""+introspectionEndpoint+
				"\",\"userinfo_endpoint\":\""+userInfoEndpoint+"\"}");
	}



	// ***** Invocazione *****

	public static Map<String, String> headers(String ... nameValue) {
		Map<String, String> m = new HashMap<>();
		for (int i = 0; i < nameValue.length; i=i+2) {
			m.put(nameValue[i], nameValue[i+1]);
		}
		return m;
	}
	public static Map<String, String> bearer(Map<String, String> headers, String token) {
		headers.put(HttpConstants.AUTHORIZATION, HttpConstants.AUTHORIZATION_PREFIX_BEARER+token);
		return headers;
	}

	public static HttpResponse invoke(String azione, Map<String, String> headers) throws Exception {
		HttpRequest request = new HttpRequest();
		for (Map.Entry<String, String> h : headers.entrySet()) {
			request.addHeader(h.getKey(), h.getValue());
		}
		request.setReadTimeout(120000);
		request.setMethod(HttpRequestMethod.POST);
		request.setContentType(HttpConstants.CONTENT_TYPE_JSON);
		request.setContent(Bodies.getJson(Bodies.SMALL_SIZE).getBytes());
		request.setUrl(System.getProperty("govway_base_path") + "/SoggettoInternoTest/"+API+"/v1/"+azione);
		HttpResponse response = HttpUtilities.httpInvoke(request);
		assertNotNull("GovWay-Transaction-ID", response.getHeaderFirstValue("GovWay-Transaction-ID"));
		return response;
	}



	// ***** Verifiche *****

	private static long esito(EsitoTransazioneName esito) throws Exception {
		return EsitiProperties.getInstanceFromProtocolName(ConfigLoader.getLoggerCore(),
				org.openspcoop2.protocol.engine.constants.Costanti.TRASPARENTE_PROTOCOL_NAME).convertoToCode(esito);
	}

	/**
	 * Verifica che la richiesta sia stata autorizzata e, se indicato, che il soggetto del token salvato nella transazione
	 * sia quello atteso (es. quello restituito dal servizio di introspection risolto dinamicamente)
	 */
	public static void verifyOk(HttpResponse response, String subjectExpected) throws Exception {
		String idTransazione = response.getHeaderFirstValue("GovWay-Transaction-ID");
		assertEquals("IdTransazione: "+idTransazione+" body: "+new String(response.getContent()), 200, response.getResultHTTPOperation());
		verifyDb(idTransazione, esito(EsitoTransazioneName.OK), subjectExpected);
	}

	/** Verifica che la richiesta sia stata rifiutata durante la gestione del token */
	public static void verifyKoToken(HttpResponse response, String ... diagnostici) throws Exception {
		verifyKo(response, 401, EsitoTransazioneName.ERRORE_TOKEN, diagnostici);
	}
	public static void verifyKo(HttpResponse response, int code, EsitoTransazioneName esitoExpected, String ... diagnostici) throws Exception {
		String idTransazione = response.getHeaderFirstValue("GovWay-Transaction-ID");
		assertEquals("IdTransazione: "+idTransazione+" body: "+new String(response.getContent()), code, response.getResultHTTPOperation());
		verifyDb(idTransazione, esito(esitoExpected), null, diagnostici);
	}

	private static void verifyDb(String idTransazione, long esitoExpected, String subjectExpected, String ... diagnostici) throws Exception {
		// La scrittura su database avviene dopo aver risposto al client
		int [] attese = {100, 500, 2000, 5000};
		AssertionError last = null;
		for (int attesa : attese) {
			Utilities.sleep(attesa);
			try {
				verifyDbEngine(idTransazione, esitoExpected, subjectExpected, diagnostici);
				return;
			}catch(AssertionError e) {
				last = e;
			}
		}
		throw last;
	}
	private static void verifyDbEngine(String idTransazione, long esitoExpected, String subjectExpected, String ... diagnostici) throws Exception {
		String msg = "IdTransazione: "+idTransazione;
		List<Map<String, Object>> rows = ConfigLoader.getDbUtils().readRows("select esito,token_subject from transazioni where id = ?", idTransazione);
		assertNotNull(msg, rows);
		assertEquals(msg, 1, rows.size());
		Object oEsito = rows.get(0).get("esito");
		assertNotNull(msg, oEsito);
		assertEquals(msg+" esito", esitoExpected, ((Number)oEsito).longValue());
		if(subjectExpected!=null) {
			// la colonna contiene l'identificativo della credenziale mittente
			Object oIdCredenziale = rows.get(0).get("token_subject");
			assertNotNull(msg+" token_subject", oIdCredenziale);
			long idCredenziale = Long.parseLong(oIdCredenziale.toString());
			String subject = ConfigLoader.getDbUtils().readValue("select credenziale from credenziale_mittente where id = ? and tipo = ?", String.class,
					idCredenziale, TipoCredenzialeMittente.TOKEN_SUBJECT.getRawValue());
			assertEquals(msg+" token_subject (credenziale mittente "+idCredenziale+")", subjectExpected, subject);
		}
		if(diagnostici!=null) {
			for (String diagnostico : diagnostici) {
				String query = "select count(*) from msgdiagnostici where id_transazione = ? and messaggio LIKE '%"+diagnostico.replace("'", "''")+"%'";
				int count = ConfigLoader.getDbUtils().readValue(query, Integer.class, idTransazione);
				assertTrue(msg+" Cerco diagnostico '"+diagnostico+"'; count trovati: "+count, count>0);
			}
		}
	}

	// *** Proxy (mitmdump) ***

	/** Porte e credenziali riportate nelle policy della configurazione di test */
	public static final int PORT_PROXY_NO_AUTH = 19910;
	public static final int PORT_PROXY_AUTH = 19911;
	public static final String PROXY_USERNAME = "govway-rd-user";
	public static final String PROXY_PS = "govway-rd-password-123456";

	/** Avvia un proxy che aggiunge alle richieste inoltrate l'header atteso dal backend che restituisce i keystore */
	public static HttpProxyThread startProxy(int port, String username, String ps) throws Exception {
		String command = System.getProperty(HttpProxyUtils.PROPERTY_MITMDUMP_OPENSSL_COMMAND);
		int waitStartupServer = Integer.parseInt(System.getProperty(HttpProxyUtils.PROPERTY_MITMDUMP_WAIT_STARTUP_SERVER));
		return HttpProxyThread.newHttpProxyThread(command, waitStartupServer, port, username, ps, HDR_VIA_PROXY);
	}
	public static void stopProxy(HttpProxyThread proxy) throws Exception {
		if(proxy!=null) {
			int waitStopServer = Integer.parseInt(System.getProperty(HttpProxyUtils.PROPERTY_MITMDUMP_WAIT_STOP_SERVER));
			HttpProxyThread.stopHttpProxyThread(proxy, waitStopServer);
		}
	}

}
