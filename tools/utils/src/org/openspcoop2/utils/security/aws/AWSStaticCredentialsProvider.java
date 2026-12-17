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
 * Credenziali fornite direttamente dalla configurazione.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSStaticCredentialsProvider implements IAWSCredentialsProvider {

	private final AWSCredentials credentials;

	public AWSStaticCredentialsProvider(AWSCredentials credentials) {
		if (credentials == null) {
			throw new IllegalArgumentException("AWS credentials undefined");
		}
		this.credentials = credentials;
	}

	public AWSStaticCredentialsProvider(String accessKeyId, String secretAccessKey, String sessionToken) {
		this(new AWSCredentials(accessKeyId, secretAccessKey, sessionToken, null, AWSCredentialsSource.STATIC.getValue()));
	}

	@Override
	public AWSCredentials getCredentials() {
		return this.credentials;
	}

	@Override
	public String getDescription() {
		return "static credentials (accessKeyId " + this.credentials.accessKeyId() + ")";
	}

}
