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

package org.openspcoop2.core.protocolli.trasparente.testsuite.observability.metrics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.observability.ErogazioneTestMetricsUtils;
import org.openspcoop2.core.protocolli.trasparente.testsuite.observability.PrometheusMetricsUtils;
import org.openspcoop2.core.protocolli.trasparente.testsuite.rate_limiting.TipoServizio;
import org.openspcoop2.utils.Utilities;

/**
 * MeterTypesMetricsTest
 *
 * Nella testsuite (file 'govway_local.observability.properties') le famiglie a distribuzione sono esposte con
 * tutti e tre i tipi ({@code type=histogram,summary,quantile}): ogni metrica e' registrata una volta per tipo con
 * nome {@code <nome>_<tipo>}. Per ciascuna famiglia (duration, size, processing, persistence) il test verifica che:
 * <ul>
 *   <li>{@code _histogram} esponga i bucket, {@code _summary} solo count/sum/max, {@code _quantile} i percentili
 *       configurati (0.5, 0.95, 0.99) senza bucket;</li>
 *   <li>i tre tipi registrino gli stessi campioni (stesso delta del count);</li>
 *   <li>il nome originale non sia piu' esposto e l'unita' non venga ripetuta dopo il suffisso di tipo.</li>
 * </ul>
 * Verifica inoltre la precedenza della chiave con scope: le per-servizio 'duration' e 'size' restano di solo tipo
 * 'summary' con il nome originale, per il default di scope 'service' del file base.
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class MeterTypesMetricsTest extends ConfigLoader {

	private static final String OP_PHASES = "phases";
	private static final int CALLS = 3;

	private static final Set<String> QUANTILI = new TreeSet<>(Arrays.asList("0.5", "0.95", "0.99"));

	private static final int[] POLL_BACKOFF_MS = { 200, 300, 500, 1000, 1000, 2000, 2000, 3000, 5000 };

	@Test
	public void treTipiErogazione() throws Exception {
		test(TipoServizio.EROGAZIONE);
	}

	@Test
	public void treTipiFruizione() throws Exception {
		test(TipoServizio.FRUIZIONE);
	}

	private void test(TipoServizio tipo) throws Exception {
		String metricsUrl = ErogazioneTestMetricsUtils.metricsUrl();
		String role = ErogazioneTestMetricsUtils.pddRole(tipo);
		String api = ErogazioneTestMetricsUtils.api(tipo);

		Map<String,String> durata = labels("role", role, "protocol", "trasparente", "result_class", "OK", "phase", "total");
		Map<String,String> dimensione = labels("role", role, "protocol", "trasparente", "result_class", "OK", "direction", "in_req");
		Map<String,String> fasi = labels("role", role, "service", api);
		Map<String,String> persistenza = labels("phase", "POST_OUT_RESPONSE");

		PrometheusMetricsUtils before = PrometheusMetricsUtils.scrape(metricsUrl);
		ErogazioneTestMetricsUtils.invoke(tipo, OP_PHASES, CALLS, getLoggerCore());

		PrometheusMetricsUtils after = null;
		for (int i = 0; i < POLL_BACKOFF_MS.length; i++) {
			Utilities.sleep(POLL_BACKOFF_MS[i]);
			after = PrometheusMetricsUtils.scrape(metricsUrl);
			if(PrometheusMetricsUtils.delta(before, after, "govway_request_duration_seconds_quantile_count", durata) >= CALLS
					&& PrometheusMetricsUtils.delta(before, after, "govway_processing_phase_seconds_quantile_count", fasi) > 0
					&& PrometheusMetricsUtils.delta(before, after, "govway_tracing_persistence_seconds_quantile_count", persistenza) > 0) {
				break;
			}
		}

		verificaTreTipi(tipo, before, after, "govway_request_duration_seconds", durata, CALLS);
		verificaTreTipi(tipo, before, after, "govway_request_size_bytes", dimensione, CALLS);
		verificaTreTipi(tipo, before, after, "govway_processing_phase_seconds", fasi, -1);
		verificaTreTipi(tipo, before, after, "govway_tracing_persistence_seconds", persistenza, -1);

		// Precedenza della chiave con scope: per servizio resta solo il default 'summary', con il nome originale
		Map<String,String> durataServizio = labels("role", role, "service", api, "phase", "total");
		assertEquals("["+tipo+"] La latenza per-servizio deve restare 'summary' con il nome originale",
				(double) CALLS, PrometheusMetricsUtils.delta(before, after, "govway_service_request_duration_seconds_count", durataServizio), 0.0);
		for (String variante : new String[] {"_histogram_count", "_summary_count", "_quantile_count", "_bucket"}) {
			assertTrue("["+tipo+"] La latenza per-servizio non deve esporre la variante '"+variante+"' (scope 'service' di tipo summary)",
					after.samples("govway_service_request_duration_seconds"+variante, durataServizio).isEmpty());
		}
	}

	/**
	 * @param deltaAtteso numero di campioni attesi su ciascun tipo, oppure -1 per richiedere solo che sia positivo
	 *        e uguale tra i tre tipi
	 */
	private static void verificaTreTipi(TipoServizio tipo, PrometheusMetricsUtils before, PrometheusMetricsUtils after,
			String nome, Map<String,String> filtro, int deltaAtteso) {
		String tag = "["+tipo+" "+nome+"] ";

		double histogram = PrometheusMetricsUtils.delta(before, after, nome+"_histogram_count", filtro);
		double summary = PrometheusMetricsUtils.delta(before, after, nome+"_summary_count", filtro);
		double quantile = PrometheusMetricsUtils.delta(before, after, nome+"_quantile_count", filtro);
		if(deltaAtteso>=0) {
			assertEquals(tag+"Il count della variante '_histogram' non corrisponde alle chiamate", deltaAtteso, histogram, 0.0);
		}
		else {
			assertTrue(tag+"Il count della variante '_histogram' deve aumentare", histogram > 0);
		}
		assertEquals(tag+"Le varianti '_histogram' e '_summary' devono registrare gli stessi campioni", histogram, summary, 0.0);
		assertEquals(tag+"Le varianti '_histogram' e '_quantile' devono registrare gli stessi campioni", histogram, quantile, 0.0);

		// histogram: bucket, ultimo +Inf pari al count
		assertFalse(tag+"La variante '_histogram' deve esporre i bucket", after.samples(nome+"_histogram_bucket", filtro).isEmpty());
		assertEquals(tag+"Il bucket +Inf della variante '_histogram' deve contare tutti i campioni", histogram,
				PrometheusMetricsUtils.delta(before, after, nome+"_histogram_bucket", with(filtro, "le", "+Inf")), 0.0);

		// summary: solo count/sum/max
		assertTrue(tag+"La variante '_summary' non deve esporre bucket", after.samples(nome+"_summary_bucket", filtro).isEmpty());
		assertFalse(tag+"La variante '_summary' deve esporre la somma", after.samples(nome+"_summary_sum", filtro).isEmpty());
		assertFalse(tag+"La variante '_summary' deve esporre il massimo", after.samples(nome+"_summary_max", filtro).isEmpty());
		assertTrue(tag+"La variante '_summary' non deve esporre percentili", after.labelValues(nome+"_summary", "quantile", filtro).isEmpty());

		// quantile: percentili configurati, nessun bucket
		assertEquals(tag+"La variante '_quantile' deve esporre i percentili configurati", QUANTILI, after.labelValues(nome+"_quantile", "quantile", filtro));
		assertTrue(tag+"La variante '_quantile' non deve esporre bucket", after.samples(nome+"_quantile_bucket", filtro).isEmpty());

		// nome originale non piu' esposto; unita' non ripetuta dopo il suffisso di tipo
		assertTrue(tag+"Con piu' tipi il nome originale non deve essere esposto", after.samples(nome+"_count").isEmpty() && after.samples(nome+"_bucket").isEmpty());
		for (String n : after.names()) {
			assertFalse(tag+"Unita' ripetuta dopo il suffisso di tipo: "+n,
					n.startsWith(nome+"_histogram_seconds") || n.startsWith(nome+"_histogram_bytes")
					|| n.startsWith(nome+"_summary_seconds") || n.startsWith(nome+"_quantile_seconds"));
		}
	}

	private static Map<String,String> labels(String... kv) {
		Map<String,String> m = new HashMap<>();
		for (int i = 0; i+1 < kv.length; i += 2) {
			m.put(kv[i], kv[i+1]);
		}
		return m;
	}
	private static Map<String,String> with(Map<String,String> base, String key, String value) {
		Map<String,String> m = new HashMap<>(base);
		m.put(key, value);
		return m;
	}
}
