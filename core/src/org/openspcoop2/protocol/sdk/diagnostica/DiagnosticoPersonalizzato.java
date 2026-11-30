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

package org.openspcoop2.protocol.sdk.diagnostica;

import java.io.Serializable;

/**
 * Riferimento ad un messaggio diagnostico personalizzato (govway.msgDiagnostici.properties).
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class DiagnosticoPersonalizzato implements Serializable {

	private static final long serialVersionUID = 1L;

	/** Modulo funzionale (es. 'all.'); se non indicato viene utilizzato il modulo in cui il diagnostico viene emesso */
	private final String moduloFunzionale;
	/** Identificativo del diagnostico all'interno del modulo funzionale */
	private final String idDiagnostico;

	public DiagnosticoPersonalizzato(String idDiagnostico) {
		this(null, idDiagnostico);
	}
	public DiagnosticoPersonalizzato(String moduloFunzionale, String idDiagnostico) {
		this.moduloFunzionale = moduloFunzionale;
		this.idDiagnostico = idDiagnostico;
	}

	public String getModuloFunzionale() {
		return this.moduloFunzionale;
	}
	public String getIdDiagnostico() {
		return this.idDiagnostico;
	}

	@Override
	public String toString() {
		return (this.moduloFunzionale!=null ? this.moduloFunzionale : "") + this.idDiagnostico;
	}
}
