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
package org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.tls;

import java.util.List;

import org.openspcoop2.pdd.config.ConfigurazioneNodiRuntime;
import org.openspcoop2.pdd.config.InvokerNodiRuntime;
import org.openspcoop2.pdd.core.jmx.AbstractConfigChecker;
import org.slf4j.Logger;

/**
 * Verifica dei certificati su più nodi, con le risorse e i metodi JMX utilizzati dalla console (console.properties)
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class NodiMultipliConfigChecker extends AbstractConfigChecker {

	private Logger logger;

	public NodiMultipliConfigChecker(Logger logger, InvokerNodiRuntime invoker, ConfigurazioneNodiRuntime config, List<String> nodiRuntime) {
		super(invoker, config, nodiRuntime);
		this.logger = logger;
	}

	@Override
	public void error(String msg) {
		this.logger.error(msg);
	}
	@Override
	public void error(String msg, Throwable t) {
		this.logger.error(msg, t);
	}
	@Override
	public Logger getInternalLogger() {
		return this.logger;
	}
	@Override
	public boolean isUseApiCertificatoApplicativoById() {
		return false;
	}
	@Override
	public boolean isUseApiCertificatoSoggettoById() {
		return false;
	}
	@Override
	public String getJmxResourceType() {
		return "type";
	}
	@Override
	public String getJmxResourceNomeRisorsaConfigurazionePdD() {
		return "ConfigurazionePdD";
	}
	@Override
	public String getJmxResourceNomeRisorsaAccessoRegistroServizi() {
		return "AccessoRegistroServizi";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckConnettoreById() {
		return "checkConnettoreById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatoApplicativoById() {
		return "checkCertificatoApplicativoById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatoModIApplicativoById() {
		return "checkCertificatoModIApplicativoById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatoSoggettoById() {
		return "checkCertificatoSoggettoById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiConnettoreHttpsById() {
		return "checkCertificatiConnettoreHttpsById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiModIErogazioneById() {
		return "checkCertificatiModIErogazioneById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiModIFruizioneById() {
		return "checkCertificatiModIFruizioneById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiMessageSecurityErogazioneById() {
		return "checkCertificatiMessageSecurityErogazioneById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiMessageSecurityFruizioneById() {
		return "checkCertificatiMessageSecurityFruizioneById";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiJvm() {
		return "checkCertificatiJvm";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiConnettoreHttpsTokenPolicyValidazione() {
		return "checkCertificatiConnettoreHttpsTokenPolicyValidazione";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiValidazioneJwtTokenPolicyValidazione() {
		return "checkCertificatiValidazioneJwtTokenPolicyValidazione";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiForwardToJwtTokenPolicyValidazione() {
		return "checkCertificatiForwardToJwtTokenPolicyValidazione";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiConnettoreHttpsTokenPolicyNegoziazione() {
		return "checkCertificatiConnettoreHttpsTokenPolicyNegoziazione";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiSignedJwtTokenPolicyNegoziazione() {
		return "checkCertificatiSignedJwtTokenPolicyNegoziazione";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiDpopJwtTokenPolicyNegoziazione() {
		return "checkCertificatiDpopJwtTokenPolicyNegoziazione";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiConnettoreHttpsAttributeAuthority() {
		return "checkCertificatiConnettoreHttpsAttributeAuthority";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiAttributeAuthorityJwtRichiesta() {
		return "checkCertificatiAttributeAuthorityJwtRichiesta";
	}
	@Override
	public String getJmxResourceNomeMetodoCheckCertificatiAttributeAuthorityJwtRisposta() {
		return "checkCertificatiAttributeAuthorityJwtRisposta";
	}

}
