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

import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.AlgorithmParameterSpec;

import javax.crypto.KeyAgreementSpi;
import javax.crypto.SecretKey;
import javax.crypto.ShortBufferException;
import javax.crypto.spec.SecretKeySpec;

import org.openspcoop2.utils.UtilsException;

/**
 * Accordo di chiavi ECDH con una chiave privata EC in AWS KMS (uso KEY_AGREEMENT): il segreto condiviso con la chiave
 * pubblica dell'altra parte è calcolato da KMS ({@code DeriveSharedSecret}). Usato ad esempio da JWE ECDH-ES.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsKeyAgreementSpi extends KeyAgreementSpi {

	private AWSKmsECPrivateKey key;
	private ECPublicKey peer;

	@Override
	protected void engineInit(Key k, SecureRandom random) throws InvalidKeyException {
		if (!(k instanceof AWSKmsECPrivateKey ec)) {
			throw new InvalidKeyException("Key not supported by " + AWSKmsCostanti.PROVIDER_NAME + " ECDH: " + (k == null ? "null" : k.getClass().getName()));
		}
		if (!ec.getInfo().isUsage(AWSKmsCostanti.KEY_USAGE_KEY_AGREEMENT)) {
			throw new InvalidKeyException(ec.getInfo().describe() + ": key usage does not allow key agreement (KEY_AGREEMENT required)");
		}
		this.key = ec;
		this.peer = null;
	}

	@Override
	protected void engineInit(Key k, AlgorithmParameterSpec params, SecureRandom random) throws InvalidKeyException,
			InvalidAlgorithmParameterException {
		if (params != null) {
			throw new InvalidAlgorithmParameterException("No parameters expected for ECDH");
		}
		engineInit(k, random);
	}

	@Override
	protected Key engineDoPhase(Key k, boolean lastPhase) throws InvalidKeyException {
		if (this.key == null) {
			throw new IllegalStateException("KeyAgreement not initialized");
		}
		if (!lastPhase) {
			throw new IllegalStateException("ECDH has only one phase");
		}
		if (!(k instanceof ECPublicKey ecPub)) {
			throw new InvalidKeyException("EC public key expected");
		}
		if (ecPub.getParams().getCurve().getField().getFieldSize() != this.key.getParams().getCurve().getField().getFieldSize()) {
			throw new InvalidKeyException("The public key is on a different curve");
		}
		this.peer = ecPub;
		return null;
	}

	@Override
	protected byte[] engineGenerateSecret() {
		if (this.key == null || this.peer == null) {
			throw new IllegalStateException("KeyAgreement not completed");
		}
		try {
			return this.key.getClient().deriveSharedSecret(this.key.getKeyId(), this.peer.getEncoded());
		} catch (UtilsException e) {
			throw new ProviderException(e.getMessage(), e);
		} finally {
			this.peer = null;
		}
	}

	@Override
	protected int engineGenerateSecret(byte[] sharedSecret, int offset) throws ShortBufferException {
		byte[] secret = engineGenerateSecret();
		if (sharedSecret.length - offset < secret.length) {
			throw new ShortBufferException("Output buffer too short: " + secret.length + " bytes needed");
		}
		System.arraycopy(secret, 0, sharedSecret, offset, secret.length);
		return secret.length;
	}

	@Override
	protected SecretKey engineGenerateSecret(String algorithm) {
		return new SecretKeySpec(engineGenerateSecret(), algorithm);
	}

}
