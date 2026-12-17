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
package org.openspcoop2.utils.security.aws.kms;

import java.io.ByteArrayOutputStream;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.NoSuchAlgorithmException;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.security.spec.MGF1ParameterSpec;
import java.util.Locale;

import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.CipherSpi;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.NoSuchPaddingException;
import javax.crypto.ShortBufferException;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

import org.openspcoop2.utils.UtilsException;

/**
 * Decifratura RSA-OAEP con una chiave privata in AWS KMS (uso ENCRYPT_DECRYPT), anche come 'unwrap' di una chiave
 * simmetrica (JWE, XML Encryption, WS-Security).
 * <p>
 * KMS ammette solo OAEP con SHA-1 o SHA-256 e MGF1 sullo stesso hash, senza etichetta. Senza parametri espliciti la
 * trasformazione {@code OAEPWithSHA-256AndMGF1Padding} usa MGF1 con SHA-256 (come JOSE 'RSA-OAEP-256'), mentre
 * {@code OAEPPadding} usa SHA-1. La cifratura si esegue con la chiave pubblica e un provider qualsiasi.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsCipherSpi extends CipherSpi {

	private static final String SHA_1 = "SHA-1";
	private static final String SHA_256 = "SHA-256";

	/** Hash OAEP fissato dalla trasformazione (null: dai parametri, SHA-1 se assenti). */
	private final String fixedDigest;

	private String digest;
	private AWSKmsRSAPrivateKey key;
	private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

	public AWSKmsCipherSpi(String fixedDigest) {
		this.fixedDigest = fixedDigest;
	}

	@Override
	protected void engineSetMode(String mode) throws NoSuchAlgorithmException {
		if (!"ECB".equalsIgnoreCase(mode) && !"NONE".equalsIgnoreCase(mode)) {
			throw new NoSuchAlgorithmException("Mode " + mode + " not supported");
		}
	}

	@Override
	protected void engineSetPadding(String padding) throws NoSuchPaddingException {
		String p = padding == null ? "" : padding.toUpperCase(Locale.ROOT);
		if (!p.startsWith("OAEP")) {
			throw new NoSuchPaddingException("Padding " + padding + " not supported by AWS KMS (OAEP only)");
		}
	}

	@Override
	protected int engineGetBlockSize() {
		return 0;
	}

	@Override
	protected int engineGetOutputSize(int inputLen) {
		return this.key == null ? 0 : (this.key.getModulus().bitLength() + 7) / 8;
	}

	@Override
	protected byte[] engineGetIV() {
		return null; // NOSONAR: nessun IV per RSA
	}

	@Override
	protected AlgorithmParameters engineGetParameters() {
		if (this.digest == null) {
			return null;
		}
		try {
			AlgorithmParameters ap = AlgorithmParameters.getInstance("OAEP");
			ap.init(new OAEPParameterSpec(this.digest, "MGF1", new MGF1ParameterSpec(this.digest), PSource.PSpecified.DEFAULT));
			return ap;
		} catch (NoSuchAlgorithmException | InvalidParameterSpecException e) {
			throw new ProviderException(e.getMessage(), e);
		}
	}

	@Override
	protected void engineInit(int opmode, Key k, SecureRandom random) throws InvalidKeyException {
		try {
			init(opmode, k, null);
		} catch (InvalidAlgorithmParameterException e) {
			throw new InvalidKeyException(e.getMessage(), e);
		}
	}

	@Override
	protected void engineInit(int opmode, Key k, AlgorithmParameterSpec params, SecureRandom random) throws InvalidKeyException,
			InvalidAlgorithmParameterException {
		init(opmode, k, params);
	}

	@Override
	protected void engineInit(int opmode, Key k, AlgorithmParameters params, SecureRandom random) throws InvalidKeyException,
			InvalidAlgorithmParameterException {
		OAEPParameterSpec spec = null;
		if (params != null) {
			try {
				spec = params.getParameterSpec(OAEPParameterSpec.class);
			} catch (InvalidParameterSpecException e) {
				throw new InvalidAlgorithmParameterException(e.getMessage(), e);
			}
		}
		init(opmode, k, spec);
	}

	private void init(int opmode, Key k, AlgorithmParameterSpec params) throws InvalidKeyException, InvalidAlgorithmParameterException {
		if (!(k instanceof AWSKmsRSAPrivateKey rsa)) {
			throw new InvalidKeyException("Key not supported by " + AWSKmsCostanti.PROVIDER_NAME + " RSA-OAEP: " + (k == null ? "null" : k.getClass().getName()));
		}
		if (opmode != Cipher.DECRYPT_MODE && opmode != Cipher.UNWRAP_MODE) {
			throw new InvalidKeyException(rsa.getInfo().describe() + ": only decryption is performed by AWS KMS (encrypt with the public key)");
		}
		if (!rsa.getInfo().isUsage(AWSKmsCostanti.KEY_USAGE_ENCRYPT_DECRYPT)) {
			throw new InvalidKeyException(rsa.getInfo().describe() + ": key usage does not allow decryption (ENCRYPT_DECRYPT required)");
		}
		this.digest = resolveDigest(params);
		this.key = rsa;
		this.buffer.reset();
	}

	private String resolveDigest(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
		if (params == null) {
			return this.fixedDigest == null ? SHA_1 : this.fixedDigest;
		}
		if (!(params instanceof OAEPParameterSpec oaep)) {
			throw new InvalidAlgorithmParameterException("OAEPParameterSpec expected");
		}
		String d = AWSKmsSignatureSpi.normalizeDigest(oaep.getDigestAlgorithm());
		boolean mgfOk = "MGF1".equalsIgnoreCase(oaep.getMGFAlgorithm()) && oaep.getMGFParameters() instanceof MGF1ParameterSpec mgf
				&& d.equals(AWSKmsSignatureSpi.normalizeDigest(mgf.getDigestAlgorithm()));
		boolean labelOk = oaep.getPSource() instanceof PSource.PSpecified ps && ps.getValue().length == 0;
		if ((!SHA_1.equals(d) && !SHA_256.equals(d)) || !mgfOk || !labelOk) {
			throw new InvalidAlgorithmParameterException("OAEP parameters not supported by AWS KMS: SHA-1 or SHA-256 with MGF1 on the same hash and no label required");
		}
		if (this.fixedDigest != null && !this.fixedDigest.equals(d)) {
			throw new InvalidAlgorithmParameterException("OAEP digest " + oaep.getDigestAlgorithm() + " does not match the transformation (" + this.fixedDigest + ")");
		}
		return d;
	}

	@Override
	protected byte[] engineUpdate(byte[] input, int inputOffset, int inputLen) {
		if (input != null && inputLen > 0) {
			this.buffer.write(input, inputOffset, inputLen);
		}
		return new byte[0];
	}

	@Override
	protected int engineUpdate(byte[] input, int inputOffset, int inputLen, byte[] output, int outputOffset) {
		engineUpdate(input, inputOffset, inputLen);
		return 0;
	}

	@Override
	protected byte[] engineDoFinal(byte[] input, int inputOffset, int inputLen) throws IllegalBlockSizeException, BadPaddingException {
		engineUpdate(input, inputOffset, inputLen);
		byte[] ciphertext = this.buffer.toByteArray();
		this.buffer.reset();
		return decrypt(ciphertext);
	}

	@Override
	protected int engineDoFinal(byte[] input, int inputOffset, int inputLen, byte[] output, int outputOffset) throws ShortBufferException,
			IllegalBlockSizeException, BadPaddingException {
		byte[] out = engineDoFinal(input, inputOffset, inputLen);
		if (output.length - outputOffset < out.length) {
			throw new ShortBufferException("Output buffer too short: " + out.length + " bytes needed");
		}
		System.arraycopy(out, 0, output, outputOffset, out.length);
		return out.length;
	}

	@Override
	protected byte[] engineWrap(Key k) throws InvalidKeyException {
		throw new InvalidKeyException(AWSKmsCostanti.PROVIDER_NAME + ": wrap is performed with the public key by another provider");
	}

	@Override
	protected Key engineUnwrap(byte[] wrappedKey, String wrappedKeyAlgorithm, int wrappedKeyType) throws InvalidKeyException,
			NoSuchAlgorithmException {
		if (wrappedKeyType != Cipher.SECRET_KEY) {
			throw new InvalidKeyException(AWSKmsCostanti.PROVIDER_NAME + ": only secret keys can be unwrapped");
		}
		try {
			return new SecretKeySpec(decrypt(wrappedKey), wrappedKeyAlgorithm);
		} catch (IllegalBlockSizeException | BadPaddingException e) {
			throw new InvalidKeyException(e.getMessage(), e);
		}
	}

	@Override
	protected int engineGetKeySize(Key k) throws InvalidKeyException {
		if (k instanceof AWSKmsRSAPrivateKey rsa) {
			return rsa.getModulus().bitLength();
		}
		throw new InvalidKeyException("Key not supported");
	}

	private byte[] decrypt(byte[] ciphertext) throws IllegalBlockSizeException, BadPaddingException {
		if (this.key == null) {
			throw new IllegalStateException("Cipher not initialized");
		}
		if (ciphertext.length == 0 || ciphertext.length > AWSKmsCostanti.MAX_RSA_CIPHERTEXT_BYTES) {
			throw new IllegalBlockSizeException("Invalid RSA ciphertext length: " + ciphertext.length);
		}
		String algorithm = SHA_256.equals(this.digest) ? AWSKmsCostanti.ENCRYPTION_RSAES_OAEP_SHA_256 : AWSKmsCostanti.ENCRYPTION_RSAES_OAEP_SHA_1;
		try {
			return this.key.getClient().decrypt(this.key.getKeyId(), ciphertext, algorithm);
		} catch (AWSKmsException e) {
			// testo cifrato non valido per la chiave o per l'algoritmo: come un padding errato
			if ("InvalidCiphertextException".equals(e.getErrorType())) {
				BadPaddingException bpe = new BadPaddingException(e.getMessage());
				bpe.initCause(e);
				throw bpe;
			}
			throw new ProviderException(e.getMessage(), e);
		} catch (UtilsException e) {
			throw new ProviderException(e.getMessage(), e);
		}
	}

}
