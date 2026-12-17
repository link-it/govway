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

import java.io.Serializable;
import java.time.Instant;

/**
 * Credenziali AWS: access key id, secret access key e, per le credenziali temporanee, session token e
 * scadenza. {@link #toString()} non espone mai i segreti.
 *
 * @param accessKeyId     access key id ({@code AKIA*} permanente, {@code ASIA*} temporanea)
 * @param secretAccessKey secret access key
 * @param sessionToken    session token (null per credenziali permanenti; stringa vuota equivale a null)
 * @param expiration      scadenza (null per credenziali che non scadono)
 * @param source          descrizione della sorgente, usata solo nei messaggi diagnostici
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public record AWSCredentials(String accessKeyId, String secretAccessKey, String sessionToken, Instant expiration, String source)
		implements Serializable {

	public AWSCredentials {
		if (accessKeyId == null || accessKeyId.isBlank()) {
			throw new IllegalArgumentException("AWS access key id undefined");
		}
		if (secretAccessKey == null || secretAccessKey.isEmpty()) {
			throw new IllegalArgumentException("AWS secret access key undefined");
		}
		accessKeyId = accessKeyId.trim();
		sessionToken = (sessionToken == null || sessionToken.isEmpty()) ? null : sessionToken;
	}

	public AWSCredentials(String accessKeyId, String secretAccessKey) {
		this(accessKeyId, secretAccessKey, null, null, null);
	}

	/** Vero se le credenziali sono temporanee (presenza del session token). */
	public boolean isTemporary() {
		return this.sessionToken != null;
	}

	/**
	 * Vero se le credenziali scadono entro {@code marginMs} millisecondi da {@code nowMs}.
	 * Credenziali senza scadenza non scadono mai.
	 */
	public boolean isExpiringWithin(long nowMs, long marginMs) {
		if (this.expiration == null) {
			return false;
		}
		return this.expiration.toEpochMilli() - marginMs <= nowMs;
	}

	@Override
	public String toString() {
		StringBuilder sb = new StringBuilder("AWSCredentials{accessKeyId='").append(this.accessKeyId).append('\'');
		sb.append(", secretAccessKey='").append(AWSSecretMasker.mask(this.secretAccessKey)).append('\'');
		if (this.sessionToken != null) {
			sb.append(", sessionToken='").append(AWSSecretMasker.mask(this.sessionToken)).append('\'');
		}
		if (this.expiration != null) {
			sb.append(", expiration='").append(this.expiration).append('\'');
		}
		if (this.source != null) {
			sb.append(", source='").append(this.source).append('\'');
		}
		return sb.append('}').toString();
	}

}
