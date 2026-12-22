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

import static org.junit.Assert.assertTrue;
import static org.openspcoop2.core.protocolli.trasparente.testsuite.token.validazione.RisoluzioneDinamicaUtils.*;

import java.io.File;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.protocol.sdk.constants.EsitoTransazioneName;
import org.openspcoop2.utils.transport.http.HttpResponse;

/**
 * Validazione JWT (JWS e JWE) con i campi del keystore, della connessione https e dei timeout
 * definiti tramite parti dinamiche: ogni richiesta deve utilizzare i valori risolti per essa
 * e non quelli della prima richiesta che ha utilizzato la policy.
 *
 * Quando il valore da verificare riguarda il download del keystore (truststore ssl, crl, timeout),
 * la richiesta successiva utilizza anche un keystore con un path diverso, poiché i keystore
 * scaricati vengono salvati in cache per url.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ValidazioneJWTRisoluzioneDinamicaTest extends ConfigLoader {

	@Before
	public void prepareTest() throws Exception {
		resetCacheRisoluzioneDinamica();
	}
	@After
	public void cleanTest() {
		deleteFiles();
	}


	// *** Location del keystore ***

	@Test
	public void jwkUrl() throws Exception {
		File jwksA = jwks(EROGATORE);
		File jwksB = jwks(SOGGETTO1);
		sequenzaJwks("jws-jwk-url", jwksA, jwksB);
	}

	@Test
	public void jwkFile() throws Exception {
		File jwksA = jwks(EROGATORE);
		File jwksB = jwks(SOGGETTO1);
		sequenzaJwks("jws-jwk-file", jwksA, jwksB);
	}

	/** A, B, A; svuotata la cache, B, A, B: ogni richiesta deve essere validata con il proprio JWKSet */
	private void sequenzaJwks(String azione, File jwksA, File jwksB) throws Exception {
		verifyJwks(azione, EROGATORE, jwksA);
		verifyJwks(azione, SOGGETTO1, jwksB);
		verifyJwks(azione, EROGATORE, jwksA);
		resetCacheRisoluzioneDinamica();
		verifyJwks(azione, SOGGETTO1, jwksB);
		verifyJwks(azione, EROGATORE, jwksA);
		verifyJwks(azione, SOGGETTO1, jwksB);
	}
	private void verifyJwks(String azione, Chiave chiave, File jwks) throws Exception {
		verifyOk(invoke(azione, bearer(headers(HDR_KEYSTORE, jwks.getAbsolutePath()), jws(chiave))), chiave.getSubject());
	}


	// *** Keystore JKS: location, alias, password e tipo ***

	private static final String AZIONE_KEYSTORE = "jws-keystore-file";

	private Map<String, String> keystore(String file, String type, String alias, String ps, String token){
		return bearer(headers(HDR_KEYSTORE, file, HDR_KEYSTORE_TYPE, type, HDR_KEYSTORE_ALIAS, alias, HDR_KEYSTORE_PS, ps), token);
	}

	@Test
	public void keystoreLocation() throws Exception {
		// stesso alias 'erogatore' in due truststore diversi, contenenti rispettivamente il certificato di 'erogatore' e di 'soggetto1'
		String truststoreA = EROGATORE.getFile();
		String truststoreB = truststore(SOGGETTO1, EROGATORE.getAlias(), EROGATORE.getPs()).getAbsolutePath();

		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststoreA, JKS, EROGATORE.getAlias(), EROGATORE.getPs(), jws(EROGATORE))), EROGATORE.getSubject());
		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststoreB, JKS, EROGATORE.getAlias(), EROGATORE.getPs(), jws(SOGGETTO1))), SOGGETTO1.getSubject());
		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststoreA, JKS, EROGATORE.getAlias(), EROGATORE.getPs(), jws(EROGATORE))), EROGATORE.getSubject());
	}

	@Test
	public void keystoreAlias() throws Exception {
		// erogatore.jks contiene sia il certificato 'erogatore' che il certificato 'soggetto1'
		String truststore = EROGATORE.getFile();

		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststore, JKS, EROGATORE.getAlias(), EROGATORE.getPs(), jws(EROGATORE))), EROGATORE.getSubject());
		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststore, JKS, SOGGETTO1.getAlias(), EROGATORE.getPs(), jws(SOGGETTO1))), SOGGETTO1.getSubject());
		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststore, JKS, EROGATORE.getAlias(), EROGATORE.getPs(), jws(EROGATORE))), EROGATORE.getSubject());
	}

	@Test
	public void keystorePassword() throws Exception {
		// i keystore sono salvati in cache per path: la seconda richiesta utilizza una copia del truststore con un path diverso
		String truststoreA = copy(EROGATORE.getFile()).getAbsolutePath();
		String truststoreB = copy(EROGATORE.getFile()).getAbsolutePath();

		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststoreA, JKS, EROGATORE.getAlias(), EROGATORE.getPs(), jws(EROGATORE))), EROGATORE.getSubject());
		verifyKoToken(invoke(AZIONE_KEYSTORE, keystore(truststoreB, JKS, EROGATORE.getAlias(), PS_ERRATA, jws(EROGATORE))));
	}

	@Test
	public void keystoreType() throws Exception {
		// prima un truststore 'jks', poi un JWKSet 'jwk' (alias = kid)
		String truststoreA = EROGATORE.getFile();
		String jwksB = jwks(SOGGETTO1).getAbsolutePath();

		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststoreA, JKS, EROGATORE.getAlias(), EROGATORE.getPs(), jws(EROGATORE))), EROGATORE.getSubject());
		verifyOk(invoke(AZIONE_KEYSTORE, keystore(jwksB, JWK, SOGGETTO1.getAlias(), EROGATORE.getPs(), jws(SOGGETTO1))), SOGGETTO1.getSubject());
		verifyOk(invoke(AZIONE_KEYSTORE, keystore(truststoreA, JKS, EROGATORE.getAlias(), EROGATORE.getPs(), jws(EROGATORE))), EROGATORE.getSubject());
	}


	// *** Download del keystore: truststore ssl, crl e timeout ***

	private static final String AZIONE_HTTPS = "jws-jwk-https";

	private Map<String, String> https(Chiave chiave, String location, String ps, String type) throws Exception{
		return bearer(headers(HDR_KEYSTORE, jwks(chiave).getAbsolutePath(), HDR_SSL_LOCATION, location, HDR_SSL_PS, ps, HDR_SSL_TYPE, type), jws(chiave));
	}
	private Map<String, String> httpsOk(Chiave chiave) throws Exception{
		return https(chiave, copy(TRUSTSTORE_SSL).getAbsolutePath(), TRUSTSTORE_SSL_PS, JKS);
	}

	@Test
	public void httpsTruststoreLocation() throws Exception {
		sequenzaChiave(AZIONE_HTTPS, EROGATORE, SOGGETTO1, this::httpsOk,
				c -> https(c, pathInesistente(".jks"), TRUSTSTORE_SSL_PS, JKS), Ko.token());
	}

	@Test
	public void httpsTruststorePassword() throws Exception {
		sequenzaChiave(AZIONE_HTTPS, EROGATORE, SOGGETTO1, this::httpsOk,
				c -> https(c, copy(TRUSTSTORE_SSL).getAbsolutePath(), PS_ERRATA, JKS), Ko.token());
	}

	@Test
	public void httpsTruststoreType() throws Exception {
		sequenzaChiave(AZIONE_HTTPS, EROGATORE, SOGGETTO1, this::httpsOk,
				c -> https(c, copy(TRUSTSTORE_SSL).getAbsolutePath(), TRUSTSTORE_SSL_PS, "tipo-errato"), Ko.token());
	}

	@Test
	public void httpsTruststoreCrl() throws Exception {
		sequenzaChiave("jws-jwk-https-crl", EROGATORE, SOGGETTO1,
				c -> bearer(headers(HDR_KEYSTORE, jwks(c).getAbsolutePath(), HDR_SSL_CRL, copy(CRL_VALIDA).getAbsolutePath()), jws(c)),
				c -> bearer(headers(HDR_KEYSTORE, jwks(c).getAbsolutePath(), HDR_SSL_CRL, pathInesistente(".crl")), jws(c)), Ko.token());
	}

	@Test
	public void readTimeout() throws Exception {
		// il servizio risponde dopo 4 secondi alla richiesta con il read timeout di 1 secondo
		sequenzaChiave("jws-jwk-read-timeout", EROGATORE, SOGGETTO1,
				c -> bearer(headers(HDR_KEYSTORE, jwks(c).getAbsolutePath(), HDR_SLEEP, "0", HDR_READ_TIMEOUT, "15000", HDR_CONNECTION_TIMEOUT, "10000"), jws(c)),
				c -> bearer(headers(HDR_KEYSTORE, jwks(c).getAbsolutePath(), HDR_SLEEP, "4000", HDR_READ_TIMEOUT, "1000", HDR_CONNECTION_TIMEOUT, "10000"), jws(c)), Ko.timeout(EsitoTransazioneName.ERRORE_RESPONSE_TIMEOUT, 0));
	}

	@Test
	public void connectionTimeout() throws Exception {
		// indirizzo non raggiungibile (regola iptables DROP): con il connection timeout della richiesta corretta (60s) la risposta arriverebbe dopo almeno 60 secondi
		sequenzaChiave("jws-jwk-connection-timeout", EROGATORE, SOGGETTO1,
				c -> bearer(headers(HDR_URL, echoUrl(jwks(c)), HDR_READ_TIMEOUT, "15000", HDR_CONNECTION_TIMEOUT, "60000"), jws(c)),
				c -> bearer(headers(HDR_URL, URL_BLACKHOLE+"/"+jwks(c).getName(), HDR_READ_TIMEOUT, "15000", HDR_CONNECTION_TIMEOUT, "1500"), jws(c)), Ko.timeout(EsitoTransazioneName.ERRORE_CONNECTION_TIMEOUT, 30000));
	}


	// *** JWE: keystore di decifratura ***

	@Test
	public void jweKeystore() throws Exception {
		jwe(EROGATORE);
		jwe(SOGGETTO1);
		jwe(EROGATORE);
		resetCacheRisoluzioneDinamica();
		jwe(SOGGETTO1);
		jwe(EROGATORE);
		jwe(SOGGETTO1);
	}
	private void jwe(Chiave chiave) throws Exception {
		verifyOk(invoke(AZIONE_JWE, jweHeaders(chiave, chiave.getFile(), chiave.getKeyPs())), chiave.getSubject());
	}
	private static final String AZIONE_JWE = "jwe-keystore-file";
	private Map<String, String> jweHeaders(Chiave chiave, String keystore, String keyPs) throws Exception {
		return bearer(headers(HDR_KEYSTORE, keystore, HDR_KEYSTORE_TYPE, JKS,
				HDR_KEYSTORE_ALIAS, chiave.getAlias(), HDR_KEYSTORE_PS, chiave.getPs(), HDR_KEY_PS, keyPs), RisoluzioneDinamicaUtils.jwe(chiave));
	}

	@Test
	public void jweKeyPassword() throws Exception {
		// password della chiave privata di decifratura; il keystore è sempre una nuova copia (i keystore vengono salvati in cache per path)
		sequenzaChiave(AZIONE_JWE, EROGATORE, SOGGETTO1,
				c -> jweHeaders(c, copy(c.getFile()).getAbsolutePath(), c.getKeyPs()),
				c -> jweHeaders(c, copy(c.getFile()).getAbsolutePath(), PS_ERRATA), Ko.token());
	}


	// *** JWKSet: kid della chiave pubblica da utilizzare ***

	@Test
	public void kidAlias() throws Exception {
		// il JWKSet contiene entrambe le chiavi: viene utilizzata quella con il kid indicato
		sequenzaChiave("jws-jwk-kid-alias", EROGATORE, SOGGETTO1,
				c -> bearer(headers(HDR_KEYSTORE, jwks(EROGATORE, SOGGETTO1).getAbsolutePath(), HDR_KEYSTORE_ALIAS, c.getAlias()), jws(c)),
				c -> bearer(headers(HDR_KEYSTORE, jwks(EROGATORE, SOGGETTO1).getAbsolutePath(), HDR_KEYSTORE_ALIAS, altra(c).getAlias()), jws(c)), Ko.token());
	}


	// *** CRL utilizzata per verificare il certificato di firma (x5c) ***

	private static final String AZIONE_CRL = "jws-crl";

	@Test
	public void crl() throws Exception {
		sequenzaChiave(AZIONE_CRL, XCA, XCA,
				c -> bearer(headers(HDR_CRL, copy(CRL_VALIDA).getAbsolutePath()), jwsX5c(XCA_CLIENT, XCA_CLIENT_ALIAS)),
				c -> bearer(headers(HDR_CRL, pathInesistente(".crl")), jwsX5c(XCA_CLIENT, XCA_CLIENT_ALIAS)), Ko.token());
		// la CRL risolta viene effettivamente utilizzata: il certificato revocato viene rifiutato
		verifyKoToken(invoke(AZIONE_CRL, bearer(headers(HDR_CRL, copy(CRL_VALIDA).getAbsolutePath()), jwsX5c(XCA_REVOCATO, XCA_REVOCATO_ALIAS))));
	}

}
