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
package org.openspcoop2.pdd.core.token;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.core.config.ServizioApplicativo;
import org.openspcoop2.core.constants.CostantiDB;
import org.openspcoop2.core.constants.CostantiLabel;
import org.openspcoop2.core.id.IDFruizione;
import org.openspcoop2.core.id.IDServizio;
import org.openspcoop2.core.id.IDServizioApplicativo;
import org.openspcoop2.core.id.IDSoggetto;
import org.openspcoop2.core.registry.AccordoServizioParteSpecifica;
import org.openspcoop2.core.registry.ProtocolProperty;
import org.openspcoop2.core.registry.driver.IDServizioFactory;
import org.openspcoop2.pdd.config.ConfigurazionePdDManager;
import org.openspcoop2.pdd.config.OpenSPCoop2Properties;
import org.openspcoop2.pdd.core.CostantiPdD;
import org.openspcoop2.pdd.core.PdDContext;
import org.openspcoop2.pdd.core.byok.BYOKUnwrapPolicyUtilities;
import org.openspcoop2.pdd.core.dynamic.DynamicException;
import org.openspcoop2.pdd.core.dynamic.DynamicUtils;
import org.openspcoop2.pdd.core.dynamic.Template;
import org.openspcoop2.protocol.registry.RegistroServiziManager;
import org.openspcoop2.protocol.sdk.Busta;
import org.openspcoop2.protocol.sdk.IProtocolFactory;
import org.openspcoop2.protocol.sdk.ProtocolException;
import org.openspcoop2.protocol.sdk.properties.ProtocolPropertiesUtils;
import org.openspcoop2.protocol.sdk.state.IState;
import org.openspcoop2.protocol.sdk.state.RequestInfo;
import org.openspcoop2.protocol.utils.ModIKeystoreUtils;
import org.openspcoop2.protocol.utils.ModIKeystoreUtils.ModIKeystoreConfigType;
import org.openspcoop2.security.SecurityException;
import org.openspcoop2.security.keystore.JWKSetStore;
import org.openspcoop2.security.keystore.KeyPairStore;
import org.openspcoop2.security.keystore.MerlinKeystore;
import org.openspcoop2.security.keystore.cache.GestoreKeystoreCache;
import org.openspcoop2.security.utils.SignatureAlgorithmUtilities;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.byok.BYOKProvider;
import org.openspcoop2.utils.certificate.byok.BYOKRequestParams;
import org.openspcoop2.utils.digest.DigestEncoding;
import org.openspcoop2.utils.digest.DigestType;
import org.openspcoop2.utils.digest.DigestUtils;
import org.openspcoop2.utils.transport.http.HttpRequestMethod;

/**
 * AttributeAuthorityDynamicParameter
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class NegoziazioneTokenDynamicParameters extends AbstractDynamicParameters {

	@SuppressWarnings("unused")
	private PolicyNegoziazioneToken policyNegoziazioneToken;
	
	private String endpoint;
	/** path risolti dei keystore della policy, valorizzati solo se definiti con parti dinamiche */
	private String signatureKeystore;
	private String dpopKeystore;
	private String basicUsername;
	private String basicPassword;
	private String bearerToken;
	
	private String usernamePasswordGrantUsername;
	private String usernamePasswordGrantPassword;
	
	private String signedJwtIssuer;
	private String signedJwtClientId;
	private String signedJwtSubject;
	private String signedJwtAudience;
	private String signedJwtJti;
	private String signedJwtPurposeId;
	private String signedJwtSessionInfo;
	private String signedJwtClaims;
	private String signedJwtAuditDigest;
	private String signedJwtAuditDigestAlgo;
	
	private String signedJwtCustomId; 
	private String signedJwtX509Url;
	
	private String scope;
	private String audience;
	private String formClientId;
	private String formResource;
	private String parameters;
	
	private HttpRequestMethod httpMethod;
	private String httpContentType;
	private String httpHeaders;
	private String httpPayloadTemplateType;
	private String httpPayload;
	
	private IDServizioApplicativo idApplicativoRichiedente;
	private ServizioApplicativo applicativoRichiedente;
	private String kidApplicativoModI; // nella chiave della cache non viene aggiunto il kid ma l'applicativo richiedente, poichè il kid potrebbe essere condiviso tra più applicativi
	private ModIKeystoreUtils keystoreApplicativoModI;
	private ModIKeystoreUtils keystoreDPoPApplicativoModI;

	private IDFruizione idFruizione;
	private String kidFruizioneModI; // nella chiave della cache non viene aggiunto il kid ma l'identificativo della fruizione, poichè il kid potrebbe essere condiviso tra più fruizioni
	private ModIKeystoreUtils keystoreFruizioneModI;
	private ModIKeystoreUtils keystoreDPoPFruizioneModI;
	
	// AWS Signature V4: proprietà della policy con i valori dinamici risolti
	private Properties awsProperties;
	
	
	// static config
	
	private static boolean signedJwtIssuerCacheKey;
	private static boolean signedJwtClientIdCacheKey;
	private static boolean signedJwtSubjectCacheKey;
	private static boolean signedJwtAudienceCacheKey;
	private static boolean signedJwtJtiCacheKey;
	private static boolean signedJwtPurposeIdCacheKey;
	private static boolean signedJwtSessionInfoCacheKey;
	private static boolean signedJwtClaimsCacheKey;
	private static boolean signedJwtAuditDigestCacheKey;
	
	private static boolean signedJwtCustomIdCacheKey; 
	private static boolean signedJwtX509UrlCacheKey;
	
	private static boolean scopeCacheKey;
	private static boolean audienceCacheKey;
	private static boolean formClientIdCacheKey;
	private static boolean formResourceCacheKey;
	private static boolean parametersCacheKey;
	private static List<String> parametersCacheKeyBlackList;

	private static boolean httpMethodCacheKey; 
	private static boolean httpContentTypeCacheKey; 
	private static boolean httpHeadersCacheKey;
	private static List<String> httpHeadersCacheKeyBlackList;
	private static boolean httpPayloadTemplateTypeCacheKey;
	private static boolean httpPayloadCacheKey; 
	
	private static boolean applicativoRichiedenteCacheKey;
	private static boolean dpopKeystoreApplicativoCacheKey;

	private static boolean fruizioneCacheKey;
	private static boolean dpopKeystoreFruizioneCacheKey;

	// keystore della policy (firma del JWT e della prova DPoP) definiti con parti dinamiche
	public static final String CACHE_KEY_SIGNATURE_KEYSTORE = "signatureKeystore";
	public static final String CACHE_KEY_DPOP_KEYSTORE = "dpopKeystore";
	private static boolean signatureKeystoreCacheKey;
	private static boolean dpopKeystoreCacheKey;

	// AWS Signature V4: per ogni campo dinamico della policy, se concorre alla chiave della cache
	private static Map<String, Boolean> awsCacheKey;
	
	private static Boolean initCacheKey = null;
	private static synchronized void initCacheKey() {
		if(initCacheKey==null) {
			OpenSPCoop2Properties op2Properties = OpenSPCoop2Properties.getInstance();
			
			signedJwtIssuerCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_ISSUER);
			signedJwtClientIdCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_CLIENT_ID);
			signedJwtSubjectCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_SUBJECT);
			signedJwtAudienceCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_AUDIENCE);
			signedJwtJtiCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_IDENTIFIER);
			signedJwtPurposeIdCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_PURPOSE_ID);
			signedJwtSessionInfoCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_SESSION_INFO);
			signedJwtClaimsCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_CLAIMS);
			signedJwtAuditDigestCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_AUDIT_DIGEST);
			
			signedJwtCustomIdCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_HEADER_KID); 
			signedJwtX509UrlCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_HEADER_X509_URL);
			
			scopeCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_FORM_REQUEST_SCOPE);
			audienceCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_FORM_REQUEST_AUDIENCE);
			formClientIdCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_FORM_REQUEST_CLIENT_ID);
			formResourceCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_FORM_REQUEST_RESOURCE);
			parametersCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_FORM_REQUEST_PARAMETERS);
			parametersCacheKeyBlackList = op2Properties.getGestioneRetrieveTokenCacheKeyBlackList(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_FORM_REQUEST_PARAMETERS);
			
			httpMethodCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_HTTP_METHOD); 
			httpContentTypeCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_HTTP_CONTENT_TYPE); 
			httpHeadersCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_HTTP_HEADERS);
			httpHeadersCacheKeyBlackList = op2Properties.getGestioneRetrieveTokenCacheKeyBlackList(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_HTTP_HEADERS);
			httpPayloadTemplateTypeCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_HTTP_PAYLOAD_TEMPLATE_TYPE); 
			httpPayloadCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_HTTP_PAYLOAD); 

			applicativoRichiedenteCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_FORM_APPLICATIVE_REQUESTER);
			dpopKeystoreApplicativoCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_DPOP_KEYSTORE_APPLICATIVE_REQUESTER);

			fruizioneCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_FORM_OUTBOUND_INTERFACE);
			dpopKeystoreFruizioneCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_DPOP_KEYSTORE_OUTBOUND_INTERFACE);

			signatureKeystoreCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CACHE_KEY_SIGNATURE_KEYSTORE);
			dpopKeystoreCacheKey = op2Properties.isGestioneRetrieveTokenCacheKey(CACHE_KEY_DPOP_KEYSTORE);

			Map<String, Boolean> aws = new java.util.HashMap<>();
			for (String name : Costanti.getPolicyRetrieveTokenAwsDynamicProperties()) {
				String tipo = CostantiPdD.HEADER_INTEGRAZIONE_TOKEN_AWS_PREFIX + name.substring(Costanti.POLICY_RETRIEVE_TOKEN_AWS_PREFIX.length());
				aws.put(name, op2Properties.isGestioneRetrieveTokenCacheKey(tipo));
			}
			awsCacheKey = aws;

			initCacheKey = true;
		}
	}
	private static void checkInitCacheKey() {
		if(initCacheKey==null) {
			initCacheKey();
		}
	}
	
	private static final String ERRORE_RICHIEDE_IDENTIFICAZIONE_DATI_FRUIZIONE = "richiede l'identificazione dei dati di una fruizione";
	private static final String ERRORE_NON_UTILIZZABILE_APPLICATIVO_IDENTIFICATO = "non è utilizzabile con l'applicativo identificato";
	private static final String ERRORE_CONFIGURAZIONE_APPLICATIVO_NON_COMPLETA = "nella configurazione dell'applicativo non è stato definito un";
	private static final String ERRORE_SEZIONE = "nella sezione";
	private static final String ERRORE_NON_UTILIZZABILE_FRUIZIONE = "non è utilizzabile con la fruizione";
	private static final String ERRORE_CONFIGURAZIONE_MODI_NON_COMPLETA = "nella configurazione 'ModI' non è stato definito un";
	private static final String ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO = "richiede l'autenticazione e l'identificazione di un applicativo fruitore";

	// Scambi di dati asincroni PDND
	private Map<String, Object> pdndAsyncClaims;
	private boolean pdndAsyncPurposeIdDisabled = false;
	private boolean pdndAsyncNoCache = false;
	
	@SuppressWarnings("unchecked")
	private void initPdndAsync(PdDContext pddContext, PolicyNegoziazioneToken policyNegoziazioneToken) throws TokenException {
		if(pddContext==null || !pddContext.containsKey(Costanti.PDND_ASYNC_CONTEXT_FASE) || !policyNegoziazioneToken.isPDND()) {
			return;
		}
		String fase = (String) pddContext.getObject(Costanti.PDND_ASYNC_CONTEXT_FASE);
		String endpointAsync = policyNegoziazioneToken.getEndpointAsync();
		if(endpointAsync==null || "".equals(endpointAsync)) {
			throw new TokenException("La policy di negoziazione '"+policyNegoziazioneToken.getName()+"' non definisce la URL da utilizzare per gli scambi di dati asincroni (fase '"+fase+"')");
		}
		this.endpoint = endpointAsync;
		Object claims = pddContext.getObject(Costanti.PDND_ASYNC_CONTEXT_CLAIMS);
		if(claims instanceof Map<?,?>) {
			this.pdndAsyncClaims = (Map<String, Object>) claims;
		}
		this.pdndAsyncPurposeIdDisabled = Boolean.TRUE.equals(pddContext.getObject(Costanti.PDND_ASYNC_CONTEXT_PURPOSE_ID_DISABLED));
		this.pdndAsyncNoCache = Boolean.TRUE.equals(pddContext.getObject(Costanti.PDND_ASYNC_CONTEXT_NO_CACHE));
	}
	
	public NegoziazioneTokenDynamicParameters(Map<String, Object> dynamicMap, 
			PdDContext pddContext, RequestInfo requestInfo, Busta busta, IState state, IProtocolFactory<?> protocolFactory,
			PolicyNegoziazioneToken policyNegoziazioneToken) throws TokenException, DynamicException, ProtocolException {
		super(dynamicMap, pddContext, requestInfo);
						
		this.policyNegoziazioneToken = policyNegoziazioneToken;
		
		this.endpoint = policyNegoziazioneToken.getEndpoint();
		initPdndAsync(pddContext, policyNegoziazioneToken);
		if(this.endpoint!=null && !"".equals(this.endpoint)) {
			this.endpoint = DynamicUtils.convertDynamicPropertyValue("endpoint.gwt", this.endpoint, dynamicMap, pddContext);	
		}
		
		initKeystoreDinamici(policyNegoziazioneToken, dynamicMap, pddContext);
		
		boolean basic = policyNegoziazioneToken.isBasicAuthentication();
		if(basic) {
			this.basicUsername = policyNegoziazioneToken.getBasicAuthenticationUsername();
			if(this.basicUsername!=null && !"".equals(this.basicUsername)) {
				this.basicUsername = DynamicUtils.convertDynamicPropertyValue("username.gwt", this.basicUsername, dynamicMap, pddContext);	
			}
			
			this.basicPassword = policyNegoziazioneToken.getBasicAuthenticationPassword();
			if(this.basicPassword!=null && !"".equals(this.basicPassword)) {
				this.basicPassword = DynamicUtils.convertDynamicPropertyValue("password.gwt", this.basicPassword, dynamicMap, pddContext);	
			}
		}
		
		boolean bearer = policyNegoziazioneToken.isBearerAuthentication();
		if(bearer) {
			this.bearerToken = policyNegoziazioneToken.getBeareAuthenticationToken();
			if(this.bearerToken!=null && !"".equals(this.bearerToken)) {
				this.bearerToken = DynamicUtils.convertDynamicPropertyValue("bearerToken.gwt", this.bearerToken, dynamicMap, pddContext);	
			}
		}
		
		if(policyNegoziazioneToken.isUsernamePasswordGrant()) {
			this.usernamePasswordGrantUsername = policyNegoziazioneToken.getUsernamePasswordGrantUsername();
			if(this.usernamePasswordGrantUsername!=null && !"".equals(this.usernamePasswordGrantUsername)) {
				this.usernamePasswordGrantUsername = DynamicUtils.convertDynamicPropertyValue("usernamePasswordGrant_username.gwt", this.usernamePasswordGrantUsername, dynamicMap, pddContext);	
			}
			
			this.usernamePasswordGrantPassword = policyNegoziazioneToken.getUsernamePasswordGrantPassword();
			if(this.usernamePasswordGrantPassword!=null && !"".equals(this.usernamePasswordGrantPassword)) {
				this.usernamePasswordGrantPassword = DynamicUtils.convertDynamicPropertyValue("usernamePasswordGrant_password.gwt", this.usernamePasswordGrantPassword, dynamicMap, pddContext);	
			}
		}
		
		initAwsSigV4(policyNegoziazioneToken, dynamicMap, pddContext);
		
		String clientIdApplicativoModI = null;
		String idApp = null;
		
		String clientIdFruizioneModI = null;
		String idFruizioneLabel = null;
		List<ProtocolProperty> listProtocolPropertiesFruizione = null;
		
		if(policyNegoziazioneToken.isRfc7523x509Grant() || policyNegoziazioneToken.isRfc7523ClientSecretGrant()) {
			
			if(policyNegoziazioneToken.isRfc7523x509Grant()) {
				
				boolean usaApplicativoKeystore = policyNegoziazioneToken.isJwtSignKeystoreApplicativoModI();
				boolean usaApplicativoDPoPKeystore = policyNegoziazioneToken.isDpop() && policyNegoziazioneToken.isDpopSignKeystoreApplicativoModI();
				boolean usaFruizioneKeystore = false;
				boolean usaFruizioneDPoPKeystore = false;
				if(!usaApplicativoKeystore && !usaApplicativoDPoPKeystore) {
					usaFruizioneKeystore = policyNegoziazioneToken.isJwtSignKeystoreFruizioneModI();
					usaFruizioneDPoPKeystore = policyNegoziazioneToken.isDpop() && policyNegoziazioneToken.isDpopSignKeystoreFruizioneModI();
				}
				
				if(usaApplicativoKeystore || usaApplicativoDPoPKeystore) {
					String prefixError = "Il tipo di keystore indicato nella token policy '"+policyNegoziazioneToken.getName()+"' "; 
					if(busta.getServizioApplicativoFruitore()==null) {
						throw new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO);
					}
					if(busta.getTipoMittente()==null || busta.getMittente()==null) {
						throw new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO+": dominio non identificato");
					}
					
					ConfigurazionePdDManager configurazionePdDManager = ConfigurazionePdDManager.getInstance(state);
					
					TokenException te = null;
					this.idApplicativoRichiedente = new IDServizioApplicativo();
					this.idApplicativoRichiedente.setNome(busta.getServizioApplicativoFruitore());
					this.idApplicativoRichiedente.setIdSoggettoProprietario(new IDSoggetto(busta.getTipoMittente(), busta.getMittente()));
					try {
						this.applicativoRichiedente = configurazionePdDManager.getServizioApplicativo(this.idApplicativoRichiedente, this.getRequestInfo());
					}catch(Exception t) {
						te = new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO+": "+t.getMessage(),t);
					}
					
					TokenException teToken = null;
					if(this.applicativoRichiedente==null) {
						// provo a vedere se l'applicativo fruitore è stato identificato tramite autenticazione token
						IDServizioApplicativo idServizioApplicativoToken = null;
				    	if(pddContext!=null && pddContext.containsKey(org.openspcoop2.core.constants.Costanti.ID_APPLICATIVO_TOKEN)) {
				    		idServizioApplicativoToken = (IDServizioApplicativo) pddContext.getObject(org.openspcoop2.core.constants.Costanti.ID_APPLICATIVO_TOKEN);
				    	}
				    	if(idServizioApplicativoToken!=null) {
				    		try {
				    			this.idApplicativoRichiedente = idServizioApplicativoToken;
								this.applicativoRichiedente = configurazionePdDManager.getServizioApplicativo(this.idApplicativoRichiedente, this.getRequestInfo());
							}catch(Exception t) {
								teToken = new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO+": "+t.getMessage(),t);
							}
				    	}
					}
					
					if(this.applicativoRichiedente==null) {
						if(te!=null) {
							throw te;
						}
						else if(teToken!=null) {
							throw teToken;
						}
						else {
							throw new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO);
						}
					}
					
					if(!org.openspcoop2.protocol.engine.constants.Costanti.MODIPA_PROTOCOL_NAME.equals(protocolFactory.getProtocol())) {
						throw new TokenException(prefixError+"è utilizzabile solamente con il profilo di interoperabilità 'ModI'");
					}
					
					idApp = this.idApplicativoRichiedente.getNome() + " (Soggetto: "+this.idApplicativoRichiedente.getIdSoggettoProprietario().getNome()+")";

					if(usaApplicativoDPoPKeystore && ModIKeystoreUtils.isKeystoreConfigEnabled(this.applicativoRichiedente, ModIKeystoreConfigType.DPOP)) {
						try {
							this.keystoreDPoPApplicativoModI = new ModIKeystoreUtils(this.applicativoRichiedente, ModIKeystoreConfigType.DPOP);
						}catch(Exception t) {
							throw new TokenException(prefixError+"(DPoP) non è utilizzabile: "+t.getMessage(),t);
						}
					}
					
					if(usaApplicativoKeystore || (usaApplicativoDPoPKeystore && this.keystoreDPoPApplicativoModI==null)) {
						try {
							String tipo = "Signed JWT";
							if(!usaApplicativoKeystore) {
								tipo = "DPoP";
							}
							this.keystoreApplicativoModI = new ModIKeystoreUtils(this.applicativoRichiedente, "Token Policy Negoziazione - "+tipo);
						}catch(Exception t) {
							throw new TokenException(prefixError+"non è utilizzabile: "+t.getMessage(),t);
						}
					}

				}
				else if(usaFruizioneKeystore || usaFruizioneDPoPKeystore) {
					String prefixError = "Il tipo di keystore indicato nella token policy '"+policyNegoziazioneToken.getName()+"' "; 
					
					if(busta.getTipoMittente()==null || busta.getMittente()==null) {
						throw new TokenException(prefixError+"non è utilizzabile: soggetto fruitore non identificato");
					}
					if(busta.getTipoDestinatario()==null || busta.getDestinatario()==null) {
						throw new TokenException(prefixError+"non è utilizzabile: soggetto erogatore non identificato");
					}
					if(busta.getTipoServizio()==null || busta.getServizio()==null || busta.getVersioneServizio()==null) {
						throw new TokenException(prefixError+"non è utilizzabile: dati servizio non identificati");
					}
					
					RegistroServiziManager registroServiziManager = RegistroServiziManager.getInstance(state);
					
					IDSoggetto idFruitore = new IDSoggetto(busta.getTipoMittente(), busta.getMittente());
					IDServizio idServizio = null;
					try {
						idServizio = IDServizioFactory.getInstance().getIDServizioFromValues(busta.getTipoServizio(), busta.getServizio(), 
								busta.getTipoDestinatario(), busta.getDestinatario(), 
								busta.getVersioneServizio());
					}catch(Exception e) {
						throw new TokenException(e.getMessage(),e);
					}
					this.idFruizione = new IDFruizione();
					this.idFruizione.setIdFruitore(idFruitore);
					this.idFruizione.setIdServizio(idServizio);
					
					if(!org.openspcoop2.protocol.engine.constants.Costanti.MODIPA_PROTOCOL_NAME.equals(protocolFactory.getProtocol())) {
						throw new TokenException(prefixError+"è utilizzabile solamente con il profilo di interoperabilità 'ModI'");
					}
					
					AccordoServizioParteSpecifica asps = null;
					try {
						asps = registroServiziManager.getAccordoServizioParteSpecifica(this.idFruizione.getIdServizio(), null, false, this.getRequestInfo());
					}catch(Exception t) {
						throw new TokenException(prefixError+"richiede l'identificazione di servizio: "+t.getMessage(),t);
					}
										
					idFruizioneLabel = this.idFruizione.getIdFruitore().getNome() + " -> "+this.idFruizione.getIdServizio().getNome()+" (Soggetto: "+this.idFruizione.getIdServizio().getSoggettoErogatore().getNome()+")";
					
					if(usaFruizioneDPoPKeystore) {
						if(ModIKeystoreUtils.isKeystoreConfigRidefinito(this.idFruizione.getIdFruitore(), asps, ModIKeystoreConfigType.DPOP)) {
							try {
								this.keystoreDPoPFruizioneModI = new ModIKeystoreUtils(this.idFruizione.getIdFruitore(), asps, ModIKeystoreConfigType.DPOP);
							}catch(Exception t) {
								throw new TokenException(prefixError+"(DPoP) non è utilizzabile: "+t.getMessage(),t);
							}
						}
						else if(ModIKeystoreUtils.isKeystoreConfigDefault(this.idFruizione.getIdFruitore(), asps, ModIKeystoreConfigType.DPOP)) {
							try {
								this.keystoreDPoPFruizioneModI = new ModIKeystoreUtils(this.idFruizione.getIdFruitore(), asps, ModIKeystoreConfigType.DPOP,
										NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyStoreTipo(),
										NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyStorePath(),
										NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyStorePassword(),
										NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyAlias(),
										NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyPassword());
							}catch(Exception t) {
								throw new TokenException(prefixError+"(DPoP default) non è utilizzabile: "+t.getMessage(),t);
							}
						}
					}
					
					if(usaFruizioneKeystore || (usaFruizioneDPoPKeystore && this.keystoreDPoPFruizioneModI==null)) {
						try {
							String tipo = "Signed JWT";
							if(!usaFruizioneKeystore) {
								tipo = "DPoP";
							}
							this.keystoreFruizioneModI = new ModIKeystoreUtils(true, this.idFruizione.getIdFruitore(), asps, "Token Policy Negoziazione - "+tipo,
									NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyStoreTipo(),
									NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyStorePath(),
									NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyStorePassword(),
									NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyAlias(),
									NegoziazioneTokenDynamicParametersModIUtils.getSicurezzaMessaggioCertificatiKeyPassword());
						}catch(Exception t) {
							throw new TokenException(prefixError+"non è utilizzabile: "+t.getMessage(),t);
						}
					}

					listProtocolPropertiesFruizione = ProtocolPropertiesUtils.getProtocolProperties(true, this.idFruizione.getIdFruitore(), asps);
				}
				
				resolveKeystoreModIDinamici(dynamicMap, pddContext);
			}
			
			if(policyNegoziazioneToken.isJwtSignIncludeKeyIdApplicativoModI()) {
				String prefixError = "La modalità di generazione del Key Id (kid), indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
				if(this.applicativoRichiedente==null) {
					throw new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO);
				}
				String kidApplicativoModIConfig = ProtocolPropertiesUtils.getOptionalStringValuePropertyConfig(this.applicativoRichiedente.getProtocolPropertyList(), CostantiDB.MODIPA_SICUREZZA_TOKEN_KID_ID);
				if(kidApplicativoModIConfig==null || StringUtils.isEmpty(kidApplicativoModIConfig)) {
					throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_APPLICATIVO_IDENTIFICATO+" '"+idApp+
							"': "+ERRORE_CONFIGURAZIONE_APPLICATIVO_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_KID+
							"' "+ERRORE_SEZIONE+" '"+CostantiLabel.MODIPA_SICUREZZA_TOKEN_SUBTITLE_LABEL+"'");
				}
				this.kidApplicativoModI = kidApplicativoModIConfig;
				if(this.kidApplicativoModI!=null && !"".equals(this.kidApplicativoModI) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.kidApplicativoModI)) {
					this.kidApplicativoModI = DynamicUtils.convertDynamicPropertyValue("kid.gwt", this.kidApplicativoModI, dynamicMap, pddContext);	
				}
			}
			else if(policyNegoziazioneToken.isJwtSignIncludeKeyIdFruizioneModI()) {
				String prefixError = "La modalità di generazione del Key Id (kid), indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
				if(this.idFruizione==null) {
					throw new TokenException(prefixError+ERRORE_RICHIEDE_IDENTIFICAZIONE_DATI_FRUIZIONE);
				}
				String kidFruizioneModIConfig = ProtocolPropertiesUtils.getOptionalStringValuePropertyRegistry(listProtocolPropertiesFruizione, CostantiDB.MODIPA_PROFILO_SICUREZZA_OAUTH_KID);
				if(kidFruizioneModIConfig==null || StringUtils.isEmpty(kidFruizioneModIConfig)) {
					throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_FRUIZIONE+" '"+idFruizioneLabel+
							"': "+ERRORE_CONFIGURAZIONE_MODI_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_KID+"'");
				}
				this.kidFruizioneModI = kidFruizioneModIConfig;
				if(this.kidFruizioneModI!=null && !"".equals(this.kidFruizioneModI) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.kidFruizioneModI)) {
					this.kidFruizioneModI = DynamicUtils.convertDynamicPropertyValue("kid.gwt", this.kidFruizioneModI, dynamicMap, pddContext);	
				}
			}
			
			if(policyNegoziazioneToken.isJwtIssuerApplicativoModI()) {
				String prefixError = "La modalità di generazione dell'Issuer, indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
				if(this.applicativoRichiedente==null) {
					throw new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO);
				}
				clientIdApplicativoModI = ProtocolPropertiesUtils.getOptionalStringValuePropertyConfig(this.applicativoRichiedente.getProtocolPropertyList(), CostantiDB.MODIPA_SICUREZZA_TOKEN_CLIENT_ID);
				if(clientIdApplicativoModI==null || StringUtils.isEmpty(clientIdApplicativoModI)) {
					throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_APPLICATIVO_IDENTIFICATO+" '"+idApp+
							"': "+ERRORE_CONFIGURAZIONE_APPLICATIVO_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID+
							"' "+ERRORE_SEZIONE+" '"+CostantiLabel.MODIPA_SICUREZZA_TOKEN_SUBTITLE_LABEL+"'");
				}
				this.signedJwtIssuer = clientIdApplicativoModI;
			}
			else if(policyNegoziazioneToken.isJwtIssuerFruizioneModI()) {
				String prefixError = "La modalità di generazione dell'Issuer, indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
				if(this.idFruizione==null) {
					throw new TokenException(prefixError+ERRORE_RICHIEDE_IDENTIFICAZIONE_DATI_FRUIZIONE);
				}
				clientIdFruizioneModI = ProtocolPropertiesUtils.getOptionalStringValuePropertyRegistry(listProtocolPropertiesFruizione, CostantiDB.MODIPA_PROFILO_SICUREZZA_OAUTH_IDENTIFICATIVO);
				if(clientIdFruizioneModI==null || StringUtils.isEmpty(clientIdFruizioneModI)) {
					throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_FRUIZIONE+" '"+idFruizioneLabel+
							"': "+ERRORE_CONFIGURAZIONE_MODI_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID+
							" "+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID_SEARCH+"'");
				}
				this.signedJwtIssuer = clientIdFruizioneModI;
			}
			else {
				this.signedJwtIssuer = policyNegoziazioneToken.getJwtIssuer();
			}
			if(this.signedJwtIssuer!=null && !"".equals(this.signedJwtIssuer) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.signedJwtIssuer)) {
				this.signedJwtIssuer = DynamicUtils.convertDynamicPropertyValue("issuer.gwt", this.signedJwtIssuer, dynamicMap, pddContext);	
			}
			
			
			if(policyNegoziazioneToken.isJwtClientIdApplicativoModI()) {
				if(clientIdApplicativoModI==null) {
					String prefixError = "La modalità di generazione del Client ID, indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
					if(this.applicativoRichiedente==null) {
						throw new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO);
					}
					String clientId = ProtocolPropertiesUtils.getOptionalStringValuePropertyConfig(this.applicativoRichiedente.getProtocolPropertyList(), CostantiDB.MODIPA_SICUREZZA_TOKEN_CLIENT_ID);
					if(clientId==null || StringUtils.isEmpty(clientId)) {
						throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_APPLICATIVO_IDENTIFICATO+" '"+idApp+
								"': "+ERRORE_CONFIGURAZIONE_APPLICATIVO_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID+
								"' "+ERRORE_SEZIONE+" '"+CostantiLabel.MODIPA_SICUREZZA_TOKEN_SUBTITLE_LABEL+"'");
					}
					clientIdApplicativoModI = clientId;
				}
				this.signedJwtClientId = clientIdApplicativoModI;
			}
			else if(policyNegoziazioneToken.isJwtClientIdFruizioneModI()) {
				if(clientIdFruizioneModI==null) {
					String prefixError = "La modalità di generazione del Client ID, indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
					if(this.idFruizione==null) {
						throw new TokenException(prefixError+ERRORE_RICHIEDE_IDENTIFICAZIONE_DATI_FRUIZIONE);
					}
					String clientId = ProtocolPropertiesUtils.getOptionalStringValuePropertyRegistry(listProtocolPropertiesFruizione, CostantiDB.MODIPA_PROFILO_SICUREZZA_OAUTH_IDENTIFICATIVO);
					if(clientId==null || StringUtils.isEmpty(clientId)) {
						throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_FRUIZIONE+" '"+idFruizioneLabel+
								"': "+ERRORE_CONFIGURAZIONE_MODI_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID+
								" "+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID_SEARCH+"'");
					}
					clientIdFruizioneModI = clientId;
				}
				this.signedJwtClientId = clientIdFruizioneModI;
			}
			else {
				this.signedJwtClientId = policyNegoziazioneToken.getJwtClientId();
			}
			if(this.signedJwtClientId!=null && !"".equals(this.signedJwtClientId) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.signedJwtClientId)) {
				this.signedJwtClientId = DynamicUtils.convertDynamicPropertyValue("clientId.gwt", this.signedJwtClientId, dynamicMap, pddContext);	
			}
			
			
			if(policyNegoziazioneToken.isJwtSubjectApplicativoModI()) {
				if(clientIdApplicativoModI==null) {
					String prefixError = "La modalità di generazione del Subject, indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
					if(this.applicativoRichiedente==null) {
						throw new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO);
					}
					String clientId = ProtocolPropertiesUtils.getOptionalStringValuePropertyConfig(this.applicativoRichiedente.getProtocolPropertyList(), CostantiDB.MODIPA_SICUREZZA_TOKEN_CLIENT_ID);
					if(clientId==null || StringUtils.isEmpty(clientId)) {
						throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_APPLICATIVO_IDENTIFICATO+" '"+idApp+
								"': "+ERRORE_CONFIGURAZIONE_APPLICATIVO_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID+
								"' "+ERRORE_SEZIONE+" '"+CostantiLabel.MODIPA_SICUREZZA_TOKEN_SUBTITLE_LABEL+"'");
					}
					clientIdApplicativoModI = clientId;
				}
				this.signedJwtSubject = clientIdApplicativoModI;
			}
			else if(policyNegoziazioneToken.isJwtSubjectFruizioneModI()) {
				if(clientIdFruizioneModI==null) {
					String prefixError = "La modalità di generazione del Subject, indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
					if(this.idFruizione==null) {
						throw new TokenException(prefixError+ERRORE_RICHIEDE_IDENTIFICAZIONE_DATI_FRUIZIONE);
					}
					String clientId = ProtocolPropertiesUtils.getOptionalStringValuePropertyRegistry(listProtocolPropertiesFruizione, CostantiDB.MODIPA_PROFILO_SICUREZZA_OAUTH_IDENTIFICATIVO);
					if(clientId==null || StringUtils.isEmpty(clientId)) {
						throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_FRUIZIONE+" '"+idFruizioneLabel+
								"': "+ERRORE_CONFIGURAZIONE_MODI_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID+
								" "+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID_SEARCH+"'");
					}
					clientIdFruizioneModI = clientId;
				}
				this.signedJwtSubject = clientIdFruizioneModI;
			}
			else {
				this.signedJwtSubject = policyNegoziazioneToken.getJwtSubject();
			}
			if(this.signedJwtSubject!=null && !"".equals(this.signedJwtSubject) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.signedJwtSubject)) {
				this.signedJwtSubject = DynamicUtils.convertDynamicPropertyValue("subject.gwt", this.signedJwtSubject, dynamicMap, pddContext);	
			}
			
			this.signedJwtAudience = policyNegoziazioneToken.getJwtAudience();
			if(this.signedJwtAudience!=null && !"".equals(this.signedJwtAudience) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.signedJwtAudience)) {
				this.signedJwtAudience = DynamicUtils.convertDynamicPropertyValue("jwtAudience.gwt", this.signedJwtAudience, dynamicMap, pddContext);	
			}
			
			this.signedJwtJti = policyNegoziazioneToken.getJwtIdentifier();
			if(this.signedJwtJti!=null && !"".equals(this.signedJwtJti) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.signedJwtJti)) {
				this.signedJwtJti = DynamicUtils.convertDynamicPropertyValue("jti.gwt", this.signedJwtJti, dynamicMap, pddContext);	
			}
			
			if(policyNegoziazioneToken.isPDND()) {
				
				this.signedJwtPurposeId = policyNegoziazioneToken.getJwtPurposeId();
				if(this.pdndAsyncPurposeIdDisabled) {
					// scambi di dati asincroni PDND: fasi in cui il purposeId non deve essere inviato
					this.signedJwtPurposeId = Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED;
				}
				if(this.signedJwtPurposeId!=null && !"".equals(this.signedJwtPurposeId) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.signedJwtPurposeId)) {
					this.signedJwtPurposeId = DynamicUtils.convertDynamicPropertyValue("jwtPurposeId.gwt", this.signedJwtPurposeId, dynamicMap, pddContext);	
				}
				
				this.signedJwtSessionInfo = policyNegoziazioneToken.getJwtSessionInfo();
				if(this.signedJwtSessionInfo!=null && !"".equals(this.signedJwtSessionInfo)) {
					this.signedJwtSessionInfo = DynamicUtils.convertDynamicPropertyValues("sessionInfo.gwt", this.signedJwtSessionInfo, dynamicMap, pddContext);	
				}
				
			}
			
			this.signedJwtClaims = policyNegoziazioneToken.getJwtClaims();
			if(this.signedJwtClaims!=null && !"".equals(this.signedJwtClaims)) {
				this.signedJwtClaims = DynamicUtils.convertDynamicPropertyValues("claims.gwt", this.signedJwtClaims, dynamicMap, pddContext);	
			}
			
			if(this.getPddContext()!=null && this.getPddContext().containsKey(Costanti.MODIPA_CONTEXT_AUDIT_DIGEST)) {
				this.signedJwtAuditDigest = (String) this.getPddContext().get(Costanti.MODIPA_CONTEXT_AUDIT_DIGEST);
			}
			if(this.getPddContext()!=null && this.getPddContext().containsKey(Costanti.MODIPA_CONTEXT_AUDIT_DIGEST_ALGO)) {
				this.signedJwtAuditDigestAlgo = (String) this.getPddContext().get(Costanti.MODIPA_CONTEXT_AUDIT_DIGEST_ALGO);
			}
			
			this.signedJwtCustomId = policyNegoziazioneToken.getJwtSignIncludeKeyIdCustom();
			if(this.signedJwtCustomId!=null && !"".equals(this.signedJwtCustomId)) {
				this.signedJwtCustomId = DynamicUtils.convertDynamicPropertyValue("kid.customId.gwt", this.signedJwtCustomId, dynamicMap, pddContext);	
			}
			
			this.signedJwtX509Url = policyNegoziazioneToken.getJwtSignIncludeX509URL();
			if(this.signedJwtX509Url!=null && !"".equals(this.signedJwtX509Url)) {
				this.signedJwtX509Url = DynamicUtils.convertDynamicPropertyValue("url-x5u.gwt", this.signedJwtX509Url, dynamicMap, pddContext);	
			}
		}
		
		this.scope = policyNegoziazioneToken.getScopeString();
		if(this.scope!=null && !"".equals(this.scope)) {
			this.scope = DynamicUtils.convertDynamicPropertyValue("scopes.gwt", this.scope, dynamicMap, pddContext);	
		}
		
		this.audience = policyNegoziazioneToken.getAudience();
		if(this.audience!=null && !"".equals(this.audience)) {
			this.audience = DynamicUtils.convertDynamicPropertyValue("aud.gwt", this.audience, dynamicMap, pddContext);	
		}
		
		if(policyNegoziazioneToken.isPDND()) {
			
			if(policyNegoziazioneToken.isFormClientIdApplicativoModI()) {
				if(clientIdApplicativoModI==null) {
					String prefixError = "La modalità di generazione del Client ID nei dati della richiesta, indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
					if(this.applicativoRichiedente==null) {
						throw new TokenException(prefixError+ERRORE_RICHIEDE_AUTENTICAZIONE_IDENTIFICAZIONE_APPLICATIVO);
					}
					String clientId = ProtocolPropertiesUtils.getOptionalStringValuePropertyConfig(this.applicativoRichiedente.getProtocolPropertyList(), CostantiDB.MODIPA_SICUREZZA_TOKEN_CLIENT_ID);
					if(clientId==null || StringUtils.isEmpty(clientId)) {
						throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_APPLICATIVO_IDENTIFICATO+" '"+idApp+
								"': "+ERRORE_CONFIGURAZIONE_APPLICATIVO_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID+
								"' "+ERRORE_SEZIONE+" '"+CostantiLabel.MODIPA_SICUREZZA_TOKEN_SUBTITLE_LABEL+"'");
					}
					clientIdApplicativoModI = clientId;
				}
				this.formClientId = clientIdApplicativoModI;
			}
			else if(policyNegoziazioneToken.isFormClientIdFruizioneModI()) {
				if(clientIdFruizioneModI==null) {
					String prefixError = "La modalità di generazione del Client ID nei dati della richiesta, indicata nella token policy '"+policyNegoziazioneToken.getName()+"', "; 
					if(this.idFruizione==null) {
						throw new TokenException(prefixError+ERRORE_RICHIEDE_IDENTIFICAZIONE_DATI_FRUIZIONE);
					}
					String clientId = ProtocolPropertiesUtils.getOptionalStringValuePropertyRegistry(listProtocolPropertiesFruizione, CostantiDB.MODIPA_PROFILO_SICUREZZA_OAUTH_IDENTIFICATIVO);
					if(clientId==null || StringUtils.isEmpty(clientId)) {
						throw new TokenException(prefixError+ERRORE_NON_UTILIZZABILE_FRUIZIONE+" '"+idFruizioneLabel+
								"': "+ERRORE_CONFIGURAZIONE_MODI_NON_COMPLETA+" '"+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID+
								" "+CostantiLabel.LABEL_CREDENZIALI_AUTENTICAZIONE_TOKEN_CLIENT_ID_SEARCH+"'");
					}
					clientIdFruizioneModI = clientId;
				}
				this.formClientId = clientIdFruizioneModI;
			}
			else {
				this.formClientId = policyNegoziazioneToken.getFormClientId();
				if(this.formClientId==null || "".equals(this.formClientId)) {
					this.formClientId = policyNegoziazioneToken.getJwtClientId();
				}
			}
			if(this.formClientId!=null && !"".equals(this.formClientId) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.formClientId)) {
				this.formClientId = DynamicUtils.convertDynamicPropertyValue("formClientId.gwt", this.formClientId, dynamicMap, pddContext);	
			}
			
			this.formResource = policyNegoziazioneToken.getFormResource();
			if(this.formResource!=null && !"".equals(this.formResource) && !Costanti.POLICY_RETRIEVE_TOKEN_JWT_CLAIM_UNDEFINED.equals(this.formResource)) {
				this.formResource = DynamicUtils.convertDynamicPropertyValue("formResource.gwt", this.formResource, dynamicMap, pddContext);	
			}
		}
		
		this.parameters = policyNegoziazioneToken.getFormParameters();
		if(this.parameters!=null && !"".equals(this.parameters)) {
			this.parameters = DynamicUtils.convertDynamicPropertyValues("parameters.gwt", this.parameters, dynamicMap, pddContext);	
		}
		
		String sHttpMethod = policyNegoziazioneToken.getHttpMethod();
		if(sHttpMethod!=null && !"".equals(sHttpMethod)) {
			// per adesso viene preso da una select list
			/** this.httpMethod = DynamicUtils.convertDynamicPropertyValue("httpMethod.gwt", sHttpMethod, dynamicMap, pddContext); */
			this.httpMethod = HttpRequestMethod.valueOf(sHttpMethod);
		}
		
		this.httpContentType = policyNegoziazioneToken.getHttpContentType();
		if(this.httpContentType!=null && !"".equals(this.httpContentType)) {
			this.httpContentType = DynamicUtils.convertDynamicPropertyValue("httpContentType.gwt", this.httpContentType, dynamicMap, pddContext);	
		}
		
		this.httpHeaders = policyNegoziazioneToken.getHttpHeaders();
		if(this.httpHeaders!=null && !"".equals(this.httpHeaders)) {
			this.httpHeaders = DynamicUtils.convertDynamicPropertyValues("httpHeaders.gwt", this.httpHeaders, dynamicMap, pddContext);	
		}
		
		this.httpPayloadTemplateType = policyNegoziazioneToken.getDynamicPayloadType();
		if(this.httpPayloadTemplateType!=null && !"".equals(this.httpPayloadTemplateType)) {
			// Non è un valore dinamico, ma serve come info da far apparire nella chiave per tipizzare il payload
			/** this.httpPayloadTemplateType = DynamicUtils.convertDynamicPropertyValue("httpPayloadTemplateType.gwt", this.httpPayloadTemplateType, dynamicMap, pddContext);*/	
			String httpPayloadDynamic = policyNegoziazioneToken.getDynamicPayload();
			if(httpPayloadDynamic!=null && !"".equals(httpPayloadDynamic)) {
				if(policyNegoziazioneToken.isDynamicPayloadTemplate()) {
					this.httpPayload = DynamicUtils.convertDynamicPropertyValue("httpPayload.gwt", httpPayloadDynamic, dynamicMap, pddContext);
				}
				else if(policyNegoziazioneToken.isDynamicPayloadFreemarkerTemplate()) {
					ConfigurazionePdDManager configurazionePdDManager = ConfigurazionePdDManager.getInstance(state);
						
					ByteArrayOutputStream bout = new ByteArrayOutputStream();
					try {
						Template template = configurazionePdDManager.getTemplatePolicyNegoziazioneRequest(policyNegoziazioneToken.getName(), httpPayloadDynamic.getBytes(), requestInfo);
						DynamicUtils.convertFreeMarkerTemplate(template, dynamicMap, bout);
						bout.flush();
						bout.close();
					}catch(Exception e) {
						throw new TokenException(e.getMessage(),e);
					}
					this.httpPayload = bout.toString();
				}
				else if(policyNegoziazioneToken.isDynamicPayloadVelocityTemplate()) {
					ConfigurazionePdDManager configurazionePdDManager = ConfigurazionePdDManager.getInstance(state);
						
					ByteArrayOutputStream bout = new ByteArrayOutputStream();
					try {
						Template template = configurazionePdDManager.getTemplatePolicyNegoziazioneRequest(policyNegoziazioneToken.getName(), httpPayloadDynamic.getBytes(), requestInfo);
						DynamicUtils.convertVelocityTemplate(template, dynamicMap, bout);
						bout.flush();
						bout.close();
					}catch(Exception e) {
						throw new TokenException(e.getMessage(),e);
					}
					this.httpPayload = bout.toString();
				}
			}
		}
	}
	
	@Override
	protected String toStringRepresentation() {
		return null; // viene ridefinito il metodo toString
	}
	@Override
	public String toString() {
		return toString("\n", false);
	}
	public String toString(String separator, boolean cacheKey) {
		StringBuilder sb = new StringBuilder();
		String superS = super.toString();
		if(StringUtils.isNotEmpty(superS)) {
			sb.append(superS);
		}
		
		if(cacheKey) {
			checkInitCacheKey();
		}
		
		if(StringUtils.isNotEmpty(this.endpoint)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("endpoint:").append(this.endpoint);
		}
		if(this.pdndAsyncClaims!=null && !this.pdndAsyncClaims.isEmpty()) {
			// i claims degli scambi asincroni (es. interactionId) fanno sempre parte della chiave di cache
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("pdndAsync:").append(new java.util.TreeMap<>(this.pdndAsyncClaims));
		}
		if(this.awsProperties!=null && !this.awsProperties.isEmpty()) {
			if(!sb.isEmpty()) {
				sb.append(separator);
			}
			sb.append("aws:").append(toStringAwsSigV4(cacheKey));
		}
		if(StringUtils.isNotEmpty(this.basicUsername)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("user:").append(this.basicUsername);
		}
		if(StringUtils.isNotEmpty(this.basicPassword) && (!cacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("password:").append(this.basicPassword);
		}
		if(StringUtils.isNotEmpty(this.bearerToken)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("token:").append(this.bearerToken);
		}
		
		if(StringUtils.isNotEmpty(this.usernamePasswordGrantUsername)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("usernamePasswordGrant_username:").append(this.usernamePasswordGrantUsername);
		}
		if(StringUtils.isNotEmpty(this.usernamePasswordGrantPassword) && (!cacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("usernamePasswordGrant_password:").append(this.usernamePasswordGrantPassword);
		}
		
		if(StringUtils.isNotEmpty(this.signedJwtIssuer) && (!cacheKey || signedJwtIssuerCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("iss:").append(this.signedJwtIssuer);
		}
		if(StringUtils.isNotEmpty(this.signedJwtClientId) && (!cacheKey || signedJwtClientIdCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("clientId:").append(this.signedJwtClientId);
		}
		if(StringUtils.isNotEmpty(this.signedJwtSubject) && (!cacheKey || signedJwtSubjectCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("sub:").append(this.signedJwtSubject);
		}
		if(StringUtils.isNotEmpty(this.signedJwtAudience) && (!cacheKey || signedJwtAudienceCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("aud:").append(this.signedJwtAudience);
		}
		if(StringUtils.isNotEmpty(this.signedJwtJti) && (!cacheKey || signedJwtJtiCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("jti:").append(this.signedJwtJti);
		}
		if(StringUtils.isNotEmpty(this.signedJwtPurposeId) && (!cacheKey || signedJwtPurposeIdCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("purposeId:").append(this.signedJwtPurposeId);
		}
		if(StringUtils.isNotEmpty(this.signedJwtSessionInfo) && (!cacheKey || signedJwtSessionInfoCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("sInfo:").append(this.signedJwtSessionInfo);
		}
		if(StringUtils.isNotEmpty(this.signedJwtClaims) && (!cacheKey || signedJwtClaimsCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("claims:").append(this.signedJwtClaims);
		}
		if(StringUtils.isNotEmpty(this.signedJwtAuditDigest) && (!cacheKey || signedJwtAuditDigestCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("auditDigest:").append(this.signedJwtAuditDigest);
		}
		if(StringUtils.isNotEmpty(this.signedJwtAuditDigestAlgo) && (!cacheKey || signedJwtAuditDigestCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("auditDigestAlgo:").append(this.signedJwtAuditDigestAlgo);
		}
		
		if(StringUtils.isNotEmpty(this.signedJwtCustomId) && (!cacheKey || signedJwtCustomIdCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("kid:").append(this.signedJwtCustomId);
		}
		if(StringUtils.isNotEmpty(this.signedJwtX509Url) && (!cacheKey || signedJwtX509UrlCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("x5u:").append(this.signedJwtX509Url);
		}
		
		if(StringUtils.isNotEmpty(this.scope) && (!cacheKey || scopeCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("scope:").append(this.scope);
		}
		if(StringUtils.isNotEmpty(this.audience) && (!cacheKey || audienceCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("formAudience:").append(this.audience);
		}
		if(StringUtils.isNotEmpty(this.formClientId) && (!cacheKey || formClientIdCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("formClientId:").append(this.formClientId);
		}
		if(StringUtils.isNotEmpty(this.formResource) && (!cacheKey || formResourceCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("formResource:").append(this.formResource);
		}
		// nella chiave della cache i singoli parametri possono essere esclusi per nome tramite black list
		String parametersValue = cacheKey ? TokenUtilities.buildCacheKeyValue(this.parameters, parametersCacheKeyBlackList) : this.parameters;
		if(StringUtils.isNotEmpty(parametersValue) && (!cacheKey || parametersCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("parameters:").append(parametersValue);
		}

		if(this.httpMethod!=null && (!cacheKey || httpMethodCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("httpMethod:").append(this.httpMethod.name());
		}
		if(StringUtils.isNotEmpty(this.httpContentType) && (!cacheKey || httpContentTypeCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("httpContentType:").append(this.httpContentType);
		}
		// nella chiave della cache i singoli header possono essere esclusi per nome tramite black list
		String httpHeadersValue = cacheKey ? TokenUtilities.buildCacheKeyValue(this.httpHeaders, httpHeadersCacheKeyBlackList) : this.httpHeaders;
		if(StringUtils.isNotEmpty(httpHeadersValue) && (!cacheKey || httpHeadersCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("httpHeaders:").append(httpHeadersValue);
		}
		if(StringUtils.isNotEmpty(this.httpPayloadTemplateType) && (!cacheKey || httpPayloadTemplateTypeCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("httpPayloadTemplateType:").append(this.httpPayloadTemplateType);
		}
		if(StringUtils.isNotEmpty(this.httpPayload) && (!cacheKey || httpPayloadCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("httpPayload:").append(this.httpPayload);
		}
		
		if(this.idApplicativoRichiedente!=null && (!cacheKey || applicativoRichiedenteCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("applicativeRequester:").append(this.idApplicativoRichiedente.toFormatString());
		}
		if(this.keystoreDPoPApplicativoModI!=null && (!cacheKey || dpopKeystoreApplicativoCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("dpopKeystoreApplicativeRequester:").append(getDPoPKeystoreCacheKeyValue(this.keystoreDPoPApplicativoModI));
		}

		if(this.idFruizione!=null && (!cacheKey || fruizioneCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("outbound:").append(this.idFruizione.toFormatString());
		}
		if(this.keystoreDPoPFruizioneModI!=null && (!cacheKey || dpopKeystoreFruizioneCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("dpopKeystoreOutboundInterface:").append(getDPoPKeystoreCacheKeyValue(this.keystoreDPoPFruizioneModI));
		}
		appendKeystoreDinamici(sb, separator, cacheKey);

		return sb.toString();
	}
	
	/**
	 * I keystore della policy definiti con parti dinamiche concorrono alla chiave della cache tramite il path risolto:
	 * richieste che risolvono keystore diversi non condividono il token negoziato (con DPoP il token è legato alla chiave della prova).
	 */
	private void initKeystoreDinamici(PolicyNegoziazioneToken policyNegoziazioneToken, Map<String, Object> dynamicMap, PdDContext pddContext) throws DynamicException {
		String file = policyNegoziazioneToken.getJwtSignKeystoreFile();
		if(GestoreTokenNegoziazioneUtilities.isDynamicValue(file)) {
			this.signatureKeystore = DynamicUtils.convertDynamicPropertyValue("signatureKeystore.gwt", file, dynamicMap, pddContext);
		}
		String fileDPoP = policyNegoziazioneToken.isDpop() ? policyNegoziazioneToken.getDpopSignKeystoreFile() : null;
		if(GestoreTokenNegoziazioneUtilities.isDynamicValue(fileDPoP)) {
			this.dpopKeystore = DynamicUtils.convertDynamicPropertyValue("dpopKeystore.gwt", fileDPoP, dynamicMap, pddContext);
		}
	}
	/**
	 * Keystore dell'applicativo o della fruizione ModI definiti con parti dinamiche: vengono risolti per la richiesta corrente
	 * e il path risolto concorre alla chiave della cache come per i keystore della policy.
	 */
	private void resolveKeystoreModIDinamici(Map<String, Object> dynamicMap, PdDContext pddContext) throws TokenException {
		ModIKeystoreUtils.DynamicValueResolver resolver = (nome, valore) -> DynamicUtils.convertDynamicPropertyValue(nome+".gwt", valore, dynamicMap, pddContext);
		try {
			for (ModIKeystoreUtils keystore : new ModIKeystoreUtils[] {this.keystoreApplicativoModI, this.keystoreFruizioneModI}) {
				if(keystore!=null) {
					keystore.resolveDynamicValues(resolver);
					if(keystore.isSecurityMessageKeystoreDynamic() && this.signatureKeystore==null) {
						this.signatureKeystore = keystore.getSecurityMessageKeystorePath();
					}
				}
			}
			for (ModIKeystoreUtils keystore : new ModIKeystoreUtils[] {this.keystoreDPoPApplicativoModI, this.keystoreDPoPFruizioneModI}) {
				if(keystore!=null) {
					keystore.resolveDynamicValues(resolver);
					if(keystore.isSecurityMessageKeystoreDynamic() && this.dpopKeystore==null) {
						this.dpopKeystore = keystore.getSecurityMessageKeystorePath();
					}
				}
			}
		}catch(Exception e) {
			throw new TokenException(e.getMessage(),e);
		}
	}
	private void appendKeystoreDinamici(StringBuilder sb, String separator, boolean cacheKey) {
		if(this.signatureKeystore!=null && (!cacheKey || signatureKeystoreCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("signatureKeystore:").append(this.signatureKeystore);
		}
		if(this.dpopKeystore!=null && (!cacheKey || dpopKeystoreCacheKey)) {
			if(sb.length()>0) {
				sb.append(separator);
			}
			sb.append("dpopKeystore:").append(this.dpopKeystore);
		}
	}
	
	public Map<String, Object> getPdndAsyncClaims() {
		return this.pdndAsyncClaims;
	}
	public boolean isPdndAsyncNoCache() {
		return this.pdndAsyncNoCache;
	}
	
	private void initAwsSigV4(PolicyNegoziazioneToken policyNegoziazioneToken, Map<String, Object> dynamicMap, PdDContext pddContext) throws DynamicException {
		if(!policyNegoziazioneToken.isAwsSigV4Grant()) {
			return;
		}
		Properties pDefault = TokenUtilities.getDefaultProperties(policyNegoziazioneToken.getProperties());
		this.awsProperties = new Properties();
		for (String name : pDefault.stringPropertyNames()) {
			if(!name.startsWith(Costanti.POLICY_RETRIEVE_TOKEN_AWS_PREFIX)) {
				continue;
			}
			String value = pDefault.getProperty(name);
			if(Costanti.isPolicyRetrieveTokenAwsDynamicProperty(name) && StringUtils.isNotEmpty(value)) {
				value = DynamicUtils.convertDynamicPropertyValue(name+".gwt", value, dynamicMap, pddContext);
			}
			if(value!=null) {
				this.awsProperties.setProperty(name, value);
			}
		}
	}
	/** Proprietà 'AWS Signature V4' della policy con i valori dinamici risolti (null per gli altri tipi di negoziazione). */
	public Properties getAwsProperties() {
		return this.awsProperties;
	}
	/**
	 * Rappresentazione ordinata delle proprietà AWS risolte: i valori riservati compaiono solo come impronta SHA-256.
	 * Nella chiave della cache i campi dinamici sono inclusi secondo le proprietà
	 * 'org.openspcoop2.pdd.retrieveToken.cacheKey.aws.*' di govway.properties.
	 */
	private String toStringAwsSigV4(boolean cacheKey) {
		StringBuilder sb = new StringBuilder();
		for (String name : new TreeSet<>(this.awsProperties.stringPropertyNames())) {
			if(cacheKey && Boolean.FALSE.equals(awsCacheKey.get(name))) {
				continue;
			}
			String value = this.awsProperties.getProperty(name);
			if(Costanti.isPolicyRetrieveTokenAwsSecretProperty(name)) {
				value = digestAwsSigV4Secret(value);
			}
			sb.append(name.substring(Costanti.POLICY_RETRIEVE_TOKEN_AWS_PREFIX.length())).append('=').append(value).append(';');
		}
		return sb.toString();
	}
	
	private static String digestAwsSigV4Secret(String value) {
		try {
			return "sha256:"+DigestUtils.getDigestValue(value.getBytes(StandardCharsets.UTF_8), DigestType.SHA256.getAlgorithmName(), DigestEncoding.HEX);
		}catch(UtilsException e) {
			// il valore riservato non deve comparire: senza impronta la chiave distingue comunque per access key
			return "sha256:undefined";
		}
	}
	
	public String getEndpoint() {
		return this.endpoint;
	}

	public String getBasicUsername() {
		return this.basicUsername;
	}
	public String getBasicPassword() {
		return this.basicPassword;
	}
	
	public String getBearerToken() {
		return this.bearerToken;
	}
	
	public String getUsernamePasswordGrantUsername() {
		return this.usernamePasswordGrantUsername;
	}
	public String getUsernamePasswordGrantPassword() {
		return this.usernamePasswordGrantPassword;
	}
	
	public String getSignedJwtIssuer() {
		return this.signedJwtIssuer;
	}

	public String getSignedJwtClientId() {
		return this.signedJwtClientId;
	}

	public String getSignedJwtSubject() {
		return this.signedJwtSubject;
	}

	public String getSignedJwtAudience() {
		return this.signedJwtAudience;
	}

	public String getSignedJwtJti() {
		return this.signedJwtJti;
	}

	public String getSignedJwtPurposeId() {
		return this.signedJwtPurposeId;
	}

	public String getSignedJwtSessionInfo() {
		return this.signedJwtSessionInfo;
	}

	public String getSignedJwtClaims() {
		return this.signedJwtClaims;
	}
	
	public String getSignedJwtAuditDigest() {
		return this.signedJwtAuditDigest;
	}
	
	public String getSignedJwtAuditDigestAlgo() {
		return this.signedJwtAuditDigestAlgo;
	}
	
	public String getSignedJwtCustomId() {
		return this.signedJwtCustomId;
	}
	
	public String getSignedJwtX509Url() {
		return this.signedJwtX509Url;
	}
	
	public String getScope() {
		return this.scope;
	}
	
	public String getAudience() {
		return this.audience;
	}

	public String getFormClientId() {
		return this.formClientId;
	}
	
	public String getFormResource() {
		return this.formResource;
	}

	public String getParameters() {
		return this.parameters;
	}
	
	public HttpRequestMethod getHttpMethod() {
		return this.httpMethod;
	}
	public String getHttpContentType() {
		return this.httpContentType;
	}
	public String getHttpHeaders() {
		return this.httpHeaders;
	}
	public String getHttpPayloadTemplateType() {
		return this.httpPayloadTemplateType;
	}
	public String getHttpPayload() {
		return this.httpPayload;
	}
	
	public IDServizioApplicativo getIdApplicativoRichiedente() {
		return this.idApplicativoRichiedente;
	}
	public ServizioApplicativo getApplicativoRichiedente() {
		return this.applicativoRichiedente;
	}
	public String getKidApplicativoModI() {
		return this.kidApplicativoModI;
	}
	public String getTipoKeystoreApplicativoModI() {
		return this.keystoreApplicativoModI.getSecurityMessageKeystoreType();
	}
	public boolean isByokPolicyDefinedApplicativoModI() {
		return BYOKProvider.isPolicyDefined(this.keystoreApplicativoModI.getSecurityMessageKeystoreByokPolicy());
	}
	public KeyPairStore getKeyPairStoreApplicativoModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{
		
		String keystoreFile = this.keystoreApplicativoModI.getSecurityMessageKeystorePath();
		if(keystoreFile==null) {
			throw new TokenException("JWT Signature private key file undefined");
		}
		String keystoreFilePublicKey = this.keystoreApplicativoModI.getSecurityMessageKeystorePathPublicKey();
		if(keystoreFilePublicKey==null) {
			throw new TokenException("JWT Signature public key file undefined");
		}

		// Correggo l'algoritmo rispetto al signature algo
		String keyPairAlgorithm = null;
		String signAlgo = null;
		if(this.policyNegoziazioneToken.isJwtSignKeystoreApplicativoModI()) {
			signAlgo = this.policyNegoziazioneToken.getJwtSignAlgorithm();
		}
		else if(this.policyNegoziazioneToken.isDpopSignKeystoreApplicativoModI()) {
			signAlgo = this.policyNegoziazioneToken.getDpopSignAlgorithm();
		}
		if(signAlgo!=null) {
			keyPairAlgorithm = SignatureAlgorithmUtilities.covertToKeyPairAlgorithm(signAlgo);
		}
		if(keyPairAlgorithm==null) {
			keyPairAlgorithm = this.keystoreApplicativoModI.getSecurityMessageKeystoreKeyAlgorithm();
		}
		if(keyPairAlgorithm==null) {
			throw new TokenException("JWT Signature key pair algorithm undefined");
		}
		
		String keyPassword = this.keystoreApplicativoModI.getSecurityMessageKeyPassword();
		
		String keystoreByokPolicy = this.keystoreApplicativoModI.getSecurityMessageKeystoreByokPolicy();
		BYOKRequestParams byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
		
		return GestoreKeystoreCache.getKeyPairStore(this.getRequestInfo(), keystoreFile, keystoreFilePublicKey, keyPassword, keyPairAlgorithm, byokParams);
	}
	public JWKSetStore getJWKSetStoreApplicativoModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{
		
		String keystoreFile = this.keystoreApplicativoModI.getSecurityMessageKeystorePath();
		if(keystoreFile==null) {
			throw new TokenException("JWT Signature keystore file undefined");
		}
		
		String keystoreByokPolicy = this.keystoreApplicativoModI.getSecurityMessageKeystoreByokPolicy();
		BYOKRequestParams byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
		
		return GestoreKeystoreCache.getJwkSetStore(this.getRequestInfo(), keystoreFile, byokParams);
	}
	public org.openspcoop2.utils.certificate.KeyStore getKeystoreApplicativoModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{
		if(this.keystoreApplicativoModI.getSecurityMessageKeystorePath()!=null || this.keystoreApplicativoModI.isSecurityMessageKeystoreHSM()) {
			
			String keystoreByokPolicy = this.keystoreApplicativoModI.getSecurityMessageKeystoreByokPolicy();
			BYOKRequestParams byokParams = null;
			if(this.keystoreApplicativoModI.getSecurityMessageKeystorePath()!=null) {
				byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
			}
			
			MerlinKeystore merlinKs = GestoreKeystoreCache.getMerlinKeystore(this.getRequestInfo(), this.keystoreApplicativoModI.getSecurityMessageKeystorePath(), this.keystoreApplicativoModI.getSecurityMessageKeystoreType(), 
					this.keystoreApplicativoModI.getSecurityMessageKeystorePassword(), byokParams);
			if(merlinKs==null) {
				throw new TokenException("Accesso al keystore '"+this.keystoreApplicativoModI.getSecurityMessageKeystorePath()+"' non riuscito");
			}
			return merlinKs.getKeyStore();
		}
		else {
			MerlinKeystore merlinKs = GestoreKeystoreCache.getMerlinKeystore(this.getRequestInfo(), this.keystoreApplicativoModI.getSecurityMessageKeystoreArchive(), this.keystoreApplicativoModI.getSecurityMessageKeystoreType(), 
					this.keystoreApplicativoModI.getSecurityMessageKeystorePassword());
			if(merlinKs==null) {
				throw new TokenException("Accesso al keystore non riuscito");
			}
			return merlinKs.getKeyStore();
		}
	}
	public String getKeyAliasApplicativoModI() {
		return this.keystoreApplicativoModI.getSecurityMessageKeyAlias();
	}
	public String getKeyPasswordApplicativoModI() {
		return this.keystoreApplicativoModI.getSecurityMessageKeyPassword();
	}

	public boolean hasKeystoreDPoPApplicativoModI() {
		return this.keystoreDPoPApplicativoModI != null;
	}
	public String getTipoKeystoreDPoPApplicativoModI() {
		return this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreType();
	}
	public boolean isByokPolicyDefinedDPoPApplicativoModI() {
		return BYOKProvider.isPolicyDefined(this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreByokPolicy());
	}
	public KeyPairStore getKeyPairStoreDPoPApplicativoModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{

		String keystoreFile = this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePath();
		if(keystoreFile==null) {
			throw new TokenException("DPoP Signature private key file undefined");
		}
		String keystoreFilePublicKey = this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePathPublicKey();
		if(keystoreFilePublicKey==null) {
			throw new TokenException("DPoP Signature public key file undefined");
		}
		
		// Correggo l'algoritmo rispetto al signature algo
		String keyPairAlgorithm = null;
		String signAlgo = null;
		if(this.policyNegoziazioneToken.isDpopSignKeystoreApplicativoModI()) {
			signAlgo = this.policyNegoziazioneToken.getDpopSignAlgorithm();
		}
		if(signAlgo!=null) {
			keyPairAlgorithm = SignatureAlgorithmUtilities.covertToKeyPairAlgorithm(signAlgo);
		}
		if(keyPairAlgorithm==null) {
			keyPairAlgorithm = this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreKeyAlgorithm();
		}
		if(keyPairAlgorithm==null) {
			throw new TokenException("DPoP Signature key pair algorithm undefined");
		}

		String keyPassword = this.keystoreDPoPApplicativoModI.getSecurityMessageKeyPassword();

		String keystoreByokPolicy = this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreByokPolicy();
		BYOKRequestParams byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);

		return GestoreKeystoreCache.getKeyPairStore(this.getRequestInfo(), keystoreFile, keystoreFilePublicKey, keyPassword, keyPairAlgorithm, byokParams);
	}
	public JWKSetStore getJWKSetStoreDPoPApplicativoModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{

		String keystoreFile = this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePath();
		if(keystoreFile==null) {
			throw new TokenException("DPoP Signature keystore file undefined");
		}

		String keystoreByokPolicy = this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreByokPolicy();
		BYOKRequestParams byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);

		return GestoreKeystoreCache.getJwkSetStore(this.getRequestInfo(), keystoreFile, byokParams);
	}
	public org.openspcoop2.utils.certificate.KeyStore getKeystoreDPoPApplicativoModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{
		if(this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePath()!=null || this.keystoreDPoPApplicativoModI.isSecurityMessageKeystoreHSM()) {

			String keystoreByokPolicy = this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreByokPolicy();
			BYOKRequestParams byokParams = null;
			if(this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePath()!=null) {
				byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
			}

			MerlinKeystore merlinKs = GestoreKeystoreCache.getMerlinKeystore(this.getRequestInfo(), this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePath(), this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreType(),
					this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePassword(), byokParams);
			if(merlinKs==null) {
				throw new TokenException("Accesso al keystore DPoP '"+this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePath()+"' non riuscito");
			}
			return merlinKs.getKeyStore();
		}
		else {
			MerlinKeystore merlinKs = GestoreKeystoreCache.getMerlinKeystore(this.getRequestInfo(), this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreArchive(), this.keystoreDPoPApplicativoModI.getSecurityMessageKeystoreType(),
					this.keystoreDPoPApplicativoModI.getSecurityMessageKeystorePassword());
			if(merlinKs==null) {
				throw new TokenException("Accesso al keystore DPoP non riuscito");
			}
			return merlinKs.getKeyStore();
		}
	}
	public String getKeyAliasDPoPApplicativoModI() {
		return this.keystoreDPoPApplicativoModI.getSecurityMessageKeyAlias();
	}
	public String getKeyPasswordDPoPApplicativoModI() {
		return this.keystoreDPoPApplicativoModI.getSecurityMessageKeyPassword();
	}

	public IDFruizione getIdFruizione() {
		return this.idFruizione;
	}
	public String getKidFruizioneModI() {
		return this.kidFruizioneModI;
	}
	public String getTipoKeystoreFruizioneModI() {
		return this.keystoreFruizioneModI.getSecurityMessageKeystoreType();
	}
	public boolean isByokPolicyDefinedFruizioneModI() {
		return BYOKProvider.isPolicyDefined(this.keystoreFruizioneModI.getSecurityMessageKeystoreByokPolicy());
	}
	public KeyPairStore getKeyPairStoreFruizioneModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{
		
		String keystoreFile = this.keystoreFruizioneModI.getSecurityMessageKeystorePath();
		if(keystoreFile==null) {
			throw new TokenException("JWT Signature private key file undefined");
		}
		String keystoreFilePublicKey = this.keystoreFruizioneModI.getSecurityMessageKeystorePathPublicKey();
		if(keystoreFilePublicKey==null) {
			throw new TokenException("JWT Signature public key file undefined");
		}
		
		// Correggo l'algoritmo rispetto al signature algo
		String keyPairAlgorithm = null;
		String signAlgo = null;
		if(this.policyNegoziazioneToken.isJwtSignKeystoreFruizioneModI()) {
			signAlgo = this.policyNegoziazioneToken.getJwtSignAlgorithm();
		}
		else if(this.policyNegoziazioneToken.isDpopSignKeystoreFruizioneModI()) {
			signAlgo = this.policyNegoziazioneToken.getDpopSignAlgorithm();
		}
		if(signAlgo!=null) {
			keyPairAlgorithm = SignatureAlgorithmUtilities.covertToKeyPairAlgorithm(signAlgo);
		}
		if(keyPairAlgorithm==null) {
			keyPairAlgorithm = this.keystoreFruizioneModI.getSecurityMessageKeystoreKeyAlgorithm();
		}
		if(keyPairAlgorithm==null) {
			throw new TokenException("JWT Signature key pair algorithm undefined");
		}
		
		String keyPassword = this.keystoreFruizioneModI.getSecurityMessageKeyPassword();
		
		String keystoreByokPolicy = this.keystoreFruizioneModI.getSecurityMessageKeystoreByokPolicy();
		BYOKRequestParams byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
		
		return GestoreKeystoreCache.getKeyPairStore(this.getRequestInfo(), keystoreFile, keystoreFilePublicKey, keyPassword, keyPairAlgorithm, byokParams);
	}
	public JWKSetStore getJWKSetStoreFruizioneModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{
		
		String keystoreFile = this.keystoreFruizioneModI.getSecurityMessageKeystorePath();
		if(keystoreFile==null) {
			throw new TokenException("JWT Signature keystore file undefined");
		}
		
		String keystoreByokPolicy = this.keystoreFruizioneModI.getSecurityMessageKeystoreByokPolicy();
		BYOKRequestParams byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
		
		return GestoreKeystoreCache.getJwkSetStore(this.getRequestInfo(), keystoreFile, byokParams);
	}
	public org.openspcoop2.utils.certificate.KeyStore getKeystoreFruizioneModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{
		if(this.keystoreFruizioneModI.getSecurityMessageKeystorePath()!=null || this.keystoreFruizioneModI.isSecurityMessageKeystoreHSM()) {
			
			String keystoreByokPolicy = this.keystoreFruizioneModI.getSecurityMessageKeystoreByokPolicy();
			BYOKRequestParams byokParams = null;
			if(this.keystoreFruizioneModI.getSecurityMessageKeystorePath()!=null) {
				byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
			}
			
			MerlinKeystore merlinKs = GestoreKeystoreCache.getMerlinKeystore(this.getRequestInfo(), this.keystoreFruizioneModI.getSecurityMessageKeystorePath(), this.keystoreFruizioneModI.getSecurityMessageKeystoreType(), 
					this.keystoreFruizioneModI.getSecurityMessageKeystorePassword(), byokParams);
			if(merlinKs==null) {
				throw new TokenException("Accesso al keystore '"+this.keystoreFruizioneModI.getSecurityMessageKeystorePath()+"' non riuscito");
			}
			return merlinKs.getKeyStore();
		}
		else {
			MerlinKeystore merlinKs = GestoreKeystoreCache.getMerlinKeystore(this.getRequestInfo(), this.keystoreFruizioneModI.getSecurityMessageKeystoreArchive(), this.keystoreFruizioneModI.getSecurityMessageKeystoreType(), 
					this.keystoreFruizioneModI.getSecurityMessageKeystorePassword());
			if(merlinKs==null) {
				throw new TokenException("Accesso al keystore non riuscito");
			}
			return merlinKs.getKeyStore();
		}
	}
	public String getKeyAliasFruizioneModI() {
		return this.keystoreFruizioneModI.getSecurityMessageKeyAlias();
	}
	public String getKeyPasswordFruizioneModI() {
		return this.keystoreFruizioneModI.getSecurityMessageKeyPassword();
	}

	public boolean hasKeystoreDPoPFruizioneModI() {
		return this.keystoreDPoPFruizioneModI != null;
	}
	public String getTipoKeystoreDPoPFruizioneModI() {
		return this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreType();
	}
	public boolean isByokPolicyDefinedDPoPFruizioneModI() {
		return BYOKProvider.isPolicyDefined(this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreByokPolicy());
	}
	public KeyPairStore getKeyPairStoreDPoPFruizioneModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{

		String keystoreFile = this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePath();
		if(keystoreFile==null) {
			throw new TokenException("DPoP Signature private key file undefined");
		}
		String keystoreFilePublicKey = this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePathPublicKey();
		if(keystoreFilePublicKey==null) {
			throw new TokenException("DPoP Signature public key file undefined");
		}
		
		// Correggo l'algoritmo rispetto al signature algo
		String keyPairAlgorithm = null;
		String signAlgo = null;
		if(this.policyNegoziazioneToken.isJwtSignKeystoreFruizioneModI()) {
			signAlgo = this.policyNegoziazioneToken.getJwtSignAlgorithm();
		}
		else if(this.policyNegoziazioneToken.isDpopSignKeystoreFruizioneModI()) {
			signAlgo = this.policyNegoziazioneToken.getDpopSignAlgorithm();
		}
		if(signAlgo!=null) {
			keyPairAlgorithm = SignatureAlgorithmUtilities.covertToKeyPairAlgorithm(signAlgo);
		}
		if(keyPairAlgorithm==null) {
			keyPairAlgorithm = this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreKeyAlgorithm();
		}
		if(keyPairAlgorithm==null) {
			throw new TokenException("DPoP Signature key pair algorithm undefined");
		}

		String keyPassword = this.keystoreDPoPFruizioneModI.getSecurityMessageKeyPassword();

		String keystoreByokPolicy = this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreByokPolicy();
		BYOKRequestParams byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);

		return GestoreKeystoreCache.getKeyPairStore(this.getRequestInfo(), keystoreFile, keystoreFilePublicKey, keyPassword, keyPairAlgorithm, byokParams);
	}
	public JWKSetStore getJWKSetStoreDPoPFruizioneModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{

		String keystoreFile = this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePath();
		if(keystoreFile==null) {
			throw new TokenException("DPoP Signature keystore file undefined");
		}

		String keystoreByokPolicy = this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreByokPolicy();
		BYOKRequestParams byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);

		return GestoreKeystoreCache.getJwkSetStore(this.getRequestInfo(), keystoreFile, byokParams);
	}
	public org.openspcoop2.utils.certificate.KeyStore getKeystoreDPoPFruizioneModI(Map<String,Object> dynamicMap) throws TokenException, SecurityException{
		if(this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePath()!=null || this.keystoreDPoPFruizioneModI.isSecurityMessageKeystoreHSM()) {

			String keystoreByokPolicy = this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreByokPolicy();
			BYOKRequestParams byokParams = null;
			if(this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePath()!=null) {
				byokParams = getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
			}

			MerlinKeystore merlinKs = GestoreKeystoreCache.getMerlinKeystore(this.getRequestInfo(), this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePath(), this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreType(),
					this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePassword(), byokParams);
			if(merlinKs==null) {
				throw new TokenException("Accesso al keystore DPoP '"+this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePath()+"' non riuscito");
			}
			return merlinKs.getKeyStore();
		}
		else {
			MerlinKeystore merlinKs = GestoreKeystoreCache.getMerlinKeystore(this.getRequestInfo(), this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreArchive(), this.keystoreDPoPFruizioneModI.getSecurityMessageKeystoreType(),
					this.keystoreDPoPFruizioneModI.getSecurityMessageKeystorePassword());
			if(merlinKs==null) {
				throw new TokenException("Accesso al keystore DPoP non riuscito");
			}
			return merlinKs.getKeyStore();
		}
	}
	public String getKeyAliasDPoPFruizioneModI() {
		return this.keystoreDPoPFruizioneModI.getSecurityMessageKeyAlias();
	}
	public String getKeyPasswordDPoPFruizioneModI() {
		return this.keystoreDPoPFruizioneModI.getSecurityMessageKeyPassword();
	}


	private static String getDPoPKeystoreCacheKeyValue(ModIKeystoreUtils keystoreUtils) {
		if(keystoreUtils.getSecurityMessageKeystorePath()!=null) {
			return keystoreUtils.getSecurityMessageKeystorePath();
		}
		else if(keystoreUtils.getSecurityMessageKeystoreArchive()!=null) {
			try {
				return "archive-sha256:" + DigestUtils.getDigestValue(keystoreUtils.getSecurityMessageKeystoreArchive(), DigestType.SHA256.getAlgorithmName(), DigestEncoding.HEX);
			} catch(Exception e) {
				return "archive-length:" + keystoreUtils.getSecurityMessageKeystoreArchive().length;
			}
		}
		return "unknown";
	}

	private BYOKRequestParams getBYOKRequestParams(String keystoreByokPolicy, Map<String,Object> dynamicMap) throws SecurityException {
		return BYOKUnwrapPolicyUtilities.getBYOKRequestParams(keystoreByokPolicy, dynamicMap);
	}
}
