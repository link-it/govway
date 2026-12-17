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

import java.security.PublicKey;
import java.util.List;

/**
 * Metadati di una chiave asimmetrica KMS restituiti da GetPublicKey (non contengono segreti).
 *
 * @param keyId      identificativo indicato nella configurazione (alias, id o ARN)
 * @param keyArn     ARN della chiave restituito da KMS
 * @param keySpec    tipo di chiave KMS (es. RSA_2048, ECC_NIST_P256)
 * @param keyUsage   uso della chiave (SIGN_VERIFY, ENCRYPT_DECRYPT, KEY_AGREEMENT)
 * @param publicKey  chiave pubblica
 * @param algorithms algoritmi ammessi da KMS per l'uso della chiave (di firma, di cifratura o di accordo)
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public record AWSKmsKeyInfo(String keyId, String keyArn, String keySpec, String keyUsage, PublicKey publicKey, List<String> algorithms) {

	public boolean isUsage(String usage) {
		return usage.equals(this.keyUsage);
	}

	public boolean isAlgorithmAllowed(String algorithm) {
		return this.algorithms != null && this.algorithms.contains(algorithm);
	}

	/** Descrizione per i messaggi d'errore e i log. */
	public String describe() {
		return "KMS key '" + this.keyId + "' (" + this.keySpec + ", " + this.keyUsage + ")";
	}

}
