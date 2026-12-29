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

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.openspcoop2.core.observability.MetricFamily;
import org.openspcoop2.core.observability.MetricFamily.Scope;
import org.openspcoop2.core.observability.MetricLabel;
import org.openspcoop2.core.observability.MetricsConfig;
import org.openspcoop2.core.observability.MetricsConfig.LabelFilter;
import org.openspcoop2.core.observability.MeterSpec;
import org.openspcoop2.core.observability.MeterType;
import org.openspcoop2.utils.UtilsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MetricsConfigTest
 *
 * Verifica il parsing, la risoluzione (famiglia vs famiglia+scope) e la validazione delle proprieta'
 * di {@link MetricsConfig}: abilitazione delle famiglie, tipo/bucket/percentili degli istogrammi,
 * filtri delle etichette ({@code labels.exclude}, {@code labels.<label>.exclude-value}), politiche
 * d'errore opposte di {@link MetricsConfig#fromGlobal} (fail-fast) e {@link MetricsConfig#withOverrides}
 * (warn e mantieni il valore globale).
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class MetricsConfigTest {

	public static void main(String[] args) throws Exception {
		test();
	}

	private static final Logger LOG = LoggerFactory.getLogger(MetricsConfigTest.class);
	private static final String P = "observability.metrics.";

	private static int verifiche = 0;

	public static void test() throws Exception {
		verifiche = 0;

		defaultConfig();
		abilitazioneFamiglie();
		tipoIstogramma();
		bucketEPercentili();
		excludeLabel();
		excludeValue();
		risoluzioneScope();
		override();
		abilitazionePerScope();
		excludeValuePerFamiglia();
		statisticaDistribuzione();
		tipiMultipli();
		dettaglioDefault();
		serializzazione();

		System.out.println("Test configurazione metriche completato: "+verifiche+" verifiche effettuate");
	}

	// ---- 1) Default ----

	private static void defaultConfig() throws Exception {
		MetricsConfig c = fromGlobal(new HashMap<>());
		// Tutte le famiglie abilitate
		for (MetricFamily f : MetricFamily.values()) {
			check("default: "+f.getKey()+" abilitata", true, c.isEnabled(f));
		}
		// Famiglie a distribuzione: tipo di default HISTOGRAM, nessun bucket configurato
		MeterSpec duration = c.getSpec(MetricFamily.DURATION, Scope.GLOBAL);
		check("default: DURATION tipo HISTOGRAM", MeterType.HISTOGRAM, duration.getType());
		check("default: DURATION senza bucket", false, duration.hasBuckets());
		// Famiglia non a distribuzione: nessuna spec
		check("default: REQUESTS senza spec", null, c.getSpec(MetricFamily.REQUESTS, Scope.GLOBAL));
		// Nessun filtro
		check("default: nessuna label azzerata", true, c.getLabelFilter(MetricFamily.REQUESTS, Scope.GLOBAL).getBlankedLabels().isEmpty());
	}

	// ---- 2) Abilitazione famiglie ----

	private static void abilitazioneFamiglie() throws Exception {
		Map<String,String> p = new HashMap<>();
		p.put(kEnabled(MetricFamily.JVM), "false");
		p.put(kEnabled(MetricFamily.EVENTS), "false");
		MetricsConfig c = fromGlobal(p);
		check("enabled=false: JVM disabilitata", false, c.isEnabled(MetricFamily.JVM));
		check("enabled=false: EVENTS disabilitata", false, c.isEnabled(MetricFamily.EVENTS));
		check("enabled=false: DURATION resta abilitata", true, c.isEnabled(MetricFamily.DURATION));
		// Valore booleano non valido -> fail-fast
		Map<String,String> bad = new HashMap<>();
		bad.put(kEnabled(MetricFamily.JVM), "si");
		checkThrows("enabled non booleano -> throw", bad);
	}

	// ---- 3) Tipo istogramma ----

	private static void tipoIstogramma() throws Exception {
		// summary
		Map<String,String> s = new HashMap<>();
		s.put(kType(MetricFamily.DURATION), "summary");
		check("type=summary", MeterType.SUMMARY, fromGlobal(s).getSpec(MetricFamily.DURATION, Scope.GLOBAL).getType());

		// quantile senza percentili -> fail-fast
		Map<String,String> q = new HashMap<>();
		q.put(kType(MetricFamily.DURATION), "quantile");
		checkThrows("type=quantile senza percentili -> throw", q);

		// quantile con percentili -> ok
		Map<String,String> qok = new HashMap<>();
		qok.put(kType(MetricFamily.DURATION), "quantile");
		qok.put(kPercentile(MetricFamily.DURATION), "0.5,0.95,0.99");
		MeterSpec spec = fromGlobal(qok).getSpec(MetricFamily.DURATION, Scope.GLOBAL);
		check("type=quantile con percentili: tipo", MeterType.QUANTILE, spec.getType());
		check("type=quantile con percentili: presenti", true, spec.hasPercentiles());

		// type non valido -> fail-fast
		Map<String,String> bad = new HashMap<>();
		bad.put(kType(MetricFamily.DURATION), "gauge");
		checkThrows("type non valido -> throw", bad);

		// type su famiglia non a distribuzione (REQUESTS, counter) -> fail-fast
		Map<String,String> nd = new HashMap<>();
		nd.put(kType(MetricFamily.REQUESTS), "histogram");
		checkThrows("type su famiglia non a distribuzione -> throw", nd);
	}

	// ---- 4) Bucket e percentili ----

	private static void bucketEPercentili() throws Exception {
		// bucket globali
		Map<String,String> p = new HashMap<>();
		p.put(kSlotMs(MetricFamily.DURATION), "5,10,100");
		MetricsConfig c = fromGlobal(p);
		check("bucket globali DURATION", "[5.0, 10.0, 100.0]", Arrays.toString(c.getSpec(MetricFamily.DURATION, Scope.GLOBAL).getBuckets()));
		check("bucket globali ereditati su SERVICE", "[5.0, 10.0, 100.0]", Arrays.toString(c.getSpec(MetricFamily.DURATION, Scope.SERVICE).getBuckets()));

		// override scoped: SERVICE ridefinisce, GLOBAL resta
		Map<String,String> ps = new HashMap<>();
		ps.put(kSlotMs(MetricFamily.DURATION), "5,10,100");
		ps.put(kSlotMsScoped(MetricFamily.DURATION, Scope.SERVICE), "1,2");
		MetricsConfig cs = fromGlobal(ps);
		check("bucket scoped: SERVICE ridefinito", "[1.0, 2.0]", Arrays.toString(cs.getSpec(MetricFamily.DURATION, Scope.SERVICE).getBuckets()));
		check("bucket scoped: GLOBAL invariato", "[5.0, 10.0, 100.0]", Arrays.toString(cs.getSpec(MetricFamily.DURATION, Scope.GLOBAL).getBuckets()));

		// unita' byte per SIZE
		Map<String,String> pb = new HashMap<>();
		pb.put(kSlotByte(MetricFamily.SIZE), "256,1024");
		check("bucket byte SIZE", "[256.0, 1024.0]", Arrays.toString(fromGlobal(pb).getSpec(MetricFamily.SIZE, Scope.GLOBAL).getBuckets()));

		// bucket non valido (<=0) -> fail-fast
		Map<String,String> neg = new HashMap<>();
		neg.put(kSlotMs(MetricFamily.DURATION), "5,-1,10");
		checkThrows("bucket <=0 -> throw", neg);
		// bucket non numerico -> fail-fast
		Map<String,String> nan = new HashMap<>();
		nan.put(kSlotMs(MetricFamily.DURATION), "5,x,10");
		checkThrows("bucket non numerico -> throw", nan);
		// percentile fuori (0,1) -> fail-fast
		Map<String,String> pc = new HashMap<>();
		pc.put(kType(MetricFamily.DURATION), "quantile");
		pc.put(kPercentile(MetricFamily.DURATION), "0.5,1.5");
		checkThrows("percentile fuori (0,1) -> throw", pc);
	}

	// ---- 5) labels.exclude (azzeramento) ----

	private static void excludeLabel() throws Exception {
		Map<String,String> p = new HashMap<>();
		p.put(kExclude(MetricFamily.REQUESTS), "role,protocol");
		LabelFilter f = fromGlobal(p).getLabelFilter(MetricFamily.REQUESTS, Scope.GLOBAL);
		check("exclude: role azzerata", true, f.isLabelBlanked(MetricLabel.ROLE));
		check("exclude: protocol azzerata", true, f.isLabelBlanked(MetricLabel.PROTOCOL));
		check("exclude: result_class non azzerata", false, f.isLabelBlanked(MetricLabel.RESULT_CLASS));

		// etichetta sconosciuta -> fail-fast
		Map<String,String> bad = new HashMap<>();
		bad.put(kExclude(MetricFamily.REQUESTS), "role,nonEsiste");
		checkThrows("exclude label sconosciuta -> throw", bad);
	}

	// ---- 6) labels.<label>.exclude-value (esclusione valori) ----

	private static void excludeValue() throws Exception {
		// enumerabile valida: phase su processing
		Map<String,String> p = new HashMap<>();
		p.put(kExcludeValue(MetricFamily.PROCESSING, MetricLabel.PHASE), "token,authentication");
		LabelFilter f = fromGlobal(p).getLabelFilter(MetricFamily.PROCESSING, Scope.SERVICE);
		check("exclude-value: phase=token esclusa", true, f.isValueDropped(MetricLabel.PHASE, "token"));
		check("exclude-value: phase=authorization non esclusa", false, f.isValueDropped(MetricLabel.PHASE, "authorization"));

		// direction su size
		Map<String,String> pd = new HashMap<>();
		pd.put(kExcludeValue(MetricFamily.SIZE, MetricLabel.DIRECTION), "in_req");
		check("exclude-value: direction=in_req esclusa", true,
				fromGlobal(pd).getLabelFilter(MetricFamily.SIZE, Scope.GLOBAL).isValueDropped(MetricLabel.DIRECTION, "in_req"));

		// valore non valido per label enumerabile con dominio noto -> fail-fast
		Map<String,String> bad = new HashMap<>();
		bad.put(kExcludeValue(MetricFamily.PROCESSING, MetricLabel.PHASE), "token,nonEsiste");
		checkThrows("exclude-value valore non valido -> throw", bad);

		// exclude-value su label NON enumerabile -> fail-fast
		Map<String,String> ne = new HashMap<>();
		ne.put(kExcludeValue(MetricFamily.REQUESTS, MetricLabel.ROLE), "inbound");
		checkThrows("exclude-value su label non enumerabile -> throw", ne);
	}

	// ---- 7) Risoluzione famiglia vs famiglia+scope ----

	private static void risoluzioneScope() throws Exception {
		// sostituzione completa: scope ridefinisce, non fa merge
		Map<String,String> p = new HashMap<>();
		p.put(kExclude(MetricFamily.DURATION), "role");
		p.put(kExcludeScoped(MetricFamily.DURATION, Scope.SERVICE), "protocol");
		MetricsConfig c = fromGlobal(p);
		LabelFilter g = c.getLabelFilter(MetricFamily.DURATION, Scope.GLOBAL);
		LabelFilter s = c.getLabelFilter(MetricFamily.DURATION, Scope.SERVICE);
		check("scope: GLOBAL azzera role", true, g.isLabelBlanked(MetricLabel.ROLE));
		check("scope: GLOBAL non azzera protocol", false, g.isLabelBlanked(MetricLabel.PROTOCOL));
		check("scope: SERVICE azzera protocol (sostituzione completa)", true, s.isLabelBlanked(MetricLabel.PROTOCOL));
		check("scope: SERVICE non eredita role", false, s.isLabelBlanked(MetricLabel.ROLE));

		// presente-ma-vuoto a livello scope azzera il livello famiglia
		Map<String,String> pe = new HashMap<>();
		pe.put(kExclude(MetricFamily.DURATION), "role");
		pe.put(kExcludeScoped(MetricFamily.DURATION, Scope.SERVICE), "");
		MetricsConfig ce = fromGlobal(pe);
		check("scope vuoto: SERVICE non azzera nulla", true, ce.getLabelFilter(MetricFamily.DURATION, Scope.SERVICE).getBlankedLabels().isEmpty());
		check("scope vuoto: GLOBAL mantiene role", true, ce.getLabelFilter(MetricFamily.DURATION, Scope.GLOBAL).isLabelBlanked(MetricLabel.ROLE));

		// 'none' equivale al vuoto (maiuscole e spazi ammessi), per labels.exclude e per exclude-value
		Map<String,String> pn = new HashMap<>();
		pn.put(kExclude(MetricFamily.DURATION), "role");
		pn.put(kExcludeScoped(MetricFamily.DURATION, Scope.SERVICE), " NONE ");
		pn.put(kExcludeValue(MetricFamily.DURATION, MetricLabel.PHASE), "gateway");
		pn.put(kExcludeValueScoped(MetricFamily.DURATION, Scope.SERVICE, MetricLabel.PHASE), MetricsConfig.NESSUN_FILTRO);
		MetricsConfig cn = fromGlobal(pn);
		check("scope none: SERVICE non azzera nulla", true, cn.getLabelFilter(MetricFamily.DURATION, Scope.SERVICE).getBlankedLabels().isEmpty());
		check("scope none: GLOBAL mantiene role", true, cn.getLabelFilter(MetricFamily.DURATION, Scope.GLOBAL).isLabelBlanked(MetricLabel.ROLE));
		check("scope none: SERVICE non esclude la fase gateway", false, cn.getLabelFilter(MetricFamily.DURATION, Scope.SERVICE).isValueDropped(MetricLabel.PHASE, "gateway"));
		check("scope none: GLOBAL esclude la fase gateway", true, cn.getLabelFilter(MetricFamily.DURATION, Scope.GLOBAL).isValueDropped(MetricLabel.PHASE, "gateway"));

		// 'none' non puo' essere combinato con altri valori
		Map<String,String> pnc = new HashMap<>();
		pnc.put(kExcludeScoped(MetricFamily.DURATION, Scope.SERVICE), "none,role");
		checkThrows("labels.exclude 'none' insieme ad altri valori -> throw", pnc);
		Map<String,String> pnv = new HashMap<>();
		pnv.put(kExcludeValue(MetricFamily.DURATION, MetricLabel.PHASE), "gateway,none");
		checkThrows("exclude-value 'none' insieme ad altri valori -> throw", pnv);
	}

	// ---- 8) withOverrides (override per-servizio) ----

	private static void override() throws Exception {
		MetricsConfig base = fromGlobal(new HashMap<>());

		// override di enabled
		Map<String,String> o1 = new HashMap<>();
		o1.put(kEnabled(MetricFamily.DURATION), "false");
		MetricsConfig c1 = base.withOverrides(LOG, o1::get);
		check("override: DURATION disabilitata", false, c1.isEnabled(MetricFamily.DURATION));
		check("override: base invariata (copy-on-write)", true, base.isEnabled(MetricFamily.DURATION));

		// override di un filtro label
		Map<String,String> o2 = new HashMap<>();
		o2.put(kExclude(MetricFamily.REQUESTS), "role");
		check("override: label azzerata", true,
				base.withOverrides(LOG, o2::get).getLabelFilter(MetricFamily.REQUESTS, Scope.GLOBAL).isLabelBlanked(MetricLabel.ROLE));

		// override NON valido -> non lancia, mantiene il valore base
		Map<String,String> oBad = new HashMap<>();
		oBad.put(kExclude(MetricFamily.REQUESTS), "nonEsiste");
		MetricsConfig cBad = base.withOverrides(LOG, oBad::get); // non deve lanciare
		check("override non valido: nessuna eccezione, label non azzerata", false,
				cBad.getLabelFilter(MetricFamily.REQUESTS, Scope.GLOBAL).isLabelBlanked(MetricLabel.ROLE));

		// override con valore vuoto o 'none' (solo quest'ultimo utilizzabile tra le Proprieta' della porta, dove il
		// valore e' obbligatorio): annulla il filtro del globale per il servizio
		Map<String,String> gAction = new HashMap<>();
		gAction.put(kExcludeScoped(MetricFamily.REQUESTS, Scope.SERVICE), "action");
		MetricsConfig baseAction = fromGlobal(gAction);
		for (String annulla : new String[] {"", MetricsConfig.NESSUN_FILTRO}) {
			Map<String,String> oNone = new HashMap<>();
			oNone.put(kExcludeScoped(MetricFamily.REQUESTS, Scope.SERVICE), annulla);
			check("override ["+annulla+"]: action non piu' azzerata sul servizio", false,
					baseAction.withOverrides(LOG, oNone::get).getLabelFilter(MetricFamily.REQUESTS, Scope.SERVICE).isLabelBlanked(MetricLabel.ACTION));
		}
		check("override none: globale invariato", true,
				baseAction.getLabelFilter(MetricFamily.REQUESTS, Scope.SERVICE).isLabelBlanked(MetricLabel.ACTION));

		// parametro global-only (type) su override -> ignorato (resta il valore base)
		Map<String,String> oType = new HashMap<>();
		oType.put(kType(MetricFamily.DURATION), "summary");
		check("override: type (global-only) ignorato",
				MeterType.HISTOGRAM, base.withOverrides(LOG, oType::get).getSpec(MetricFamily.DURATION, Scope.GLOBAL).getType());
	}

	// ---- 9) Abilitazione per scope (aggregata / per-servizio) ----

	private static void abilitazionePerScope() throws Exception {
		// solo la variante per-servizio disabilitata: l'aggregata resta
		Map<String,String> p = new HashMap<>();
		p.put(kEnabledScoped(MetricFamily.DURATION, Scope.SERVICE), "false");
		MetricsConfig c = fromGlobal(p);
		check("enabled scope: DURATION/GLOBAL abilitata", true, c.isEnabled(MetricFamily.DURATION, Scope.GLOBAL));
		check("enabled scope: DURATION/SERVICE disabilitata", false, c.isEnabled(MetricFamily.DURATION, Scope.SERVICE));
		check("enabled scope: DURATION abilitata su almeno uno scope", true, c.isEnabled(MetricFamily.DURATION));

		// famiglia disabilitata, ma lo scope GLOBAL la riabilita (lo scope vince sulla famiglia)
		Map<String,String> p2 = new HashMap<>();
		p2.put(kEnabled(MetricFamily.REQUESTS), "false");
		p2.put(kEnabledScoped(MetricFamily.REQUESTS, Scope.GLOBAL), "true");
		MetricsConfig c2 = fromGlobal(p2);
		check("enabled scope: REQUESTS/GLOBAL riabilitata dallo scope", true, c2.isEnabled(MetricFamily.REQUESTS, Scope.GLOBAL));
		check("enabled scope: REQUESTS/SERVICE disabilitata dalla famiglia", false, c2.isEnabled(MetricFamily.REQUESTS, Scope.SERVICE));

		// scope non supportato dalla famiglia: sempre false, chiave ignorata
		check("enabled scope: PERSISTENCE/SERVICE non supportato", false, c.isEnabled(MetricFamily.PERSISTENCE, Scope.SERVICE));

		// valore non booleano sullo scope -> fail-fast
		Map<String,String> bad = new HashMap<>();
		bad.put(kEnabledScoped(MetricFamily.SIZE, Scope.GLOBAL), "forse");
		checkThrows("enabled scope non booleano -> throw", bad);

		// override per-servizio con scope
		MetricsConfig o = fromGlobal(new HashMap<>()).withOverrides(LOG, Map.of(kEnabledScoped(MetricFamily.SIZE, Scope.SERVICE), "false")::get);
		check("override enabled scope: SIZE/SERVICE disabilitata", false, o.isEnabled(MetricFamily.SIZE, Scope.SERVICE));
	}

	// ---- 10) exclude-value validato per famiglia ----

	private static void excludeValuePerFamiglia() throws Exception {
		// persistence: fasi del tracciamento e componenti
		Map<String,String> p = new HashMap<>();
		p.put(kExcludeValue(MetricFamily.PERSISTENCE, MetricLabel.PHASE), "IN_REQUEST,OUT_REQUEST");
		p.put(kExcludeValue(MetricFamily.PERSISTENCE, MetricLabel.COMPONENT), "fillTransaction,commit");
		LabelFilter f = fromGlobal(p).getLabelFilter(MetricFamily.PERSISTENCE, Scope.GLOBAL);
		check("persistence: phase=IN_REQUEST esclusa", true, f.isValueDropped(MetricLabel.PHASE, "IN_REQUEST"));
		check("persistence: phase=POST_OUT_RESPONSE non esclusa", false, f.isValueDropped(MetricLabel.PHASE, "POST_OUT_RESPONSE"));
		check("persistence: component=commit esclusa", true, f.isValueDropped(MetricLabel.COMPONENT, "commit"));

		// duration: solo total/service/gateway
		Map<String,String> pd = new HashMap<>();
		pd.put(kExcludeValue(MetricFamily.DURATION, MetricLabel.PHASE), "gateway");
		check("duration: phase=gateway esclusa", true,
				fromGlobal(pd).getLabelFilter(MetricFamily.DURATION, Scope.SERVICE).isValueDropped(MetricLabel.PHASE, "gateway"));

		// valori di un'altra famiglia -> fail-fast
		checkThrows("duration: phase=token (fase di processing) -> throw",
				Map.of(kExcludeValue(MetricFamily.DURATION, MetricLabel.PHASE), "token"));
		checkThrows("processing: phase=total (fase di duration) -> throw",
				Map.of(kExcludeValue(MetricFamily.PROCESSING, MetricLabel.PHASE), "total"));
		checkThrows("persistence: phase=total (fase di duration) -> throw",
				Map.of(kExcludeValue(MetricFamily.PERSISTENCE, MetricLabel.PHASE), "total"));
		checkThrows("persistence: component sconosciuto -> throw",
				Map.of(kExcludeValue(MetricFamily.PERSISTENCE, MetricLabel.COMPONENT), "nonEsiste"));

		// label non enumerabile per la famiglia -> fail-fast
		checkThrows("duration: direction non usata dalla famiglia -> throw",
				Map.of(kExcludeValue(MetricFamily.DURATION, MetricLabel.DIRECTION), "in_req"));
		checkThrows("requests: component non usata dalla famiglia -> throw",
				Map.of(kExcludeValue(MetricFamily.REQUESTS, MetricLabel.COMPONENT), "commit"));
		checkThrows("requests: phase non usata dalla famiglia -> throw",
				Map.of(kExcludeValue(MetricFamily.REQUESTS, MetricLabel.PHASE), "total"));
	}

	// ---- 11) Parametri della statistica di distribuzione (Micrometer) ----

	private static void statisticaDistribuzione() throws Exception {
		// default: non configurati (si usano i default di Micrometer)
		MeterSpec d = fromGlobal(new HashMap<>()).getSpec(MetricFamily.DURATION, Scope.GLOBAL);
		check("statistica default: expiry non configurata", null, d.getExpirySeconds());
		check("statistica default: bufferLength non configurato", null, d.getBufferLength());
		check("statistica default: precisione non configurata", null, d.getPercentilePrecision());

		// valori di famiglia e override per scope
		Map<String,String> p = new HashMap<>();
		p.put(kStat(MetricFamily.DURATION, "expiryS"), "60");
		p.put(kStat(MetricFamily.DURATION, "bufferLength"), "2");
		p.put(kStat(MetricFamily.DURATION, "percentilePrecision"), "2");
		p.put(kStatScoped(MetricFamily.DURATION, Scope.SERVICE, "expiryS"), "30");
		MetricsConfig c = fromGlobal(p);
		MeterSpec g = c.getSpec(MetricFamily.DURATION, Scope.GLOBAL);
		MeterSpec sv = c.getSpec(MetricFamily.DURATION, Scope.SERVICE);
		check("statistica: GLOBAL expiry di famiglia", 60, g.getExpirySeconds());
		check("statistica: SERVICE expiry di scope", 30, sv.getExpirySeconds());
		check("statistica: SERVICE bufferLength ereditato dalla famiglia", 2, sv.getBufferLength());
		check("statistica: precisione", 2, g.getPercentilePrecision());

		// validazione -> fail-fast
		checkThrows("expiryS=0 -> throw", Map.of(kStat(MetricFamily.DURATION, "expiryS"), "0"));
		checkThrows("expiryS non intero -> throw", Map.of(kStat(MetricFamily.DURATION, "expiryS"), "1.5"));
		checkThrows("bufferLength=0 -> throw", Map.of(kStat(MetricFamily.SIZE, "bufferLength"), "0"));
		checkThrows("percentilePrecision=6 -> throw", Map.of(kStat(MetricFamily.PROCESSING, "percentilePrecision"), "6"));
		checkThrows("expiryS su famiglia non a distribuzione -> throw", Map.of(kStat(MetricFamily.REQUESTS, "expiryS"), "60"));

		// sulla porta e' globale: ignorata
		MetricsConfig base = fromGlobal(new HashMap<>());
		check("override: expiryS (global-only) ignorata", null,
				base.withOverrides(LOG, Map.of(kStat(MetricFamily.DURATION, "expiryS"), "10")::get).getSpec(MetricFamily.DURATION, Scope.SERVICE).getExpirySeconds());
	}

	// ---- 12) Piu' tipi di esposizione ----

	private static void tipiMultipli() throws Exception {
		Map<String,String> p = new HashMap<>();
		p.put(kType(MetricFamily.DURATION), "histogram, summary ,quantile");
		p.put(kPercentile(MetricFamily.DURATION), "0.5,0.95");
		MeterSpec spec = fromGlobal(p).getSpec(MetricFamily.DURATION, Scope.GLOBAL);
		check("multi: tre tipi nell'ordine configurato", "[HISTOGRAM, SUMMARY, QUANTILE]", spec.getTypes());
		check("multi: isMultiType", true, spec.isMultiType());
		check("multi: nome con suffisso histogram", "govway_request_duration_seconds_histogram",
				spec.meterName("govway_request_duration_seconds", MeterType.HISTOGRAM));
		check("multi: nome con suffisso quantile", "govway_request_duration_seconds_quantile",
				spec.meterName("govway_request_duration_seconds", MeterType.QUANTILE));

		// un solo tipo: nome invariato
		MeterSpec single = fromGlobal(new HashMap<>()).getSpec(MetricFamily.DURATION, Scope.GLOBAL);
		check("single: isMultiType false", false, single.isMultiType());
		check("single: nome invariato", "govway_request_duration_seconds",
				single.meterName("govway_request_duration_seconds", MeterType.HISTOGRAM));

		// lo scope ridefinisce la lista
		Map<String,String> ps = new HashMap<>();
		ps.put(kType(MetricFamily.SIZE), "histogram,summary");
		ps.put(P+"family.size.service.type", "summary");
		MetricsConfig cs = fromGlobal(ps);
		check("multi scope: GLOBAL histogram+summary", "[HISTOGRAM, SUMMARY]", cs.getSpec(MetricFamily.SIZE, Scope.GLOBAL).getTypes());
		check("multi scope: SERVICE solo summary", "[SUMMARY]", cs.getSpec(MetricFamily.SIZE, Scope.SERVICE).getTypes());

		// errori: duplicato, tipo non valido nella lista, quantile senza percentili nella lista
		checkThrows("multi: tipo duplicato -> throw", Map.of(kType(MetricFamily.DURATION), "histogram,histogram"));
		checkThrows("multi: tipo non valido nella lista -> throw", Map.of(kType(MetricFamily.DURATION), "histogram,gauge"));
		checkThrows("multi: quantile senza percentili -> throw", Map.of(kType(MetricFamily.PROCESSING), "summary,quantile"));
	}

	// ---- Default globale delle metriche di dettaglio ----

	private static void dettaglioDefault() throws Exception {
		check("details: default false", false, fromGlobal(new HashMap<>()).isDetailsDefault());
		check("details: true", true, fromGlobal(Map.of(P+"details", " TRUE ")).isDetailsDefault());
		check("details: false esplicito", false, fromGlobal(Map.of(P+"details", "false")).isDetailsDefault());
		check("details: vuoto = default", false, fromGlobal(Map.of(P+"details", "")).isDetailsDefault());
		checkThrows("details: valore non booleano -> throw", Map.of(P+"details", "si"));
		// la derivazione per servizio mantiene il default globale (la proprieta' sulla porta e' valutata altrove)
		MetricsConfig g = fromGlobal(Map.of(P+"details", "true"));
		Map<String,String> o = new HashMap<>();
		o.put(P+"details", "false");
		check("details: preservato da withOverrides", true, g.withOverrides(LOG, o::get).isDetailsDefault());
	}

	// ---- Serializzazione (la configurazione per servizio e' mantenuta nella RequestConfig, Serializable) ----

	private static void serializzazione() throws Exception {
		Map<String,String> p = new HashMap<>();
		p.put(P+"details", "true");
		p.put(kType(MetricFamily.DURATION), "histogram,summary,quantile");
		p.put(kPercentile(MetricFamily.DURATION), "0.5,0.95");
		p.put(P+"family.duration.service.type", "summary");
		p.put(P+"family.requests.service.labels.exclude", "action");
		p.put(P+"family.size.service.labels.direction.exclude-value", "out_req,in_resp");
		p.put(P+"family.processing.enabled", "false");
		MetricsConfig c = fromGlobal(p);
		check("serial: filtro vuoto condiviso (EMPTY)", true,
				c.getLabelFilter(MetricFamily.DURATION, Scope.GLOBAL)==MetricsConfig.LabelFilter.EMPTY);

		java.io.ByteArrayOutputStream bout = new java.io.ByteArrayOutputStream();
		try(java.io.ObjectOutputStream out = new java.io.ObjectOutputStream(bout)){
			out.writeObject(c);
		}
		MetricsConfig d;
		try(java.io.ObjectInputStream in = new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bout.toByteArray()))){
			d = (MetricsConfig) in.readObject();
		}
		check("serial: details", true, d.isDetailsDefault());
		check("serial: processing disabilitata", false, d.isEnabled(MetricFamily.PROCESSING, Scope.SERVICE));
		check("serial: tipi duration global", "[HISTOGRAM, SUMMARY, QUANTILE]", d.getSpec(MetricFamily.DURATION, Scope.GLOBAL).getTypes());
		check("serial: tipi duration service", "[SUMMARY]", d.getSpec(MetricFamily.DURATION, Scope.SERVICE).getTypes());
		check("serial: percentili", "[0.5, 0.95]", java.util.Arrays.toString(d.getSpec(MetricFamily.DURATION, Scope.GLOBAL).getPercentiles()));
		check("serial: action azzerata", true, d.getLabelFilter(MetricFamily.REQUESTS, Scope.SERVICE).isLabelBlanked(MetricLabel.ACTION));
		check("serial: direction esclusa", true, d.getLabelFilter(MetricFamily.SIZE, Scope.SERVICE).isValueDropped(MetricLabel.DIRECTION, "out_req"));
		check("serial: filtro vuoto torna EMPTY", true,
				d.getLabelFilter(MetricFamily.DURATION, Scope.GLOBAL)==MetricsConfig.LabelFilter.EMPTY);
	}

	// ---- Helper ----

	private static MetricsConfig fromGlobal(Map<String,String> props) throws UtilsException {
		return MetricsConfig.fromGlobal(LOG, props::get);
	}

	private static void checkThrows(String nome, Map<String,String> props) throws Exception {
		boolean sollevata = false;
		try {
			MetricsConfig.fromGlobal(LOG, props::get);
		} catch(UtilsException e) {
			sollevata = true;
		}
		if(!sollevata) {
			throw new Exception("Verifica '"+nome+"' fallita: attesa UtilsException, non sollevata");
		}
		verifiche++;
	}

	private static void check(String nome, Object atteso, Object ottenuto) throws Exception {
		String a = String.valueOf(atteso);
		String o = String.valueOf(ottenuto);
		if(!a.equals(o)) {
			throw new Exception("Verifica '"+nome+"' fallita: atteso <"+a+"> ottenuto <"+o+">");
		}
		verifiche++;
	}

	// ---- Costruttori delle chiavi di proprieta' (rispecchiano MetricsConfig) ----

	private static String kEnabled(MetricFamily f) { return P+"family."+f.getKey()+".enabled"; }
	private static String kEnabledScoped(MetricFamily f, Scope s) { return P+"family."+f.getKey()+"."+s.getToken()+".enabled"; }
	private static String kStat(MetricFamily f, String prop) { return P+"family."+f.getKey()+"."+prop; }
	private static String kStatScoped(MetricFamily f, Scope s, String prop) { return P+"family."+f.getKey()+"."+s.getToken()+"."+prop; }
	private static String kType(MetricFamily f) { return P+"family."+f.getKey()+".type"; }
	private static String kSlotMs(MetricFamily f) { return P+f.getKey()+"-slotMs"; }
	private static String kSlotMsScoped(MetricFamily f, Scope s) { return P+f.getKey()+"."+s.getToken()+"-slotMs"; }
	private static String kSlotByte(MetricFamily f) { return P+f.getKey()+"-slotByte"; }
	private static String kPercentile(MetricFamily f) { return P+f.getKey()+"-percentileMs"; }
	private static String kExclude(MetricFamily f) { return P+"family."+f.getKey()+".labels.exclude"; }
	private static String kExcludeScoped(MetricFamily f, Scope s) { return P+"family."+f.getKey()+"."+s.getToken()+".labels.exclude"; }
	private static String kExcludeValue(MetricFamily f, MetricLabel l) { return P+"family."+f.getKey()+".labels."+l.getName()+".exclude-value"; }
	private static String kExcludeValueScoped(MetricFamily f, Scope s, MetricLabel l) { return P+"family."+f.getKey()+"."+s.getToken()+".labels."+l.getName()+".exclude-value"; }
}
