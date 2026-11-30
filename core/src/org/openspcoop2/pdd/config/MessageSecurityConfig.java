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
package org.openspcoop2.pdd.config;

import java.util.List;
import java.util.Map;

import org.openspcoop2.pdd.logger.MsgDiagnostico;
import org.openspcoop2.protocol.sdk.diagnostica.DiagnosticoPersonalizzato;

/**
 * MessageSecurityConfig
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class MessageSecurityConfig {

	private java.util.Map<String,Object> flowParameters;
	private Boolean applyToMtom = null;
	private Map<String, Object> dynamicMap;
	/** Diagnostici personalizzati da emettere quando la configurazione viene applicata */
	private List<DiagnosticoPersonalizzato> diagnosticiProtocollo;

	public java.util.Map<String, Object> getFlowParameters() {
		return this.flowParameters;
	}
	public void setFlowParameters(java.util.Map<String, Object> flowParameters) {
		this.flowParameters = flowParameters;
	}
	public Boolean getApplyToMtom() {
		return this.applyToMtom;
	}
	public void setApplyToMtom(Boolean applyToMtom) {
		this.applyToMtom = applyToMtom;
	}
	public Map<String, Object> getDynamicMap() {
		return this.dynamicMap;
	}
	public void setDynamicMap(Map<String, Object> dynamicMap) {
		this.dynamicMap = dynamicMap;
	}
	public List<DiagnosticoPersonalizzato> getDiagnosticiProtocollo() {
		return this.diagnosticiProtocollo;
	}
	public void setDiagnosticiProtocollo(List<DiagnosticoPersonalizzato> diagnosticiProtocollo) {
		this.diagnosticiProtocollo = diagnosticiProtocollo;
	}

	/**
	 * Emette i diagnostici personalizzati associati alla configurazione, una sola volta.
	 */
	public static void emitDiagnosticiProtocollo(MessageSecurityConfig config, MsgDiagnostico msgDiag) {
		if(config==null || msgDiag==null || config.diagnosticiProtocollo==null || config.diagnosticiProtocollo.isEmpty()) {
			return;
		}
		List<DiagnosticoPersonalizzato> diagnostici = config.diagnosticiProtocollo;
		config.diagnosticiProtocollo = null;
		for (DiagnosticoPersonalizzato diagnostico : diagnostici) {
			if(diagnostico==null || diagnostico.getIdDiagnostico()==null) {
				continue;
			}
			if(diagnostico.getModuloFunzionale()!=null) {
				msgDiag.logPersonalizzato(diagnostico.getModuloFunzionale(), diagnostico.getIdDiagnostico());
			}
			else {
				msgDiag.logPersonalizzato(diagnostico.getIdDiagnostico());
			}
		}
	}
}
