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
package org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione;

import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import java.io.File;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;

/**
 * URL dei servizi di introspection e userinfo della token policy definite con parti dinamiche,
 * sia per un parametro della URL che per l'intera URL.
 *
 * Le richieste A e B ottengono dal servizio risposte con subject differenti:
 * ogni richiesta deve invocare la URL risolta per essa e non quella della richiesta precedente.
 * Ogni richiesta utilizza un token diverso, in modo che l'esito non venga recuperato dalla cache.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class IntrospectionUserInfoUrlRisoluzioneDinamicaTest extends ConfigLoader {

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}

	@FunctionalInterface
	private interface Invocazione {
		void invoke(File risposta, String subject) throws Exception;
	}

	/** A, B, A; svuotata la cache, B, A, B */
	private void sequenza(Invocazione invocazione, File rispostaA, File rispostaB) throws Exception {
		invocazione.invoke(rispostaA, EROGATORE.getSubject());
		invocazione.invoke(rispostaB, SOGGETTO1.getSubject());
		invocazione.invoke(rispostaA, EROGATORE.getSubject());
		resetCacheRisoluzioneDinamica();
		invocazione.invoke(rispostaB, SOGGETTO1.getSubject());
		invocazione.invoke(rispostaA, EROGATORE.getSubject());
		invocazione.invoke(rispostaB, SOGGETTO1.getSubject());
	}


	// *** Introspection ***

	@Test
	public void introspectionUrl() throws Exception {
		sequenza((risposta, subject) -> verifyOk(invoke("introspection-url", bearer(headers(HDR_INTROSPECTION, risposta.getAbsolutePath()), opaco())), subject),
				introspectionResponse(EROGATORE.getSubject()), introspectionResponse(SOGGETTO1.getSubject()));
	}

	@Test
	public void introspectionUrlCompleta() throws Exception {
		sequenza((risposta, subject) -> verifyOk(invoke("introspection-url-completa", bearer(headers(HDR_URL, echoUrl(risposta)), opaco())), subject),
				introspectionResponse(EROGATORE.getSubject()), introspectionResponse(SOGGETTO1.getSubject()));
	}


	// *** UserInfo ***

	@Test
	public void userInfoUrl() throws Exception {
		sequenza((risposta, subject) -> verifyOk(invoke("userinfo-url", bearer(headers(HDR_USERINFO, risposta.getAbsolutePath()), opaco())), subject),
				userInfoResponse(EROGATORE.getSubject()), userInfoResponse(SOGGETTO1.getSubject()));
	}

	@Test
	public void userInfoUrlCompleta() throws Exception {
		sequenza((risposta, subject) -> verifyOk(invoke("userinfo-url-completa", bearer(headers(HDR_URL, echoUrl(risposta)), opaco())), subject),
				userInfoResponse(EROGATORE.getSubject()), userInfoResponse(SOGGETTO1.getSubject()));
	}

}
