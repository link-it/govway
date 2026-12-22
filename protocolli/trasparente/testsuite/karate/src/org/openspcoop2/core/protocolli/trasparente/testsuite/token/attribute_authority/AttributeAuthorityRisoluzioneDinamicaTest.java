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

import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.opzioni_avanzate.HttpProxyThread;
import org.openspcoop2.protocol.sdk.constants.EsitoTransazioneName;

/**
 * Attribute Authority con risposta JWS validata tramite un keystore la cui location contiene una parte dinamica:
 * ogni richiesta deve validare la risposta con il proprio keystore.
 *
 * La porta verifica tramite autorizzazione per contenuti gli attributi recuperati:
 * una risposta non validata comporta il rifiuto della richiesta.
 *
 * Il test 'keystoreProxy' scarica il keystore tramite il proxy configurato nella policy
 * (il backend restituisce il keystore solo se la richiesta è transitata dal proxy).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AttributeAuthorityRisoluzioneDinamicaTest extends ConfigLoader {

	private static HttpProxyThread proxy;

	@BeforeClass
	public static void startProxies() throws Exception {
		proxy = startProxy(PORT_PROXY_NO_AUTH, null, null);
	}
	@AfterClass
	public static void stopProxies() throws Exception {
		stopProxy(proxy);
	}

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}

	@Test
	public void keystoreLocation() throws Exception {
		attributeAuthority("aa-jwk-url", EROGATORE);
		attributeAuthority("aa-jwk-url", SOGGETTO1);
		attributeAuthority("aa-jwk-url", EROGATORE);
		resetCacheRisoluzioneDinamica();
		attributeAuthority("aa-jwk-url", SOGGETTO1);
		attributeAuthority("aa-jwk-url", EROGATORE);
		attributeAuthority("aa-jwk-url", SOGGETTO1);
	}

	@Test
	public void keystoreProxy() throws Exception {
		attributeAuthority("aa-proxy", EROGATORE);
		attributeAuthority("aa-proxy", SOGGETTO1);
	}

	// *** Truststore della chiamata https all'Attribute Authority (connettore) ***

	@Test
	public void httpsTruststore() throws Exception {
		java.io.File a = copy(TRUSTSTORE_SSL);
		java.io.File b = copy(TRUSTSTORE_SSL);
		verifyOk(invoke("aa-https", https(a.getAbsolutePath())), null);
		verifyOk(invoke("aa-https", https(b.getAbsolutePath())), null);
		verifyKo(invoke("aa-https", https(pathInesistente(".jks"))), 403, EsitoTransazioneName.ERRORE_AUTORIZZAZIONE, "Recupero attributi dall'Authority");
		org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.verifyKeystoreCacheResolved(java.util.List.of(a.getAbsolutePath(), b.getAbsolutePath()));
	}
	private static java.util.Map<String, String> https(String truststore) throws Exception {
		return headers(HDR_AA_RESPONSE, risposta(jws(EROGATORE, attributi())), HDR_KEYSTORE, jwks(EROGATORE).getAbsolutePath(),
				HDR_SSL_LOCATION, truststore, HDR_SSL_PS, TRUSTSTORE_SSL_PS, HDR_SSL_TYPE, JKS);
	}

	/** Risposta dell'attribute authority firmata con la chiave indicata, validata con il JWKSet della stessa chiave */
	private static void attributeAuthority(String azione, Chiave chiave) throws Exception {
		verifyOk(invoke(azione, headers(HDR_AA_RESPONSE, risposta(jws(chiave, attributi())), HDR_KEYSTORE, jwks(chiave).getAbsolutePath())), null);
	}
	/** Attributi a1 e a2 verificati dall'autorizzazione per contenuti della porta */
	static String attributi() {
		long now = System.currentTimeMillis()/1000;
		return "{\"iss\":\"rd-aa\",\"a1\":\"v1\",\"a2\":\"v2\",\"iat\":"+now+",\"exp\":"+(now+3600)+",\"jti\":\""+java.util.UUID.randomUUID().toString()+"\"}";
	}
	/** File contenente la risposta restituita dal servizio dell'attribute authority */
	static String risposta(String jws) throws Exception {
		return newFile(".jwt", jws).getAbsolutePath();
	}


	// *** Truststore JKS della risposta: password e alias ***

	private static final String AZIONE_KEYSTORE = "aa-keystore";

	/** erogatore.jks contiene sia il certificato 'erogatore' che il certificato 'soggetto1'; ogni richiesta utilizza una nuova copia */
	private static java.util.Map<String, String> keystore(Chiave chiave, String alias, String ps) throws Exception {
		return headers(HDR_AA_RESPONSE, risposta(jws(chiave, attributi())), HDR_KEYSTORE, copy(EROGATORE.getFile()).getAbsolutePath(),
				HDR_KEYSTORE_ALIAS, alias, HDR_KEYSTORE_PS, ps);
	}

	@Test
	public void keystorePassword() throws Exception {
		sequenzaChiave(AZIONE_KEYSTORE, EROGATORE, SOGGETTO1,
				c -> keystore(c, c.getAlias(), EROGATORE.getPs()),
				c -> keystore(c, c.getAlias(), PS_ERRATA), Ko.attributeAuthority());
	}

	@Test
	public void keystoreAlias() throws Exception {
		sequenzaChiave(AZIONE_KEYSTORE, EROGATORE, SOGGETTO1,
				c -> keystore(c, c.getAlias(), EROGATORE.getPs()),
				c -> keystore(c, altra(c).getAlias(), EROGATORE.getPs()), Ko.attributeAuthority());
	}


	// *** JWKSet della risposta: kid della chiave pubblica da utilizzare ***

	@Test
	public void kidAlias() throws Exception {
		sequenzaChiave("aa-jwk-kid-alias", EROGATORE, SOGGETTO1,
				c -> headers(HDR_AA_RESPONSE, risposta(jws(c, attributi())), HDR_KEYSTORE, jwks(EROGATORE, SOGGETTO1).getAbsolutePath(), HDR_KEYSTORE_ALIAS, c.getAlias()),
				c -> headers(HDR_AA_RESPONSE, risposta(jws(c, attributi())), HDR_KEYSTORE, jwks(EROGATORE, SOGGETTO1).getAbsolutePath(), HDR_KEYSTORE_ALIAS, altra(c).getAlias()),
				Ko.attributeAuthority());
	}


	// *** CRL utilizzata per verificare il certificato di firma della risposta (x5c) ***

	private static final String AZIONE_CRL = "aa-crl";

	@Test
	public void crl() throws Exception {
		sequenzaChiave(AZIONE_CRL, XCA, XCA,
				c -> headers(HDR_AA_RESPONSE, risposta(jwsX5c(XCA_CLIENT, XCA_CLIENT_ALIAS, attributi())), HDR_CRL, copy(CRL_VALIDA).getAbsolutePath()),
				c -> headers(HDR_AA_RESPONSE, risposta(jwsX5c(XCA_CLIENT, XCA_CLIENT_ALIAS, attributi())), HDR_CRL, pathInesistente(".crl")),
				Ko.attributeAuthority());
		// la CRL risolta viene effettivamente utilizzata: il certificato revocato viene rifiutato
		verifyKo(invoke(AZIONE_CRL, headers(HDR_AA_RESPONSE, risposta(jwsX5c(XCA_REVOCATO, XCA_REVOCATO_ALIAS, attributi())), HDR_CRL, copy(CRL_VALIDA).getAbsolutePath())),
				403, EsitoTransazioneName.ERRORE_AUTORIZZAZIONE, "Recupero attributi dall'Authority");
	}


	// *** Keystore JCEKS della risposta (HS256): password della chiave segreta ***

	@Test
	public void secretKeyPassword() throws Exception {
		sequenzaChiave("aa-jceks", EROGATORE, SOGGETTO1,
				c -> headers(HDR_AA_RESPONSE, risposta(jwsHmac(attributi())), HDR_KEYSTORE, copy(JCEKS).getAbsolutePath(), HDR_KEY_PS, JCEKS_KEY_PS),
				c -> headers(HDR_AA_RESPONSE, risposta(jwsHmac(attributi())), HDR_KEYSTORE, copy(JCEKS).getAbsolutePath(), HDR_KEY_PS, PS_ERRATA),
				Ko.attributeAuthority());
	}

}
