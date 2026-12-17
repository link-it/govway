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
package org.openspcoop2.pdd.core.token.aws;

import org.openspcoop2.utils.security.aws.AWSCredentialsConfig;

/**
 * Configurazione di una token policy 'AWS Signature V4': regione e servizio della firma, sorgente delle credenziali
 * (eventualmente con AssumeRole).
 *
 * @param region      regione della firma (es. eu-west-1)
 * @param service     servizio AWS della firma (es. kms, bedrock, execute-api)
 * @param credentials sorgente delle credenziali
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public record AWSTokenPolicyConfig(String region, String service, AWSCredentialsConfig credentials) {

	/** Endpoint STS usato per l'AssumeRole (quello indicato o quello regionale di default); null senza AssumeRole. */
	public String getStsEndpoint() {
		if (this.credentials == null || !this.credentials.isAssumeRole()) {
			return null;
		}
		String endpoint = this.credentials.getAssumeRoleStsEndpoint();
		if (endpoint != null && !endpoint.isBlank()) {
			return endpoint.trim();
		}
		String stsRegion = this.credentials.getAssumeRoleRegion();
		return "https://sts." + (stsRegion == null || stsRegion.isBlank() ? this.region : stsRegion.trim()) + ".amazonaws.com/";
	}

}
