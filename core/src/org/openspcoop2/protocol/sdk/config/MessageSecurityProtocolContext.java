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

package org.openspcoop2.protocol.sdk.config;

import org.openspcoop2.core.constants.TipoPdD;
import org.openspcoop2.protocol.sdk.Busta;
import org.openspcoop2.protocol.sdk.Context;
import org.openspcoop2.protocol.sdk.constants.RuoloMessaggio;
import org.slf4j.Logger;

/**
 * Informazioni sul flusso di Message Security
 * ({@link IProtocolManager#updateMessageSecurity(MessageSecurityProtocolContext, java.util.Map)}).
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class MessageSecurityProtocolContext {

	/** {@link TipoPdD#DELEGATA} (fruizione) o {@link TipoPdD#APPLICATIVA} (erogazione) */
	private TipoPdD tipoPorta;
	/** Nome della porta delegata o applicativa */
	private String nomePorta;
	/** Richiesta o risposta */
	private RuoloMessaggio ruoloMessaggio;
	/** Ricezione o spedizione */
	private boolean ricezione;
	/** Busta di richiesta della transazione */
	private Busta busta;
	private Context context;
	private Logger log;

	public TipoPdD getTipoPorta() {
		return this.tipoPorta;
	}
	public void setTipoPorta(TipoPdD tipoPorta) {
		this.tipoPorta = tipoPorta;
	}
	public String getNomePorta() {
		return this.nomePorta;
	}
	public void setNomePorta(String nomePorta) {
		this.nomePorta = nomePorta;
	}
	public RuoloMessaggio getRuoloMessaggio() {
		return this.ruoloMessaggio;
	}
	public void setRuoloMessaggio(RuoloMessaggio ruoloMessaggio) {
		this.ruoloMessaggio = ruoloMessaggio;
	}
	public boolean isRicezione() {
		return this.ricezione;
	}
	public void setRicezione(boolean ricezione) {
		this.ricezione = ricezione;
	}
	public Busta getBusta() {
		return this.busta;
	}
	public void setBusta(Busta busta) {
		this.busta = busta;
	}
	public Context getContext() {
		return this.context;
	}
	public void setContext(Context context) {
		this.context = context;
	}
	public Logger getLog() {
		return this.log;
	}
	public void setLog(Logger log) {
		this.log = log;
	}

	public boolean isFruizione() {
		return TipoPdD.DELEGATA.equals(this.tipoPorta);
	}
	public boolean isErogazione() {
		return TipoPdD.APPLICATIVA.equals(this.tipoPorta);
	}
}
