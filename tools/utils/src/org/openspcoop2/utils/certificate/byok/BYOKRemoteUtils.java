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
package org.openspcoop2.utils.certificate.byok;

import org.apache.commons.lang3.StringUtils;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.io.Base64Utilities;
import org.openspcoop2.utils.io.HexBinaryUtilities;
import org.openspcoop2.utils.json.JSONUtils;
import org.openspcoop2.utils.json.JsonPathExpressionEngine;
import org.openspcoop2.utils.security.auth.HttpAuthenticationUtils;
import org.openspcoop2.utils.security.aws.AWSRetryPolicy;
import org.openspcoop2.utils.security.aws.AWSSecretMasker;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpResponse;
import org.openspcoop2.utils.transport.http.HttpUtilities;
import org.slf4j.Logger;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * BYOKRemoteUtils
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKRemoteUtils {
	
	private BYOKRemoteUtils() {}

	/** Header della risposta AWS con l'identificativo della richiesta (utile per ritrovarla in CloudTrail). */
	public static final String AWS_HEADER_REQUEST_ID = "x-amzn-RequestId";

	private static final int MAX_ERROR_BODY_LENGTH = 4096;

	/**
	 * Invia la richiesta remota del BYOK. Se è configurata un'autenticazione ('http.auth', es. AWS Signature V4)
	 * gli header vengono calcolati qui, al momento dell'invio: una firma è valida solo per pochi minuti e un token
	 * può ruotare, e questi header non devono entrare nella chiave di cache dell'istanza.
	 */
	public static HttpResponse invoke(BYOKInstance instance) throws UtilsException {
		return invoke(instance, null);
	}

	/**
	 * Come {@link #invoke(BYOKInstance)}; se abilitato ('http.retry', default false) un errore transitorio
	 * (limitazione del traffico, errore interno del servizio, firma non riconosciuta, errore di comunicazione) provoca
	 * un singolo nuovo tentativo, preceduto da una breve attesa e con gli header di autenticazione ricalcolati
	 * (nuova firma). Vedi {@link AWSRetryPolicy} per gli errori ripetuti.
	 *
	 * @param log logger su cui segnalare il nuovo tentativo (può essere null)
	 */
	public static HttpResponse invoke(BYOKInstance instance, Logger log) throws UtilsException {
		if(instance==null || instance.getHttpRequest()==null) {
			throw new UtilsException("BYOK remote request undefined");
		}
		BYOKRemoteConfig remote = instance.getConfig()==null ? null : instance.getConfig().getRemoteConfig();
		boolean retry = remote!=null && remote.isHttpRetry();
		HttpResponse response = null;
		AWSRetryPolicy.Reason reason = null;
		try {
			response = send(instance);
			reason = retry ? AWSRetryPolicy.getRetryReason(response.getResultHTTPOperation(), response.getContent()) : null;
		}catch(UtilsException e) {
			reason = retry ? AWSRetryPolicy.getRetryReason(e) : null;
			if(reason==null) {
				throw e;
			}
		}
		// un motivo per ripetere c'è solo con il nuovo tentativo abilitato, quindi con la configurazione remota presente
		if(reason==null || remote==null) {
			return response;
		}
		if(!waitBeforeRetry(instance.getConfig().getLabel(), remote, reason, response, log)) {
			if(response!=null) {
				return response;
			}
			throw new UtilsException("BYOK remote request interrupted before retry");
		}
		return send(instance);
	}
	/** Segnala il nuovo tentativo e attende; false se il thread è stato interrotto. */
	private static boolean waitBeforeRetry(String label, BYOKRemoteConfig remote, AWSRetryPolicy.Reason reason, HttpResponse response, Logger log) {
		long wait = AWSRetryPolicy.getWaitMillis(reason, remote.getHttpRetryWaitMs(), remote.getHttpRetryThrottlingWaitMs());
		if(log!=null) {
			String detail = response==null ? "communication error" : "returnCode:"+response.getResultHTTPOperation()+" "+getErrorDetail(response);
			log.warn("BYOK '{}': transient error ({}: {}), retry in {} ms", label, reason, detail, wait);
		}
		return AWSRetryPolicy.sleep(wait);
	}
	private static HttpResponse send(BYOKInstance instance) throws UtilsException {
		HttpRequest request = instance.getHttpRequest();
		if(instance.getAuthenticator()!=null) {
			// a ogni invio: data e firma nuove anche nel secondo tentativo
			HttpAuthenticationUtils.apply(instance.getAuthenticator(), request);
		}
		return HttpUtilities.httpInvoke(request);
	}

	/**
	 * Dettaglio leggibile di una risposta d'errore, da aggiungere ai messaggi diagnostici: per i servizi AWS
	 * il tipo d'errore ({@code __type}, es. {@code AccessDeniedException}), il messaggio e l'identificativo della
	 * richiesta. Restituisce una stringa vuota se la risposta non contiene informazioni utili.
	 */
	public static String getErrorDetail(HttpResponse response) {
		if(response==null) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		appendJsonError(sb, response.getContent());
		String requestId = response.getHeaderFirstValue(AWS_HEADER_REQUEST_ID);
		if(requestId!=null && StringUtils.isNotEmpty(requestId)) {
			sb.append(sb.isEmpty() ? "" : " ").append("(requestId: ").append(requestId).append(")");
		}
		return sb.toString();
	}
	private static void appendJsonError(StringBuilder sb, byte[] content) {
		if(content==null || content.length==0 || content.length>MAX_ERROR_BODY_LENGTH) {
			return;
		}
		try {
			JSONUtils jsonUtils = JSONUtils.getInstance();
			if(!jsonUtils.isJson(content)) {
				return;
			}
			JsonNode node = jsonUtils.getAsNode(content);
			String type = text(node, "__type");
			String message = text(node, "message");
			if(message==null) {
				message = text(node, "Message");
			}
			if(type!=null) {
				// AWS può restituire il tipo qualificato (es. 'com.amazonaws.kms#AccessDeniedException')
				sb.append(type.substring(type.lastIndexOf('#') + 1));
			}
			if(message!=null) {
				// gli errori di firma (InvalidSignatureException) riportano la canonical request con il session token
				sb.append(sb.isEmpty() ? "" : ": ").append(AWSSecretMasker.maskTextSecrets(message));
			}
		}catch(Exception e) {
			// corpo non interpretabile: nessun dettaglio
		}
	}
	private static String text(JsonNode node, String field) {
		JsonNode n = node==null ? null : node.get(field);
		return (n==null || n.isNull()) ? null : n.asText();
	}

	public static byte[] normalizeResponse(BYOKInstance instance, byte [] content, Logger log) throws UtilsException {
		if(content!=null && content.length>0) {
			if(instance.getConfig().getRemoteConfig().isHttpResponseBase64Encoded()) {
				content = Base64Utilities.decode(content);
			}
			else if(instance.getConfig().getRemoteConfig().isHttpResponseHexEncoded()) {
				content = HexBinaryUtilities.decode(new String(content).toCharArray());
			}
			
			return normalizeResponseByJsonPath(instance, content, log);
		}
		return content;
	}
	private static byte[] normalizeResponseByJsonPath(BYOKInstance instance, byte [] content, Logger log) throws UtilsException {
		String pattern = instance.getConfig().getRemoteConfig().getHttpResponseJsonPath();
		if(pattern!=null && StringUtils.isNotEmpty(pattern)) {
			JSONUtils jsonUtils = JSONUtils.getInstance();
			if(jsonUtils.isJson(content)) {
				String elementJson = new String(content); 
				try {
					String valoreEstratto = JsonPathExpressionEngine.extractAndConvertResultAsString(elementJson, pattern, log);
					if(valoreEstratto==null || StringUtils.isEmpty(valoreEstratto)) {
						throw new UtilsException("Read failure with pattern '"+pattern+"'");
					}
					content = valoreEstratto.getBytes();
					if(instance.getConfig().getRemoteConfig().isHttpResponseJsonPathBase64Encoded()) {
						content = Base64Utilities.decode(content);
					}
					else if(instance.getConfig().getRemoteConfig().isHttpResponseJsonPathHexEncoded()) {
						content = HexBinaryUtilities.decode(new String(content).toCharArray());
					}
				}catch(Exception e) {
					throw new UtilsException(e.getMessage(),e);
				}
			}
		}
		return content;
	}
	
}
