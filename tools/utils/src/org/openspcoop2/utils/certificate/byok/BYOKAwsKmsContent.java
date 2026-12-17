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
package org.openspcoop2.utils.certificate.byok;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.io.Base64Utilities;
import org.openspcoop2.utils.json.JSONUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Contenuto cifrato con AWS KMS nel formato 'govway-kms' (JSON):
 * <pre>
 * {"format":"govway-kms","version":1,"keyId":"alias/...","encryptionContext":{"ente":"...","uso":"..."},
 *  "mode":"direct","ciphertext":"&lt;CiphertextBlob base64&gt;"}
 * {..., "mode":"envelope","encryptedDataKey":"&lt;CiphertextBlob della data key&gt;","iv":"&lt;12 byte base64&gt;",
 *  "ciphertext":"&lt;AES-256-GCM con tag, base64&gt;"}
 * </pre>
 * In 'direct' l'intestazione è protetta da KMS tramite l'encryption context; in 'envelope' {@link #getAad()} (formato,
 * versione, chiave, context e modalità) è il dato autenticato di AES-GCM: un'intestazione alterata fa fallire la
 * decifratura. Il contenuto non contiene mai dati in chiaro.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class BYOKAwsKmsContent {

	public static final String FORMAT = "govway-kms";
	public static final int VERSION = 1;
	public static final String MODE_DIRECT = "direct";
	public static final String MODE_ENVELOPE = "envelope";

	private static final String FIELD_FORMAT = "format";
	private static final String FIELD_VERSION = "version";
	private static final String FIELD_KEY_ID = "keyId";
	private static final String FIELD_CONTEXT = "encryptionContext";
	private static final String FIELD_MODE = "mode";
	private static final String FIELD_ENCRYPTED_DATA_KEY = "encryptedDataKey";
	private static final String FIELD_IV = "iv";
	private static final String FIELD_CIPHERTEXT = "ciphertext";
	private static final String INVALID = "Invalid '" + FORMAT + "' content: ";
	private static final String FIELD_MSG = "field '";

	private final String keyId;
	private final Map<String, String> encryptionContext;
	private final String mode;
	private final byte[] encryptedDataKey;
	private final byte[] iv;
	private final byte[] ciphertext;

	private BYOKAwsKmsContent(String keyId, Map<String, String> encryptionContext, String mode, byte[] encryptedDataKey, byte[] iv, byte[] ciphertext) {
		this.keyId = keyId;
		this.encryptionContext = Collections.unmodifiableMap(new TreeMap<>(encryptionContext));
		this.mode = mode;
		this.encryptedDataKey = encryptedDataKey;
		this.iv = iv;
		this.ciphertext = ciphertext;
	}

	public static BYOKAwsKmsContent direct(String keyId, Map<String, String> encryptionContext, byte[] ciphertextBlob) {
		return new BYOKAwsKmsContent(keyId, encryptionContext, MODE_DIRECT, null, null, ciphertextBlob);
	}

	public static BYOKAwsKmsContent envelope(String keyId, Map<String, String> encryptionContext, byte[] encryptedDataKey, byte[] iv, byte[] ciphertext) {
		return new BYOKAwsKmsContent(keyId, encryptionContext, MODE_ENVELOPE, encryptedDataKey, iv, ciphertext);
	}

	public String getKeyId() {
		return this.keyId;
	}
	public Map<String, String> getEncryptionContext() {
		return this.encryptionContext;
	}
	public String getMode() {
		return this.mode;
	}
	public boolean isEnvelope() {
		return MODE_ENVELOPE.equals(this.mode);
	}
	public byte[] getEncryptedDataKey() {
		return this.encryptedDataKey;
	}
	public byte[] getIv() {
		return this.iv;
	}
	public byte[] getCiphertext() {
		return this.ciphertext;
	}

	/** Intestazione in forma canonica (campi in ordine fisso, context ordinato): dato autenticato di AES-GCM. */
	public byte[] getAad() throws UtilsException {
		return JSONUtils.getInstance().toByteArray(header());
	}

	private ObjectNode header() throws UtilsException {
		ObjectNode n = JSONUtils.getInstance().newObjectNode();
		n.put(FIELD_FORMAT, FORMAT);
		n.put(FIELD_VERSION, VERSION);
		n.put(FIELD_KEY_ID, this.keyId);
		ObjectNode c = n.putObject(FIELD_CONTEXT);
		this.encryptionContext.forEach(c::put);
		n.put(FIELD_MODE, this.mode);
		return n;
	}

	public byte[] toBytes() throws UtilsException {
		ObjectNode n = header();
		if (this.isEnvelope()) {
			n.put(FIELD_ENCRYPTED_DATA_KEY, Base64Utilities.encodeAsString(this.encryptedDataKey));
			n.put(FIELD_IV, Base64Utilities.encodeAsString(this.iv));
		}
		n.put(FIELD_CIPHERTEXT, Base64Utilities.encodeAsString(this.ciphertext));
		return JSONUtils.getInstance().toByteArray(n);
	}

	/** True se il contenuto sembra un JSON 'govway-kms' (senza validarlo). */
	public static boolean isContent(byte[] content) {
		if (content == null) {
			return false;
		}
		String s = new String(content, StandardCharsets.UTF_8).trim();
		return s.startsWith("{") && s.contains("\"" + FORMAT + "\"");
	}

	public static BYOKAwsKmsContent parse(byte[] content) throws UtilsException {
		JsonNode n;
		try {
			n = JSONUtils.getInstance().getAsNode(content);
		} catch (UtilsException e) {
			throw new UtilsException(INVALID + "not a JSON document", e);
		}
		if (n == null || !n.isObject() || !FORMAT.equals(n.path(FIELD_FORMAT).asText(null))) {
			throw new UtilsException(INVALID + FIELD_MSG + FIELD_FORMAT + "' is not '" + FORMAT + "'");
		}
		if (!n.path(FIELD_VERSION).isInt() || n.path(FIELD_VERSION).asInt() != VERSION) {
			throw new UtilsException(INVALID + "unsupported version '" + n.path(FIELD_VERSION).asText() + "' (supported: " + VERSION + ")");
		}
		String keyId = text(n, FIELD_KEY_ID);
		Map<String, String> context = context(n.path(FIELD_CONTEXT));
		String mode = text(n, FIELD_MODE);
		byte[] ciphertext = binary(n, FIELD_CIPHERTEXT);
		if (MODE_DIRECT.equals(mode)) {
			return direct(keyId, context, ciphertext);
		}
		if (MODE_ENVELOPE.equals(mode)) {
			return envelope(keyId, context, binary(n, FIELD_ENCRYPTED_DATA_KEY), binary(n, FIELD_IV), ciphertext);
		}
		throw new UtilsException(INVALID + "unsupported mode '" + mode + "' (supported: " + MODE_DIRECT + ", " + MODE_ENVELOPE + ")");
	}

	private static String text(JsonNode n, String field) throws UtilsException {
		String v = n.path(field).asText(null);
		if (v == null || v.isEmpty()) {
			throw new UtilsException(INVALID + FIELD_MSG + field + "' missing");
		}
		return v;
	}

	private static byte[] binary(JsonNode n, String field) throws UtilsException {
		try {
			// decodifica rigorosa: un valore non base64 è un contenuto non valido (nessun invio a KMS)
			return Base64.getDecoder().decode(text(n, field));
		} catch (IllegalArgumentException e) {
			throw new UtilsException(INVALID + FIELD_MSG + field + "' is not base64", e);
		}
	}

	private static Map<String, String> context(JsonNode c) throws UtilsException {
		Map<String, String> m = new TreeMap<>();
		if (c.isMissingNode() || c.isNull()) {
			return m;
		}
		if (!c.isObject()) {
			throw new UtilsException(INVALID + FIELD_MSG + FIELD_CONTEXT + "' is not an object");
		}
		for (Map.Entry<String, JsonNode> e : c.properties()) {
			if (!e.getValue().isTextual()) {
				throw new UtilsException(INVALID + "value of '" + FIELD_CONTEXT + "." + e.getKey() + "' is not a string");
			}
			m.put(e.getKey(), e.getValue().asText());
		}
		return m;
	}

}
