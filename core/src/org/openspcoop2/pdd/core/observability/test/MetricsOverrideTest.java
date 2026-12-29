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
package org.openspcoop2.pdd.core.observability.test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.openspcoop2.core.constants.TipoPdD;
import org.openspcoop2.core.controllo_traffico.beans.MisurazioniTransazione;
import org.openspcoop2.core.observability.MetricFamily;
import org.openspcoop2.core.observability.MetricFamily.Scope;
import org.openspcoop2.core.observability.MetricLabel;
import org.openspcoop2.core.observability.MetricsConfig;
import org.openspcoop2.pdd.core.observability.GovwayMeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.micrometer.core.instrument.MockClock;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import io.prometheus.metrics.model.registry.PrometheusRegistry;

/**
 * MetricsOverrideTest
 *
 * Verifica l'effetto, sulle metriche effettivamente esposte, della configurazione per-servizio
 * ({@link MetricsConfig#withOverrides}) applicata da {@link GovwayMeterRegistry} allo scope SERVICE:
 * una famiglia disabilitata non produce la metrica per-servizio (l'aggregata resta), un'etichetta
 * azzerata viene esposta a {@code ""}, un valore escluso ({@code exclude-value}) non registra la serie.
 * L'aggregata (scope GLOBAL) usa sempre la configurazione globale e non e' influenzata dall'override.
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class MetricsOverrideTest {

	public static void main(String[] args) throws Exception {
		test();
	}

	private static final Logger LOG = LoggerFactory.getLogger(MetricsOverrideTest.class);
	private static final String P = "observability.metrics.";

	private static final String METRIC_REQUESTS = "govway_requests_total";
	private static final String METRIC_DURATION = "govway_request_duration_seconds";
	private static final String METRIC_SERVICE_REQUESTS = "govway_service_requests_total";
	private static final String METRIC_SERVICE_DURATION = "govway_service_request_duration_seconds";
	private static final String METRIC_SERVICE_SIZE = "govway_service_request_size_bytes";
	private static final String METRIC_PERSISTENCE = "govway_tracing_persistence_seconds";
	private static final String METRIC_PROCESSING = "govway_processing_phase_seconds";
	private static final String METRIC_PERSISTENCE_COMPONENTS = "govway_tracing_persistence_components_seconds";

	private static int verifiche = 0;

	public static void test() throws Exception {
		verifiche = 0;

		famigliaDisabilitataPerServizio();
		labelAzzerataPerServizio();
		valoreEsclusoPerServizio();
		abilitazioneGlobalePerScope();
		fasiPersistenzaEscluse();
		// file locale che annulla il default del file base: valore vuoto e 'none'
		fasiPersistenzaRiattivate("");
		fasiPersistenzaRiattivate(MetricsConfig.NESSUN_FILTRO);
		finestraQuantili();
		tipiMultipli();
		defaultPerServizio();
		// valore vuoto (file) e 'none' (utilizzabile anche tra le Proprieta' della porta, dove il valore e' obbligatorio)
		overridePortaRiabilitaAction("");
		overridePortaRiabilitaAction(MetricsConfig.NESSUN_FILTRO);

		System.out.println("Test override per-servizio delle metriche completato: "+verifiche+" verifiche effettuate");
	}

	/** Disabilitando la famiglia DURATION per il servizio, la metrica per-servizio sparisce ma l'aggregata resta. */
	private static void famigliaDisabilitataPerServizio() throws Exception {
		Map<String,String> o = new HashMap<>();
		o.put(P+"family.duration.enabled", "false");
		String scrape = emitti(o);

		check("aggregata duration presente", true, scrape.contains(METRIC_DURATION));
		check("per-servizio requests presente (famiglia non toccata)", true, scrape.contains(METRIC_SERVICE_REQUESTS));
		check("per-servizio duration ASSENTE (famiglia disabilitata per servizio)", false, scrape.contains(METRIC_SERVICE_DURATION));
	}

	/** Azzerando l'etichetta 'role' sulle requests per-servizio, la serie per-servizio espone role="". */
	private static void labelAzzerataPerServizio() throws Exception {
		Map<String,String> o = new HashMap<>();
		o.put(P+"family.requests.service.labels.exclude", "role");
		String scrape = emitti(o);

		check("per-servizio requests presente", true, scrape.contains(METRIC_SERVICE_REQUESTS));
		// L'etichetta role viene esposta vuota solo per effetto dell'azzeramento (nell'aggregata vale inbound/outbound).
		check("per-servizio requests con role azzerato", true, lineaConTag(scrape, METRIC_SERVICE_REQUESTS, "role=\"\""));
		check("aggregata requests con role valorizzato", true,
				lineaConTag(scrape, METRIC_REQUESTS, "role=\"inbound\"") || lineaConTag(scrape, METRIC_REQUESTS, "role=\"outbound\""));
	}

	/** Escludendo il valore 'in_req' della direzione sulla SIZE per-servizio, quella serie non viene registrata. */
	private static void valoreEsclusoPerServizio() throws Exception {
		Map<String,String> o = new HashMap<>();
		o.put(P+"family.size.service.labels.direction.exclude-value", "in_req");
		String scrape = emitti(o);

		check("per-servizio size presente per altre direzioni", true, lineaConTag(scrape, METRIC_SERVICE_SIZE, "direction=\"out_req\""));
		check("per-servizio size: direction=in_req ESCLUSA", false, lineaConTag(scrape, METRIC_SERVICE_SIZE, "direction=\"in_req\""));
	}

	/** Configurazione globale: 'family.duration.service.enabled=false' toglie solo il dettaglio, 'global' solo l'aggregata. */
	private static void abilitazioneGlobalePerScope() throws Exception {
		Map<String,String> g = new HashMap<>();
		g.put(P+"family.duration.service.enabled", "false");
		String scrape = emitti(g, new HashMap<>(), new MockClock());
		check("global service.enabled=false: aggregata duration presente", true, scrape.contains(METRIC_DURATION+"_"));
		check("global service.enabled=false: per-servizio duration ASSENTE", false, scrape.contains(METRIC_SERVICE_DURATION));

		Map<String,String> g2 = new HashMap<>();
		g2.put(P+"family.duration.global.enabled", "false");
		String scrape2 = emitti(g2, new HashMap<>(), new MockClock());
		check("global global.enabled=false: aggregata duration ASSENTE", false, scrape2.contains(METRIC_DURATION+"_"));
		check("global global.enabled=false: per-servizio duration presente", true, scrape2.contains(METRIC_SERVICE_DURATION));
	}

	/** Escludendo la fase IN_REQUEST e la componente 'commit' della persistenza, quelle serie non vengono registrate. */
	private static void fasiPersistenzaEscluse() throws Exception {
		Map<String,String> g = new HashMap<>();
		g.put(P+"family.persistence.labels.phase.exclude-value", "IN_REQUEST");
		g.put(P+"family.persistence.labels.component.exclude-value", "commit");
		MockClock clock = new MockClock();
		PrometheusMeterRegistry prom = newProm(clock);
		GovwayMeterRegistry gmr = newGovwayMeterRegistry(composite(prom, clock), config(g));
		Map<String,Long> comp = new LinkedHashMap<>();
		comp.put("fillTransaction", 3L);
		comp.put("commit", 2L);
		gmr.recordTracciamentoPersistenza("IN_REQUEST", 5, comp, comp);
		gmr.recordTracciamentoPersistenza("POST_OUT_RESPONSE", 5, comp, comp);
		String scrape = prom.scrape();

		check("persistence: fase POST_OUT_RESPONSE presente", true, lineaConTag(scrape, METRIC_PERSISTENCE, "phase=\"POST_OUT_RESPONSE\""));
		check("persistence: fase IN_REQUEST ESCLUSA", false, lineaConTag(scrape, METRIC_PERSISTENCE, "phase=\"IN_REQUEST\""));
		check("persistence: componente fillTransaction presente", true, lineaConTag(scrape, METRIC_PERSISTENCE_COMPONENTS, "component=\"fillTransaction\""));
		check("persistence: componente commit ESCLUSA", false, lineaConTag(scrape, METRIC_PERSISTENCE_COMPONENTS, "component=\"commit\""));
	}

	/**
	 * type=quantile con finestra di 10 secondi e una sola sotto-finestra ('expiryS', 'bufferLength'): il
	 * quantile e' valorizzato subito dopo la registrazione e torna a 0 quando la finestra e' trascorsa.
	 */
	private static void finestraQuantili() throws Exception {
		Map<String,String> g = new HashMap<>();
		g.put(P+"family.duration.type", "quantile");
		g.put(P+"duration-percentileMs", "0.5");
		g.put(P+"family.duration.expiryS", "10");
		g.put(P+"family.duration.bufferLength", "1");
		MockClock clock = new MockClock();
		PrometheusMeterRegistry prom = newProm(clock);
		GovwayMeterRegistry gmr = newGovwayMeterRegistry(composite(prom, clock), config(g));
		gmr.recordTransazione(misurazione(), 200, serviceLabels(), null);

		String subito = prom.scrape();
		check("quantile: serie {quantile=0.5} esposta", true, lineaConTag(subito, METRIC_DURATION, "quantile=\"0.5\""));
		check("quantile: valorizzato entro la finestra", true, valoreQuantile(subito) > 0);

		clock.add(java.time.Duration.ofSeconds(11));
		String dopo = prom.scrape();
		check("quantile: azzerato dopo la finestra di 10s", 0.0, valoreQuantile(dopo));
	}

	/**
	 * Tre tipi per le famiglie a distribuzione: ogni metrica e' esposta tre volte, con suffisso _histogram,
	 * _summary e _quantile (senza ripetere l'unita'), e il nome originale non e' piu' esposto.
	 */
	private static void tipiMultipli() throws Exception {
		Map<String,String> g = new HashMap<>();
		for (String fam : new String[] {"duration", "size", "persistence"}) {
			g.put(P+"family."+fam+".type", "histogram,summary,quantile");
		}
		g.put(P+"family.processing.service.type", "histogram,summary,quantile");
		g.put(P+"duration-percentileMs", "0.5,0.95");
		g.put(P+"size-percentileByte", "0.5,0.95");
		g.put(P+"persistence-percentileMs", "0.5,0.95");
		g.put(P+"processing-percentileMs", "0.5,0.95");
		MockClock clock = new MockClock();
		PrometheusMeterRegistry prom = newProm(clock);
		GovwayMeterRegistry gmr = newGovwayMeterRegistry(composite(prom, clock), config(g));
		gmr.recordTransazione(misurazione(), 200, serviceLabels(), null);
		gmr.recordTempiElaborazione(tempiElaborazione(), processingLabels(), null);
		Map<String,Long> comp = new LinkedHashMap<>();
		comp.put("fillTransaction", 3L);
		gmr.recordTracciamentoPersistenza("POST_OUT_RESPONSE", 5, comp, comp);
		String scrape = prom.scrape();

		String[][] attese = {
				{METRIC_DURATION, "duration"}, {METRIC_SERVICE_DURATION, "duration per-servizio"},
				{"govway_request_size_bytes", "size"}, {METRIC_SERVICE_SIZE, "size per-servizio"},
				{METRIC_PROCESSING, "processing"}, {METRIC_PERSISTENCE, "persistence"}};
		for (String[] a : attese) {
			String m = a[0];
			check("multi "+a[1]+": _histogram_bucket", true, scrape.contains("\n"+m+"_histogram_bucket{"));
			check("multi "+a[1]+": _summary_count", true, scrape.contains("\n"+m+"_summary_count{"));
			check("multi "+a[1]+": _summary senza bucket", false, scrape.contains("\n"+m+"_summary_bucket{"));
			check("multi "+a[1]+": _quantile{quantile=0.95}", true, lineaConTag(scrape, m+"_quantile{", "quantile=\"0.95\""));
			check("multi "+a[1]+": nome originale non esposto", false, scrape.contains("\n"+m+"_bucket{") || scrape.contains("\n"+m+"_count{"));
			check("multi "+a[1]+": unita' non ripetuta", false, scrape.contains(m+"_histogram_seconds") || scrape.contains(m+"_histogram_bytes"));
		}
	}

	/**
	 * Default per-servizio del file base 'govway.observability.properties': distribuzioni per servizio summary,
	 * etichetta action azzerata, niente fase 'gateway' ne' direzioni out_req/in_resp, persistenza solo POST_OUT_RESPONSE,
	 * famiglia 'processing' disabilitata (se riabilitata: summary con action azzerata).
	 * Le metriche aggregate non sono toccate.
	 */
	private static void defaultPerServizio() throws Exception {
		MetricsConfig global = MetricsConfig.fromGlobal(LOG, fileBase()::get);
		MockClock clock = new MockClock();
		PrometheusMeterRegistry prom = newProm(clock);
		GovwayMeterRegistry gmr = newGovwayMeterRegistry(composite(prom, clock), global);
		gmr.recordTransazione(misurazione(), 200, serviceLabels(), null);
		gmr.recordTempiElaborazione(tempiElaborazione(), processingLabels(), null);
		Map<String,Long> comp = new LinkedHashMap<>();
		comp.put("fillTransaction", 3L);
		for (String fase : new String[] {"IN_REQUEST", "OUT_REQUEST", "OUT_RESPONSE", "POST_OUT_RESPONSE"}) {
			gmr.recordTracciamentoPersistenza(fase, 5, comp, comp);
		}
		String scrape = prom.scrape();

		// tipo summary per servizio, istogramma sull'aggregata
		check("default: duration per-servizio summary (count)", true, scrape.contains(METRIC_SERVICE_DURATION+"_count{"));
		check("default: duration per-servizio senza bucket", false, scrape.contains(METRIC_SERVICE_DURATION+"_bucket{"));
		check("default: size per-servizio senza bucket", false, scrape.contains(METRIC_SERVICE_SIZE+"_bucket{"));
		check("default: processing disabilitata", false, scrape.contains(METRIC_PROCESSING));
		check("default: duration aggregata con bucket", true, scrape.contains(METRIC_DURATION+"_bucket{"));
		// action azzerata per servizio
		for (String m : new String[] {METRIC_SERVICE_REQUESTS, METRIC_SERVICE_DURATION, METRIC_SERVICE_SIZE}) {
			check("default: "+m+" con action azzerata", true, lineaConTag(scrape, m, "action=\"\""));
			check("default: "+m+" senza action valorizzata", false, lineaConTag(scrape, m, "action=\"azione\""));
		}
		// fasi della durata per servizio
		check("default: duration per-servizio phase=total", true, lineaConTag(scrape, METRIC_SERVICE_DURATION, "phase=\"total\""));
		check("default: duration per-servizio phase=service", true, lineaConTag(scrape, METRIC_SERVICE_DURATION, "phase=\"service\""));
		check("default: duration per-servizio senza phase=gateway", false, lineaConTag(scrape, METRIC_SERVICE_DURATION, "phase=\"gateway\""));
		check("default: duration aggregata con phase=gateway", true, lineaConTag(scrape, METRIC_DURATION+"_", "phase=\"gateway\""));
		// direzioni della dimensione per servizio
		check("default: size per-servizio in_req", true, lineaConTag(scrape, METRIC_SERVICE_SIZE, "direction=\"in_req\""));
		check("default: size per-servizio out_resp", true, lineaConTag(scrape, METRIC_SERVICE_SIZE, "direction=\"out_resp\""));
		check("default: size per-servizio senza out_req", false, lineaConTag(scrape, METRIC_SERVICE_SIZE, "direction=\"out_req\""));
		check("default: size per-servizio senza in_resp", false, lineaConTag(scrape, METRIC_SERVICE_SIZE, "direction=\"in_resp\""));
		check("default: size aggregata con out_req", true, lineaConTag(scrape, "govway_request_size_bytes_", "direction=\"out_req\""));
		// persistenza: solo POST_OUT_RESPONSE
		check("default: persistence POST_OUT_RESPONSE", true, lineaConTag(scrape, METRIC_PERSISTENCE+"_", "phase=\"POST_OUT_RESPONSE\""));
		for (String fase : new String[] {"IN_REQUEST", "OUT_REQUEST", "OUT_RESPONSE"}) {
			check("default: persistence senza "+fase, false, lineaConTag(scrape, METRIC_PERSISTENCE, "phase=\""+fase+"\""));
		}

		// processing riabilitata con la sola chiave di famiglia: valgono gli altri default di scope 'service'
		Map<String,String> base = fileBase();
		base.put(P+"family.processing.enabled", "true");
		MetricsConfig conProcessing = MetricsConfig.fromGlobal(LOG, base::get);
		PrometheusMeterRegistry prom2 = newProm(clock);
		GovwayMeterRegistry gmr2 = newGovwayMeterRegistry(composite(prom2, clock), conProcessing);
		gmr2.recordTempiElaborazione(tempiElaborazione(), processingLabels(), null);
		String scrape2 = prom2.scrape();
		check("processing abilitata: summary (count)", true, scrape2.contains(METRIC_PROCESSING+"_count{"));
		check("processing abilitata: senza bucket", false, scrape2.contains(METRIC_PROCESSING+"_bucket{"));
		check("processing abilitata: action azzerata", true, lineaConTag(scrape2, METRIC_PROCESSING, "action=\"\""));
		check("processing abilitata: senza action valorizzata", false, lineaConTag(scrape2, METRIC_PROCESSING, "action=\"azione\""));
	}

	/** Sulla porta una chiave con scope presente ma vuota annulla il default: l'etichetta action torna valorizzata. */
	private static void overridePortaRiabilitaAction(String annulla) throws Exception {
		MetricsConfig global = MetricsConfig.fromGlobal(LOG, fileBase()::get);
		Map<String,String> o = new HashMap<>();
		o.put(P+"family.requests.service.labels.exclude", annulla);
		MetricsConfig service = global.withOverrides(LOG, o::get);
		MockClock clock = new MockClock();
		PrometheusMeterRegistry prom = newProm(clock);
		GovwayMeterRegistry gmr = newGovwayMeterRegistry(composite(prom, clock), global);
		gmr.recordTransazione(misurazione(), 200, serviceLabels(), service);
		String scrape = prom.scrape();
		check("override porta ["+annulla+"]: requests per-servizio con action valorizzata", true, lineaConTag(scrape, METRIC_SERVICE_REQUESTS, "action=\"azione\""));
		check("override porta ["+annulla+"]: duration per-servizio ancora con action azzerata", true, lineaConTag(scrape, METRIC_SERVICE_DURATION, "action=\"\""));
	}

	/**
	 * Il file base registra la persistenza del tracciamento solo per POST_OUT_RESPONSE; un file locale che ridefinisce
	 * il filtro con valore vuoto o con 'none' riattiva tutte le fasi (es. il file della testsuite).
	 */
	private static void fasiPersistenzaRiattivate(String annulla) throws Exception {
		Map<String,String> props = fileBase();
		check("file base: fase IN_REQUEST esclusa per default", true,
				MetricsConfig.fromGlobal(LOG, props::get).getLabelFilter(MetricFamily.PERSISTENCE, Scope.GLOBAL).isValueDropped(MetricLabel.PHASE, "IN_REQUEST"));
		props.put(P+"family.persistence.labels.phase.exclude-value", annulla);
		MockClock clock = new MockClock();
		PrometheusMeterRegistry prom = newProm(clock);
		GovwayMeterRegistry gmr = newGovwayMeterRegistry(composite(prom, clock), MetricsConfig.fromGlobal(LOG, props::get));
		Map<String,Long> comp = new LinkedHashMap<>();
		comp.put("fillTransaction", 3L);
		for (String fase : new String[] {"IN_REQUEST", "OUT_REQUEST", "OUT_RESPONSE", "POST_OUT_RESPONSE"}) {
			gmr.recordTracciamentoPersistenza(fase, 5, comp, comp);
		}
		String scrape = prom.scrape();
		for (String fase : new String[] {"IN_REQUEST", "OUT_REQUEST", "OUT_RESPONSE", "POST_OUT_RESPONSE"}) {
			check("persistence ["+annulla+"]: fase "+fase+" riattivata", true, lineaConTag(scrape, METRIC_PERSISTENCE, "phase=\""+fase+"\""));
		}
	}

	/** Proprieta' del file base 'govway.observability.properties' del repository. */
	private static Map<String,String> fileBase() throws Exception {
		String rel = "deploy/properties/govway.observability.properties";
		java.io.File f = null;
		for (String c : new String[] {System.getProperty("govway.observability.properties.base", ""), rel, "core/"+rel, "../core/"+rel}) {
			if(c!=null && !c.isEmpty() && new java.io.File(c).isFile()) {
				f = new java.io.File(c);
				break;
			}
		}
		if(f==null) {
			throw new Exception("File base govway.observability.properties non trovato (impostare -Dgovway.observability.properties.base)");
		}
		java.util.Properties p = new java.util.Properties();
		try(java.io.InputStream is = new java.io.FileInputStream(f)){
			p.load(is);
		}
		Map<String,String> m = new HashMap<>();
		for (String k : p.stringPropertyNames()) {
			m.put(k, p.getProperty(k));
		}
		return m;
	}

	private static org.openspcoop2.core.transazioni.utils.TempiElaborazione tempiElaborazione() {
		org.openspcoop2.core.transazioni.utils.TempiElaborazione te = new org.openspcoop2.core.transazioni.utils.TempiElaborazione();
		org.openspcoop2.core.transazioni.utils.TempiElaborazioneFunzionalita f = new org.openspcoop2.core.transazioni.utils.TempiElaborazioneFunzionalita();
		f.setDataIngresso(new Date(1_000_000L));
		f.setDataUscita(new Date(1_000_004L));
		te.setAutorizzazione(f);
		return te;
	}
	private static Map<String,String> processingLabels() {
		Map<String,String> l = new LinkedHashMap<>();
		l.put("role", "inbound");
		l.putAll(serviceLabels());
		return l;
	}

	/** Valore del quantile 0.5 della fase 'total' sull'aggregata (prima riga trovata). */
	private static double valoreQuantile(String scrape) {
		for (String riga : scrape.split("\n")) {
			if(riga.startsWith(METRIC_DURATION+"{") && riga.contains("phase=\"total\"") && riga.contains("quantile=\"0.5\"")) {
				return Double.parseDouble(riga.substring(riga.lastIndexOf(' ')+1));
			}
		}
		return -1;
	}

	// ---- Harness ----

	/**
	 * Registra una transazione con label di servizio applicando l'override indicato alla sola
	 * configurazione di SERVICE, e restituisce lo scrape Prometheus.
	 */
	private static String emitti(Map<String,String> overrideProps) throws Exception {
		return emitti(new HashMap<>(), overrideProps, new MockClock());
	}

	/**
	 * Come {@link #emitti(Map)}, con proprieta' globali aggiuntive (sovrapposte ai bucket di default).
	 */
	private static String emitti(Map<String,String> globalProps, Map<String,String> overrideProps, MockClock clock) throws Exception {
		PrometheusMeterRegistry prom = newProm(clock);

		MetricsConfig global = config(globalProps);
		MetricsConfig service = global.withOverrides(LOG, overrideProps::get);

		GovwayMeterRegistry gmr = newGovwayMeterRegistry(composite(prom, clock), global);
		gmr.recordTransazione(misurazione(), 200, serviceLabels(), service);

		return prom.scrape();
	}

	private static PrometheusMeterRegistry newProm(MockClock clock) {
		PrometheusMeterRegistry prom = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT, new PrometheusRegistry(), clock);
		GovwayMeterRegistry.configurePrometheusRegistry(prom);
		return prom;
	}
	private static CompositeMeterRegistry composite(PrometheusMeterRegistry prom, MockClock clock) {
		CompositeMeterRegistry composite = new CompositeMeterRegistry(clock);
		composite.add(prom);
		return composite;
	}

	/** Configurazione globale: bucket di default (come il file base) piu' le proprieta' indicate. */
	private static MetricsConfig config(Map<String,String> extra) throws Exception {
		Map<String,String> props = new HashMap<>();
		props.put(P+"duration-slotMs",    "5,10,25,50,100,250,500,1000,2500,5000,10000");
		props.put(P+"size-slotByte",      "256,1024,4096,16384,65536,262144,1048576,4194304,16777216");
		props.put(P+"processing-slotMs",  "5,10,25,50,100,250,500,1000,2500,5000,10000");
		props.put(P+"persistence-slotMs", "5,10,25,50,100,250,500,1000,2500,5000,10000");
		props.putAll(extra);
		return MetricsConfig.fromGlobal(LOG, props::get);
	}

	private static GovwayMeterRegistry newGovwayMeterRegistry(CompositeMeterRegistry composite, MetricsConfig global) throws Exception {
		Constructor<GovwayMeterRegistry> c = GovwayMeterRegistry.class.getDeclaredConstructor(Logger.class);
		c.setAccessible(true);
		GovwayMeterRegistry gmr = c.newInstance(LOG);
		setField(gmr, "registry", composite);
		setField(gmr, "metricsConfig", global);
		setField(gmr, "active", true);
		return gmr;
	}
	private static void setField(Object o, String name, Object value) throws Exception {
		Field f = GovwayMeterRegistry.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

	private static MisurazioniTransazione misurazione() {
		MisurazioniTransazione m = new MisurazioniTransazione();
		m.setProtocollo("trasparente");
		m.setEsitoTransazione(0);
		m.setTipoPdD(TipoPdD.APPLICATIVA);
		long t0 = 1_000_000L;
		m.setDataIngressoRichiesta(new Date(t0));
		m.setDataUscitaRichiesta(new Date(t0 + 2));
		m.setDataIngressoRisposta(new Date(t0 + 5));
		m.setDataUscitaRisposta(new Date(t0 + 7));
		m.setRichiestaIngressoBytes(100L);
		m.setRichiestaUscitaBytes(120L);
		m.setRispostaIngressoBytes(200L);
		m.setRispostaUscitaBytes(220L);
		return m;
	}
	private static Map<String,String> serviceLabels() {
		Map<String,String> l = new LinkedHashMap<>();
		l.put("interface_id", "gw_ENTE/gw_Servizio/v1");
		l.put("group", "Predefinito");
		l.put("provider_type", "gw");
		l.put("provider", "ENTE");
		l.put("service", "Servizio");
		l.put("service_version", "1");
		l.put("action", "azione");
		l.put("tags", "");
		return l;
	}

	/** Esiste almeno una riga dello scrape che riguarda la metrica indicata e contiene il tag indicato. */
	private static boolean lineaConTag(String scrape, String metrica, String tag) {
		for (String riga : scrape.split("\n")) {
			if(riga.startsWith(metrica) && riga.contains(tag)) {
				return true;
			}
		}
		return false;
	}

	private static void check(String nome, Object atteso, Object ottenuto) throws Exception {
		String a = String.valueOf(atteso);
		String o = String.valueOf(ottenuto);
		if(!a.equals(o)) {
			throw new Exception("Verifica '"+nome+"' fallita: atteso <"+a+"> ottenuto <"+o+">");
		}
		verifiche++;
	}
}
