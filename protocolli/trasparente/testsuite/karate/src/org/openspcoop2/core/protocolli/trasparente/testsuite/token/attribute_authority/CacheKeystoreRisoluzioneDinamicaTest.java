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
package org.openspcoop2.core.protocolli.trasparente.testsuite.token.attribute_authority;

import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.attribute_authority.AttributeAuthorityRisoluzioneDinamicaTest.attributi;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.attribute_authority.AttributeAuthorityRisoluzioneDinamicaTest.risposta;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import java.io.File;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Utils;

/**
 * Cache dei keystore utilizzati dalle Attribute Authority per validare la risposta: per ogni campo con parti dinamiche
 * due richieste con due path diversi; la cache dei keystore deve contenere i path risolti, mai il template.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CacheKeystoreRisoluzioneDinamicaTest extends ConfigLoader {

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}

	@FunctionalInterface
	private interface Richiesta {
		Map<String, String> headers(String path) throws Exception;
	}
	/** Due richieste con due copie del keystore: gli attributi vengono recuperati in entrambe e la cache contiene i due path risolti */
	private static void verifica(String azione, File a, File b, Richiesta richiesta) throws Exception {
		verifyOk(invoke(azione, richiesta.headers(a.getAbsolutePath())), null);
		verifyOk(invoke(azione, richiesta.headers(b.getAbsolutePath())), null);
		Utils.verifyKeystoreCacheResolved(List.of(a.getAbsolutePath(), b.getAbsolutePath()));
	}

	@Test
	public void truststoreJks() throws Exception {
		verifica("aa-keystore", copy(EROGATORE.getFile()), copy(EROGATORE.getFile()),
				p -> headers(HDR_AA_RESPONSE, risposta(jws(EROGATORE, attributi())), HDR_KEYSTORE, p,
						HDR_KEYSTORE_ALIAS, EROGATORE.getAlias(), HDR_KEYSTORE_PS, EROGATORE.getPs()));
	}

	@Test
	public void jwksFile() throws Exception {
		verifica("aa-jwk-kid-alias", jwks(EROGATORE, SOGGETTO1), jwks(EROGATORE, SOGGETTO1),
				p -> headers(HDR_AA_RESPONSE, risposta(jws(EROGATORE, attributi())), HDR_KEYSTORE, p, HDR_KEYSTORE_ALIAS, EROGATORE.getAlias()));
	}

	@Test
	public void jwksUrl() throws Exception {
		// il path compare nella url del keystore scaricato (HttpStore)
		verifica("aa-jwk-url", jwks(EROGATORE), jwks(EROGATORE),
				p -> headers(HDR_AA_RESPONSE, risposta(jws(EROGATORE, attributi())), HDR_KEYSTORE, p));
	}

	@Test
	public void crlFirma() throws Exception {
		verifica("aa-crl", copy(CRL_VALIDA), copy(CRL_VALIDA),
				p -> headers(HDR_AA_RESPONSE, risposta(jwsX5c(XCA_CLIENT, XCA_CLIENT_ALIAS, attributi())), HDR_CRL, p));
	}

	@Test
	public void secretKeyJceks() throws Exception {
		verifica("aa-jceks", copy(JCEKS), copy(JCEKS),
				p -> headers(HDR_AA_RESPONSE, risposta(jwsHmac(attributi())), HDR_KEYSTORE, p, HDR_KEY_PS, JCEKS_KEY_PS));
	}

}
