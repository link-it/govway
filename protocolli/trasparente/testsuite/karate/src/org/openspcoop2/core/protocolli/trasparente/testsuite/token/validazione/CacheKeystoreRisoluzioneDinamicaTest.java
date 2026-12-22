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
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.Utils;

/**
 * Cache dei keystore utilizzati dalle token policy di validazione: per ogni campo con parti dinamiche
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

	/** Header di una richiesta, valida, che utilizza il keystore indicato */
	@FunctionalInterface
	private interface Richiesta {
		Map<String, String> headers(String path) throws Exception;
	}
	/** Due richieste con due copie del keystore: vanno entrambe a buon fine e la cache contiene i due path risolti */
	private static void verifica(String azione, String subject, File a, File b, Richiesta richiesta) throws Exception {
		verifyOk(invoke(azione, richiesta.headers(a.getAbsolutePath())), subject);
		verifyOk(invoke(azione, richiesta.headers(b.getAbsolutePath())), subject);
		Utils.verifyKeystoreCacheResolved(List.of(a.getAbsolutePath(), b.getAbsolutePath()));
	}


	// *** Validazione JWT ***

	@Test
	public void jwtTruststore() throws Exception {
		verifica("jws-keystore-file", EROGATORE.getSubject(), copy(EROGATORE.getFile()), copy(EROGATORE.getFile()),
				p -> bearer(headers(HDR_KEYSTORE, p, HDR_KEYSTORE_TYPE, JKS, HDR_KEYSTORE_ALIAS, EROGATORE.getAlias(), HDR_KEYSTORE_PS, EROGATORE.getPs()), jws(EROGATORE)));
	}

	@Test
	public void jwksFile() throws Exception {
		verifica("jws-jwk-file", EROGATORE.getSubject(), jwks(EROGATORE), jwks(EROGATORE),
				p -> bearer(headers(HDR_KEYSTORE, p), jws(EROGATORE)));
	}

	@Test
	public void jwksUrl() throws Exception {
		// il path compare nella url del keystore scaricato (HttpStore)
		verifica("jws-jwk-url", EROGATORE.getSubject(), jwks(EROGATORE), jwks(EROGATORE),
				p -> bearer(headers(HDR_KEYSTORE, p), jws(EROGATORE)));
	}

	@Test
	public void jweKeystore() throws Exception {
		verifica("jwe-keystore-file", EROGATORE.getSubject(), copy(EROGATORE.getFile()), copy(EROGATORE.getFile()),
				p -> bearer(headers(HDR_KEYSTORE, p, HDR_KEYSTORE_TYPE, JKS, HDR_KEYSTORE_ALIAS, EROGATORE.getAlias(), HDR_KEYSTORE_PS, EROGATORE.getPs(),
						HDR_KEY_PS, EROGATORE.getKeyPs()), RisoluzioneDinamicaUtils.jwe(EROGATORE)));
	}

	@Test
	public void crlFirma() throws Exception {
		verifica("jws-crl", XCA_SUBJECT, copy(CRL_VALIDA), copy(CRL_VALIDA),
				p -> bearer(headers(HDR_CRL, p), jwsX5c(XCA_CLIENT, XCA_CLIENT_ALIAS)));
	}

	@Test
	public void discoveryJwksUri() throws Exception {
		// jwks_uri del documento di discovery con una parte dinamica
		String discovery = discoveryDocument(ECHO_HTTP+"?destFile=${header:"+HDR_KEYSTORE+"}&destFileContentType=application/json", "-", "-").getAbsolutePath();
		verifica("discovery", EROGATORE.getSubject(), jwks(EROGATORE), jwks(EROGATORE),
				p -> bearer(headers(HDR_DISCOVERY, discovery, HDR_KEYSTORE, p), jws(EROGATORE)));
	}


	// *** Download del JWKSet via https ***

	@Test
	public void httpsDownloadTruststore() throws Exception {
		verifica("jws-jwk-https", EROGATORE.getSubject(), copy(TRUSTSTORE_SSL), copy(TRUSTSTORE_SSL),
				p -> bearer(headers(HDR_KEYSTORE, jwks(EROGATORE).getAbsolutePath(), HDR_SSL_LOCATION, p, HDR_SSL_PS, TRUSTSTORE_SSL_PS, HDR_SSL_TYPE, JKS), jws(EROGATORE)));
	}

	@Test
	public void httpsDownloadCrl() throws Exception {
		verifica("jws-jwk-https-crl", EROGATORE.getSubject(), copy(CRL_VALIDA), copy(CRL_VALIDA),
				p -> bearer(headers(HDR_KEYSTORE, jwks(EROGATORE).getAbsolutePath(), HDR_SSL_CRL, p), jws(EROGATORE)));
	}


	// *** Introspection via https ***

	@Test
	public void introspectionHttpsTruststore() throws Exception {
		introspectionResponseFissa("introspection-https", EROGATORE.getSubject());
		verifica("introspection-https", EROGATORE.getSubject(), copy(TRUSTSTORE_SSL), copy(TRUSTSTORE_SSL),
				p -> bearer(headers(HDR_SSL_LOCATION, p, HDR_SSL_PS, TRUSTSTORE_SSL_PS, HDR_SSL_TYPE, JKS), opaco()));
	}

	@Test
	public void introspectionHttpsCrl() throws Exception {
		introspectionResponseFissa("introspection-https-crl", EROGATORE.getSubject());
		verifica("introspection-https-crl", EROGATORE.getSubject(), copy(CRL_VALIDA), copy(CRL_VALIDA),
				p -> bearer(headers(HDR_SSL_CRL, p), opaco()));
	}

	@Test
	public void introspectionHttpsKeystoreClient() throws Exception {
		introspectionResponseFissa("introspection-https-client", EROGATORE.getSubject());
		verifica("introspection-https-client", EROGATORE.getSubject(), copy(SOGGETTO1.getFile()), copy(SOGGETTO1.getFile()),
				p -> bearer(headers(HDR_CLIENT_LOCATION, p, HDR_CLIENT_PS, SOGGETTO1.getPs(), HDR_CLIENT_TYPE, JKS, HDR_CLIENT_ALIAS, SOGGETTO1.getAlias(),
						HDR_CLIENT_KEY_PS, SOGGETTO1.getKeyPs(), HDR_CLIENT_ALGORITHM, ALGORITMO_KEY_MANAGER), opaco()));
	}

}
