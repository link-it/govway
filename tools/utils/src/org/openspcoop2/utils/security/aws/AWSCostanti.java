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
package org.openspcoop2.utils.security.aws;

/**
 * Costanti dell'integrazione AWS: variabili d'ambiente standard, endpoint dei servizi di metadati e nomi
 * delle proprietà di configurazione delle credenziali (relativi a un prefisso scelto dal chiamante).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSCostanti {

	private AWSCostanti() {
		// costanti
	}

	/* === Variabili d'ambiente standard (le stesse lette da AWS CLI e SDK) === */

	public static final String ENV_ACCESS_KEY_ID = "AWS_ACCESS_KEY_ID";
	public static final String ENV_SECRET_ACCESS_KEY = "AWS_SECRET_ACCESS_KEY";
	public static final String ENV_SESSION_TOKEN = "AWS_SESSION_TOKEN";
	public static final String ENV_EC2_METADATA_SERVICE_ENDPOINT = "AWS_EC2_METADATA_SERVICE_ENDPOINT";
	public static final String ENV_CONTAINER_CREDENTIALS_RELATIVE_URI = "AWS_CONTAINER_CREDENTIALS_RELATIVE_URI";
	public static final String ENV_CONTAINER_CREDENTIALS_FULL_URI = "AWS_CONTAINER_CREDENTIALS_FULL_URI";
	public static final String ENV_CONTAINER_AUTHORIZATION_TOKEN = "AWS_CONTAINER_AUTHORIZATION_TOKEN";
	public static final String ENV_CONTAINER_AUTHORIZATION_TOKEN_FILE = "AWS_CONTAINER_AUTHORIZATION_TOKEN_FILE";

	/* === IMDSv2 === */

	public static final String IMDS_DEFAULT_ENDPOINT = "http://169.254.169.254";
	public static final String IMDS_PATH_TOKEN = "/latest/api/token";
	public static final String IMDS_PATH_SECURITY_CREDENTIALS = "/latest/meta-data/iam/security-credentials/";
	public static final String IMDS_HEADER_TOKEN_TTL = "X-aws-ec2-metadata-token-ttl-seconds";
	public static final String IMDS_HEADER_TOKEN = "X-aws-ec2-metadata-token";
	/** Durata massima del token di sessione IMDSv2 (6 ore). */
	public static final int IMDS_TOKEN_TTL_SECONDS_DEFAULT = 21600;
	public static final int IMDS_CONNECT_TIMEOUT_MS_DEFAULT = 1000;
	public static final int IMDS_READ_TIMEOUT_MS_DEFAULT = 2000;

	/* === Credenziali dei container (ECS, EKS Pod Identity) === */

	public static final String CONTAINER_ECS_ENDPOINT = "http://169.254.170.2";
	public static final String CONTAINER_ECS_HOST = "169.254.170.2";
	public static final String CONTAINER_EKS_HOST_IPV4 = "169.254.170.23";
	public static final String CONTAINER_EKS_HOST_IPV6 = "[fd00:ec2::23]";
	public static final int CONTAINER_CONNECT_TIMEOUT_MS_DEFAULT = 1000;
	public static final int CONTAINER_READ_TIMEOUT_MS_DEFAULT = 2000;

	/* === STS === */

	public static final String STS_SERVICE = "sts";
	public static final String STS_API_VERSION = "2011-06-15";
	public static final int STS_ASSUME_ROLE_DURATION_MIN_SECONDS = 900;
	public static final int STS_ASSUME_ROLE_DURATION_MAX_SECONDS = 43200;
	public static final int STS_ASSUME_ROLE_DURATION_DEFAULT_SECONDS = 3600;
	public static final String STS_ASSUME_ROLE_SESSION_NAME_DEFAULT = "govway";
	public static final int STS_CONNECT_TIMEOUT_MS_DEFAULT = 5000;
	public static final int STS_READ_TIMEOUT_MS_DEFAULT = 10000;
	public static final String IAM_ARN_PREFIX = "arn:aws:iam::";

	/* === Cache delle credenziali === */

	/** Margine di rinnovo prima della scadenza delle credenziali temporanee. */
	public static final int CREDENTIALS_REFRESH_MARGIN_SECONDS_DEFAULT = 300;

	/* === Campi delle risposte JSON (IMDS e container) === */

	public static final String JSON_CODE = "Code";
	public static final String JSON_CODE_SUCCESS = "Success";
	public static final String JSON_ACCESS_KEY_ID = "AccessKeyId";
	public static final String JSON_SECRET_ACCESS_KEY = "SecretAccessKey";
	public static final String JSON_TOKEN = "Token";
	public static final String JSON_EXPIRATION = "Expiration";
	public static final String JSON_MESSAGE = "Message";

	/* === Proprietà di configurazione (relative al prefisso scelto dal chiamante) === */

	/** Sorgente delle credenziali: vedi {@link AWSCredentialsSource}. */
	public static final String PROPERTY_CREDENTIALS_SOURCE = "credentials.source";
	public static final String PROPERTY_CREDENTIALS_ACCESS_KEY_ID = "credentials.accessKeyId";
	public static final String PROPERTY_CREDENTIALS_SECRET_ACCESS_KEY = "credentials.secretAccessKey";
	public static final String PROPERTY_CREDENTIALS_SESSION_TOKEN = "credentials.sessionToken";

	public static final String PROPERTY_CREDENTIALS_IMDS_ENDPOINT = "credentials.instanceProfile.endpoint";
	public static final String PROPERTY_CREDENTIALS_IMDS_ROLE = "credentials.instanceProfile.role";
	public static final String PROPERTY_CREDENTIALS_IMDS_TOKEN_TTL = "credentials.instanceProfile.tokenTtlSeconds";
	public static final String PROPERTY_CREDENTIALS_IMDS_CONNECT_TIMEOUT = "credentials.instanceProfile.connectTimeout";
	public static final String PROPERTY_CREDENTIALS_IMDS_READ_TIMEOUT = "credentials.instanceProfile.readTimeout";

	public static final String PROPERTY_CREDENTIALS_ASSUME_ROLE_ARN = "credentials.assumeRole.roleArn";
	public static final String PROPERTY_CREDENTIALS_ASSUME_ROLE_SESSION_NAME = "credentials.assumeRole.sessionName";
	public static final String PROPERTY_CREDENTIALS_ASSUME_ROLE_DURATION = "credentials.assumeRole.durationSeconds";
	public static final String PROPERTY_CREDENTIALS_ASSUME_ROLE_EXTERNAL_ID = "credentials.assumeRole.externalId";
	public static final String PROPERTY_CREDENTIALS_ASSUME_ROLE_REGION = "credentials.assumeRole.region";
	public static final String PROPERTY_CREDENTIALS_ASSUME_ROLE_STS_ENDPOINT = "credentials.assumeRole.stsEndpoint";
	public static final String PROPERTY_CREDENTIALS_ASSUME_ROLE_CONNECT_TIMEOUT = "credentials.assumeRole.connectTimeout";
	public static final String PROPERTY_CREDENTIALS_ASSUME_ROLE_READ_TIMEOUT = "credentials.assumeRole.readTimeout";

	public static final String PROPERTY_CREDENTIALS_REFRESH_MARGIN = "credentials.refreshMarginSeconds";
	/** Singolo nuovo tentativo sugli errori transitori di STS, IMDS e dell'endpoint dei container (default: true). */
	public static final String PROPERTY_CREDENTIALS_RETRY = "credentials.retry";

}
