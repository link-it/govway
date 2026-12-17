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

/**
 * Costanti del provider JCA per AWS KMS: nomi del provider e del keystore, operazioni e algoritmi KMS, proprietà di
 * configurazione.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsCostanti {

	private AWSKmsCostanti() {}

	/** Nome del provider JCA (le istanze configurate aggiungono il suffisso '-' + nome della configurazione). */
	public static final String PROVIDER_NAME = "GovWayAWSKMS";
	public static final String PROVIDER_VERSION = "1.0";
	public static final String PROVIDER_INFO = "GovWay AWS KMS provider (KeyStore, Signature, Cipher RSA-OAEP, KeyAgreement ECDH)";

	/** Tipo di keystore da indicare in 'hsm.properties' ('hsm.&lt;id&gt;.keystoreType'). */
	public static final String KEYSTORE_TYPE = "awskms";

	/* === API KMS === */

	public static final String SERVICE = "kms";
	public static final String CONTENT_TYPE = "application/x-amz-json-1.1";
	public static final String HEADER_TARGET = "X-Amz-Target";
	public static final String HEADER_REQUEST_ID = "x-amzn-RequestId";
	public static final String TARGET_PREFIX = "TrentService.";

	public static final String OPERATION_SIGN = "Sign";
	public static final String OPERATION_GET_PUBLIC_KEY = "GetPublicKey";
	public static final String OPERATION_DECRYPT = "Decrypt";
	public static final String OPERATION_DERIVE_SHARED_SECRET = "DeriveSharedSecret";
	public static final String OPERATION_ENCRYPT = "Encrypt";
	public static final String OPERATION_GENERATE_DATA_KEY = "GenerateDataKey";

	public static final String JSON_KEY_ID = "KeyId";
	public static final String JSON_MESSAGE = "Message";
	public static final String JSON_MESSAGE_TYPE = "MessageType";
	public static final String JSON_SIGNING_ALGORITHM = "SigningAlgorithm";
	public static final String JSON_SIGNATURE = "Signature";
	public static final String JSON_PUBLIC_KEY = "PublicKey";
	public static final String JSON_KEY_SPEC = "KeySpec";
	public static final String JSON_KEY_USAGE = "KeyUsage";
	public static final String JSON_SIGNING_ALGORITHMS = "SigningAlgorithms";
	public static final String JSON_ENCRYPTION_ALGORITHMS = "EncryptionAlgorithms";
	public static final String JSON_KEY_AGREEMENT_ALGORITHMS = "KeyAgreementAlgorithms";
	public static final String JSON_CIPHERTEXT_BLOB = "CiphertextBlob";
	public static final String JSON_ENCRYPTION_ALGORITHM = "EncryptionAlgorithm";
	public static final String JSON_PLAINTEXT = "Plaintext";
	public static final String JSON_KEY_AGREEMENT_ALGORITHM = "KeyAgreementAlgorithm";
	public static final String JSON_SHARED_SECRET = "SharedSecret";
	public static final String JSON_ERROR_TYPE = "__type";
	public static final String JSON_ENCRYPTION_CONTEXT = "EncryptionContext";
	public static final String KEY_SPEC_AES_256 = "AES_256";

	public static final String MESSAGE_TYPE_DIGEST = "DIGEST";
	public static final String KEY_AGREEMENT_ECDH = "ECDH";

	public static final String KEY_USAGE_SIGN_VERIFY = "SIGN_VERIFY";
	public static final String KEY_USAGE_ENCRYPT_DECRYPT = "ENCRYPT_DECRYPT";
	public static final String KEY_USAGE_KEY_AGREEMENT = "KEY_AGREEMENT";

	public static final String ENCRYPTION_RSAES_OAEP_SHA_1 = "RSAES_OAEP_SHA_1";
	public static final String ENCRYPTION_RSAES_OAEP_SHA_256 = "RSAES_OAEP_SHA_256";

	/** Dimensione massima del contenuto accettato da Encrypt (chiavi simmetriche). */
	public static final int MAX_ENCRYPT_PLAINTEXT_BYTES = 4096;

	/** Dimensione massima del testo cifrato accettato da Decrypt per le chiavi asimmetriche (RSA_4096). */
	public static final int MAX_RSA_CIPHERTEXT_BYTES = 512;

	/* === Configurazione del provider (file indicato in 'hsm.<id>.provider.configFile' o testo in 'provider.config') === */

	/** Nome della configurazione: suffisso del nome dell'istanza del provider. */
	public static final String PROPERTY_NAME = "name";
	public static final String PROPERTY_REGION = "aws.region";
	/**
	 * Regione o elenco ordinato di regioni separate da virgola: le successive alla prima sono usate, in ordine, solo se
	 * la precedente non risponde (errori di comunicazione, timeout, HTTP 5xx). Con le chiavi multi-regione.
	 */
	public static final String PROPERTY_REGION_LIST_SEPARATOR = ",";
	/**
	 * Endpoint di KMS della prima regione (default https://kms.&lt;regione&gt;.amazonaws.com/; un VPC endpoint va indicato
	 * qui); per le altre regioni 'aws.kms.endpoint.&lt;regione&gt;', che vale anche per la prima.
	 */
	public static final String PROPERTY_ENDPOINT = "aws.kms.endpoint";
	public static final String PROPERTY_CONNECT_TIMEOUT = "aws.kms.connectTimeout";
	public static final String PROPERTY_READ_TIMEOUT = "aws.kms.readTimeout";
	/** Singolo nuovo tentativo sugli errori transitori di KMS (default: true; le operazioni non hanno effetti collaterali). */
	public static final String PROPERTY_RETRY = "aws.kms.retry";
	public static final String PROPERTY_RETRY_WAIT_MS = "aws.kms.retry.waitMs";
	public static final String PROPERTY_RETRY_THROTTLING_WAIT_MS = "aws.kms.retry.throttling.waitMs";
	/**
	 * Lettura delle chiavi da KMS: 'lazy' (default) al primo utilizzo di ogni chiave, 'eager' al caricamento del
	 * keystore (che fallisce se una chiave non è disponibile).
	 */
	public static final String PROPERTY_KEYS_LOAD = "aws.kms.keys.load";
	public static final String KEYS_LOAD_LAZY = "lazy";
	public static final String KEYS_LOAD_EAGER = "eager";
	/** Prefisso delle proprietà delle credenziali (es. 'aws.credentials.source'): vedi AWSCredentialsConfig. */
	public static final String PROPERTY_CREDENTIALS_PREFIX = "aws.";

	/** Chiavi del keystore: 'key.&lt;alias&gt;.keyId', 'key.&lt;alias&gt;.certificate', 'key.&lt;alias&gt;.verifyCertificate'. */
	public static final String PROPERTY_KEY_PREFIX = "key.";
	public static final String PROPERTY_KEY_SUFFIX_KEY_ID = ".keyId";
	/** File PEM con il certificato (o la catena, a partire dal certificato della chiave). Facoltativo. */
	public static final String PROPERTY_KEY_SUFFIX_CERTIFICATE = ".certificate";
	/** Verifica che il certificato contenga la chiave pubblica restituita da KMS (default: true). */
	public static final String PROPERTY_KEY_SUFFIX_VERIFY_CERTIFICATE = ".verifyCertificate";

	public static final int DEFAULT_CONNECT_TIMEOUT_MS = 5000;
	public static final int DEFAULT_READ_TIMEOUT_MS = 15000;

}
