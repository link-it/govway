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
package org.openspcoop2.testsuite.zap;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.openspcoop2.utils.Utilities;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import org.zaproxy.clientapi.core.ApiResponse;
import org.zaproxy.clientapi.core.ApiResponseElement;
import org.zaproxy.clientapi.core.ApiResponseList;
import org.zaproxy.clientapi.core.ApiResponseSet;
import org.zaproxy.clientapi.core.ClientApi;
import org.zaproxy.clientapi.core.ClientApiException;

/**
 * Scansione attiva delle API, eseguita sulle richieste generate dall'import del contratto (OpenAPI o WSDL).
 * Le richieste usano i valori di esempio prodotti da ZAP: la scansione verifica soprattutto la validazione
 * dei contratti e la gestione degli errori di GovWay.
 * Si abilita con la proprietà di sistema 'zaproxy.api.active=true'; la durata massima (minuti) è indicata
 * da 'zaproxy.api.active.maxDurationMinutes'.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ApiActiveScan {
	
	private ApiActiveScan() {}

	private static final String PROP_ENABLED = "zaproxy.api.active";
	private static final String PROP_MAX_DURATION = "zaproxy.api.active.maxDurationMinutes";
	private static final int DEFAULT_MAX_DURATION_MINUTES = 20;

	/* Policy della scansione attiva delle API: la policy di default senza le regole che richiedono un browser.
	   - 40026 (Cross Site Scripting DOM Based): apre ogni URL in Firefox headless, ma le API restituiscono JSON,
	     problem+json o XML che il browser non esegue; occupava fino a 12 dei 20 minuti (api-monitor su Jenkins).
	     Le XSS riflesse e persistenti restano verificate dalle regole 40012, 40014, 40016 e 40017. */
	private static final String SCAN_POLICY = "govway-api";
	private static final String SCAN_POLICY_DISABLED_RULES = "40026";

	public static boolean isEnabled() {
		return "true".equalsIgnoreCase(readProperty(PROP_ENABLED));
	}
	
	private static String readProperty(String name) {
		String v = System.getProperty(name);
		if(v==null || v.trim().isEmpty() || v.startsWith("${")) {
			return null;
		}
		return v.trim();
	}
	
	public static void scan(ClientApi api, String targetUrl, String contextId) throws ClientApiException {
		scan(api, targetUrl, contextId, null);
	}
	public static void scan(ClientApi api, String targetUrl, String contextId, String openapiPath) throws ClientApiException {

		// Le risposte delle richieste importate devono essere state analizzate dallo scanner passivo
		ConsoleUtils.waitPassiveScanInProgress(api);
		
		if(!isEnabled()) {
			LoggerManager.info("Scansione attiva delle API non abilitata ('"+PROP_ENABLED+"')");
			return;
		}
		
		int maxDuration = ConsoleUtils.readIntProperty(PROP_MAX_DURATION, DEFAULT_MAX_DURATION_MINUTES);
		api.ascan.setOptionMaxScanDurationInMins(maxDuration);

		initScanPolicy(api);

		String baseUrl = targetUrl.endsWith("/") ? targetUrl : targetUrl+"/";
		removeExcludedParams(api, baseUrl); // eventuali residui di un'esecuzione interrotta (ZAP salva le opzioni nella propria home)
		try {
			addExcludedParams(api, baseUrl, openapiPath);
			waitActiveScan(api, targetUrl, contextId, maxDuration);
		}finally {
			removeExcludedParams(api, baseUrl);
		}
	}

	private static void waitActiveScan(ClientApi api, String targetUrl, String contextId, int maxDuration) throws ClientApiException {
		LoggerManager.info("Active (max "+maxDuration+" minuti, policy '"+SCAN_POLICY+"') su '"+targetUrl+"' ...");
		ApiResponse resp = api.ascan.scan(targetUrl, ConsoleParams.RECURSE_ENABLED, ConsoleParams.INSCOPE_ONLY_ENABLED, SCAN_POLICY, null, null, Integer.valueOf(contextId));
		String scanId = ConsoleUtils.getScanId(resp);

		// ZAP ferma da solo la scansione allo scadere della durata massima; il margine copre la chiusura delle regole in corso
		long timeout = (maxDuration + 2) * 60000l;
		long start = System.currentTimeMillis();
		int lastProgress = -1;
		int lastProgressBeforeEnd = 0;
		while(true) {
			Utilities.sleep(5000);
			int progress = Integer.parseInt(((ApiResponseElement) api.ascan.status(scanId)).getValue());
			if(progress!=lastProgress) {
				LoggerManager.info("Active scan progress (id:"+scanId+") : " + progress + "%");
				lastProgress = progress;
			}
			if(progress>=100) {
				// Allo scadere della durata massima ZAP ferma la scansione e ne riporta lo stato al 100%: lo si distingue dalla durata
				if((System.currentTimeMillis() - start) >= (maxDuration * 60000l) - 10000l) {
					LoggerManager.info("Active scan (id:"+scanId+") fermata da ZAP per la durata massima ("+maxDuration+" minuti): scansione incompleta, ultimo avanzamento "+lastProgressBeforeEnd+"%");
				}
				break;
			}
			lastProgressBeforeEnd = progress;
			if((System.currentTimeMillis() - start) > timeout) {
				api.ascan.stop(scanId);
				LoggerManager.info("Active scan (id:"+scanId+") fermata per timeout ("+(timeout/60000l)+" minuti) al "+progress+"%");
				break;
			}
		}
		
		ConsoleUtils.waitPassiveScanInProgress(api);
		LoggerManager.info("Active complete ("+((System.currentTimeMillis() - start)/1000l)+"s)");
	}

	/* Parametri query ripetuti su quasi tutte le operazioni (es. 'profilo' e 'soggetto'): ZAP li attaccava con tutti i
	   payload su ogni operazione (api-config: 476 dei 1.492 parametri del contratto). Restano attaccati in ogni categoria
	   del contratto, cioè per ogni tag OpenAPI (a ogni tag corrisponde una classe di servizio della API REST), sui primi
	   N path del tag (i più corti: di norma elenco/creazione e lettura/eliminazione) e sono esclusi sugli altri path.
	   I campi dei body non sono interessati (esclusione limitata alla query). */
	private static final String PROP_REPEATED_PARAMS = "zaproxy.api.active.repeatedParams";
	private static final String PROP_REPEATED_PARAMS_PATHS_PER_TAG = "zaproxy.api.active.repeatedParams.pathsPerTag";
	private static final int DEFAULT_REPEATED_PARAMS_PATHS_PER_TAG = 2;
	private static final String EXCLUDED_PARAM_TYPE_QUERY = "1";
	private static final List<String> HTTP_METHODS = List.of("get", "post", "put", "delete", "patch");

	private static void addExcludedParams(ClientApi api, String baseUrl, String openapiPath) throws ClientApiException {
		String params = readProperty(PROP_REPEATED_PARAMS);
		if(params==null || openapiPath==null) {
			return;
		}
		List<String> paramNames = Arrays.asList(params.split("\\s*,\\s*"));
		String paramRegex = String.join("|", paramNames);
		int pathsPerTag = ConsoleUtils.readIntProperty(PROP_REPEATED_PARAMS_PATHS_PER_TAG, DEFAULT_REPEATED_PARAMS_PATHS_PER_TAG);

		Map<String, List<String>> pathsByTag;
		try {
			pathsByTag = readPathsByTag(openapiPath, paramNames);
		}catch(Exception e) {
			LoggerManager.info("Parametri ripetuti ("+paramRegex+"): lettura del contratto '"+openapiPath+"' non riuscita ("+e.getMessage()+"), nessuna esclusione");
			return;
		}
		if(pathsByTag.isEmpty()) {
			LoggerManager.info("Parametri ripetuti ("+paramRegex+"): non presenti nel contratto, nessuna esclusione");
			return;
		}

		Set<String> kept = new LinkedHashSet<>();
		Set<String> candidates = new LinkedHashSet<>();
		for (List<String> paths : pathsByTag.values()) {
			// path più corti prima (a parità di lunghezza vale l'ordine del contratto)
			List<String> sorted = new ArrayList<>(paths);
			sorted.sort(Comparator.comparingInt(p -> p.split("/").length));
			for (int i = 0; i < sorted.size(); i++) {
				(i < pathsPerTag ? kept : candidates).add(sorted.get(i));
			}
		}
		candidates.removeAll(kept); // un path di più tag resta attaccato se è tra i primi di almeno uno
		
		// Nel wildcard di ZAP '*' vale qualsiasi sequenza (anche con '/') e '?' qualsiasi carattere: un'esclusione che
		// coprirebbe anche un path mantenuto non viene aggiunta (il parametro resta attaccato anche su quel path)
		List<String> keptSamples = new ArrayList<>();
		for (String k : kept) {
			keptSamples.add((baseUrl+k.substring(1).replaceAll("\\{[^}]*\\}", "x")+"?"+paramNames.get(0)+"=x").toUpperCase());
		}
		int excluded = 0;
		int overlapping = 0;
		for (String c : candidates) {
			String wildcard = baseUrl+c.substring(1).replaceAll("\\{[^}]*\\}", "*")+"?*";
			Pattern p = Pattern.compile(("\\Q"+wildcard.toUpperCase()+"\\E").replace("?", "\\E.\\Q").replace("*", "\\E.*\\Q"));
			if(keptSamples.stream().anyMatch(s -> p.matcher(s).matches())) {
				overlapping++;
				continue;
			}
			api.ascan.addExcludedParam(paramRegex, EXCLUDED_PARAM_TYPE_QUERY, wildcard);
			excluded++;
		}
		LoggerManager.info("Parametri ripetuti ("+paramRegex+"): attaccati su "+kept.size()+" path ("+pathsPerTag+" per ognuno dei "+pathsByTag.size()+" tag "+pathsByTag.keySet()+"), esclusi su "+excluded+" path, mantenuti per sovrapposizione del wildcard su "+overlapping+" path");
	}
	
	private static Map<String, List<String>> readPathsByTag(String openapiPath, List<String> paramNames) throws IOException {
		JsonNode root = new ObjectMapper(new YAMLFactory()).readTree(new File(openapiPath));
		JsonNode componentParams = root.path("components").path("parameters");
		Map<String, List<String>> pathsByTag = new LinkedHashMap<>();
		for (Map.Entry<String, JsonNode> path : root.path("paths").properties()) {
			List<String> pathParams = readParamNames(path.getValue().path("parameters"), componentParams);
			for (String method : HTTP_METHODS) {
				JsonNode op = path.getValue().get(method);
				if(op==null) {
					continue;
				}
				List<String> names = new ArrayList<>(pathParams);
				names.addAll(readParamNames(op.path("parameters"), componentParams));
				if(names.stream().noneMatch(paramNames::contains)) {
					continue;
				}
				List<String> tags = new ArrayList<>();
				op.path("tags").forEach(t -> tags.add(t.asText()));
				if(tags.isEmpty()) {
					tags.add(path.getKey().split("/")[1]);
				}
				for (String tag : tags) {
					List<String> l = pathsByTag.computeIfAbsent(tag, k -> new ArrayList<>());
					if(!l.contains(path.getKey())) {
						l.add(path.getKey());
					}
				}
			}
		}
		return pathsByTag;
	}
	private static List<String> readParamNames(JsonNode params, JsonNode componentParams) {
		List<String> names = new ArrayList<>();
		for (JsonNode p : params) {
			JsonNode param = p;
			if(p.has("$ref")) {
				String ref = p.get("$ref").asText();
				param = componentParams.path(ref.substring(ref.lastIndexOf('/')+1));
			}
			if("query".equals(param.path("in").asText())) {
				names.add(param.path("name").asText());
			}
		}
		return names;
	}

	private static void removeExcludedParams(ClientApi api, String baseUrl) throws ClientApiException {
		ApiResponse resp = api.ascan.excludedParams();
		if(!(resp instanceof ApiResponseList list)) {
			return;
		}
		List<ApiResponse> items = list.getItems();
		for (int i = items.size()-1; i >= 0; i--) {
			// Le URL dei filtri sono conservate in maiuscolo; l'indice da rimuovere è la posizione nella lista
			ApiResponse item = items.get(i);
			String url = item instanceof ApiResponseSet set ? set.getStringValue("url") : item.toString();
			if(url!=null && url.toUpperCase().contains(baseUrl.toUpperCase())) {
				api.ascan.removeExcludedParam(String.valueOf(i));
			}
		}
	}

	private static void initScanPolicy(ClientApi api) throws ClientApiException {
		/* ZAP salva le policy nella propria home (policies/<nome>.policy) e le ricarica a ogni avvio: una policy già
		   presente (API precedente o esecuzione precedente) viene ricreata, così la configurazione è sempre quella indicata qui. */
		ApiResponse names = api.ascan.scanPolicyNames();
		if(names instanceof ApiResponseList list) {
			for (ApiResponse item : list.getItems()) {
				if(item instanceof ApiResponseElement el && SCAN_POLICY.equals(el.getValue())) {
					api.ascan.removeScanPolicy(SCAN_POLICY);
					break;
				}
			}
		}
		api.ascan.addScanPolicy(SCAN_POLICY, null, null);
		api.ascan.disableScanners(SCAN_POLICY_DISABLED_RULES, SCAN_POLICY);
		LoggerManager.info("Policy '"+SCAN_POLICY+"' per la scansione attiva delle API creata (regole disabilitate: "+SCAN_POLICY_DISABLED_RULES+")");
	}
}
