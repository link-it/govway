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

package org.openspcoop2.pdd.core.observability;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.openspcoop2.core.observability.MetricsConfig;
import org.openspcoop2.pdd.config.OpenSPCoop2Properties;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.properties.InstanceProperties;
import org.slf4j.Logger;

/**
 * ObservabilityProperties
 *
 * Legge la configurazione dell'observability (file 'govway.observability.properties',
 * ridefinibile tramite 'govway_local.observability.properties'). All'inizializzazione
 * i collettori vengono parsati, validati e memorizzati (nessun lazy loading):
 * un errore di configurazione fa fallire subito l'avvio.
 *
 * Struttura:
 *   observability.collectors=<lista>
 *   observability.collector.<name>.type=(prometheus|otel)
 *   observability.collector.<name>.<signal>.<prop>=<value>
 * con default (validi per tutti i collettori) a livello di segnale:
 *   observability.<signal>.<prop>=<value>
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
* @author $Author$
* @version $Rev$, $Date$
 */
public class ObservabilityProperties extends InstanceProperties {

	private static final String PROPERTIES = "OBSERVABILITY_PROPERTIES";
	private static final String PROPERTIES_LOCAL_PATH = "govway_local.observability.properties";
	private static final String BASE_RESOURCE = "/govway.observability.properties";
	public static final String OPENSPCOOP2_LOCAL_HOME = "GOVWAY_HOME";

	/** Elenco dei collettori */
	static final String COLLECTORS_PROP = "observability.collectors";
	/** Prefisso della sezione di un singolo collettore */
	static final String COLLECTOR_PREFIX = "observability.collector.";
	/** Prefisso dei default (validi per tutti i collettori), a livello di segnale */
	static final String DEFAULT_PREFIX = "observability.";

	/** Alias deprecato di 'family.jvm.enabled' + 'family.gateway.enabled' */
	static final String METRICS_SYSTEM_ENABLED = "observability.metrics.system-metrics.enabled";
	/** Alias deprecato di 'observability.metrics.duration-slotMs' (bucket della famiglia 'duration') */
	static final String METRICS_LATENCY_SLO = "observability.metrics.latency-slotMs";

	/** Collettori parsati e validati all'init (chiave = nome, ordine preservato) */
	private final Map<String, CollectorProperties> collectors;

	/** Bucket della famiglia 'duration' (con alias deprecato 'latency-slotMs') */
	private static final String METRICS_DURATION_SLO = "observability.metrics.duration-slotMs";

	/** Chiavi di abilitazione jvm/gateway, con fallback sull'alias 'system-metrics.enabled' */
	private static final String METRICS_FAMILY_JVM_ENABLED = "observability.metrics.family.jvm.enabled";
	private static final String METRICS_FAMILY_GATEWAY_ENABLED = "observability.metrics.family.gateway.enabled";

	/** Configurazione delle famiglie di metriche, risolta e validata all'init (fail-fast). */
	private final MetricsConfig metricsConfig;

	/** volatile: letta senza lock da {@link #getInstance()} sul data plane (double-checked locking). */
	private static volatile ObservabilityProperties instance = null;
	/** Lock privato per l'inizializzazione (evita di esporre il monitor della classe: SEI CERT LCK00-J) */
	private static final Object INIT_LOCK = new Object();

	public static void initialize(Logger log) throws UtilsException {
		synchronized (INIT_LOCK) {
			if(instance==null) {
				instance = new ObservabilityProperties(log);
			}
		}
	}

	/**
	 * Istanza inizializzata. Invocato per ogni transazione: dopo l'inizializzazione e' una semplice lettura
	 * del campo volatile, il lock e' acquisito solo finche' l'istanza non e' stata creata.
	 */
	public static ObservabilityProperties getInstance() throws UtilsException {
		ObservabilityProperties i = instance;
		if(i==null) {
			synchronized (INIT_LOCK) {
				if(instance==null) {
					initialize(LoggerWrapperFactory.getLogger(ObservabilityProperties.class));
				}
				i = instance;
			}
		}
		return i;
	}

	private ObservabilityProperties(Logger log) throws UtilsException {
		super(OPENSPCOOP2_LOCAL_HOME, loadBaseProperties(log), log);

		// Directory di configurazione (per la ricerca di govway_local.observability.properties):
		// come le altre componenti (cfr. ConfigLocalProperties), si usa la root directory di GovWay.
		String confDir = null;
		try {
			confDir = OpenSPCoop2Properties.getInstance().getRootDirectory();
		}catch(Exception e) {
			if(log!=null) {
				log.warn("Observability: impossibile determinare la directory di configurazione ('org.openspcoop2.pdd.confDirectory'): {}", e.getMessage());
			}
		}

		super.setLocalFileImplementation(PROPERTIES, PROPERTIES_LOCAL_PATH, confDir);

		// Parsing + validazione + cache dei collettori (fail-fast all'inizializzazione)
		this.collectors = parseAndValidateCollectors();

		// Configurazione delle famiglie di metriche (abilitazione, tipo/bucket/percentili, filtri label):
		// risolta e validata all'init, fail-fast (un errore interrompe l'avvio).
		this.metricsConfig = MetricsConfig.fromGlobal(log, this::resolveObservabilityProperty);
	}

	private static Properties loadBaseProperties(Logger log) throws UtilsException {
		Properties p = new Properties();
		try (InputStream is = ObservabilityProperties.class.getResourceAsStream(BASE_RESOURCE)) {
			if(is!=null) {
				p.load(is);
			}
			else if(log!=null) {
				log.warn("File base '"+BASE_RESOURCE+"' non trovato nel classpath: verranno usati solo eventuali override locali");
			}
		}catch(Exception e) {
			throw new UtilsException("Lettura del file '"+BASE_RESOURCE+"' fallita: "+e.getMessage(), e);
		}
		return p;
	}

	// ---- API pubblica (legge dalla struttura cachata, nessun lazy loading) ----

	/** Nomi dei collettori configurati. */
	public List<String> getCollectorNames() {
		return new ArrayList<>(this.collectors.keySet());
	}

	/** Collettore per nome ({@code null} se non presente). */
	public CollectorProperties getCollector(String collectorName) {
		return (collectorName!=null) ? this.collectors.get(collectorName) : null;
	}

	/** Tutti i collettori configurati. */
	public List<CollectorProperties> getCollectors() {
		return new ArrayList<>(this.collectors.values());
	}

	/** Collettori con il segnale metrics abilitato. */
	public List<CollectorProperties> getCollectorsForMetrics() {
		List<CollectorProperties> list = new ArrayList<>();
		for (CollectorProperties c : this.collectors.values()) {
			if(c.isMetricsEnabled()) {
				list.add(c);
			}
		}
		return list;
	}

	/** Configurazione delle famiglie di metriche (abilitazione, tipo/bucket/percentili, filtri label). */
	public MetricsConfig getMetricsConfig() {
		return this.metricsConfig;
	}

	// ---- Parsing / validazione (eseguiti una sola volta all'init) ----

	private Map<String, CollectorProperties> parseAndValidateCollectors() throws UtilsException {
		Map<String, CollectorProperties> map = new LinkedHashMap<>();
		int prometheusCount = 0;
		for (String name : readCollectorNames()) {

			if(map.containsKey(name)) {
				throw new UtilsException("Collettore '"+name+"' duplicato nella proprieta' '"+COLLECTORS_PROP+"'");
			}

			// Il collettore effettua parsing e validazione degli argomenti alla creazione,
			// usando il resolver override+default passato come lambda
			CollectorProperties collector = new CollectorProperties(name, key -> resolveCollectorProperty(name, key));

			// Vincolo: al massimo un collettore prometheus (endpoint /metrics unico)
			if(collector.isPrometheus()) {
				prometheusCount++;
				if(prometheusCount>1) {
					throw new UtilsException("E' ammesso al massimo un collettore di tipo 'prometheus' (l'endpoint di scrape e' unico)");
				}
			}

			map.put(name, collector);
		}
		return map;
	}

	/**
	 * Risolutore chiave -&gt; valore per {@link MetricsConfig} (le Function non propagano eccezioni checked:
	 * un errore di lettura viene rilanciato come RuntimeException e fa fallire l'init).
	 * Gestisce l'alias deprecato 'observability.metrics.latency-slotMs' per i bucket della famiglia 'duration'
	 * (con precedenza su 'duration-slotMs') e 'system-metrics.enabled' per l'abilitazione di jvm/gateway.
	 */
	private String resolveObservabilityProperty(String key) {
		try {
			// retrocompatibilita': l'alias deprecato 'latency-slotMs', se valorizzato, ha precedenza su 'duration-slotMs'.
			// Il file base definisce 'duration-slotMs': controllandolo per primo, un 'latency-slotMs' personalizzato
			// nel file locale verrebbe ignorato.
			if(METRICS_DURATION_SLO.equals(key)) {
				String alias = super.getValueConvertEnvProperties(METRICS_LATENCY_SLO);
				if(alias!=null && !alias.trim().isEmpty()) {
					return alias;
				}
			}
			String value = super.getValueConvertEnvProperties(key);
			// retrocompatibilita': se l'abilitazione di jvm/gateway non e' valorizzata, si usa 'system-metrics.enabled'
			if((value==null || value.trim().isEmpty()) &&
					(METRICS_FAMILY_JVM_ENABLED.equals(key) || METRICS_FAMILY_GATEWAY_ENABLED.equals(key))) {
				value = super.getValueConvertEnvProperties(METRICS_SYSTEM_ENABLED);
			}
			return value;
		}catch(UtilsException e) {
			throw new IllegalStateException("Errore lettura della proprieta' '"+key+"': "+e.getMessage(), e);
		}
	}

	private List<String> readCollectorNames() throws UtilsException {
		List<String> names = new ArrayList<>();
		String v = super.getValueConvertEnvProperties(COLLECTORS_PROP);
		if(v!=null) {
			for (String s : v.split(",")) {
				String t = s.trim();
				if(!t.isEmpty()) {
					names.add(t);
				}
			}
		}
		return names;
	}

	/**
	 * Risolve una chiave di un collettore applicando override+default:
	 *   1) override:  observability.collector.&lt;collector&gt;.&lt;key&gt;
	 *   2) default:   observability.&lt;key&gt;
	 * Vince l'override se presente.
	 * NOTA: la Function passata al collettore non puo' propagare eccezioni checked;
	 * un errore di lettura viene rilanciato come RuntimeException (fa fallire l'init).
	 */
	private String resolveCollectorProperty(String collectorName, String key) {
		try {
			String override = super.getValueConvertEnvProperties(COLLECTOR_PREFIX + collectorName + "." + key);
			if(override!=null) {
				return override;
			}
			return super.getValueConvertEnvProperties(DEFAULT_PREFIX + key);
		}catch(UtilsException e) {
			throw new IllegalStateException("Errore lettura chiave '"+key+"' del collettore '"+collectorName+"': "+e.getMessage(), e);
		}
	}
}
