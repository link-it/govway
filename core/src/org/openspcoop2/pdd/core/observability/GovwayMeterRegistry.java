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

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics;
import io.micrometer.core.instrument.binder.system.FileDescriptorMetrics;
import io.micrometer.core.instrument.binder.system.ProcessorMetrics;
import io.micrometer.core.instrument.binder.system.UptimeMetrics;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import io.micrometer.registry.otlp.OtlpConfig;
import io.micrometer.registry.otlp.OtlpMeterRegistry;
import io.micrometer.core.instrument.Clock;
import org.apache.hc.core5.pool.PoolStats;

import java.util.HashMap;
import java.util.concurrent.ThreadFactory;

import org.openspcoop2.core.controllo_traffico.ConfigurazioneGenerale;
import org.openspcoop2.pdd.config.ConfigurazionePdDManager;
import org.openspcoop2.core.observability.MetricFamily;
import org.openspcoop2.core.observability.MetricFamily.Scope;
import org.openspcoop2.core.observability.MetricLabel;
import org.openspcoop2.core.observability.MeterSpec;
import org.openspcoop2.core.observability.MeterType;
import org.openspcoop2.core.observability.MetricsConfig;
import org.openspcoop2.core.observability.MetricsConfig.LabelFilter;
import org.openspcoop2.pdd.config.DBConsegneMessageBoxManager;
import org.openspcoop2.pdd.config.DBConsegnePreseInCaricoManager;
import org.openspcoop2.pdd.config.DBManager;
import org.openspcoop2.pdd.config.DBStatisticheManager;
import org.openspcoop2.pdd.config.DBTransazioniManager;
import org.openspcoop2.pdd.config.OpenSPCoop2Properties;
import org.openspcoop2.pdd.core.CostantiPdD;
import org.openspcoop2.pdd.config.QueueManager;
import org.openspcoop2.pdd.logger.OpenSPCoop2Logger;
import org.openspcoop2.pdd.logger.filetrace.ResultClass;
import org.openspcoop2.protocol.sdk.state.URLProtocolContext;
import org.openspcoop2.pdd.core.connettori.RepositoryConnettori;
import org.openspcoop2.pdd.core.controllo_traffico.GestoreControlloTraffico;
import org.openspcoop2.pdd.core.transazioni.TransactionContext;
import org.openspcoop2.utils.cache.Cache;
import org.openspcoop2.core.constants.TipoPdD;
import org.openspcoop2.core.controllo_traffico.beans.MisurazioniTransazione;
import org.openspcoop2.core.eventi.utils.SeveritaConverter;
import org.openspcoop2.core.transazioni.utils.TempiElaborazione;
import org.openspcoop2.core.transazioni.utils.TempiElaborazioneFunzionalita;
import org.openspcoop2.protocol.utils.EsitiProperties;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.datasource.DataSourceFactory;
import org.slf4j.Logger;

/**
 * GovwayMeterRegistry
 *
 * Singleton che incapsula il registry Micrometer/Prometheus condiviso per l'intera JVM.
 * Viene inizializzato all'avvio (OpenSPCoop2Startup) e utilizzato dal servlet MetricsExporter
 * per lo scrape sull'endpoint '/metrics', nonche' dagli hook che registrano le metriche.
 *
 * Accesso tramite {@link #getInstance()}.
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class GovwayMeterRegistry {

	private static GovwayMeterRegistry staticInstance = null;
	// Letto ad ogni transazione senza acquisire lock: true solo se il registry e' stato inizializzato allo startup.
	// Con le metriche disabilitate (default) evita che isInitialized() acquisisca il lock di getInstance()
	private static volatile boolean initialized = false;
	/** Lock privato per l'inizializzazione (evita di esporre il monitor della classe: SEI CERT LCK00-J) */
	private static final Object INIT_LOCK = new Object();
	/**
	 * Crea l'istanza e inizializza il registry composito a partire dai collettori configurati
	 * (ObservabilityProperties), collegandovi i binder di default JVM/process.
	 * Invocato allo startup (OpenSPCoop2Startup); successive invocazioni non hanno effetto.
	 */
	public static void initialize(Logger startupLog) throws UtilsException {
		synchronized (INIT_LOCK) {
			if(staticInstance==null) {
				// Metriche disabilitate se non è configurato alcun collettore con il segnale metrics (default)
				if(ObservabilityProperties.getInstance().getCollectorsForMetrics().isEmpty()) {
					startupLog.info("Observability: nessun collettore metrics configurato, metriche disabilitate");
					return;
				}
				GovwayMeterRegistry instance = new GovwayMeterRegistry(startupLog);
				instance.initRegistry(startupLog);
				staticInstance = instance;
				initialized = true;
			}
		}
	}
	public static GovwayMeterRegistry getInstance() {
		if(staticInstance==null) {
			// spotbugs warning 'SING_SINGLETON_GETTER_NOT_SYNCHRONIZED': l'istanza viene creata allo startup
			synchronized (INIT_LOCK) {
				return staticInstance;
			}
		}
		return staticInstance;
	}
	/** Indica se il registry è stato inizializzato allo startup ed è attivo (non ancora rilasciato allo shutdown) */
	public static boolean isInitialized() {
		if(!initialized) {
			return false; // metriche disabilitate: nessun lock
		}
		GovwayMeterRegistry instance = getInstance();
		return instance!=null && instance.isActive();
	}

	private GovwayMeterRegistry(Logger startupLog) {
		// logger runtime: logger core di GovWay, se non disponibile quello di startup
		Logger coreLogger = OpenSPCoop2Logger.getLoggerOpenSPCoopCore();
		this.log = coreLogger!=null ? coreLogger : startupLog;
	}

	/** Registry composito: tutti i meter vengono pubblicati su tutti i collettori configurati */
	private CompositeMeterRegistry registry = null;

	/** true dopo l'inizializzazione del registry e fino alla chiusura: letto ad ogni transazione senza acquisire il lock (cfr. isActive) */
	private volatile boolean active = false;

	/**
	 * Meter registrati dalle metriche per-transazione, per nome e valori delle label: evita di ricostruire ad ogni
	 * transazione builder, configurazione degli istogrammi e identificativo del meter (ricerca nel registry).
	 * Contiene gli stessi meter del registry (stessa cardinalita'); viene svuotata alla chiusura.
	 */
	private final Map<MeterKey, Meter> meters = new ConcurrentHashMap<>();

	/** Lock privato dell'istanza (evita di esporre il monitor dell'istanza, raggiungibile tramite getInstance(): SEI CERT LCK00-J) */
	private final Object instanceLock = new Object();

	/** Registry Prometheus (se e' configurato un collettore prometheus): usato da scrape() per l'endpoint /metrics */
	private PrometheusMeterRegistry prometheusRegistry = null;

	/** Registry OTLP push (uno per collettore otel): mantenuti per lo stop/flush allo shutdown */
	private final List<OtlpMeterRegistry> otlpRegistries = new ArrayList<>();

	/** JvmGcMetrics è Closeable: va mantenuto per poterlo rilasciare allo shutdown */
	private JvmGcMetrics jvmGcMetrics = null;

	/** MultiGauge per il numero di elementi nelle cache, aggiornato ad ogni scrape */
	private MultiGauge cacheElements = null;

	/** MultiGauge per lo stato dei pool di connessioni HTTP client, aggiornato ad ogni scrape */
	private MultiGauge httpPoolConnections = null;

	/** MultiGauge per le connessioni allocate su ciascun datasource, aggiornato ad ogni scrape */
	private MultiGauge datasourceConnections = null;

	/** Configurazione delle famiglie di metriche (abilitazione, tipo/bucket/percentili): letta all'init dalle property */
	private MetricsConfig metricsConfig = null;

	private final Logger log;

	// Nomi delle metriche esposte
	public static final String METRIC_CACHE_ELEMENTS = "govway_cache_elements";
	public static final String METRIC_HTTP_POOL_CONNECTIONS = "govway_http_pool_connections";
	public static final String METRIC_ACTIVE_TRANSACTIONS = "govway_active_transactions";
	public static final String METRIC_ACTIVE_PROTOCOL_IDS = "govway_active_protocol_ids";
	public static final String METRIC_RATE_LIMITING_ACTIVE_THREADS = "govway_rate_limiting_active_threads";
	public static final String METRIC_CONGESTED = "govway_congested";
	public static final String METRIC_ACTIVE_CONNECTORS = "govway_active_connectors";
	public static final String METRIC_DATASOURCE_ALLOCATED_CONNECTIONS = "govway_datasource_allocated_connections";
	public static final String METRIC_DB_CONNECTIONS_HELD = "govway_db_connections_held";
	public static final String METRIC_QUEUE_ALLOCATED_CONNECTIONS = "govway_queue_allocated_connections";
	public static final String METRIC_REQUESTS_TOTAL = "govway_requests_total";
	public static final String METRIC_REQUEST_DURATION_SECONDS = "govway_request_duration_seconds";
	public static final String METRIC_REQUEST_SIZE_BYTES = "govway_request_size_bytes";
	public static final String METRIC_SERVICE_REQUESTS_TOTAL = "govway_service_requests_total";
	public static final String METRIC_SERVICE_REQUEST_DURATION_SECONDS = "govway_service_request_duration_seconds";
	public static final String METRIC_SERVICE_REQUEST_SIZE_BYTES = "govway_service_request_size_bytes";
	public static final String METRIC_PROCESSING_PHASE_SECONDS = "govway_processing_phase_seconds";
	public static final String METRIC_TRACING_PERSISTENCE_SECONDS = "govway_tracing_persistence_seconds";
	public static final String METRIC_TRACING_PERSISTENCE_COMPONENTS_SECONDS = "govway_tracing_persistence_components_seconds";
	public static final String METRIC_TRACING_PERSISTENCE_COMPONENTS_DETAILS_SECONDS = "govway_tracing_persistence_components_details_seconds";
	public static final String METRIC_EVENTS_TOTAL = "govway_events_total";

	private static final String ROLE = "role";
	private static final String RESULT_CLASS = "result_class";
	private static final String RESULT_CODE = "result_code";
	private static final String HTTP_STATUS = "http_status";
	private static final String PHASE = "phase";
	private static final String DATASOURCE = "datasource";
	private static final String COMPONENT = "component";
	private static final String PROTOCOL = "protocol";
	private static final String DIRECTION = "direction";
	private void initRegistry(Logger startupLog) throws UtilsException {
		synchronized (this.instanceLock) {
			initRegistryEngine(startupLog);
		}
	}
	private void initRegistryEngine(Logger startupLog) throws UtilsException {

		CompositeMeterRegistry composite = new CompositeMeterRegistry();

		// Un registry per ciascun collettore con il segnale metrics abilitato
		for (CollectorProperties collector : ObservabilityProperties.getInstance().getCollectorsForMetrics()) {
			addMetricsCollector(composite, collector, startupLog);
		}

		// Configurazione delle famiglie di metriche (abilitazione, tipo/bucket/percentili)
		this.metricsConfig = ObservabilityProperties.getInstance().getMetricsConfig();

		// Famiglia 'jvm': binder di default JVM/process
		if(this.metricsConfig.isEnabled(MetricFamily.JVM, Scope.GLOBAL)) {
			new ClassLoaderMetrics().bindTo(composite);
			new JvmMemoryMetrics().bindTo(composite);
			this.jvmGcMetrics = new JvmGcMetrics();
			this.jvmGcMetrics.bindTo(composite);
			new JvmThreadMetrics().bindTo(composite);
			new ProcessorMetrics().bindTo(composite);
			new UptimeMetrics().bindTo(composite);
			new FileDescriptorMetrics().bindTo(composite);
		}

		// Famiglia 'gateway': gauge interni di GovWay e MultiGauge (cache/pool/datasource), letti live allo scrape
		if(this.metricsConfig.isEnabled(MetricFamily.GATEWAY, Scope.GLOBAL)) {
			bindGovwayGauges(composite);

			// MultiGauge per il numero di elementi delle cache (popolato ad ogni scrape via refreshCacheMetrics)
			this.cacheElements = MultiGauge.builder(METRIC_CACHE_ELEMENTS)
				.description("Number of elements in each cache")
				.register(composite);

			// MultiGauge per lo stato dei pool di connessioni HTTP client (popolato ad ogni scrape)
			this.httpPoolConnections = MultiGauge.builder(METRIC_HTTP_POOL_CONNECTIONS)
				.description("HTTP client connection pool state")
				.register(composite);

			// MultiGauge per le connessioni allocate su ciascun datasource (popolato ad ogni scrape)
			this.datasourceConnections = MultiGauge.builder(METRIC_DATASOURCE_ALLOCATED_CONNECTIONS)
				.description("Allocated connections per datasource")
				.register(composite);
		}

		this.registry = composite;
		this.active = true;
	}

	/**
	 * Configura un registry Prometheus come quello del collettore: con piu' tipi per famiglia il nome
	 * della metrica termina con il tipo ({@code <nome>_<tipo>}) senza ripetere l'unita' di misura.
	 */
	public static void configurePrometheusRegistry(PrometheusMeterRegistry prom) {
		prom.config().namingConvention(new GovwayPrometheusNamingConvention());
	}

	/** Crea e aggiunge al composite il registry corrispondente al collettore (segnale metrics). */
	private void addMetricsCollector(CompositeMeterRegistry composite, CollectorProperties collector, Logger startupLog) {
		if(collector.isPrometheus()) {
			PrometheusMeterRegistry prom = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
			configurePrometheusRegistry(prom);
			composite.add(prom);
			this.prometheusRegistry = prom; // usato da scrape() per l'endpoint /metrics
			startupLog.info("Observability: prometheus collector '{}' active (endpoint '/{}')", collector.getName(), URLProtocolContext.METRICS_FUNCTION);
		}
		else if(collector.isOtel()) {
			OtlpMeterRegistry otlp = buildOtlpRegistry(collector);
			composite.add(otlp);
			this.otlpRegistries.add(otlp);
			startupLog.info("Observability: otel collector '{}' active (OTLP push to {}, step {}s)",
				collector.getName(), collector.getMetricsEndpoint(), collector.getMetricsStepSeconds());
		}
	}

	/**
	 * Costruisce un registry OTLP push (HTTP/protobuf) dal collettore. Il costruttore avvia
	 * automaticamente lo scheduler periodico di invio, su un thread daemon dedicato.
	 * Temporalita' CUMULATIVE (compatibile con la semantica dei counter Prometheus).
	 */
	private OtlpMeterRegistry buildOtlpRegistry(CollectorProperties collector) {
		final String url = collector.getMetricsEndpoint();
		final Duration step = Duration.ofSeconds(collector.getMetricsStepSeconds());
		final String collectorName = collector.getName();
		// Header di autenticazione Basic verso il collector, se sono configurate le credenziali
		final Map<String,String> headers = new HashMap<>();
		String basicAuth = collector.getMetricsBasicAuthorizationHeader();
		if(basicAuth!=null) {
			headers.put("Authorization", basicAuth);
		}

		// Attributi di risorsa: valori del collettore se configurati, altrimenti i default
		String serviceName = collector.getResourceServiceName();
		String version = collector.getResourceServiceVersion()!=null ? collector.getResourceServiceVersion() : readVersion();
		String instanceId = collector.getResourceServiceInstanceId()!=null ? collector.getResourceServiceInstanceId() : readInstanceId();
		OtlpConfig cfg = new GovwayOtlpConfig(url, step, headers, serviceName, version, instanceId);

		// Thread daemon dedicato e con nome parlante (idioma GovWay, cfr. LocalJtiCacheManager)
		ThreadFactory tf = r -> {
			Thread t = new Thread(r, "govway-otlp-"+collectorName);
			t.setDaemon(true);
			return t;
		};

		// Registry OTLP che, prima di ogni pubblicazione periodica, aggiorna le metriche lette "al volo"
		// (MultiGauge cache/pool) — altrimenti verrebbero inviate con l'ultimo valore campionato allo scrape.
		return new GovwayOtlpMeterRegistry(cfg, Clock.SYSTEM, tf, this, collectorName, url, this.log);
	}

	/** Identificativo del nodo inviato al collector OTLP: il cluster id se configurato, altrimenti l'hostname. */
	private String readInstanceId() {
		try {
			OpenSPCoop2Properties prop = OpenSPCoop2Properties.getInstance();
			String clusterId = prop!=null ? prop.getClusterId(false) : null;
			if(clusterId!=null && !clusterId.isEmpty()) {
				return clusterId;
			}
			return java.net.InetAddress.getLocalHost().getHostName();
		}catch(Exception e) {
			this.log.debug("Observability: identificativo del nodo non disponibile: "+e.getMessage(), e);
			return null;
		}
	}

	/** Versione inviata al collector OTLP, senza il prefisso del prodotto (es. '3.4.3' anziché 'GovWay/3.4.3'). */
	private static String readVersion() {
		OpenSPCoop2Properties prop = OpenSPCoop2Properties.getInstance();
		String versione = prop!=null ? prop.getVersione() : null;
		String prefisso = CostantiPdD.OPENSPCOOP2_PRODUCT+"/";
		if(versione!=null && versione.startsWith(prefisso)) {
			versione = versione.substring(prefisso.length());
		}
		return versione;
	}

	private boolean isActive() {
		// Dopo l'inizializzazione la verifica avviene senza lock (flag volatile): il metodo e' invocato piu' volte per ogni transazione
		if(this.active) {
			return true;
		}
		return isActiveSynchronized();
	}
	private boolean isActiveSynchronized() {
		synchronized (this.instanceLock) {
			return this.registry!=null;
		}
	}

	/** Indica se è configurato un collettore prometheus (endpoint '/metrics' disponibile) */
	public boolean isPrometheusEnabled() {
		synchronized (this.instanceLock) {
			return this.prometheusRegistry!=null;
		}
	}

	/**
	 * Restituisce l'esposizione testuale delle metriche nel formato Prometheus classico.
	 * Disponibile solo se e' configurato un collettore prometheus (registry dedicato).
	 * I binder di tipo gauge (JVM/process) vengono campionati al momento dello scrape.
	 */
	public String scrape() {
		this.log.debug("Richiesta di scraping delle metriche");
		PrometheusMeterRegistry prom = this.prometheusRegistry;
		return prom!=null ? prom.scrape() : "";
	}

	/**
	 * Registra i gauge le cui misure sono già campionate dalle API interne di GovWay.
	 * I supplier vengono invocati dal registry al momento dello scrape (lettura live);
	 * sono tutti difensivi: in caso di errore restituiscono NaN anziché propagare.
	 */
	private static void bindGovwayGauges(MeterRegistry r) {

		Gauge.builder(METRIC_ACTIVE_TRANSACTIONS, GovwayMeterRegistry::readTransazioniAttive)
			.description("Transactions currently in progress").register(r);

		Gauge.builder(METRIC_ACTIVE_PROTOCOL_IDS, GovwayMeterRegistry::readIdProtocolloAttivi)
			.description("Protocol identifiers in the in-memory anti-duplicate filter").register(r);

		Gauge.builder(METRIC_RATE_LIMITING_ACTIVE_THREADS, GovwayMeterRegistry::readControlloTrafficoThreadAttivi)
			.description("Concurrent requests handled by rate limiting").register(r);

		Gauge.builder(METRIC_CONGESTED, GovwayMeterRegistry::readPddCongestionata)
			.description("Congestion flag (0/1) of the domain gateway").register(r);

		Gauge.builder(METRIC_ACTIVE_CONNECTORS, GovwayMeterRegistry::readConnettoriPd)
			.description("Connectors with a delivery in progress").tag(ROLE, "outbound").register(r);
		Gauge.builder(METRIC_ACTIVE_CONNECTORS, GovwayMeterRegistry::readConnettoriPa)
			.tag(ROLE, "inbound").register(r);

		// Connessioni trattenute da ciascun componente di GovWay: un componente che delega ad un altro
		// manager (es. tracciamento sullo stesso datasource del runtime) viene conteggiato sotto quest'ultimo
		registerDbConnectionsHeld(r, "runtime", DBManager::getStatoRisorse);
		registerDbConnectionsHeld(r, "transactions", DBTransazioniManager::getStatoRisorse);
		registerDbConnectionsHeld(r, "statistics", DBStatisticheManager::getStatoRisorse);
		registerDbConnectionsHeld(r, "scheduled_deliveries_dispatcher", DBConsegnePreseInCaricoManager::getStatoRisorseSmistatore);
		registerDbConnectionsHeld(r, "scheduled_deliveries_runtime", DBConsegnePreseInCaricoManager::getStatoRisorseRuntime);
		registerDbConnectionsHeld(r, "scheduled_deliveries_transactions", DBConsegnePreseInCaricoManager::getStatoRisorseTransazioni);
		registerDbConnectionsHeld(r, "message_box_runtime", DBConsegneMessageBoxManager::getStatoRisorse_runtime);
		registerDbConnectionsHeld(r, "message_box_transactions", DBConsegneMessageBoxManager::getStatoRisorse_transazioni);

		Gauge.builder(METRIC_QUEUE_ALLOCATED_CONNECTIONS, GovwayMeterRegistry::readQueue)
			.description("Allocated connections to the JMS broker").register(r);
	}

	private static double len(String[] a) {
		return a!=null ? a.length : 0d;
	}

	private static double readTransazioniAttive() {
		try {
			return TransactionContext.getTransactionKeys().size();
		}catch(Exception t) {
			return Double.NaN;
		}
	}

	private static double readIdProtocolloAttivi() {
		try {
			return TransactionContext.getIdBustaKeys().size();
		}catch(Exception t) {
			return Double.NaN;
		}
	}

	private static double readControlloTrafficoThreadAttivi() {
		try {
			// numero di thread attivi: valore ben sotto 2^53, la conversione in double non perde precisione
			return (double) GestoreControlloTraffico.getInstance().sizeActiveThreads();
		}catch(Exception t) {
			return Double.NaN;
		}
	}

	private static double readPddCongestionata() {
		try {
			ConfigurazioneGenerale cg = ConfigurazionePdDManager.getInstance().getConfigurazioneControlloTraffico(null);
			Long maxThreads = cg.getControlloTraffico().getControlloMaxThreadsSoglia();
			Integer threshold = cg.getControlloTraffico().getControlloCongestioneThreshold();
			Boolean congestionata = GestoreControlloTraffico.getInstance().isPortaDominioCongestionata(maxThreads, threshold);
			return (congestionata!=null && congestionata.booleanValue()) ? 1d : 0d;
		}catch(Exception t) {
			return Double.NaN;
		}
	}

	private static double readConnettoriPd() {
		try {
			return RepositoryConnettori.getConnettori_pd().size();
		}catch(Exception t) {
			return Double.NaN;
		}
	}

	private static double readConnettoriPa() {
		try {
			return RepositoryConnettori.getConnettori_pa().size();
		}catch(Exception t) {
			return Double.NaN;
		}
	}

	private static void registerDbConnectionsHeld(MeterRegistry r, String component, Callable<String[]> statoRisorse) {
		Gauge.builder(METRIC_DB_CONNECTIONS_HELD, () -> readLen(statoRisorse))
			.description("DB connections held by each GovWay component").tag(COMPONENT, component).register(r);
	}

	private static double readLen(Callable<String[]> statoRisorse) {
		try {
			return len(statoRisorse.call());
		}catch(Exception t) {
			return Double.NaN;
		}
	}

	private static double readQueue() {
		try {
			return len(QueueManager.getStatoRisorse());
		}catch(Exception t) {
			return Double.NaN;
		}
	}

	/** Nome della proprieta (su erogazione/fruizione) che abilita l'esposizione delle metriche di dettaglio (per servizio e per fase). */
	public static final String PROPRIETA_METRICHE_DETAILS = MetricsConfig.KEY_DETAILS;

	/**
	 * Registra le metriche per-transazione (Gruppo B): conteggio richieste, istogramma latenza
	 * (fase totale/servizio/porta) e istogramma dimensione messaggi. Invocato una volta per
	 * transazione dall'hook nel PostOutResponseHandler del controllo del traffico.
	 *
	 * Se {@code perServizio} è true (proprieta {@value #PROPRIETA_METRICHE_DETAILS}=true
	 * sul servizio) emette le stesse misure anche con label service/service_version/action/api/api_version,
	 * sotto nomi metrica dedicati (govway_service_*). La versione del servizio (erogazione/fruizione) e
	 * quella dell'API (accordo parte comune) sono distinte.
	 *
	 * Difensivo: eventuali errori vengono loggati e non propagati.
	 */
	public void recordTransazione(MisurazioniTransazione m, int httpStatus, Map<String,String> serviceLabels) {
		recordTransazione(m, httpStatus, serviceLabels, null);
	}

	/**
	 * Come {@link #recordTransazione(MisurazioniTransazione, int, Map)}, ma con la configurazione
	 * effettiva per-servizio (override di porta): le metriche govway_service_* (scope {@code SERVICE})
	 * usano {@code serviceConfig}, mentre l'aggregata usa sempre la configurazione globale. Se
	 * {@code serviceConfig} e' null si ricade sulla configurazione globale.
	 */
	public void recordTransazione(MisurazioniTransazione m, int httpStatus, Map<String,String> serviceLabels, MetricsConfig serviceConfig) {
		MeterRegistry r = this.registry;
		if(r==null || m==null) {
			return;
		}
		try {
			String tipoPdd = mapTipoPdD(m.getTipoPdD());
			String protocollo = m.getProtocollo()!=null ? m.getProtocollo() : "";
			String resultClass = classifyEsito(protocollo, m.getEsitoTransazione());

			// Istogrammi: solo la classe dell'esito; i contatori riportano anche codice dell'esito e status http
			String [] base = {ROLE, tipoPdd, RESULT_CLASS, resultClass, PROTOCOL, protocollo};
			String [] result = {RESULT_CODE, String.valueOf(m.getEsitoTransazione()),
					HTTP_STATUS, httpStatus>0 ? String.valueOf(httpStatus) : ""};

			// Valori calcolati una sola volta
			MisureTransazione misure = new MisureTransazione(m,
					diff(m.getDataUscitaRisposta(), m.getDataIngressoRichiesta()),
					diff(m.getDataIngressoRisposta(), m.getDataUscitaRichiesta()),
					latenzaPorta(m));

			// --- Aggregato (sempre configurazione globale) ---
			emitRequests(r, this.metricsConfig, Scope.GLOBAL, base, result, misure, NOMI_METRICHE_AGGREGATA);

			// --- Per servizio (opt-in via proprieta, label costruite da ServiceMetricsLabels, override di porta) ---
			if(serviceLabels!=null && !serviceLabels.isEmpty()) {
				MetricsConfig svcConfig = serviceConfig!=null ? serviceConfig : this.metricsConfig;
				String [] svc = concat(base, toKeyValues(serviceLabels));
				emitRequests(r, svcConfig, Scope.SERVICE, svc, result, misure, NOMI_METRICHE_SERVIZIO);
			}

		}catch(Exception t) {
			this.log.debug("Error while recording transaction metrics: "+t.getMessage(), t);
		}
	}

	/** Nomi (e descrizione del contatore) delle metriche richieste/durata/dimensione di uno scope. */
	private record NomiMetricheRichieste(String requests, String requestsDescription, String duration, String size) {}

	private static final NomiMetricheRichieste NOMI_METRICHE_AGGREGATA = new NomiMetricheRichieste(
			METRIC_REQUESTS_TOTAL, "Number of handled requests",
			METRIC_REQUEST_DURATION_SECONDS, METRIC_REQUEST_SIZE_BYTES);
	private static final NomiMetricheRichieste NOMI_METRICHE_SERVIZIO = new NomiMetricheRichieste(
			METRIC_SERVICE_REQUESTS_TOTAL, "Number of handled requests per service",
			METRIC_SERVICE_REQUEST_DURATION_SECONDS, METRIC_SERVICE_REQUEST_SIZE_BYTES);

	/**
	 * Misure di una transazione: le misurazioni rilevate (da cui si leggono le dimensioni dei messaggi) e le latenze
	 * in millisecondi (null se non misurabili), calcolate una sola volta per l'aggregata e per la per-servizio.
	 */
	private record MisureTransazione(MisurazioniTransazione misurazioni, Long latenzaTotale, Long latenzaServizio, Long latenzaPorta) {}

	/** Emette le metriche richieste/durata/dimensione per uno scope (aggregata o per-servizio), con gating e filtri per famiglia. */
	private void emitRequests(MeterRegistry r, MetricsConfig config, Scope scope,
			String[] baseTags, String[] result, MisureTransazione misure, NomiMetricheRichieste nomi) {

		if(config.isEnabled(MetricFamily.REQUESTS, scope)) {
			String[] t = applyLabelFilter(concat(baseTags, result), config.getLabelFilter(MetricFamily.REQUESTS, scope));
			if(t!=null) {
				counter(r, nomi.requests(), nomi.requestsDescription(), t).increment();
			}
		}
		if(config.isEnabled(MetricFamily.DURATION, scope)) {
			emitLatenze(r, nomi.duration(), baseTags, misure,
					config.getSpec(MetricFamily.DURATION, scope), config.getLabelFilter(MetricFamily.DURATION, scope));
		}
		if(config.isEnabled(MetricFamily.SIZE, scope)) {
			emitDimensioni(r, nomi.size(), baseTags, misure,
					config.getSpec(MetricFamily.SIZE, scope), config.getLabelFilter(MetricFamily.SIZE, scope));
		}
	}

	private void emitLatenze(MeterRegistry r, String metricName, String[] tags, MisureTransazione misure, MeterSpec spec, LabelFilter filter) {
		// fase 'totale' = tempo di elaborazione totale; 'servizio'/'porta' = latenza
		recordLatenza(r, metricName, tags, "total", misure.latenzaTotale(), spec, filter);
		recordLatenza(r, metricName, tags, "service", misure.latenzaServizio(), spec, filter);
		recordLatenza(r, metricName, tags, "gateway", misure.latenzaPorta(), spec, filter);
	}

	private void emitDimensioni(MeterRegistry r, String metricName, String[] tags, MisureTransazione misure, MeterSpec spec, LabelFilter filter) {
		MisurazioniTransazione m = misure.misurazioni();
		recordDimensione(r, metricName, tags, "in_req", m.getRichiestaIngressoBytes(), spec, filter);
		recordDimensione(r, metricName, tags, "out_req", m.getRichiestaUscitaBytes(), spec, filter);
		recordDimensione(r, metricName, tags, "in_resp", m.getRispostaIngressoBytes(), spec, filter);
		recordDimensione(r, metricName, tags, "out_resp", m.getRispostaUscitaBytes(), spec, filter);
	}

	private void recordLatenza(MeterRegistry r, String metricName, String[] tags, String fase, Long ms, MeterSpec spec, LabelFilter filter) {
		if(ms==null || ms.longValue()<0) {
			return;
		}
		String[] t = applyLabelFilter(concat(tags, PHASE, fase), filter);
		if(t==null) {
			return;
		}
		recordTimer(r, metricName, "Request processing latency", spec, t, Duration.ofMillis(ms.longValue()));
	}

	private void recordDimensione(MeterRegistry r, String metricName, String[] tags, String direzione, Long bytes, MeterSpec spec, LabelFilter filter) {
		if(bytes==null || bytes.longValue()<0) {
			return;
		}
		String[] t = applyLabelFilter(concat(tags, DIRECTION, direzione), filter);
		if(t==null) {
			return;
		}
		recordDistributionSummary(r, metricName, "Message size", "bytes", spec, t, bytes.doubleValue());
	}

	private static String nz(String s) {
		return s!=null ? s : "";
	}

	private static Long diff(java.util.Date end, java.util.Date start) {
		if(end==null || start==null) {
			return null;
		}
		return end.getTime() - start.getTime();
	}

	private static Long latenzaPorta(MisurazioniTransazione m) {
		Long reqSeg = diff(m.getDataUscitaRichiesta(), m.getDataIngressoRichiesta());
		Long respSeg = diff(m.getDataUscitaRisposta(), m.getDataIngressoRisposta());
		if(reqSeg==null || respSeg==null) {
			return null;
		}
		return reqSeg.longValue() + respSeg.longValue();
	}

	private static String mapTipoPdD(TipoPdD t) {
		if(t==null) {
			return "unknown";
		}
		switch(t) {
			case DELEGATA: return "outbound";
			case APPLICATIVA: return "inbound";
			default: return t.getTipo();
		}
	}

	/** Classe dell'esito con la stessa codifica del tracciamento su file (OK, FAULT, KO). */
	private String classifyEsito(String protocollo, int esito) {
		try {
			EsitiProperties ep = EsitiProperties.getInstanceFromProtocolName(this.log, protocollo);
			if(ep.getEsitiCodeOk_senzaFaultApplicativo().contains(esito)) {
				return ResultClass.OK.name();
			}
			if(ep.getEsitiCodeFaultApplicativo().contains(esito)) {
				return ResultClass.FAULT.name();
			}
			return ResultClass.KO.name();
		}catch(Exception t) {
			return "";
		}
	}

	/**
	 * Registra come istogrammi (govway_fase_elaborazione_seconds) le 33 fasi dei tempi di
	 * elaborazione, con le label indicate. Le singole fasi da escludere si configurano come valori
	 * esclusi dell'etichetta {@code phase} (proprieta' {@code ...family.processing.labels.phase.exclude-value}),
	 * gestiti dal {@link LabelFilter}. Invocato dalla persistenza del tracciamento solo quando abilitato
	 * via proprietà del servizio; usa la configurazione effettiva per-servizio ({@code serviceConfig}),
	 * con fallback alla globale. Difensivo: non propaga eccezioni.
	 */
	public void recordTempiElaborazione(TempiElaborazione te, Map<String,String> labels, MetricsConfig serviceConfig) {
		MeterRegistry r = this.registry;
		if(r==null || te==null) {
			return;
		}
		MetricsConfig config = serviceConfig!=null ? serviceConfig : this.metricsConfig;
		if(!config.isEnabled(MetricFamily.PROCESSING, Scope.SERVICE)) {
			return;
		}
		try {
			String [] base = toKeyValues(labels);
			MeterSpec spec = config.getSpec(MetricFamily.PROCESSING, Scope.SERVICE);
			LabelFilter filter = config.getLabelFilter(MetricFamily.PROCESSING, Scope.SERVICE);

			recordFase(r, base, "token", te.getToken(), spec, filter);
			recordFase(r, base, "authentication", te.getAutenticazione(), spec, filter);
			recordFase(r, base, "tokenAuthentication", te.getAutenticazioneToken(), spec, filter);
			recordFase(r, base, "tokenApplicationAuthentication", te.getAutenticazioneApplicativoToken(), spec, filter);
			recordFase(r, base, "authorization", te.getAutorizzazione(), spec, filter);
			recordFase(r, base, "contentAuthorization", te.getAutorizzazioneContenuti(), spec, filter);
			recordFase(r, base, "requestValidation", te.getValidazioneRichiesta(), spec, filter);
			recordFase(r, base, "responseValidation", te.getValidazioneRisposta(), spec, filter);
			recordFase(r, base, "trafficControl_maxRequests", te.getControlloTraffico_maxRequests(), spec, filter);
			recordFase(r, base, "trafficControl_rateLimiting", te.getControlloTraffico_rateLimiting(), spec, filter);
			recordFase(r, base, "requestMessageSecurity", te.getSicurezzaMessaggioRichiesta(), spec, filter);
			recordFase(r, base, "responseMessageSecurity", te.getSicurezzaMessaggioRisposta(), spec, filter);
			recordFase(r, base, "requestAttachmentsHandling", te.getGestioneAttachmentsRichiesta(), spec, filter);
			recordFase(r, base, "responseAttachmentsHandling", te.getGestioneAttachmentsRisposta(), spec, filter);
			recordFase(r, base, "requestApplicationCorrelation", te.getCorrelazioneApplicativaRichiesta(), spec, filter);
			recordFase(r, base, "responseApplicationCorrelation", te.getCorrelazioneApplicativaRisposta(), spec, filter);
			recordFase(r, base, "requestTracing", te.getTracciamentoRichiesta(), spec, filter);
			recordFase(r, base, "responseTracing", te.getTracciamentoRisposta(), spec, filter);
			recordFase(r, base, "dumpRequestInbound", te.getDumpRichiestaIngresso(), spec, filter);
			recordFase(r, base, "dumpRequestOutbound", te.getDumpRichiestaUscita(), spec, filter);
			recordFase(r, base, "dumpResponseInbound", te.getDumpRispostaIngresso(), spec, filter);
			recordFase(r, base, "dumpResponseOutbound", te.getDumpRispostaUscita(), spec, filter);
			recordFase(r, base, "dumpBinaryRequestInbound", te.getDumpBinarioRichiestaIngresso(), spec, filter);
			recordFase(r, base, "dumpBinaryRequestOutbound", te.getDumpBinarioRichiestaUscita(), spec, filter);
			recordFase(r, base, "dumpBinaryResponseInbound", te.getDumpBinarioRispostaIngresso(), spec, filter);
			recordFase(r, base, "dumpBinaryResponseOutbound", te.getDumpBinarioRispostaUscita(), spec, filter);
			recordFase(r, base, "dumpIntegrationManager", te.getDumpIntegrationManager(), spec, filter);
			recordFase(r, base, "responseCachingDigestComputation", te.getResponseCachingCalcoloDigest(), spec, filter);
			recordFase(r, base, "responseCachingReadFromCache", te.getResponseCachingReadFromCache(), spec, filter);
			recordFase(r, base, "responseCachingSaveInCache", te.getResponseCachingSaveInCache(), spec, filter);
			recordFase(r, base, "requestTransformation", te.getTrasformazioneRichiesta(), spec, filter);
			recordFase(r, base, "responseTransformation", te.getTrasformazioneRisposta(), spec, filter);
			recordFase(r, base, "attributeAuthority", te.getAttributeAuthority(), spec, filter);

		}catch(Exception t) {
			this.log.debug("Error while recording processing-times metrics: "+t.getMessage(), t);
		}
	}

	private void recordFase(MeterRegistry r, String[] base, String fase, TempiElaborazioneFunzionalita f, MeterSpec spec, LabelFilter filter) {
		if(f==null) {
			return;
		}
		long lat = f.getLatenza();
		if(lat<0) {
			return;
		}
		String[] t = applyLabelFilter(concat(base, PHASE, fase), filter);
		if(t==null) {
			return;
		}
		recordTimer(r, METRIC_PROCESSING_PHASE_SECONDS, "Latency per processing phase", spec, t, Duration.ofMillis(lat));
	}

	/** Label nella forma chiave1, valore1, chiave2, valore2, ... */
	private static String[] toKeyValues(Map<String,String> labels) {
		if(labels==null || labels.isEmpty()) {
			return new String[0];
		}
		String [] kv = new String[labels.size()*2];
		int i = 0;
		for(Map.Entry<String,String> e : labels.entrySet()) {
			kv[i++] = e.getKey();
			kv[i++] = e.getValue()!=null ? e.getValue() : "";
		}
		return kv;
	}
	private static String[] concat(String[] a, String... b) {
		String [] c = new String[a.length + b.length];
		System.arraycopy(a, 0, c, 0, a.length);
		System.arraycopy(b, 0, c, a.length, b.length);
		return c;
	}

	/** Chiave dei meter in cache: nome della metrica e label (chiave, valore) nell'ordine di costruzione */
	private static final class MeterKey {
		private final String name;
		private final String[] tags;
		private final int hash;
		private MeterKey(String name, String[] tags) {
			this.name = name;
			this.tags = tags;
			this.hash = 31 * name.hashCode() + Arrays.hashCode(tags);
		}
		@Override
		public int hashCode() {
			return this.hash;
		}
		@Override
		public boolean equals(Object o) {
			if(this == o) {
				return true;
			}
			if(!(o instanceof MeterKey)) {
				return false;
			}
			MeterKey k = (MeterKey) o;
			return this.hash == k.hash && this.name.equals(k.name) && Arrays.equals(this.tags, k.tags);
		}
	}

	/*
	 * Meter in cache: il builder (e la registrazione) e' utilizzato solo alla prima occorrenza di nome e label.
	 * Il registry restituisce comunque lo stesso meter per lo stesso identificativo: la cache non cambia le metriche esposte.
	 */
	private Counter counter(MeterRegistry r, String name, String description, String[] tags) {
		MeterKey key = new MeterKey(name, tags);
		Meter m = this.meters.get(key);
		if(m==null) {
			m = this.meters.computeIfAbsent(key, k -> Counter.builder(name)
					.description(description)
					.tags(tags)
					.register(r));
		}
		return (Counter) m;
	}
	/**
	 * Registra la durata su ciascun tipo di esposizione della spec: con un solo tipo un unico Timer con il nome
	 * originale, con piu' tipi un Timer per tipo di nome {@code <nome>_<tipo>}.
	 */
	private void recordTimer(MeterRegistry r, String name, String description, MeterSpec spec, String[] tags, Duration value) {
		if(spec==null) {
			timer(r, name, description, null, MeterType.HISTOGRAM, tags).record(value);
			return;
		}
		for (MeterType type : spec.getTypes()) {
			timer(r, spec.meterName(name, type), description, spec, type, tags).record(value);
		}
	}
	/** Come {@link #recordTimer} per le distribuzioni non temporali (byte). */
	private void recordDistributionSummary(MeterRegistry r, String name, String description, String baseUnit, MeterSpec spec, String[] tags, double value) {
		if(spec==null) {
			distributionSummary(r, name, description, baseUnit, null, MeterType.HISTOGRAM, tags).record(value);
			return;
		}
		for (MeterType type : spec.getTypes()) {
			distributionSummary(r, spec.meterName(name, type), description, baseUnit, spec, type, tags).record(value);
		}
	}
	private Timer timer(MeterRegistry r, String name, String description, MeterSpec spec, MeterType type, String[] tags) {
		MeterKey key = new MeterKey(name, tags);
		Meter m = this.meters.get(key);
		if(m==null) {
			m = this.meters.computeIfAbsent(key, k -> {
				Timer.Builder builder = Timer.builder(name)
						.description(description)
						.tags(tags);
				applyDistribution(builder, spec, type);
				return builder.register(r);
			});
		}
		return (Timer) m;
	}
	private DistributionSummary distributionSummary(MeterRegistry r, String name, String description, String baseUnit, MeterSpec spec, MeterType type, String[] tags) {
		MeterKey key = new MeterKey(name, tags);
		Meter m = this.meters.get(key);
		if(m==null) {
			m = this.meters.computeIfAbsent(key, k -> {
				DistributionSummary.Builder builder = DistributionSummary.builder(name)
						.description(description)
						.baseUnit(baseUnit)
						.tags(tags);
				applyDistribution(builder, spec, type);
				return builder.register(r);
			});
		}
		return (DistributionSummary) m;
	}

	/** Applica tipo, bucket (ms), percentili e statistica al Timer: histogram=SLO, quantile=percentili, summary=count/sum. */
	private static void applyDistribution(Timer.Builder builder, MeterSpec spec, MeterType type) {
		if(type==MeterType.QUANTILE) {
			if(spec!=null && spec.hasPercentiles()) {
				builder.publishPercentiles(spec.getPercentiles());
			}
		}
		else if(type==MeterType.HISTOGRAM && spec!=null && spec.hasBuckets()) {
			builder.serviceLevelObjectives(toDurations(spec.getBuckets()));
		}
		// SUMMARY: solo count+sum, nessun bucket/percentile

		// Statistica di distribuzione (finestra dei percentili e del _max): solo se configurata, altrimenti default Micrometer
		if(spec!=null) {
			if(spec.getExpirySeconds()!=null) {
				builder.distributionStatisticExpiry(Duration.ofSeconds(spec.getExpirySeconds().longValue()));
			}
			if(spec.getBufferLength()!=null) {
				builder.distributionStatisticBufferLength(spec.getBufferLength());
			}
			if(spec.getPercentilePrecision()!=null) {
				builder.percentilePrecision(spec.getPercentilePrecision());
			}
		}
	}

	/** Applica tipo, bucket (byte), percentili e statistica al DistributionSummary. */
	private static void applyDistribution(DistributionSummary.Builder builder, MeterSpec spec, MeterType type) {
		if(type==MeterType.QUANTILE) {
			if(spec!=null && spec.hasPercentiles()) {
				builder.publishPercentiles(spec.getPercentiles());
			}
		}
		else if(type==MeterType.HISTOGRAM && spec!=null && spec.hasBuckets()) {
			builder.serviceLevelObjectives(spec.getBuckets());
		}
		// SUMMARY: solo count+sum, nessun bucket/percentile

		// Statistica di distribuzione (finestra dei percentili e del _max): solo se configurata, altrimenti default Micrometer
		if(spec!=null) {
			if(spec.getExpirySeconds()!=null) {
				builder.distributionStatisticExpiry(Duration.ofSeconds(spec.getExpirySeconds().longValue()));
			}
			if(spec.getBufferLength()!=null) {
				builder.distributionStatisticBufferLength(spec.getBufferLength());
			}
			if(spec.getPercentilePrecision()!=null) {
				builder.percentilePrecision(spec.getPercentilePrecision());
			}
		}
	}

	/**
	 * Applica il filtro delle etichette all'array di tag (coppie chiave,valore):
	 * <ul>
	 *   <li>se un valore di un'etichetta enumerabile e' tra quelli esclusi ({@code exclude-value}),
	 *       la serie non va registrata e si restituisce {@code null};</li>
	 *   <li>le etichette azzerate ({@code labels.exclude}) vengono portate a {@code ""}.</li>
	 * </ul>
	 * Percorso caldo: con filtro {@link LabelFilter#EMPTY} ritorna l'array originale senza costi.
	 *
	 * @return i tag (eventualmente con valori azzerati), oppure {@code null} se la serie va scartata.
	 */
	private static String[] applyLabelFilter(String[] tags, LabelFilter filter) {
		String[] sNull = null;
		if(filter==null || filter==LabelFilter.EMPTY || tags==null) {
			return tags;
		}
		String[] out = null;
		for (int i=0; i+1<tags.length; i+=2) {
			MetricLabel label = MetricLabel.fromName(tags[i]);
			if(label==null) {
				continue;
			}
			if(filter.isValueDropped(label, tags[i+1])) {
				return sNull;
			}
			if(filter.isLabelBlanked(label)) {
				if(out==null) {
					out = tags.clone();
				}
				out[i+1] = "";
			}
		}
		return (out!=null) ? out : tags;
	}

	/** Converte una lista di bucket in millisecondi in {@link Duration}. */
	private static Duration[] toDurations(double[] ms) {
		Duration[] slo = new Duration[ms.length];
		for (int i=0; i<ms.length; i++) {
			slo[i] = Duration.ofMillis((long) ms[i]);
		}
		return slo;
	}

	// Invocata sia dallo scrape '/metrics' sia dal ciclo di publish di ogni collettore OTLP:
	// synchronized per evitare re-registrazioni concorrenti delle MultiGauge.
	public void refresh() {
		synchronized (this.instanceLock) {
			if(!this.active) {
				// registry chiuso (es. ultima pubblicazione OTLP durante lo shutdown): nulla da aggiornare
				return;
			}
			refreshCacheMetrics();
			refreshHttpPoolMetrics();
			refreshDatasourceMetrics();
		}
	}
	
	/**
	 * Aggiorna il MultiGauge del numero di elementi delle cache leggendo il registro centrale.
	 * Va invocato prima dello scrape (dal MetricsExporter). Economico: solo getItemCount().
	 */
	public void refreshCacheMetrics() {
		MultiGauge mg = this.cacheElements;
		if(mg==null) {
			return;
		}
		try {
			Map<String,Integer> counts = Cache.getItemCountByCache();
			List<MultiGauge.Row<?>> rows = new ArrayList<>();
			for (Map.Entry<String,Integer> e : counts.entrySet()) {
				rows.add(MultiGauge.Row.of(Tags.of("cache", e.getKey()!=null ? e.getKey() : ""), e.getValue()));
			}
			mg.register(rows, true);
		}catch(Exception t) {
			this.log.debug("Error while refreshing cache metrics: "+t.getMessage(), t);
		}
	}

	/**
	 * Aggiorna il MultiGauge dello stato dei pool di connessioni HTTP client, aggregando per
	 * 'mode' (bio/nio) le statistiche di tutti i pool. Va invocato prima dello scrape.
	 */
	private void refreshHttpPoolMetrics() {
		MultiGauge mg = this.httpPoolConnections;
		if(mg==null) {
			return;
		}
		try {
			List<MultiGauge.Row<?>> rows = new ArrayList<>();
			addHttpPoolRows(rows, "bio", org.openspcoop2.pdd.core.connettori.httpcore5.ConnettoreHTTPCOREConnectionManager.getPoolsStats());
			addHttpPoolRows(rows, "nio", org.openspcoop2.pdd.core.connettori.httpcore5.nio.ConnettoreHTTPCOREConnectionManager.getPoolsStats());
			mg.register(rows, true);
		}catch(Exception t) {
			this.log.debug("Error while refreshing http pool metrics: "+t.getMessage(), t);
		}
	}

	/**
	 * Aggiorna il MultiGauge delle connessioni allocate per datasource, con una riga per nome JNDI.
	 * Come nella console di gestione, i datasource gestiti tramite DSUtils vengono letti dal registro
	 * {@link DataSourceFactory}, mentre per i manager che non lo utilizzano (e non delegano ad un altro
	 * manager) vengono sommate le risorse da essi allocate sul datasource configurato.
	 * Va invocato prima dello scrape.
	 */
	private void refreshDatasourceMetrics() {
		MultiGauge mg = this.datasourceConnections;
		if(mg==null) {
			return;
		}
		try {
			Map<String,Integer> counts = new TreeMap<>();
			List<String> jndiNames = DataSourceFactory.getJndiNameDatasources();
			if(jndiNames!=null) {
				for (String jndiName : jndiNames) {
					addDatasourceCount(counts, jndiName, () -> DataSourceFactory.getInstance(jndiName).size());
				}
			}
			addDatasourceCountManagerSenzaDSUtils(counts);
			List<MultiGauge.Row<?>> rows = new ArrayList<>();
			for (Map.Entry<String,Integer> e : counts.entrySet()) {
				rows.add(MultiGauge.Row.of(Tags.of(DATASOURCE, e.getKey()), e.getValue()));
			}
			mg.register(rows, true);
		}catch(Exception t) {
			this.log.debug("Error while refreshing datasource metrics: "+t.getMessage(), t);
		}
	}

	/** Risorse allocate dai manager che non utilizzano DSUtils: non sono visibili nel registro DataSourceFactory. */
	private void addDatasourceCountManagerSenzaDSUtils(Map<String,Integer> counts) {
		OpenSPCoop2Properties prop = OpenSPCoop2Properties.getInstance();
		if(prop==null) {
			return;
		}

		if(!prop.isDSOp2UtilsEnabled()) {
			addDatasourceCount(counts, prop.getJNDIName_DataSource(), () -> (int) len(DBManager.getStatoRisorse()));
		}

		DBTransazioniManager transazioni = DBTransazioniManager.getInstance();
		if(transazioni!=null && !transazioni.useRuntimePdD() && !prop.isTransazioniDatasourceUseDBUtils()) {
			addDatasourceCount(counts, prop::getTransazioniDatasource, () -> (int) len(DBTransazioniManager.getStatoRisorse()));
		}

		DBStatisticheManager statistiche = prop.isStatisticheGenerazioneEnabled() ? DBStatisticheManager.getInstance() : null;
		if(statistiche!=null && !statistiche.useRuntimePdD() && !statistiche.useTransazioni() && !prop.isStatisticheDatasourceUseDBUtils()) {
			addDatasourceCount(counts, prop::getStatisticheDatasource, () -> (int) len(DBStatisticheManager.getStatoRisorse()));
		}

		addDatasourceCountConsegneSenzaDSUtils(counts, prop);
	}

	/** Risorse allocate dai manager delle consegne prese in carico e del servizio di Message Box che non utilizzano DSUtils. */
	private void addDatasourceCountConsegneSenzaDSUtils(Map<String,Integer> counts, OpenSPCoop2Properties prop) {
		if(isManagerDedicato(DBConsegnePreseInCaricoManager.getInstanceSmistatore()) && !prop.isTimerConsegnaContenutiApplicativi_smistatore_runtime_dataSource_useDBUtils()) {
			addDatasourceCount(counts, prop::getTimerConsegnaContenutiApplicativi_smistatore_runtime_dataSource, () -> (int) len(DBConsegnePreseInCaricoManager.getStatoRisorseSmistatore()));
		}
		if(isManagerDedicato(DBConsegnePreseInCaricoManager.getInstanceRuntime()) && !prop.isTimerConsegnaContenutiApplicativi_runtime_dataSource_useDBUtils()) {
			addDatasourceCount(counts, prop::getTimerConsegnaContenutiApplicativi_runtime_dataSource, () -> (int) len(DBConsegnePreseInCaricoManager.getStatoRisorseRuntime()));
		}
		if(isManagerDedicato(DBConsegnePreseInCaricoManager.getInstanceTransazioni()) && !prop.isTimerConsegnaContenutiApplicativi_transazioni_dataSource_useDBUtils()) {
			addDatasourceCount(counts, prop::getTimerConsegnaContenutiApplicativi_transazioni_dataSource, () -> (int) len(DBConsegnePreseInCaricoManager.getStatoRisorseTransazioni()));
		}

		if(isManagerDedicato(DBConsegneMessageBoxManager.getInstanceRuntime()) && !prop.isIntegrationManager_runtime_dataSource_useDBUtils()) {
			addDatasourceCount(counts, prop::getIntegrationManager_runtime_dataSource, () -> (int) len(DBConsegneMessageBoxManager.getStatoRisorse_runtime()));
		}
		if(isManagerDedicato(DBConsegneMessageBoxManager.getInstanceTransazioni()) && !prop.isIntegrationManager_transazioni_dataSource_useDBUtils()) {
			addDatasourceCount(counts, prop::getIntegrationManager_transazioni_dataSource, () -> (int) len(DBConsegneMessageBoxManager.getStatoRisorse_transazioni()));
		}
	}

	private static boolean isManagerDedicato(DBConsegnePreseInCaricoManager manager) {
		return manager!=null && !manager.useDefaultManager();
	}
	private static boolean isManagerDedicato(DBConsegneMessageBoxManager manager) {
		return manager!=null && !manager.useDefaultManager() && !manager.useConsegnePreseInCaricoManager();
	}

	private void addDatasourceCount(Map<String,Integer> counts, Callable<String> jndiName, Callable<Integer> size) {
		try {
			addDatasourceCount(counts, jndiName.call(), size);
		}catch(Exception t) {
			this.log.debug("Error while reading datasource name: "+t.getMessage(), t);
		}
	}
	private void addDatasourceCount(Map<String,Integer> counts, String jndiName, Callable<Integer> size) {
		if(jndiName==null) {
			return;
		}
		try {
			counts.merge(jndiName, size.call(), Integer::sum);
		}catch(Exception t) {
			this.log.debug("Error while reading allocated connections of datasource '"+jndiName+"': "+t.getMessage(), t);
		}
	}

	/** Somma le PoolStats dei pool di un dato mode ed aggiunge una riga per ciascuno stato (leased/pending/available/max). */
	private static void addHttpPoolRows(List<MultiGauge.Row<?>> rows, String mode, List<PoolStats> pools) {
		long leased = 0;
		long pending = 0;
		long available = 0;
		long max = 0;
		if(pools!=null) {
			for (PoolStats ps : pools) {
				if(ps!=null) {
					leased += ps.getLeased();
					pending += ps.getPending();
					available += ps.getAvailable();
					max += ps.getMax();
				}
			}
		}
		final String STATE = "state";
		rows.add(MultiGauge.Row.of(Tags.of("mode", mode, STATE, "leased"), leased));
		rows.add(MultiGauge.Row.of(Tags.of("mode", mode, STATE, "pending"), pending));
		rows.add(MultiGauge.Row.of(Tags.of("mode", mode, STATE, "available"), available));
		rows.add(MultiGauge.Row.of(Tags.of("mode", mode, STATE, "max"), max));
	}

	/**
	 * Registra gli istogrammi della persistenza del tracciamento su DB (Gruppo slow-log):
	 * la durata totale e i sotto-tempi che la compongono. Invocato dal TracciamentoManager
	 * solo quando lo slow-log è abilitato (i tempi esistono solo in quella modalità).
	 * Difensivo: non propaga eccezioni.
	 */
	public void recordTracciamentoPersistenza(String phase, long totalMs, Map<String,Long> aggregatedComponents, Map<String,Long> detailComponents) {
		MeterRegistry r = this.registry;
		if(r==null) {
			return;
		}
		if(!this.metricsConfig.isEnabled(MetricFamily.PERSISTENCE, Scope.GLOBAL)) {
			return;
		}
		try {
			String [] base = {PHASE, nz(phase)};
			MeterSpec spec = this.metricsConfig.getSpec(MetricFamily.PERSISTENCE, Scope.GLOBAL);
			LabelFilter filter = this.metricsConfig.getLabelFilter(MetricFamily.PERSISTENCE, Scope.GLOBAL);

			if(totalMs>=0) {
				String[] t = applyLabelFilter(base, filter);
				if(t!=null) {
					recordTimer(r, METRIC_TRACING_PERSISTENCE_SECONDS, "Total duration of the tracing persistence to DB", spec, t,
							Duration.ofMillis(totalMs));
				}
			}

			// Componenti aggregate (fillTransaction, checkTraffic, writeDatabase)
			emitTracingComponents(r, METRIC_TRACING_PERSISTENCE_COMPONENTS_SECONDS,
				"Duration of the aggregated tracing persistence components", base, aggregatedComponents, spec, filter);

			// Componenti di dettaglio (tutte le componenti non aggregate)
			emitTracingComponents(r, METRIC_TRACING_PERSISTENCE_COMPONENTS_DETAILS_SECONDS,
				"Duration of the detailed tracing persistence components", base, detailComponents, spec, filter);
		}catch(Exception t) {
			this.log.debug("Error while recording tracing persistence metrics: "+t.getMessage(), t);
		}
	}

	/** Registra un istogramma per ciascuna componente misurata (tag 'component' = nome componente). */
	private void emitTracingComponents(MeterRegistry r, String metricName, String description, String[] base, Map<String,Long> components, MeterSpec spec, LabelFilter filter) {
		if(components==null) {
			return;
		}
		for (Map.Entry<String,Long> e : components.entrySet()) {
			if(e.getValue()!=null && e.getValue().longValue()>=0) {
				String[] t = applyLabelFilter(concat(base, COMPONENT, e.getKey()), filter);
				if(t!=null) {
					recordTimer(r, metricName, description, spec, t, Duration.ofMillis(e.getValue().longValue()));
				}
			}
		}
	}

	
	private String convertSeverity(int severity) {
		try {
			return SeveritaConverter.toSeverita(severity).getValue();
		}catch(Exception t) {
			return String.valueOf(severity);
		}
	}
	/**
	 * Registra il conteggio degli eventi (govway_eventi_total) per tipo/codice/severita/nodo.
	 * Invocato dal GestoreEventi ad ogni evento persistito. Difensivo: non propaga eccezioni.
	 */
	public void recordEvento(String tipo, String codice, int severita, String clusterId) {
		MeterRegistry r = this.registry;
		if(r==null) {
			return;
		}
		if(!this.metricsConfig.isEnabled(MetricFamily.EVENTS, Scope.GLOBAL)) {
			return;
		}
		try {
			String sev = convertSeverity(severita);
			String[] tags = {"type", nz(tipo), "code", nz(codice), "severity", nz(sev), "cluster_id", nz(clusterId)};
			String[] t = applyLabelFilter(tags, this.metricsConfig.getLabelFilter(MetricFamily.EVENTS, Scope.GLOBAL));
			if(t!=null) {
				counter(r, METRIC_EVENTS_TOTAL, "Number of recorded events", t).increment();
			}
		}catch(Exception t) {
			this.log.debug("Error while recording event metric: "+t.getMessage(), t);
		}
	}

	public void close() {
		List<OtlpMeterRegistry> otlpDaChiudere;
		synchronized (this.instanceLock) {
			this.active = false;
			otlpDaChiudere = new ArrayList<>(this.otlpRegistries);
			this.otlpRegistries.clear();
		}
		// Chiusura dei registry OTLP fuori dal lock: OtlpMeterRegistry.close() attende la pubblicazione in corso, che invoca
		// refresh() e quindi acquisisce lo stesso lock (tenendolo qui si otterrebbe un deadlock durante lo shutdown).
		// La chiusura ferma lo scheduler ed esegue un ultimo flush.
		for (OtlpMeterRegistry otlp : otlpDaChiudere) {
			try {
				otlp.close();
			}catch(Exception t) {
				this.log.debug("Error while closing OTLP registry: "+t.getMessage(), t);
			}
		}
		synchronized (this.instanceLock) {
			this.meters.clear();
			if(this.jvmGcMetrics!=null) {
				this.jvmGcMetrics.close();
				this.jvmGcMetrics = null;
			}
			if(this.prometheusRegistry!=null) {
				this.prometheusRegistry.close();
				this.prometheusRegistry = null;
			}
			if(this.registry!=null) {
				this.registry.close();
				this.registry = null;
			}
			this.cacheElements = null;
			this.httpPoolConnections = null;
			this.datasourceConnections = null;
		}
	}
}
