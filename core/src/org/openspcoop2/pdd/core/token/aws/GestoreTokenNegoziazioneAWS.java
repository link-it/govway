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

import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import org.openspcoop2.core.constants.CostantiConnettori;
import org.openspcoop2.pdd.config.OpenSPCoop2Properties;
import org.openspcoop2.pdd.core.token.Costanti;
import org.openspcoop2.pdd.core.token.EsitoNegoziazioneToken;
import org.openspcoop2.pdd.core.token.InformazioniNegoziazioneToken;
import org.openspcoop2.pdd.core.token.InformazioniNegoziazioneToken_DatiRichiesta;
import org.openspcoop2.pdd.core.token.NegoziazioneTokenDynamicParameters;
import org.openspcoop2.pdd.core.token.PolicyNegoziazioneToken;
import org.openspcoop2.pdd.core.token.TokenException;
import org.openspcoop2.pdd.core.token.TokenUtilities;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.date.DateUtils;
import org.openspcoop2.utils.security.auth.AWSSigV4HttpRequestAuthenticator;
import org.openspcoop2.utils.security.auth.IHttpRequestAuthenticator;
import org.openspcoop2.utils.security.aws.AWSCachingCredentialsProvider;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSCredentialsConfig;
import org.openspcoop2.utils.security.aws.AWSCredentialsProviderFactory;
import org.openspcoop2.utils.security.aws.AWSSignatureV4;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.slf4j.Logger;
import org.openspcoop2.utils.digest.DigestEncoding;
import org.openspcoop2.utils.digest.DigestUtils;

/**
 * Token policy di negoziazione 'AWS Signature V4'.
 * <p>
 * Non viene negoziato un token da inoltrare: la negoziazione ottiene (o rinnova) le credenziali AWS dalla sorgente
 * configurata (statiche, variabili d'ambiente, instance profile EC2, container, catena di default), eventualmente con
 * AssumeRole, e ne registra i dati non riservati. La firma delle richieste viene calcolata dai connettori al momento
 * dell'invio, con l'autenticatore restituito da {@link #newAuthenticator(PolicyNegoziazioneToken, NegoziazioneTokenDynamicParameters, Logger)}.
 * I campi testuali della policy possono contenere valori dinamici, risolti per ogni richiesta in
 * {@link NegoziazioneTokenDynamicParameters} e compresi nella chiave di cache della negoziazione.
 * </p>
 * <p>
 * I provider delle credenziali sono condivisi per policy e configurazione: mantengono le credenziali temporanee
 * e le rinnovano prima della scadenza. La chiamata STS dell'AssumeRole usa timeout, proxy e https della policy.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class GestoreTokenNegoziazioneAWS {

	private static final Map<String, AWSCachingCredentialsProvider> PROVIDERS = new ConcurrentHashMap<>();

	private static final String PREFIX_ASSUME_ROLE = Costanti.POLICY_RETRIEVE_TOKEN_AWS_PREFIX + "credentials.assumeRole.";
	private static final String ERROR_PREFIX = "AWS Signature V4: ";

	private GestoreTokenNegoziazioneAWS() {
		// utility class
	}

	/** Svuota i provider condivisi: le credenziali vengono riottenute alla richiesta successiva. */
	public static void resetCache() {
		PROVIDERS.clear();
	}

	/* === Configurazione === */

	/**
	 * Configurazione della policy con i valori dinamici risolti per la richiesta, se disponibili; altrimenti
	 * con i valori indicati nella policy.
	 */
	public static AWSTokenPolicyConfig readConfig(PolicyNegoziazioneToken policy, NegoziazioneTokenDynamicParameters dynamicParameters) throws TokenException {
		if(dynamicParameters!=null && dynamicParameters.getAwsProperties()!=null) {
			return readConfig(dynamicParameters.getAwsProperties());
		}
		return readConfig(TokenUtilities.getDefaultProperties(policy.getProperties()));
	}

	/**
	 * Legge la configurazione dalle proprietà della policy. I campi dell'AssumeRole vengono considerati solo se
	 * l'AssumeRole è abilitato.
	 */
	public static AWSTokenPolicyConfig readConfig(Properties pDefault) throws TokenException {
		String region = trimToNull(pDefault.getProperty(Costanti.POLICY_RETRIEVE_TOKEN_AWS_REGION));
		if (region == null) {
			throw new TokenException(ERROR_PREFIX + "region undefined");
		}
		String service = trimToNull(pDefault.getProperty(Costanti.POLICY_RETRIEVE_TOKEN_AWS_SERVICE));
		if (service == null) {
			throw new TokenException(ERROR_PREFIX + "service undefined");
		}
		boolean assumeRole = TokenUtilities.isEnabled(pDefault, Costanti.POLICY_RETRIEVE_TOKEN_AWS_ASSUME_ROLE_STATO);
		if (assumeRole && trimToNull(pDefault.getProperty(Costanti.POLICY_RETRIEVE_TOKEN_AWS_ASSUME_ROLE_ARN)) == null) {
			throw new TokenException(ERROR_PREFIX + "AssumeRole enabled without role ARN");
		}
		Properties p = new Properties();
		for (String name : pDefault.stringPropertyNames()) {
			if (name.startsWith(Costanti.POLICY_RETRIEVE_TOKEN_AWS_PREFIX) && (assumeRole || !name.startsWith(PREFIX_ASSUME_ROLE))) {
				p.setProperty(name, pDefault.getProperty(name));
			}
		}
		try {
			return new AWSTokenPolicyConfig(region, service, AWSCredentialsConfig.read(p, Costanti.POLICY_RETRIEVE_TOKEN_AWS_PREFIX));
		} catch (UtilsException e) {
			throw new TokenException(ERROR_PREFIX + e.getMessage(), e);
		}
	}

	/* === Negoziazione === */

	/**
	 * Ottiene le credenziali AWS (dalla cache del provider o dalla sorgente) e restituisce l'esito della negoziazione.
	 * Con credenziali temporanee la scadenza della negoziazione coincide con quella delle credenziali.
	 */
	public static EsitoNegoziazioneToken negozia(PolicyNegoziazioneToken policy, NegoziazioneTokenDynamicParameters dynamicParameters,
			InformazioniNegoziazioneToken_DatiRichiesta datiRichiesta, Logger log) {
		EsitoNegoziazioneToken esito = new EsitoNegoziazioneToken();
		esito.setTokenInternalError();
		if (datiRichiesta != null) {
			datiRichiesta.setGrantType(Costanti.ID_RETRIEVE_TOKEN_METHOD_AWS_SIGV4);
		}
		try {
			AWSTokenPolicyConfig config = readConfig(policy, dynamicParameters);
			if (datiRichiesta != null) {
				datiRichiesta.setEndpoint(config.getStsEndpoint());
			}
			AWSCredentials credentials = getCredentialsProvider(policy, config, log).getCredentials();

			InformazioniNegoziazioneToken info = new InformazioniNegoziazioneToken();
			info.setRequest(datiRichiesta);
			info.setValid(true);
			info.setRetrievedIn(DateManager.getDate());
			if (credentials.expiration() != null) {
				info.setExpiresIn(DateUtils.convertToDateViaInstant(LocalDateTime.ofInstant(credentials.expiration(), ZoneOffset.UTC), ZoneOffset.UTC));
			}
			info.setAws(InformazioniNegoziazioneTokenAWS.newInstance(config, credentials));

			esito.setTokenValido();
			esito.setInformazioniNegoziazioneToken(info);
			esito.setNoCache(false);
		} catch (Exception e) {
			esito.setTokenValidazioneFallita();
			esito.setNoCache(!policy.isSaveErrorInCache());
			esito.setEccezioneProcessamento(e);
			esito.setDetails("(Credenziali AWS non disponibili) " + e.getMessage());
			if (OpenSPCoop2Properties.getInstance().isGestioneRetrieveTokenSaveTokenInfoRetrieveFailed()) {
				esito.setInformazioniNegoziazioneToken(new InformazioniNegoziazioneToken(datiRichiesta, esito.getDetails(), null, null));
			}
		}
		if (datiRichiesta != null && datiRichiesta.getPrepareRequest() != null) {
			datiRichiesta.setProcessComplete(DateManager.getDate());
		}
		return esito;
	}

	/* === Firma === */

	/**
	 * Autenticatore che firma le richieste verso il backend con le credenziali della policy; i parametri dinamici
	 * devono essere quelli risolti dalla negoziazione della stessa richiesta.
	 */
	public static IHttpRequestAuthenticator newAuthenticator(PolicyNegoziazioneToken policy, NegoziazioneTokenDynamicParameters dynamicParameters, Logger log) throws TokenException {
		AWSTokenPolicyConfig config = readConfig(policy, dynamicParameters);
		try {
			return new AWSSigV4HttpRequestAuthenticator(new AWSSignatureV4(getCredentialsProvider(policy, config, log), config.region(), config.service()));
		} catch (UtilsException e) {
			throw new TokenException(ERROR_PREFIX + e.getMessage(), e);
		}
	}

	/* === Provider delle credenziali === */

	static AWSCachingCredentialsProvider getCredentialsProvider(PolicyNegoziazioneToken policy, AWSTokenPolicyConfig config, Logger log) throws TokenException {
		// nuovo tentativo sugli errori transitori di STS e del servizio dei metadati: govway.properties (default true)
		config.credentials().setRetry(OpenSPCoop2Properties.getInstance().isGestioneRetrieveTokenAwsCredentialsRetry());
		String key;
		try {
			key = policy.getName() + "|" + config.region() + "|" + config.credentials().toCacheKey() + "|" + stsHttpOptionsKey(policy);
		} catch (UtilsException e) {
			throw new TokenException(ERROR_PREFIX + e.getMessage(), e);
		}
		AWSCachingCredentialsProvider provider = PROVIDERS.get(key);
		if (provider == null) {
			AWSCachingCredentialsProvider created;
			try {
				created = AWSCredentialsProviderFactory.newProvider(config.credentials(), config.region(), r -> configureStsRequest(policy, r), log);
			} catch (UtilsException e) {
				throw new TokenException(ERROR_PREFIX + e.getMessage(), e);
			}
			provider = PROVIDERS.putIfAbsent(key, created);
			if (provider == null) {
				provider = created;
			}
		}
		return provider;
	}

	/** Timeout, proxy e https della policy applicati alla chiamata STS dell'AssumeRole. */
	static void configureStsRequest(PolicyNegoziazioneToken policy, HttpRequest request) {
		Properties endpointConfig = policy.getProperties().get(Costanti.POLICY_ENDPOINT_CONFIG);
		if (endpointConfig != null) {
			Integer connectTimeout = readInt(endpointConfig, CostantiConnettori.CONNETTORE_CONNECTION_TIMEOUT);
			if (connectTimeout != null) {
				request.setConnectTimeout(connectTimeout);
			}
			Integer readTimeout = readInt(endpointConfig, CostantiConnettori.CONNETTORE_READ_CONNECTION_TIMEOUT);
			if (readTimeout != null) {
				request.setReadTimeout(readTimeout);
			}
			if (TokenUtilities.isEnabled(TokenUtilities.getDefaultProperties(policy.getProperties()), Costanti.POLICY_ENDPOINT_PROXY_STATO)) {
				configureProxy(endpointConfig, request);
			}
		}
		if (policy.isEndpointHttps()) {
			Properties sslConfig = policy.getProperties().get(Costanti.POLICY_ENDPOINT_SSL_CONFIG);
			if (sslConfig != null) {
				configureHttps(sslConfig, request);
			}
		}
	}

	private static void configureProxy(Properties endpointConfig, HttpRequest request) {
		String hostname = trimToNull(endpointConfig.getProperty(CostantiConnettori.CONNETTORE_HTTP_PROXY_HOSTNAME));
		Integer port = readInt(endpointConfig, CostantiConnettori.CONNETTORE_HTTP_PROXY_PORT);
		if (hostname == null || port == null) {
			return;
		}
		request.setProxyType(Proxy.Type.HTTP);
		request.setProxyHostname(hostname);
		request.setProxyPort(port);
		String username = trimToNull(endpointConfig.getProperty(CostantiConnettori.CONNETTORE_HTTP_PROXY_USERNAME));
		if (username != null) {
			request.setProxyUsername(username);
			request.setProxyPassword(endpointConfig.getProperty(CostantiConnettori.CONNETTORE_HTTP_PROXY_PASSWORD));
		}
	}

	private static void configureHttps(Properties sslConfig, HttpRequest request) {
		boolean trustAllCerts = Boolean.parseBoolean(sslConfig.getProperty(CostantiConnettori.CONNETTORE_HTTPS_TRUST_ALL_CERTS));
		request.setTrustAllCerts(trustAllCerts);
		if (!trustAllCerts) {
			request.setTrustStorePath(trimToNull(sslConfig.getProperty(CostantiConnettori.CONNETTORE_HTTPS_TRUST_STORE_LOCATION)));
			request.setTrustStorePassword(sslConfig.getProperty(CostantiConnettori.CONNETTORE_HTTPS_TRUST_STORE_PASSWORD));
			request.setTrustStoreType(trimToNull(sslConfig.getProperty(CostantiConnettori.CONNETTORE_HTTPS_TRUST_STORE_TYPE)));
		}
		String hostnameVerifier = trimToNull(sslConfig.getProperty(CostantiConnettori.CONNETTORE_HTTPS_HOSTNAME_VERIFIER));
		if (hostnameVerifier != null) {
			request.setHostnameVerifier(Boolean.parseBoolean(hostnameVerifier));
		}
	}

	/** Impronta delle opzioni HTTP della chiamata STS: una loro modifica crea un nuovo provider. */
	private static String stsHttpOptionsKey(PolicyNegoziazioneToken policy) throws UtilsException {
		StringBuilder sb = new StringBuilder();
		appendProperties(sb, policy.getProperties().get(Costanti.POLICY_ENDPOINT_CONFIG));
		sb.append('|').append(TokenUtilities.isEnabled(TokenUtilities.getDefaultProperties(policy.getProperties()), Costanti.POLICY_ENDPOINT_PROXY_STATO));
		sb.append('|').append(policy.isEndpointHttps());
		if (policy.isEndpointHttps()) {
			appendProperties(sb, policy.getProperties().get(Costanti.POLICY_ENDPOINT_SSL_CONFIG));
		}
		return DigestUtils.getDigestValue(sb.toString().getBytes(StandardCharsets.UTF_8), "SHA-256", DigestEncoding.HEX);
	}

	private static void appendProperties(StringBuilder sb, Properties p) {
		if (p == null) {
			sb.append("-");
			return;
		}
		Map<String, String> sorted = new TreeMap<>();
		for (String name : p.stringPropertyNames()) {
			sorted.put(name, p.getProperty(name));
		}
		for (Map.Entry<String, String> e : sorted.entrySet()) {
			sb.append(e.getKey().length()).append(':').append(e.getKey()).append('=');
			sb.append(e.getValue().length()).append(':').append(e.getValue()).append(';');
		}
	}

	private static Integer readInt(Properties p, String name) {
		String v = trimToNull(p.getProperty(name));
		if (v == null) {
			return null;
		}
		try {
			return Integer.valueOf(v);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static String trimToNull(String s) {
		return (s == null || s.isBlank()) ? null : s.trim();
	}

}
