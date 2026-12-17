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

import java.io.Serializable;
import java.util.Objects;

import org.openspcoop2.utils.security.aws.AWSCredentials;

/**
 * Informazioni sulle credenziali AWS ottenute da una token policy 'AWS Signature V4', registrate tra le informazioni
 * della negoziazione (transazione, cache). La scadenza delle credenziali temporanee è quella della negoziazione
 * ('expiresIn'). Non contiene mai la secret access key né il session token.
 * <p>
 * La classe non dichiara {@link Cloneable}: il clone per riflessione di {@link org.openspcoop2.utils.beans.BaseBean}
 * copia il riferimento, per cui i cloni di {@code InformazioniNegoziazioneToken} condividono la stessa istanza. Le
 * informazioni vengono valorizzate solo alla creazione ({@link #newInstance}); i setter servono alla deserializzazione
 * e non vanno usati per modificare un'istanza già registrata.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class InformazioniNegoziazioneTokenAWS extends org.openspcoop2.utils.beans.BaseBean implements Serializable {

	private static final long serialVersionUID = 1L;

	// NOTA: l'ordine stabilisce come viene serializzato nell'oggetto json

	private String region;
	private String service;
	private String credentialsSource;
	private String accessKeyId;
	private boolean temporary;
	private String roleArn;

	public InformazioniNegoziazioneTokenAWS() {
		// per serializzatore
	}

	public static InformazioniNegoziazioneTokenAWS newInstance(AWSTokenPolicyConfig config, AWSCredentials credentials) {
		InformazioniNegoziazioneTokenAWS info = new InformazioniNegoziazioneTokenAWS();
		info.region = config.region();
		info.service = config.service();
		if (config.credentials() != null && config.credentials().isAssumeRole()) {
			info.roleArn = config.credentials().getAssumeRoleArn();
		}
		if (credentials != null) {
			info.credentialsSource = credentials.source();
			info.accessKeyId = credentials.accessKeyId();
			info.temporary = credentials.isTemporary();
		}
		return info;
	}

	/** Il confronto di {@link org.openspcoop2.utils.beans.BaseBean} considera per riflessione tutti i campi della classe. */
	@Override
	public boolean equals(Object object) {
		return super.equals(object);
	}
	@Override
	public int hashCode() {
		return Objects.hash(this.region, this.service, this.credentialsSource, this.accessKeyId, this.temporary, this.roleArn);
	}

	public String getRegion() {
		return this.region;
	}
	public void setRegion(String region) {
		this.region = region;
	}
	public String getService() {
		return this.service;
	}
	public void setService(String service) {
		this.service = service;
	}
	public String getCredentialsSource() {
		return this.credentialsSource;
	}
	public void setCredentialsSource(String credentialsSource) {
		this.credentialsSource = credentialsSource;
	}
	public String getAccessKeyId() {
		return this.accessKeyId;
	}
	public void setAccessKeyId(String accessKeyId) {
		this.accessKeyId = accessKeyId;
	}
	public boolean isTemporary() {
		return this.temporary;
	}
	public boolean getTemporary() { // clone
		return this.temporary;
	}
	public void setTemporary(boolean temporary) {
		this.temporary = temporary;
	}
	public String getRoleArn() {
		return this.roleArn;
	}
	public void setRoleArn(String roleArn) {
		this.roleArn = roleArn;
	}

}
