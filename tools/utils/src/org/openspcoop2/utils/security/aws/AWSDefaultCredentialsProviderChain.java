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

import org.openspcoop2.utils.UtilsException;

/**
 * Catena di sorgenti, nell'ordine: variabili d'ambiente (se valorizzate), endpoint dei container (se
 * indicato dalle variabili), instance profile IMDSv2. Non legge i file di profilo di AWS CLI
 * ({@code ~/.aws/credentials}), per non dipendere dalla home dell'utente del processo.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSDefaultCredentialsProviderChain implements IAWSCredentialsProvider {

	private final AWSEnvironmentCredentialsProvider environment;
	private final AWSContainerCredentialsProvider container;
	private final AWSInstanceProfileCredentialsProvider instanceProfile;

	public AWSDefaultCredentialsProviderChain(AWSEnvironmentCredentialsProvider environment,
			AWSContainerCredentialsProvider container, AWSInstanceProfileCredentialsProvider instanceProfile) {
		if (environment == null || container == null || instanceProfile == null) {
			throw new IllegalArgumentException("AWS default chain: all providers are required");
		}
		this.environment = environment;
		this.container = container;
		this.instanceProfile = instanceProfile;
	}

	@Override
	public String getDescription() {
		return "default chain (environment, container, instance profile)";
	}

	@Override
	public AWSCredentials getCredentials() throws UtilsException {
		if (this.environment.isAvailable()) {
			return this.environment.getCredentials();
		}
		if (this.container.isAvailable()) {
			return this.container.getCredentials();
		}
		try {
			return this.instanceProfile.getCredentials();
		} catch (UtilsException e) {
			throw new UtilsException("No AWS credentials found: environment variables and container endpoint not set, " +
					"instance profile failed: " + e.getMessage(), e);
		}
	}

}
