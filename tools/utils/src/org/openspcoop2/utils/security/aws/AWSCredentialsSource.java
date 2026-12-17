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
 * Sorgenti di credenziali AWS supportate. L'AssumeRole non è una sorgente: si applica sopra una qualsiasi
 * di queste (vedi {@link AWSCredentialsConfig}).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public enum AWSCredentialsSource {

	/** Access key e secret indicati in configurazione (eventualmente risolti da variabili o BYOK). */
	STATIC("static"),
	/** Variabili d'ambiente standard AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, AWS_SESSION_TOKEN. */
	ENVIRONMENT("env"),
	/** Instance profile dell'EC2 tramite IMDSv2. */
	INSTANCE_PROFILE("instanceProfile"),
	/** Endpoint delle credenziali dei container (ECS, EKS Pod Identity). */
	CONTAINER("container"),
	/** Catena: variabili d'ambiente, poi container, poi instance profile. */
	DEFAULT_CHAIN("default");

	private final String value;

	AWSCredentialsSource(String value) {
		this.value = value;
	}

	public String getValue() {
		return this.value;
	}

	@Override
	public String toString() {
		return this.value;
	}

	public static AWSCredentialsSource toEnumConstant(String value) {
		if (value == null) {
			return null;
		}
		String v = value.trim();
		for (AWSCredentialsSource s : values()) {
			if (s.value.equalsIgnoreCase(v)) {
				return s;
			}
		}
		return null;
	}

}
