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

import java.math.BigInteger;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECParameterSpec;

/**
 * Riferimento a una chiave privata EC in AWS KMS. Implementa {@link ECPrivateKey} perché CXF (JWS ES*, JWE ECDH-ES) e
 * santuario (firma XML ECDSA) la richiedono, ma espone solo i parametri della curva: il valore privato non è
 * disponibile ({@link #getS()} lancia un'eccezione, così che nessun altro provider possa usare la chiave).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsECPrivateKey extends AWSKmsPrivateKey implements ECPrivateKey {

	private static final long serialVersionUID = 1L;

	AWSKmsECPrivateKey(AWSKmsClient client, AWSKmsKeyInfo info) {
		super(client, info);
	}

	@Override
	public String getAlgorithm() {
		return "EC";
	}

	@Override
	public ECParameterSpec getParams() {
		return ((ECPublicKey) getInfo().publicKey()).getParams();
	}

	@Override
	public BigInteger getS() {
		throw new UnsupportedOperationException(getInfo().describe() + ": the private value is held by AWS KMS and cannot be exported");
	}

}
