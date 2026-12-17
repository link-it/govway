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

import java.security.KeyPair;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.MGF1ParameterSpec;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;

import org.bouncycastle.crypto.Digest;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.digests.SHA512Digest;
import org.bouncycastle.crypto.engines.RSABlindedEngine;
import org.bouncycastle.crypto.params.ParametersWithRandom;
import org.bouncycastle.crypto.signers.PSSSigner;
import org.bouncycastle.crypto.util.PrivateKeyFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.KeyUtils;
import org.openspcoop2.utils.io.Base64Utilities;
import org.openspcoop2.utils.io.HexBinaryUtilities;
import org.openspcoop2.utils.json.JSONUtils;
import org.openspcoop2.utils.random.RandomUtilities;

/**
 * Chiavi asimmetriche simulate per {@link AWSMockServer}: GetPublicKey, Sign (MessageType DIGEST), Decrypt RSA-OAEP e
 * DeriveSharedSecret ECDH, con chiavi generate in memoria e gli stessi controlli di KMS su uso e algoritmi.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSMockKmsAsymmetricKeys {

	private static final String OP_SIGN = "Sign";
	private static final String OP_DERIVE_SHARED_SECRET = "DeriveSharedSecret";
	private static final String OP_GET_PUBLIC_KEY = "GetPublicKey";
	private static final String OP_DECRYPT = "Decrypt";

	/** Esito di un'operazione: stato HTTP e corpo JSON (successo) o tipo e messaggio d'errore. */
	public record Reply(int status, String json, String errorType, String errorMessage) {
		static Reply ok(String json) {
			return new Reply(200, json, null, null);
		}
		static Reply error(String type, String message) {
			return new Reply(400, null, type, message);
		}
	}

	private record MockKey(String arn, String keySpec, String keyUsage, KeyPair keyPair, List<String> algorithms) {}

	public static final String USAGE_SIGN_VERIFY = "SIGN_VERIFY";
	public static final String USAGE_ENCRYPT_DECRYPT = "ENCRYPT_DECRYPT";
	public static final String USAGE_KEY_AGREEMENT = "KEY_AGREEMENT";

	private static final String KEY_ID = "KeyId";
	private static final String VALIDATION = "ValidationException";
	private static final String ECDH = "ECDH";
	private static final ObjectMapper JSON = JSONUtils.getObjectMapper();
	private static final String ARN_PREFIX = "arn:aws:kms:" + AWSMockServer.STS_REGION + ":123456789012:key/";

	/** Prefissi DER DigestInfo di PKCS#1 v1.5 per SHA-256/384/512. */
	private static final Map<String, byte[]> DIGEST_INFO = Map.of(
			"256", hex("3031300d060960864801650304020105000420"),
			"384", hex("3041300d060960864801650304020205000430"),
			"512", hex("3051300d060960864801650304020305000440"));

	private final Map<String, MockKey> keys = new ConcurrentHashMap<>();
	/** ARN delle chiavi disabilitate: ogni operazione risponde DisabledException, come KMS. */
	private final Set<String> disabled = ConcurrentHashMap.newKeySet();

	private static byte[] hex(String value) {
		try {
			return HexBinaryUtilities.decode(value);
		} catch (UtilsException e) {
			throw new IllegalStateException(e.getMessage(), e);
		}
	}

	/**
	 * Registra una chiave (es. alias 'alias/govway-test-sign-rsa'): raggiungibile tramite l'alias, l'id e l'ARN.
	 * @return ARN della chiave
	 */
	public String add(String alias, KeyPair keyPair, String keySpec, String keyUsage) {
		String id = UUID.randomUUID().toString();
		MockKey k = new MockKey(ARN_PREFIX + id, keySpec, keyUsage, keyPair, algorithms(keySpec, keyUsage));
		this.keys.put(alias, k);
		this.keys.put(id, k);
		this.keys.put(k.arn(), k);
		return k.arn();
	}

	/** Disabilita (true) o riabilita (false) la chiave indicata (alias, id o ARN). */
	public void setDisabled(String keyId, boolean value) {
		MockKey k = this.keys.get(keyId);
		if (k == null) {
			throw new IllegalArgumentException("Key '" + keyId + "' does not exist");
		}
		if (value) {
			this.disabled.add(k.arn());
		} else {
			this.disabled.remove(k.arn());
		}
	}

	/** True se il KeyId della richiesta indica una chiave asimmetrica simulata. */
	public boolean isAsymmetric(JsonNode request) {
		return this.keys.containsKey(request.path(KEY_ID).asText(""));
	}

	private static List<String> algorithms(String keySpec, String keyUsage) {
		if (USAGE_KEY_AGREEMENT.equals(keyUsage)) {
			return List.of(ECDH);
		}
		if (USAGE_ENCRYPT_DECRYPT.equals(keyUsage)) {
			return List.of("RSAES_OAEP_SHA_1", "RSAES_OAEP_SHA_256");
		}
		return switch (keySpec) {
		case "ECC_NIST_P256" -> List.of("ECDSA_SHA_256");
		case "ECC_NIST_P384" -> List.of("ECDSA_SHA_384");
		case "ECC_NIST_P521" -> List.of("ECDSA_SHA_512");
		default -> List.of("RSASSA_PSS_SHA_256", "RSASSA_PSS_SHA_384", "RSASSA_PSS_SHA_512",
				"RSASSA_PKCS1_V1_5_SHA_256", "RSASSA_PKCS1_V1_5_SHA_384", "RSASSA_PKCS1_V1_5_SHA_512");
		};
	}

	/** Esegue l'operazione; null se l'operazione non riguarda le chiavi asimmetriche. */
	public Reply handle(String operation, JsonNode request) {
		MockKey k = this.keys.get(request.path(KEY_ID).asText(""));
		if (k == null) {
			return OP_GET_PUBLIC_KEY.equals(operation) || OP_SIGN.equals(operation) || OP_DERIVE_SHARED_SECRET.equals(operation)
					? Reply.error("NotFoundException", "Key '" + request.path(KEY_ID).asText("") + "' does not exist") : null;
		}
		if (this.disabled.contains(k.arn())) {
			return Reply.error("DisabledException", k.arn() + " is disabled.");
		}
		try {
			return switch (operation) {
			case OP_GET_PUBLIC_KEY -> getPublicKey(k);
			case OP_SIGN -> sign(k, request);
			case OP_DECRYPT -> decrypt(k, request);
			case OP_DERIVE_SHARED_SECRET -> derive(k, request);
			default -> Reply.error("UnsupportedOperationException", "operation '" + operation + "' not supported by the mock");
			};
		} catch (Exception e) {
			return new Reply(500, null, "KMSInternalException", e.getClass().getSimpleName() + ": " + e.getMessage());
		}
	}

	private static Reply getPublicKey(MockKey k) throws Exception {
		ObjectNode out = JSON.createObjectNode();
		out.put(KEY_ID, k.arn());
		out.put("PublicKey", Base64Utilities.encodeAsString(k.keyPair().getPublic().getEncoded()));
		out.put("KeySpec", k.keySpec());
		out.put("KeyUsage", k.keyUsage());
		String field = switch (k.keyUsage()) {
		case USAGE_ENCRYPT_DECRYPT -> "EncryptionAlgorithms";
		case USAGE_KEY_AGREEMENT -> "KeyAgreementAlgorithms";
		default -> "SigningAlgorithms";
		};
		ArrayNode a = out.putArray(field);
		k.algorithms().forEach(a::add);
		return Reply.ok(JSON.writeValueAsString(out));
	}

	private Reply sign(MockKey k, JsonNode request) throws Exception {
		if (!USAGE_SIGN_VERIFY.equals(k.keyUsage())) {
			return invalidKeyUsage(k, OP_SIGN);
		}
		String algorithm = request.path("SigningAlgorithm").asText("");
		if (!k.algorithms().contains(algorithm)) {
			return Reply.error(VALIDATION, "SigningAlgorithm " + algorithm + " is not valid for key " + k.keySpec());
		}
		if (!"DIGEST".equals(request.path("MessageType").asText(""))) {
			return Reply.error(VALIDATION, "the mock supports only MessageType DIGEST");
		}
		byte[] digest = Base64Utilities.decode(request.path("Message").asText(""));
		String bits = algorithm.substring(algorithm.length() - 3);
		if (digest.length != Integer.parseInt(bits) / 8) {
			return Reply.error(VALIDATION, "Digest is invalid length for algorithm " + algorithm);
		}
		byte[] signature;
		if (algorithm.startsWith("RSASSA_PKCS1")) {
			Signature s = Signature.getInstance("NONEwithRSA");
			s.initSign(k.keyPair().getPrivate());
			s.update(DIGEST_INFO.get(bits));
			s.update(digest);
			signature = s.sign();
		} else if (algorithm.startsWith("RSASSA_PSS")) {
			PSSSigner signer = PSSSigner.createRawSigner(new RSABlindedEngine(), digest(bits), digest(bits), digest.length, PSSSigner.TRAILER_IMPLICIT);
			signer.init(true, new ParametersWithRandom(PrivateKeyFactory.createKey(k.keyPair().getPrivate().getEncoded()), RandomUtilities.getSecureRandom()));
			signer.update(digest, 0, digest.length);
			signature = signer.generateSignature();
		} else {
			Signature s = Signature.getInstance("NONEwithECDSA");
			s.initSign(k.keyPair().getPrivate());
			s.update(digest);
			signature = s.sign();
		}
		ObjectNode out = JSON.createObjectNode();
		out.put(KEY_ID, k.arn());
		out.put("Signature", Base64Utilities.encodeAsString(signature));
		out.put("SigningAlgorithm", algorithm);
		return Reply.ok(JSON.writeValueAsString(out));
	}

	private static Reply invalidKeyUsage(MockKey k, String operation) {
		return Reply.error("InvalidKeyUsageException", "KeyUsage " + k.keyUsage() + " is not compatible with " + operation);
	}

	private static Digest digest(String bits) {
		return switch (bits) {
		case "384" -> new SHA384Digest();
		case "512" -> new SHA512Digest();
		default -> new SHA256Digest();
		};
	}

	private static Reply decrypt(MockKey k, JsonNode request) throws Exception {
		if (!USAGE_ENCRYPT_DECRYPT.equals(k.keyUsage())) {
			return invalidKeyUsage(k, OP_DECRYPT);
		}
		String algorithm = request.path("EncryptionAlgorithm").asText("");
		if (!k.algorithms().contains(algorithm)) {
			return Reply.error(VALIDATION, "EncryptionAlgorithm " + algorithm + " is not valid for key " + k.keySpec());
		}
		String hash = algorithm.endsWith("256") ? "SHA-256" : "SHA-1";
		Cipher c = Cipher.getInstance("RSA/ECB/OAEPPadding");
		c.init(Cipher.DECRYPT_MODE, k.keyPair().getPrivate(), new OAEPParameterSpec(hash, "MGF1", new MGF1ParameterSpec(hash), PSource.PSpecified.DEFAULT));
		byte[] plaintext;
		try {
			plaintext = c.doFinal(Base64Utilities.decode(request.path("CiphertextBlob").asText("")));
		} catch (Exception e) {
			return Reply.error("InvalidCiphertextException", null);
		}
		ObjectNode out = JSON.createObjectNode();
		out.put(KEY_ID, k.arn());
		out.put("Plaintext", Base64Utilities.encodeAsString(plaintext));
		out.put("EncryptionAlgorithm", algorithm);
		return Reply.ok(JSON.writeValueAsString(out));
	}

	private static Reply derive(MockKey k, JsonNode request) throws Exception {
		if (!USAGE_KEY_AGREEMENT.equals(k.keyUsage())) {
			return invalidKeyUsage(k, OP_DERIVE_SHARED_SECRET);
		}
		if (!ECDH.equals(request.path("KeyAgreementAlgorithm").asText(""))) {
			return Reply.error(VALIDATION, "KeyAgreementAlgorithm must be ECDH");
		}
		PublicKey peer = KeyUtils.getInstance("EC").readPublicKeyDERFormat(Base64Utilities.decode(request.path("PublicKey").asText("")));
		KeyAgreement ka = KeyAgreement.getInstance(ECDH);
		ka.init(k.keyPair().getPrivate());
		ka.doPhase(peer, true);
		ObjectNode out = JSON.createObjectNode();
		out.put(KEY_ID, k.arn());
		out.put("SharedSecret", Base64Utilities.encodeAsString(ka.generateSecret()));
		out.put("KeyAgreementAlgorithm", ECDH);
		return Reply.ok(JSON.writeValueAsString(out));
	}

}
