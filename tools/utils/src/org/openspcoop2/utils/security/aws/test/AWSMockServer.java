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

import java.io.Closeable;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.impl.bootstrap.HttpServer;
import org.apache.hc.core5.http.impl.bootstrap.ServerBootstrap;
import org.apache.hc.core5.http.io.SocketConfig;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.io.CloseMode;
import org.apache.hc.core5.util.Timeout;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.random.RandomUtilities;
import org.openspcoop2.utils.security.aws.AWSCostanti;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSSignatureV4;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.openspcoop2.utils.io.Base64Utilities;
import org.openspcoop2.utils.json.JSONUtils;

/**
 * Server HTTP locale che simula i servizi AWS usati dai provider di credenziali:
 * <ul>
 *   <li>IMDSv2: {@code PUT /latest/api/token}, {@code GET /latest/meta-data/iam/security-credentials/[ruolo]};</li>
 *   <li>credenziali dei container: {@code GET /container/credentials} con header {@code Authorization};</li>
 *   <li>STS: {@code POST /sts/} AssumeRole, con verifica della firma SigV4 ricevuta.</li>
 * </ul>
 * Il comportamento si regola con i setter (errori, scadenze, rifiuto del token) e i contatori permettono di
 * verificare quante chiamate ha fatto il client.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSMockServer implements Closeable {

	private static final String KMS_CONTENT_TYPE = "application/x-amz-json-1.1";

	public static final String HOST = "127.0.0.1";
	public static final String ROLE = "govway-test-role";
	public static final String CONTAINER_PATH = "/container/credentials";
	public static final String STS_PATH = "/sts/";
	public static final String STS_REGION = "eu-west-1";
	public static final String KMS_PATH = "/kms/";
	/**
	 * Restituisce in JSON gli header di autenticazione ricevuti (Authorization, X-Vault-Token) e quanti Authorization.
	 * Se la richiesta è firmata con AWS Signature V4 ne verifica la firma ('signatureCheck'), con le credenziali
	 * registrate ({@link #addEchoCallerCredentials(AWSCredentials)}) o emesse dal simulatore (STS, IMDS, container),
	 * e risponde 403 se la firma non è valida.
	 */
	public static final String ECHO_PATH = "/echo";
	/** Access key delle credenziali temporanee emesse da STS. */
	public static final String STS_ISSUED_ACCESS_KEY_ID = "ASIASTSEXAMPLE01";
	private static final String STS_ISSUED_SK = "stsSecretAccessKeyExample0123456789abcdef";
	private static final String STS_ISSUED_ST = "stsSessionTokenExample0123456789abcdefghijklmnopqrstuvwxyz";
	/** Access key delle credenziali emesse dall'endpoint dei container. */
	public static final String CONTAINER_ISSUED_ACCESS_KEY_ID = "ASIACONTEXAMPLE";
	private static final String MOCK_ISSUED_SK = "mockSecretAccessKeyExample0123456789abcd";
	private static final String MOCK_ISSUED_ST = "mockSessionTokenExample0123456789abcdefghijklmnop";
	private static final String SIGNATURE_OK = "ok";
	private static final Pattern CREDENTIAL_SCOPE = Pattern.compile("Credential=([^/,]+)/\\d{8}/([^/,]+)/([^/,]+)/aws4_request");
	private static final Pattern SIGNED_HEADERS = Pattern.compile("SignedHeaders=([^,]+),");
	public static final String ECHO_HEADER_VAULT_TOKEN = "X-Vault-Token";
	public static final String KMS_REQUEST_ID = "6c0d8a5e-0000-4000-8000-00000000kms1";
	private static final String KMS_TARGET_PREFIX = "TrentService.";
	private static final String KMS_CONTEXT = "EncryptionContext";
	private static final String KMS_PLAINTEXT = "Plaintext";
	private static final String KMS_CIPHERTEXT_BLOB = "CiphertextBlob";
	private static final String KMS_VALIDATION = "ValidationException";
	private static final String KMS_KEY_ID = "KeyId";
	private static final String KMS_TYPE = "__type";
	/** Dimensione massima del plaintext accettata da kms:Encrypt. */
	public static final int KMS_MAX_PLAINTEXT_BYTES = 4096;
	private static final ObjectMapper JSON = JSONUtils.getObjectMapper();

	private final HttpServer server;

	/* IMDS */
	private final AtomicReference<String> validImdsToken = new AtomicReference<>();
	private volatile boolean imdsTokenDisabled;
	private volatile boolean rejectNextCredentialsWith401;
	private final AtomicReference<String> imdsAccessKeyId = new AtomicReference<>("ASIAIMDSEXAMPLE0001");
	private static final DateTimeFormatter ISO_SECONDS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

	private final AtomicReference<Instant> credentialsExpiration = new AtomicReference<>(Instant.ofEpochMilli(DateManager.getTimeMillis()).plusSeconds(3600));
	private final AtomicInteger imdsTokenRequests = new AtomicInteger();
	private final AtomicInteger imdsCredentialsRequests = new AtomicInteger();
	private final AtomicInteger imdsRoleRequests = new AtomicInteger();
	private final AtomicReference<String> lastImdsTokenTtl = new AtomicReference<>();

	/* Container */
	private final AtomicReference<String> containerAuthorization = new AtomicReference<>();
	private final AtomicInteger containerRequests = new AtomicInteger();

	/* KMS */
	private final AtomicReference<AWSCredentials> kmsCallerCredentials = new AtomicReference<>();
	private volatile boolean kmsRequireContext = true;
	/** Regione attesa nella firma SigV4 di KMS (un secondo simulatore rappresenta un'altra regione per il failover). */
	private final AtomicReference<String> kmsRegion = new AtomicReference<>(STS_REGION);
	/** Ritardo della risposta KMS, per i test sui timeout di lettura. */
	private volatile long kmsDelayMillis = 0;
	private volatile long imdsDelayMillis = 0;
	private final AtomicInteger kmsRequests = new AtomicInteger();
	private final AtomicReference<String> lastKmsSignatureCheck = new AtomicReference<>();
	private final AtomicReference<String> lastKmsAuthorization = new AtomicReference<>();
	private volatile int lastKmsAuthorizationHeaders;

	/* STS */
	private final AtomicReference<AWSCredentials> stsCallerCredentials = new AtomicReference<>();
	private final AtomicReference<String> stsErrorCode = new AtomicReference<>();
	private final AtomicInteger stsRequests = new AtomicInteger();

	/* Errori iniettati: le prossime N richieste del servizio ricevono l'errore indicato (prove dei nuovi tentativi) */
	private final InjectedFailure kmsFailure = new InjectedFailure();
	private final AWSMockKmsAsymmetricKeys kmsAsymmetricKeys = new AWSMockKmsAsymmetricKeys();
	/** Chiavi simmetriche registrate: alias, id e ARN associati all'ARN della chiave (come in KMS); le altre sono confrontate per valore. */
	private final Map<String, String> kmsSymmetricKeys = new ConcurrentHashMap<>();
	private final AtomicReference<String> lastKmsOperation = new AtomicReference<>();
	private final InjectedFailure stsFailure = new InjectedFailure();
	private final InjectedFailure imdsFailure = new InjectedFailure();
	private final AtomicReference<String> lastStsBody = new AtomicReference<>();
	private final AtomicReference<String> lastStsSignatureCheck = new AtomicReference<>();
	private final AtomicReference<String> lastStsAuthorization = new AtomicReference<>();
	private final AtomicReference<String> stsDeniedRoleArn = new AtomicReference<>();
	private final AtomicBoolean stsAcceptKnownCredentials = new AtomicBoolean(false);
	private final AtomicBoolean kmsAcceptKnownCredentials = new AtomicBoolean(false);
	private final AtomicReference<String> lastKmsAccessKeyId = new AtomicReference<>();

	/* Echo */
	private final Map<String, AWSCredentials> echoCallerCredentials = new ConcurrentHashMap<>();
	private final AtomicInteger echoRequests = new AtomicInteger();
	private final AtomicReference<String> lastEchoSignatureCheck = new AtomicReference<>();

	public AWSMockServer() throws IOException {
		this(0);
	}

	/**
	 * @param port porta di ascolto (0: porta libera scelta dal sistema); una porta fissa serve quando il mock deve
	 *             essere raggiunto da un altro processo configurato a parte (es. il tool govway-vault-cli)
	 */
	public AWSMockServer(int port) throws IOException {
		SocketConfig socketConfig = SocketConfig.custom().setSoTimeout(Timeout.ofSeconds(15)).setSoReuseAddress(true).build();
		this.server = ServerBootstrap.bootstrap()
				.setListenerPort(port)
				.setCanonicalHostName(HOST)
				.setSocketConfig(socketConfig)
				.register("*", this::handle)
				.create();
		this.server.start();
	}

	@Override
	public void close() {
		this.server.close(CloseMode.IMMEDIATE);
	}

	public String getUrl() {
		return "http://" + HOST + ":" + this.server.getLocalPort();
	}


	/* === Regolazione del comportamento === */

	public void setImdsTokenDisabled(boolean v) {
		this.imdsTokenDisabled = v;
	}
	/** Il prossimo GET di IMDS risponde 401 e il token corrente è invalidato (come un token scaduto). */
	public void setRejectNextCredentialsWith401(boolean v) {
		this.rejectNextCredentialsWith401 = v;
	}
	public void setImdsAccessKeyId(String v) {
		this.imdsAccessKeyId.set(v);
	}
	public void setCredentialsExpiration(Instant d) {
		this.credentialsExpiration.set(d);
	}
	public void setContainerAuthorization(String v) {
		this.containerAuthorization.set(v);
	}
	/** Credenziali con cui il client deve firmare la chiamata a STS (null: firma non verificata). */
	public void setStsCallerCredentials(AWSCredentials c) {
		this.stsCallerCredentials.set(c);
	}
	/**
	 * Se true STS accetta, oltre alle credenziali del chiamante, quelle note al simulatore (registrate per /echo o
	 * emesse da IMDS e container): serve per un AssumeRole sopra l'instance profile. Default false.
	 */
	public void setStsAcceptKnownCredentials(boolean v) {
		this.stsAcceptKnownCredentials.set(v);
	}
	/** Ruolo per cui STS risponde AccessDenied (null: nessuno). */
	public void setStsDeniedRoleArn(String roleArn) {
		this.stsDeniedRoleArn.set(roleArn);
	}
	/** Header Authorization dell'ultima chiamata a STS (es. per verificare regione e servizio dello scope). */
	public String getLastStsAuthorization() {
		return this.lastStsAuthorization.get();
	}
	/** Codice d'errore che STS deve restituire (null: successo). */
	public void setStsErrorCode(String v) {
		this.stsErrorCode.set(v);
	}

	public int getImdsTokenRequests() {
		return this.imdsTokenRequests.get();
	}
	public int getImdsCredentialsRequests() {
		return this.imdsCredentialsRequests.get();
	}
	public int getImdsRoleRequests() {
		return this.imdsRoleRequests.get();
	}
	public String getLastImdsTokenTtl() {
		return this.lastImdsTokenTtl.get();
	}
	/** Credenziali con cui il client deve firmare le chiamate a KMS (null: firma non verificata). */
	public void setKmsCallerCredentials(AWSCredentials c) {
		this.kmsCallerCredentials.set(c);
	}
	/** Se true (default) Encrypt e Decrypt senza EncryptionContext sono rifiutati, come da key policy. */
	/** Accetta su KMS anche le credenziali emesse dal simulatore (IMDS, container, STS), oltre a quelle del chiamante. */
	public void setKmsAcceptKnownCredentials(boolean v) {
		this.kmsAcceptKnownCredentials.set(v);
	}
	/** Access key id dell'ultima richiesta KMS (dallo scope della firma). */
	public String getLastKmsAccessKeyId() {
		return this.lastKmsAccessKeyId.get();
	}
	public void setKmsRegion(String region) {
		this.kmsRegion.set(region);
	}
	/** Ritardo applicato alla risposta con le credenziali dell'IMDS (prova del timeout di lettura). */
	public void setImdsDelayMillis(long v) {
		this.imdsDelayMillis = v;
	}
	public void setKmsDelayMillis(long v) {
		this.kmsDelayMillis = v;
	}
	public void setKmsRequireContext(boolean v) {
		this.kmsRequireContext = v;
	}
	/** Chiavi asimmetriche simulate (GetPublicKey, Sign, Decrypt RSA-OAEP, DeriveSharedSecret). */
	/**
	 * Registra una chiave simmetrica raggiungibile tramite l'alias indicato, l'id e l'ARN: Encrypt e GenerateDataKey
	 * restituiscono l'ARN e Decrypt accetta come 'KeyId' una qualsiasi delle tre forme, come KMS.
	 * @return ARN della chiave
	 */
	public String addKmsSymmetricKey(String alias) {
		String id = UUID.randomUUID().toString();
		String arn = "arn:aws:kms:" + STS_REGION + ":123456789012:key/" + id;
		this.kmsSymmetricKeys.put(alias, arn);
		this.kmsSymmetricKeys.put(id, arn);
		this.kmsSymmetricKeys.put(arn, arn);
		return arn;
	}

	private String kmsSymmetricKey(String keyId) {
		return keyId == null ? null : this.kmsSymmetricKeys.getOrDefault(keyId, keyId);
	}

	public AWSMockKmsAsymmetricKeys getKmsAsymmetricKeys() {
		return this.kmsAsymmetricKeys;
	}
	/** Operazione dell'ultima chiamata a KMS (es. 'Sign'). */
	public String getLastKmsOperation() {
		return this.lastKmsOperation.get();
	}
	public int getKmsRequests() {
		return this.kmsRequests.get();
	}
	public String getLastKmsSignatureCheck() {
		return this.lastKmsSignatureCheck.get();
	}
	public String getLastKmsAuthorization() {
		return this.lastKmsAuthorization.get();
	}
	/** Numero di header Authorization ricevuti nell'ultima chiamata a KMS (deve essere 1). */
	public int getLastKmsAuthorizationHeaders() {
		return this.lastKmsAuthorizationHeaders;
	}

	public int getContainerRequests() {
		return this.containerRequests.get();
	}
	public int getStsRequests() {
		return this.stsRequests.get();
	}
	public String getLastStsBody() {
		return this.lastStsBody.get();
	}
	/** Esito della verifica della firma dell'ultima chiamata a STS: "ok" o il motivo dello scarto. */
	public String getLastStsSignatureCheck() {
		return this.lastStsSignatureCheck.get();
	}
	/** Credenziali accettate da /echo nella verifica della firma, oltre a quelle emesse dal simulatore. */
	public void addEchoCallerCredentials(AWSCredentials c) {
		this.echoCallerCredentials.put(c.accessKeyId(), c);
	}
	public int getEchoRequests() {
		return this.echoRequests.get();
	}
	/** Esito della verifica della firma dell'ultima chiamata a /echo: "ok", "not signed" o il motivo dello scarto. */
	public String getLastEchoSignatureCheck() {
		return this.lastEchoSignatureCheck.get();
	}


	/**
	 * Le prossime {@code count} richieste KMS ricevono l'errore indicato (corpo JSON con {@code __type} e
	 * {@code message}, come KMS); le successive sono gestite normalmente.
	 */
	public void failNextKms(int count, int status, String type, String message) {
		ObjectNode out = JSON.createObjectNode();
		out.put(KMS_TYPE, type);
		out.put("message", message);
		this.kmsFailure.set(count, status, out.toString(), ContentType.create(KMS_CONTENT_TYPE));
	}

	/** Errori KMS iniettati non ancora restituiti (0 quando tutte le richieste previste li hanno ricevuti). */
	public int getKmsInjectedFailuresRemaining() {
		return this.kmsFailure.remaining();
	}

	/** Errori STS iniettati non ancora restituiti. */
	public int getStsInjectedFailuresRemaining() {
		return this.stsFailure.remaining();
	}

	/** Errori IMDS iniettati non ancora restituiti. */
	public int getImdsInjectedFailuresRemaining() {
		return this.imdsFailure.remaining();
	}

	/** Le prossime {@code count} richieste STS ricevono l'errore indicato (XML con {@code Code} e {@code Message}). */
	public void failNextSts(int count, int status, String code, String message) {
		this.stsFailure.set(count, status, stsError(code, message), ContentType.TEXT_XML);
	}

	/** Le prossime {@code count} letture delle credenziali IMDS ricevono lo stato HTTP indicato. */
	public void failNextImds(int count, int status) {
		this.imdsFailure.set(count, status, "", ContentType.TEXT_PLAIN);
	}

	/** Errore da restituire alle prossime richieste di un servizio. */
	private static final class InjectedFailure {
		private int remaining;
		private int status;
		private String body;
		private ContentType contentType;

		synchronized void set(int count, int status, String body, ContentType contentType) {
			this.remaining = count;
			this.status = status;
			this.body = body;
			this.contentType = contentType;
		}

		synchronized int remaining() {
			return this.remaining;
		}

		/** Risponde con l'errore se ne restano da restituire. */
		synchronized boolean reply(ClassicHttpResponse res) {
			if (this.remaining <= 0) {
				return false;
			}
			this.remaining--;
			AWSMockServer.reply(res, this.status, this.body, this.contentType);
			return true;
		}
	}

	/* === Gestione delle richieste === */

	private void handle(ClassicHttpRequest req, ClassicHttpResponse res, HttpContext ctx) throws IOException {
		String path;
		try {
			path = req.getUri().getPath();
		} catch (Exception e) {
			reply(res, 400, "bad uri", ContentType.TEXT_PLAIN);
			return;
		}
		String method = req.getMethod();
		if ("PUT".equals(method) && AWSCostanti.IMDS_PATH_TOKEN.equals(path)) {
			handleImdsToken(req, res);
		} else if ("GET".equals(method) && path.startsWith(AWSCostanti.IMDS_PATH_SECURITY_CREDENTIALS)) {
			handleImdsCredentials(req, res, path.substring(AWSCostanti.IMDS_PATH_SECURITY_CREDENTIALS.length()));
		} else if ("GET".equals(method) && CONTAINER_PATH.equals(path)) {
			handleContainer(req, res);
		} else if ("POST".equals(method) && STS_PATH.equals(path)) {
			handleSts(req, res);
		} else if ("POST".equals(method) && KMS_PATH.equals(path)) {
			handleKms(req, res);
		} else if (ECHO_PATH.equals(path) || path.startsWith(ECHO_PATH + "/")) {
			// anche sotto-path: un connettore GovWay di un'API REST accoda alla location il path della risorsa
			handleEcho(req, res);
		} else {
			reply(res, 404, "not found", ContentType.TEXT_PLAIN);
		}
	}

	private void handleImdsToken(ClassicHttpRequest req, ClassicHttpResponse res) {
		this.imdsTokenRequests.incrementAndGet();
		Header ttl = req.getFirstHeader(AWSCostanti.IMDS_HEADER_TOKEN_TTL);
		this.lastImdsTokenTtl.set(ttl == null ? null : ttl.getValue());
		if (this.imdsTokenDisabled) {
			reply(res, 403, "", ContentType.TEXT_PLAIN);
			return;
		}
		if (ttl == null) {
			reply(res, 400, "", ContentType.TEXT_PLAIN);
			return;
		}
		this.validImdsToken.set("imds-token-" + UUID.randomUUID());
		reply(res, 200, this.validImdsToken.get(), ContentType.TEXT_PLAIN);
	}

	private void handleImdsCredentials(ClassicHttpRequest req, ClassicHttpResponse res, String role) {
		Header token = req.getFirstHeader(AWSCostanti.IMDS_HEADER_TOKEN);
		String valid = this.validImdsToken.get();
		if (token == null || valid == null || !valid.equals(token.getValue())) {
			reply(res, 401, "", ContentType.TEXT_PLAIN);
			return;
		}
		if (this.imdsFailure.reply(res)) {
			return;
		}
		if (this.rejectNextCredentialsWith401) {
			this.rejectNextCredentialsWith401 = false;
			this.validImdsToken.set(null);
			reply(res, 401, "", ContentType.TEXT_PLAIN);
			return;
		}
		if (role.isEmpty()) {
			this.imdsRoleRequests.incrementAndGet();
			reply(res, 200, ROLE + "\n", ContentType.TEXT_PLAIN);
			return;
		}
		if (!ROLE.equals(role)) {
			reply(res, 404, "", ContentType.TEXT_PLAIN);
			return;
		}
		this.imdsCredentialsRequests.incrementAndGet();
		if (this.imdsDelayMillis > 0) {
			Utilities.sleep(this.imdsDelayMillis);
		}
		reply(res, 200, credentialsJson(this.imdsAccessKeyId.get(), true), ContentType.APPLICATION_JSON);
	}

	private void handleContainer(ClassicHttpRequest req, ClassicHttpResponse res) {
		this.containerRequests.incrementAndGet();
		if (this.containerAuthorization.get() != null) {
			Header auth = req.getFirstHeader("Authorization");
			if (auth == null || !this.containerAuthorization.get().equals(auth.getValue())) {
				reply(res, 403, "{\"message\":\"forbidden\"}", ContentType.APPLICATION_JSON);
				return;
			}
		}
		reply(res, 200, credentialsJson(CONTAINER_ISSUED_ACCESS_KEY_ID, false), ContentType.APPLICATION_JSON);
	}

	private void handleSts(ClassicHttpRequest req, ClassicHttpResponse res) throws IOException {
		this.stsRequests.incrementAndGet();
		byte[] body;
		try {
			body = req.getEntity() == null ? new byte[0] : EntityUtils.toByteArray(req.getEntity());
		} catch (Exception e) {
			throw new IOException(e.getMessage(), e);
		}
		this.lastStsBody.set(new String(body, StandardCharsets.UTF_8));
		Header auth = req.getFirstHeader(AWSSignatureV4.HEADER_AUTHORIZATION);
		this.lastStsAuthorization.set(auth == null ? null : auth.getValue());
		this.lastStsSignatureCheck.set(verifyStsSignature(req, body));
		if (this.stsFailure.reply(res)) {
			return;
		}
		if (!SIGNATURE_OK.equals(this.lastStsSignatureCheck.get())) {
			reply(res, 403, stsError("SignatureDoesNotMatch", this.lastStsSignatureCheck.get()), ContentType.TEXT_XML);
			return;
		}
		String denied = this.stsDeniedRoleArn.get();
		if (denied != null && this.lastStsBody.get().contains("RoleArn=" + URLEncoder.encode(denied, StandardCharsets.UTF_8))) {
			reply(res, 403, stsError("AccessDenied", "User is not authorized to perform: sts:AssumeRole on resource: " + denied), ContentType.TEXT_XML);
			return;
		}
		if (this.stsErrorCode.get() != null) {
			reply(res, 403, stsError(this.stsErrorCode.get(), "User is not authorized to perform: sts:AssumeRole"), ContentType.TEXT_XML);
			return;
		}
		String xml = "<AssumeRoleResponse xmlns=\"https://sts.amazonaws.com/doc/2011-06-15/\">" +
				"  <AssumeRoleResult>" +
				"    <AssumedRoleUser><Arn>arn:aws:sts::123456789012:assumed-role/govway-test-role/govway</Arn>" +
				"<AssumedRoleId>AROAEXAMPLE:govway</AssumedRoleId></AssumedRoleUser>" +
				"    <Credentials>" +
				"      <AccessKeyId>" + STS_ISSUED_ACCESS_KEY_ID + "</AccessKeyId>" +
				"      <SecretAccessKey>" + STS_ISSUED_SK + "</SecretAccessKey>" +
				"      <SessionToken>" + STS_ISSUED_ST + "</SessionToken>" +
				"      <Expiration>" + iso(this.credentialsExpiration.get()) + "</Expiration>" +
				"    </Credentials>" +
				"  </AssumeRoleResult>" +
				"  <ResponseMetadata><RequestId>c6104cbe-af31-11e0-8154-cbc7ccf896c7</RequestId></ResponseMetadata>" +
				"</AssumeRoleResponse>";
		reply(res, 200, xml, ContentType.TEXT_XML);
	}

	/**
	 * Ricalcola la firma come farebbe STS: stesse credenziali, stessa data ({@code X-Amz-Date}), stessi
	 * header firmati e stesso corpo; confronta l'header Authorization.
	 */
	/**
	 * Verifica della firma della chiamata a STS (solo se sono indicate le credenziali del chiamante): la regione è
	 * quella dello scope; oltre alle credenziali del chiamante sono accettate quelle note al simulatore (es. emesse
	 * dall'instance profile), se abilitato con {@link #setStsAcceptKnownCredentials(boolean)}.
	 */
	private String verifyStsSignature(ClassicHttpRequest req, byte[] body) {
		AWSCredentials caller = this.stsCallerCredentials.get();
		if (caller == null) {
			return SIGNATURE_OK;
		}
		Header auth = req.getFirstHeader(AWSSignatureV4.HEADER_AUTHORIZATION);
		Matcher m = auth == null ? null : CREDENTIAL_SCOPE.matcher(auth.getValue());
		if (m == null || !m.find()) {
			return verifySignature(req, body, caller, STS_REGION, AWSCostanti.STS_SERVICE);
		}
		AWSCredentials c = caller;
		if (!caller.accessKeyId().equals(m.group(1)) && this.stsAcceptKnownCredentials.get()) {
			c = findEchoCredentials(m.group(1));
			if (c == null) {
				return "unknown access key '" + m.group(1) + "'";
			}
		}
		return verifySignature(req, body, c, m.group(2), AWSCostanti.STS_SERVICE);
	}

	private static String verifySignature(ClassicHttpRequest req, byte[] body, AWSCredentials c, String region, String service) {
		if (c == null) {
			return SIGNATURE_OK;
		}
		Header auth = req.getFirstHeader(AWSSignatureV4.HEADER_AUTHORIZATION);
		Header date = req.getFirstHeader(AWSSignatureV4.HEADER_X_AMZ_DATE);
		if (auth == null || date == null) {
			return "missing Authorization or X-Amz-Date";
		}
		Header token = req.getFirstHeader(AWSSignatureV4.HEADER_X_AMZ_SECURITY_TOKEN);
		if (c.sessionToken() != null && (token == null || !c.sessionToken().equals(token.getValue()))) {
			return "missing or wrong X-Amz-Security-Token";
		}
		try {
			Matcher signedHeadersMatcher = SIGNED_HEADERS.matcher(auth.getValue());
			String signedHeaders = signedHeadersMatcher.find() ? signedHeadersMatcher.group(1) : auth.getValue();
			Map<String, String> toSign = new LinkedHashMap<>();
			for (String h : signedHeaders.split(";")) {
				if (!"host".equals(h) && !"x-amz-date".equals(h) && !"x-amz-security-token".equals(h)) {
					Header v = req.getFirstHeader(h);
					if (v == null) {
						return "signed header '" + h + "' not sent";
					}
					toSign.put(h, v.getValue());
				}
			}
			Instant d = AWSSignatureV4.parseAmzDate(date.getValue());
			Header host = req.getFirstHeader("Host");
			URI uri = new URI("http://" + host.getValue() + req.getRequestUri());
			AWSSignatureV4 signer = new AWSSignatureV4(c, region, service);
			String expected = signer.sign(req.getMethod(), uri, toSign, body, d, null).get(AWSSignatureV4.HEADER_AUTHORIZATION);
			return expected.equals(auth.getValue()) ? SIGNATURE_OK :
				"signature mismatch (expected " + expected + ")" + awsCanonicalStringHint(req, signedHeaders);
		} catch (Exception e) {
			return "verification error: " + e.getMessage();
		}
	}

	/**
	 * Come AWS, l'errore di firma riporta la canonical request attesa: contiene gli header firmati così come sono
	 * stati ricevuti, compreso {@code x-amz-security-token}. Serve a verificare che GovWay mascheri il session token
	 * prima di registrare o restituire l'errore.
	 */
	private static String awsCanonicalStringHint(ClassicHttpRequest req, String signedHeaders) {
		StringBuilder sb = new StringBuilder("\n\nThe Canonical String for this request should have been\n'")
				.append(req.getMethod()).append('\n').append(req.getPath()).append("\n\n");
		for (String h : signedHeaders.split(";")) {
			Header v = req.getFirstHeader(h);
			sb.append(h).append(':').append(v == null ? "" : v.getValue()).append('\n');
		}
		return sb.append('\n').append(signedHeaders).append("'").toString();
	}

	private void handleEcho(ClassicHttpRequest req, ClassicHttpResponse res) throws IOException {
		this.echoRequests.incrementAndGet();
		byte[] body = readBody(req);
		ObjectNode out = JSON.createObjectNode();
		Header auth = req.getFirstHeader(AWSSignatureV4.HEADER_AUTHORIZATION);
		Header vault = req.getFirstHeader(ECHO_HEADER_VAULT_TOKEN);
		out.put("authorization", auth == null ? null : auth.getValue());
		out.put("vaultToken", vault == null ? null : vault.getValue());
		out.put("authorizationHeaders", req.getHeaders(AWSSignatureV4.HEADER_AUTHORIZATION).length);
		out.put("method", req.getMethod());
		out.put("bodyLength", body.length);
		String signatureCheck = verifyEchoSignature(req, body);
		this.lastEchoSignatureCheck.set(signatureCheck);
		out.put("signatureCheck", signatureCheck);
		boolean signedKo = auth != null && auth.getValue().startsWith(AWSSignatureV4.ALGORITHM) && !SIGNATURE_OK.equals(signatureCheck);
		reply(res, signedKo ? 403 : 200, JSON.writeValueAsString(out), ContentType.APPLICATION_JSON);
	}

	private String verifyEchoSignature(ClassicHttpRequest req, byte[] body) {
		Header auth = req.getFirstHeader(AWSSignatureV4.HEADER_AUTHORIZATION);
		if (auth == null || !auth.getValue().startsWith(AWSSignatureV4.ALGORITHM)) {
			return "not signed";
		}
		Matcher m = CREDENTIAL_SCOPE.matcher(auth.getValue());
		if (!m.find()) {
			return "malformed Authorization";
		}
		AWSCredentials c = findEchoCredentials(m.group(1));
		if (c == null) {
			return "unknown access key '" + m.group(1) + "'";
		}
		return verifySignature(req, body, c, m.group(2), m.group(3));
	}

	private AWSCredentials findEchoCredentials(String accessKeyId) {
		AWSCredentials c = this.echoCallerCredentials.get(accessKeyId);
		if (c != null) {
			return c;
		}
		if (STS_ISSUED_ACCESS_KEY_ID.equals(accessKeyId)) {
			return new AWSCredentials(STS_ISSUED_ACCESS_KEY_ID, STS_ISSUED_SK, STS_ISSUED_ST, null, null);
		}
		if (accessKeyId.equals(this.imdsAccessKeyId.get()) || CONTAINER_ISSUED_ACCESS_KEY_ID.equals(accessKeyId)) {
			return new AWSCredentials(accessKeyId, MOCK_ISSUED_SK, MOCK_ISSUED_ST, null, null);
		}
		return null;
	}

	/**
	 * KMS simulato. Il "ciphertext" è il base64 di un JSON con chiave, context e plaintext: non è cifrato, ma
	 * come in KMS la decifratura riesce solo presentando lo stesso EncryptionContext usato in cifratura.
	 */
	private void handleKms(ClassicHttpRequest req, ClassicHttpResponse res) throws IOException {
		this.kmsRequests.incrementAndGet();
		byte[] body = readBody(req);
		this.lastKmsAuthorizationHeaders = req.getHeaders(AWSSignatureV4.HEADER_AUTHORIZATION).length;
		Header auth = req.getFirstHeader(AWSSignatureV4.HEADER_AUTHORIZATION);
		this.lastKmsAuthorization.set(auth == null ? null : auth.getValue());
		this.lastKmsSignatureCheck.set(verifySignature(req, body, kmsCredentials(auth), this.kmsRegion.get(), "kms"));
		if (this.kmsDelayMillis > 0) {
			Utilities.sleep(this.kmsDelayMillis);
		}
		res.setHeader("x-amzn-RequestId", KMS_REQUEST_ID);
		if (this.kmsFailure.reply(res)) {
			return;
		}
		if (!SIGNATURE_OK.equals(this.lastKmsSignatureCheck.get())) {
			replyKmsError(res, 400, "InvalidSignatureException", this.lastKmsSignatureCheck.get());
			return;
		}
		Header target = req.getFirstHeader("X-Amz-Target");
		String operation = target == null ? "" : target.getValue().replace(KMS_TARGET_PREFIX, "");
		this.lastKmsOperation.set(operation);
		JsonNode request = JSON.readTree(body);
		// chiavi asimmetriche (firma, decifratura RSA-OAEP, ECDH): nessun encryption context
		AWSMockKmsAsymmetricKeys.Reply asymmetric = this.kmsAsymmetricKeys.handle(operation, request);
		if (asymmetric != null) {
			replyAsymmetric(res, asymmetric);
			return;
		}
		JsonNode context = request.get(KMS_CONTEXT);
		if (this.kmsRequireContext && (context == null || context.isEmpty())) {
			replyKmsError(res, 400, "AccessDeniedException", "EncryptionContext required by key policy");
			return;
		}
		if ("Encrypt".equals(operation)) {
			kmsEncrypt(request, context, res);
		} else if ("GenerateDataKey".equals(operation)) {
			kmsGenerateDataKey(request, context, res);
		} else if ("Decrypt".equals(operation)) {
			kmsDecrypt(request, context, res);
		} else {
			replyKmsError(res, 400, "UnsupportedOperationException", "operation '" + operation + "' not supported by the mock");
		}
	}

	/** Credenziali con cui verificare la firma KMS: quelle del chiamante o, se abilitato, quelle emesse dal simulatore. */
	private AWSCredentials kmsCredentials(Header auth) {
		Matcher m = auth == null ? null : CREDENTIAL_SCOPE.matcher(auth.getValue());
		String accessKeyId = m != null && m.find() ? m.group(1) : null;
		this.lastKmsAccessKeyId.set(accessKeyId);
		AWSCredentials caller = this.kmsCallerCredentials.get();
		if (caller != null && accessKeyId != null && !caller.accessKeyId().equals(accessKeyId) && this.kmsAcceptKnownCredentials.get()) {
			AWSCredentials known = findEchoCredentials(accessKeyId);
			return known != null ? known : caller;
		}
		return caller;
	}

	private static void replyAsymmetric(ClassicHttpResponse res, AWSMockKmsAsymmetricKeys.Reply asymmetric) throws IOException {
		if (asymmetric.status() == 200) {
			reply(res, 200, asymmetric.json(), ContentType.create(KMS_CONTENT_TYPE));
		} else {
			replyKmsError(res, asymmetric.status(), asymmetric.errorType(), asymmetric.errorMessage());
		}
	}

	private void kmsEncrypt(JsonNode request, JsonNode context, ClassicHttpResponse res) throws IOException {
		byte[] plaintext;
		try {
			plaintext = Base64Utilities.decode(request.path(KMS_PLAINTEXT).asText());
		} catch (IllegalArgumentException e) {
			replyKmsError(res, 400, KMS_VALIDATION, "Plaintext is not valid base64");
			return;
		}
		if (plaintext.length > KMS_MAX_PLAINTEXT_BYTES) {
			replyKmsError(res, 400, KMS_VALIDATION,
					"1 validation error detected: Value at 'plaintext' failed to satisfy constraint: Member must have length less than or equal to " + KMS_MAX_PLAINTEXT_BYTES);
			return;
		}
		ObjectNode blob = JSON.createObjectNode();
		blob.put("k", kmsSymmetricKey(request.path(KMS_KEY_ID).asText()));
		blob.set("c", context == null ? JSON.createObjectNode() : context);
		blob.put("p", request.path(KMS_PLAINTEXT).asText());
		ObjectNode out = JSON.createObjectNode();
		out.put(KMS_CIPHERTEXT_BLOB, Base64Utilities.encodeAsString(JSON.writeValueAsBytes(blob)));
		out.put(KMS_KEY_ID, blob.get("k").asText());
		out.put("EncryptionAlgorithm", "SYMMETRIC_DEFAULT");
		reply(res, 200, JSON.writeValueAsString(out), ContentType.APPLICATION_JSON);
	}

	/** Data key AES-256 casuale; il "ciphertext" ha lo stesso formato di Encrypt (decifrabile con Decrypt e lo stesso context). */
	private void kmsGenerateDataKey(JsonNode request, JsonNode context, ClassicHttpResponse res) throws IOException {
		if (!"AES_256".equals(request.path("KeySpec").asText())) {
			replyKmsError(res, 400, KMS_VALIDATION, "KeySpec AES_256 expected by the mock");
			return;
		}
		byte[] dataKey = new byte[32];
		RandomUtilities.getSecureRandom().nextBytes(dataKey);
		String plaintext = Base64Utilities.encodeAsString(dataKey);
		ObjectNode blob = JSON.createObjectNode();
		blob.put("k", kmsSymmetricKey(request.path(KMS_KEY_ID).asText()));
		blob.set("c", context == null ? JSON.createObjectNode() : context);
		blob.put("p", plaintext);
		ObjectNode out = JSON.createObjectNode();
		out.put(KMS_CIPHERTEXT_BLOB, Base64Utilities.encodeAsString(JSON.writeValueAsBytes(blob)));
		out.put(KMS_PLAINTEXT, plaintext);
		out.put(KMS_KEY_ID, blob.get("k").asText());
		reply(res, 200, JSON.writeValueAsString(out), ContentType.APPLICATION_JSON);
	}

	private void kmsDecrypt(JsonNode request, JsonNode context, ClassicHttpResponse res) throws IOException {
		JsonNode blob;
		try {
			blob = JSON.readTree(Base64Utilities.decode(request.path(KMS_CIPHERTEXT_BLOB).asText()));
		} catch (IllegalArgumentException e) {
			replyKmsError(res, 400, "InvalidCiphertextException", "malformed ciphertext");
			return;
		}
		String keyId = kmsSymmetricKey(request.path(KMS_KEY_ID).asText(null));
		if (keyId != null && !keyId.equals(blob.path("k").asText())) {
			// come KMS: con KeyId la decifratura usa solo quella chiave
			replyKmsError(res, 400, "IncorrectKeyException", "The key ID in the request does not identify a KMS key that can perform this operation.");
			return;
		}
		JsonNode expected = blob.get("c");
		JsonNode actual = context == null ? JSON.createObjectNode() : context;
		if (!expected.equals(actual)) {
			replyKmsError(res, 400, "InvalidCiphertextException", null);
			return;
		}
		ObjectNode out = JSON.createObjectNode();
		out.put(KMS_KEY_ID, blob.path("k").asText());
		out.put(KMS_PLAINTEXT, blob.path("p").asText());
		out.put("EncryptionAlgorithm", "SYMMETRIC_DEFAULT");
		reply(res, 200, JSON.writeValueAsString(out), ContentType.APPLICATION_JSON);
	}

	private static void replyKmsError(ClassicHttpResponse res, int code, String type, String message) throws IOException {
		ObjectNode out = JSON.createObjectNode();
		out.put(KMS_TYPE, type);
		if (message != null) {
			out.put("message", message);
		}
		reply(res, code, JSON.writeValueAsString(out), ContentType.create(KMS_CONTENT_TYPE));
	}

	private static byte[] readBody(ClassicHttpRequest req) throws IOException {
		try {
			return req.getEntity() == null ? new byte[0] : EntityUtils.toByteArray(req.getEntity());
		} catch (Exception e) {
			throw new IOException(e.getMessage(), e);
		}
	}

	private String credentialsJson(String accessKeyId, boolean imds) {
		return "{" + (imds ? "\"Code\":\"Success\",\"LastUpdated\":\"" + iso(Instant.ofEpochMilli(DateManager.getTimeMillis())) + "\",\"Type\":\"AWS-HMAC\"," : "") +
				"\"AccessKeyId\":\"" + accessKeyId + "\"," +
				"\"SecretAccessKey\":\"" + MOCK_ISSUED_SK + "\"," +
				"\"Token\":\"" + MOCK_ISSUED_ST + "\"," +
				"\"Expiration\":\"" + iso(this.credentialsExpiration.get()) + "\"}";
	}

	private static String stsError(String code, String message) {
		return "<ErrorResponse xmlns=\"https://sts.amazonaws.com/doc/2011-06-15/\"><Error><Type>Sender</Type><Code>" + code +
				"</Code><Message>" + message.replace("&", "&amp;").replace("<", "&lt;") + "</Message></Error>" +
				"<RequestId>0b6e3f2a-0000-0000-0000-000000000000</RequestId></ErrorResponse>";
	}

	private static String iso(Instant d) {
		return ISO_SECONDS.format(d);
	}

	private static void reply(ClassicHttpResponse res, int code, String body, ContentType ct) {
		res.setCode(code);
		res.setEntity(new StringEntity(body, ct));
	}

}
