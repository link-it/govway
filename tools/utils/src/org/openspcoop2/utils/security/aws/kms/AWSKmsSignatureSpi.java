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
import java.io.IOException;
import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.ProviderException;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.SignatureException;
import java.security.SignatureSpi;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.Locale;

import org.bouncycastle.crypto.signers.PlainDSAEncoding;
import org.bouncycastle.crypto.signers.StandardDSAEncoding;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.digest.DigestUtils;

/**
 * Firma con una chiave privata in AWS KMS: il digest del messaggio è calcolato localmente e firmato da KMS
 * ({@code Sign} con {@code MessageType=DIGEST}).
 * <p>
 * Algoritmi: RSA PKCS#1 v1.5, RSA PSS (con MGF1 sullo stesso hash e salt lungo quanto l'hash, gli unici parametri
 * ammessi da KMS) ed ECDSA (firma in formato DER, come le altre implementazioni JCA). La verifica non è supportata:
 * si esegue con la chiave pubblica e un provider qualsiasi.
 * </p>
 * <p>
 * Con la selezione ritardata del provider ({@code Signature.getInstance(alg)} senza provider) i parametri PSS vanno
 * impostati dopo {@code initSign}, come fanno CXF, JSSE e santuario (JSR-105): impostati prima, il JDK sceglie il primo
 * provider che offre l'algoritmo senza conoscere la chiave. Indicando esplicitamente il provider l'ordine è libero.
 * </p>
 * <p>
 * I dati da firmare sono accumulati in memoria e il digest è calcolato alla firma ({@link DigestUtils}): i
 * contenuti firmati (SignedInfo XML, intestazione e payload JWS, transcript TLS, attributi CMS) sono comunque già in
 * memoria nel chiamante.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsSignatureSpi extends SignatureSpi {

	/** Schema di firma. */
	public enum Scheme {
		RSA_PKCS1("RSASSA_PKCS1_V1_5_SHA_"), RSA_PSS("RSASSA_PSS_SHA_"), ECDSA("ECDSA_SHA_"),
		/** ECDSA con la firma nel formato R||S (IEEE P1363), richiesto ad esempio da santuario per la firma XML. */
		ECDSA_P1363("ECDSA_SHA_");

		private final String kmsPrefix;

		Scheme(String kmsPrefix) {
			this.kmsPrefix = kmsPrefix;
		}
	}

	private static final String DEPRECATED_PARAMETERS = "Parameters by name not supported";

	private final Scheme scheme;
	/** Digest fissato dall'algoritmo (null per 'RSASSA-PSS', dove lo indicano i parametri). */
	private final String fixedDigest;

	private String digestAlgorithm;
	private AWSKmsPrivateKey key;
	private final ByteArrayOutputStream data = new ByteArrayOutputStream();

	public AWSKmsSignatureSpi(Scheme scheme, String fixedDigest) {
		this.scheme = scheme;
		this.fixedDigest = fixedDigest;
		this.digestAlgorithm = fixedDigest;
	}

	@Override
	protected void engineInitSign(PrivateKey privateKey) throws InvalidKeyException {
		boolean rsa = this.scheme == Scheme.RSA_PKCS1 || this.scheme == Scheme.RSA_PSS;
		if (!(privateKey instanceof AWSKmsPrivateKey k) || rsa != (k instanceof AWSKmsRSAPrivateKey)) {
			throw new InvalidKeyException("Key not supported by " + AWSKmsCostanti.PROVIDER_NAME + " " + this.scheme + ": "
					+ (privateKey == null ? "null" : privateKey.getClass().getName()));
		}
		if (!k.getInfo().isUsage(AWSKmsCostanti.KEY_USAGE_SIGN_VERIFY)) {
			throw new InvalidKeyException(k.getInfo().describe() + ": key usage does not allow signing (SIGN_VERIFY required)");
		}
		this.key = k;
		this.data.reset();
	}

	@Override
	protected void engineInitSign(PrivateKey privateKey, SecureRandom random) throws InvalidKeyException {
		engineInitSign(privateKey);
	}

	@Override
	protected void engineInitVerify(PublicKey publicKey) throws InvalidKeyException {
		throw new InvalidKeyException(AWSKmsCostanti.PROVIDER_NAME + ": verification is performed with the public key by another provider");
	}

	@Override
	protected void engineUpdate(byte b) throws SignatureException {
		checkReady();
		this.data.write(b);
	}

	@Override
	protected void engineUpdate(byte[] b, int off, int len) throws SignatureException {
		checkReady();
		this.data.write(b, off, len);
	}

	@Override
	protected byte[] engineSign() throws SignatureException {
		checkReady();
		byte[] hash;
		try {
			hash = DigestUtils.getDigestValue(this.data.toByteArray(), this.digestAlgorithm);
		} catch (UtilsException e) {
			throw new SignatureException(e.getMessage(), e);
		} finally {
			this.data.reset();
		}
		String kmsAlgorithm = this.scheme.kmsPrefix + this.digestAlgorithm.substring("SHA-".length());
		AWSKmsKeyInfo info = this.key.getInfo();
		if (!info.isAlgorithmAllowed(kmsAlgorithm)) {
			throw new SignatureException(info.describe() + ": signing algorithm " + kmsAlgorithm + " not allowed (allowed: " + info.algorithms() + ")");
		}
		byte[] signature;
		try {
			signature = this.key.getClient().sign(this.key.getKeyId(), hash, kmsAlgorithm);
		} catch (UtilsException e) {
			throw new SignatureException(e.getMessage(), e);
		}
		return this.scheme == Scheme.ECDSA_P1363 ? toP1363(signature) : signature;
	}

	/** Firma ECDSA da DER (come restituita da KMS) al formato R||S di lunghezza fissa. */
	private byte[] toP1363(byte[] der) throws SignatureException {
		BigInteger order = ((AWSKmsECPrivateKey) this.key).getParams().getOrder();
		try {
			BigInteger[] rs = StandardDSAEncoding.INSTANCE.decode(order, der);
			return PlainDSAEncoding.INSTANCE.encode(order, rs[0], rs[1]);
		} catch (IOException | IllegalArgumentException e) {
			throw new SignatureException("Invalid ECDSA signature returned by AWS KMS: " + e.getMessage(), e);
		}
	}

	@Override
	protected boolean engineVerify(byte[] sigBytes) throws SignatureException {
		throw new SignatureException(AWSKmsCostanti.PROVIDER_NAME + ": verification not supported");
	}

	@Override
	protected void engineSetParameter(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
		if (this.scheme != Scheme.RSA_PSS) {
			if (params != null) {
				throw new InvalidAlgorithmParameterException("No parameters expected for " + this.scheme);
			}
			return;
		}
		if (!(params instanceof PSSParameterSpec pss)) {
			throw new InvalidAlgorithmParameterException("PSSParameterSpec expected");
		}
		String d = normalizeDigest(pss.getDigestAlgorithm());
		if (d == null) {
			throw new InvalidAlgorithmParameterException("PSS digest algorithm not specified");
		}
		if (this.fixedDigest != null && !this.fixedDigest.equals(d)) {
			throw new InvalidAlgorithmParameterException("Digest " + pss.getDigestAlgorithm() + " does not match the algorithm (" + this.fixedDigest + ")");
		}
		checkKmsPss(pss, d);
		this.digestAlgorithm = d;
		this.data.reset();
	}

	/** KMS ammette solo MGF1 con lo stesso hash del messaggio, salt lungo quanto l'hash e trailer field 1. */
	private static void checkKmsPss(PSSParameterSpec pss, String digest) throws InvalidAlgorithmParameterException {
		int length = digestLength(digest);
		if (length <= 0) {
			throw new InvalidAlgorithmParameterException("Digest " + pss.getDigestAlgorithm() + " not supported by AWS KMS (SHA-256, SHA-384, SHA-512)");
		}
		boolean mgfOk = "MGF1".equalsIgnoreCase(pss.getMGFAlgorithm()) && pss.getMGFParameters() instanceof MGF1ParameterSpec mgf
				&& digest.equals(normalizeDigest(mgf.getDigestAlgorithm()));
		if (!mgfOk || pss.getSaltLength() != length || pss.getTrailerField() != PSSParameterSpec.TRAILER_FIELD_BC) {
			throw new InvalidAlgorithmParameterException("PSS parameters not supported by AWS KMS: MGF1 with " + digest + ", salt length " + length
					+ " and trailer field 1 required");
		}
	}

	@Override
	protected AlgorithmParameters engineGetParameters() {
		if (this.scheme != Scheme.RSA_PSS || this.digestAlgorithm == null) {
			return null;
		}
		try {
			AlgorithmParameters ap = AlgorithmParameters.getInstance("RSASSA-PSS");
			ap.init(new PSSParameterSpec(this.digestAlgorithm, "MGF1", new MGF1ParameterSpec(this.digestAlgorithm), digestLength(this.digestAlgorithm),
					PSSParameterSpec.TRAILER_FIELD_BC));
			return ap;
		} catch (NoSuchAlgorithmException | InvalidParameterSpecException e) {
			throw new ProviderException(e.getMessage(), e);
		}
	}

	// metodi astratti di SignatureSpi (deprecati dal JDK ma da implementare): i parametri per nome non sono supportati
	@Override
	@SuppressWarnings("deprecation")
	protected void engineSetParameter(String param, Object value) {
		throw new InvalidParameterException(DEPRECATED_PARAMETERS);
	}

	@Override
	@SuppressWarnings("deprecation")
	protected Object engineGetParameter(String param) {
		throw new InvalidParameterException(DEPRECATED_PARAMETERS);
	}

	private void checkReady() throws SignatureException {
		if (this.key == null) {
			throw new SignatureException("Signature not initialized");
		}
		if (this.digestAlgorithm == null) {
			throw new SignatureException("PSS parameters not set");
		}
	}

	static String normalizeDigest(String name) {
		if (name == null) {
			return null;
		}
		String n = name.toUpperCase(Locale.ROOT).replace("-", "");
		return switch (n) {
		case "SHA256" -> "SHA-256";
		case "SHA384" -> "SHA-384";
		case "SHA512" -> "SHA-512";
		case "SHA1" -> "SHA-1";
		default -> name;
		};
	}

	static int digestLength(String digest) {
		return switch (digest == null ? "" : digest) {
		case "SHA-256" -> 32;
		case "SHA-384" -> 48;
		case "SHA-512" -> 64;
		default -> -1;
		};
	}

}
