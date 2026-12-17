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

import java.io.NotSerializableException;
import java.io.ObjectOutputStream;
import java.security.PrivateKey;

import org.openspcoop2.utils.UtilsException;

/**
 * Riferimento ("handle") a una chiave privata asimmetrica che risiede in AWS KMS e non ne esce mai: non contiene
 * materiale della chiave ({@link #getEncoded()} restituisce null) e le operazioni sono eseguite da KMS tramite il
 * client associato.
 * <p>
 * Le sottoclassi espongono i parametri pubblici necessari alle librerie (JSSE, CXF, santuario): il modulo per RSA
 * ({@code RSAKey}, non {@code RSAPrivateKey}, così che nessuno tenti di leggerne l'esponente privato) e i parametri
 * della curva per EC ({@code ECPrivateKey}, richiesta da CXF e santuario per ECDSA).
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public abstract sealed class AWSKmsPrivateKey implements PrivateKey permits AWSKmsRSAPrivateKey, AWSKmsECPrivateKey {

	private static final long serialVersionUID = 1L;

	// la chiave non è serializzabile (writeObject): client e metadati non hanno bisogno di esserlo
	private final transient AWSKmsClient client;
	private final transient AWSKmsKeyInfo info;

	protected AWSKmsPrivateKey(AWSKmsClient client, AWSKmsKeyInfo info) {
		this.client = client;
		this.info = info;
	}

	/** Riferimento alla chiave KMS descritta da {@code info} (RSA o EC). */
	public static AWSKmsPrivateKey of(AWSKmsClient client, AWSKmsKeyInfo info) throws UtilsException {
		String algorithm = AWSKmsClient.toKeyAlgorithm(info.keySpec());
		if ("RSA".equals(algorithm)) {
			return new AWSKmsRSAPrivateKey(client, info);
		}
		if ("EC".equals(algorithm)) {
			return new AWSKmsECPrivateKey(client, info);
		}
		throw new UtilsException(info.describe() + ": unsupported key spec");
	}

	public AWSKmsClient getClient() {
		return this.client;
	}
	public AWSKmsKeyInfo getInfo() {
		return this.info;
	}
	/** Identificativo indicato nella configurazione, usato nelle chiamate a KMS. */
	public String getKeyId() {
		return this.info.keyId();
	}

	@Override
	public String getFormat() {
		return null;
	}

	@Override
	public byte[] getEncoded() {
		// materiale della chiave non esportabile
		return null; // NOSONAR: per le chiavi non esportabili il contratto di Key prevede null
	}

	@Override
	public String toString() {
		return getClass().getSimpleName() + "[" + this.info.describe() + ", arn " + this.info.keyArn() + "]";
	}

	private void writeObject(ObjectOutputStream out) throws NotSerializableException {
		throw new NotSerializableException(getClass().getName() + ": reference to a key held by AWS KMS");
	}

}
