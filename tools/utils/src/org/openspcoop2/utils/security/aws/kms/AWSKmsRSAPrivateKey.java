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
import java.security.interfaces.RSAKey;
import java.security.interfaces.RSAPublicKey;

/**
 * Riferimento a una chiave privata RSA in AWS KMS. Espone solo il modulo ({@link RSAKey}), usato da JSSE e CXF per
 * la dimensione della chiave.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsRSAPrivateKey extends AWSKmsPrivateKey implements RSAKey {

	private static final long serialVersionUID = 1L;

	AWSKmsRSAPrivateKey(AWSKmsClient client, AWSKmsKeyInfo info) {
		super(client, info);
	}

	@Override
	public String getAlgorithm() {
		return "RSA";
	}

	@Override
	public BigInteger getModulus() {
		return ((RSAPublicKey) getInfo().publicKey()).getModulus();
	}

}
