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
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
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
 * PersistenceMetricsTest
 *
 * Verifica gli istogrammi di persistenza del tracciamento, registrati per TUTTE le transazioni
 * (non solo quelle lente), in ciascuna fase del tracciamento ({@code IN_REQUEST}, {@code OUT_REQUEST},
 * {@code OUT_RESPONSE}, {@code POST_OUT_RESPONSE}):
 * <ul>
 *   <li>{@code govway_tracing_persistence_seconds} (totale per fase);</li>
 *   <li>{@code govway_tracing_persistence_components_seconds} e {@code ..._components_details_seconds}
 *       (per componente).</li>
 * </ul>
 * Per ogni fase si verifica: la presenza dopo un'invocazione, i bucket di default
 * ({@code observability.metrics.persistence-slotMs}), l'insieme esatto delle label e - regressione
 * #1861 - che nessun componente registri tempi non validi (campioni oltre l'ultimo bucket finito:
 * era il caso di {@code fillTransaction} nelle fasi diverse da {@code POST_OUT_RESPONSE}, dove un
 * return anticipato in {@code TracciamentoManager.invoke} lasciava {@code timeStart=-1} e il finally
 * registrava {@code timeEnd-(-1)}, cioe' il timestamp epoch).
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class PersistenceMetricsTest extends ConfigLoader {

	// Testsuite: 'persistence' esposta con tre tipi (variante '_histogram' qui verificata) e con tutte le fasi:
	// il default del file base (solo POST_OUT_RESPONSE) e' annullato in govway_local.observability.properties
	// con 'family.persistence.labels.phase.exclude-value=' (valore vuoto), per verificare #1861 su ogni fase.
	private static final String METRIC_PERSISTENCE_COUNT = "govway_tracing_persistence_seconds_histogram_count";
	private static final String METRIC_PERSISTENCE_BUCKET = "govway_tracing_persistence_seconds_histogram_bucket";
	private static final String METRIC_PERSISTENCE_COMPONENTS_COUNT = "govway_tracing_persistence_components_seconds_histogram_count";
	private static final String METRIC_PERSISTENCE_COMPONENTS_BUCKET = "govway_tracing_persistence_components_seconds_histogram_bucket";
	private static final String METRIC_PERSISTENCE_COMPONENTS_DETAILS_COUNT = "govway_tracing_persistence_components_details_seconds_histogram_count";
	private static final String METRIC_PERSISTENCE_COMPONENTS_DETAILS_BUCKET = "govway_tracing_persistence_components_details_seconds_histogram_bucket";

	private static final String FASE_POST_OUT_RESPONSE = "POST_OUT_RESPONSE";
	// Tutte le fasi del tracciamento in cui gli istogrammi di persistenza vengono registrati.
	private static final String[] FASI = { "IN_REQUEST", "OUT_REQUEST", "OUT_RESPONSE", FASE_POST_OUT_RESPONSE };

	// Bucket 'le' attesi: default 'observability.metrics.persistence-slotMs' (ms -> secondi) + +Inf
	private static final Set<String> EXPECTED_LE = new TreeSet<>(Arrays.asList(
			"0.005", "0.01", "0.025", "0.05", "0.1", "0.25", "0.5", "1.0", "2.5", "5.0", "10.0", "+Inf"));
	// Ultimo bucket finito dell'istogramma di persistenza (persistence-slotMs: ... ,10000 ms -> 10.0 s)
	private static final String LE_ULTIMO_FINITO = "10.0";

	private static final int[] POLL_BACKOFF_MS = { 200, 300, 500, 1000, 1000, 2000, 2000, 3000, 5000 };

	@Test
	public void istogrammiPersistenzaValidiPerTutteLeFasi() throws Exception {

		String metricsUrl = ErogazioneTestMetricsUtils.metricsUrl();

		// 1) Scrape iniziale (l'endpoint puo' contenere gia' dati preesistenti)
		PrometheusMetricsUtils before = PrometheusMetricsUtils.scrape(metricsUrl);

		// 2) Invocazioni: ogni transazione registra la persistenza del tracciamento in tutte le fasi
		ErogazioneTestMetricsUtils.invoke(TipoServizio.EROGAZIONE, "info1", 3, getLoggerCore());

		// 3) Scrape finale con polling: la persistenza e' completata in PostOutResponse (asincrono);
		//    la crescita del count di POST_OUT_RESPONSE garantisce che anche le fasi precedenti siano gia' state emesse.
		double deltaPost = 0;
		PrometheusMetricsUtils after = null;
		for (int i = 0; i < POLL_BACKOFF_MS.length; i++) {
			Utilities.sleep(POLL_BACKOFF_MS[i]);
			after = PrometheusMetricsUtils.scrape(metricsUrl);
			deltaPost = PrometheusMetricsUtils.delta(before, after, METRIC_PERSISTENCE_COUNT, Map.of("phase", FASE_POST_OUT_RESPONSE));
			if(deltaPost > 0) {
				getLoggerCore().info("Persistenza tracciamento registrata dopo {} tentativi (delta count POST={})", i+1, deltaPost);
				break;
			}
		}
		assertTrue("L'istogramma '"+METRIC_PERSISTENCE_COUNT+"' deve essere aggiornato dopo le invocazioni "
				+ "(richiede slow-log abilitato)", deltaPost > 0);

		// 4) Verifiche per ciascuna fase del tracciamento
		for (String fase : FASI) {
			Map<String,String> filtro = Map.of("phase", fase);

			// 4a) Presenza: l'istogramma totale della persistenza della fase e' stato aggiornato
			double deltaCount = PrometheusMetricsUtils.delta(before, after, METRIC_PERSISTENCE_COUNT, filtro);
			assertTrue("["+fase+"] L'istogramma '"+METRIC_PERSISTENCE_COUNT+"' deve essere aggiornato dalle invocazioni", deltaCount > 0);

			// 4b) Bucket: i confini 'le' devono coincidere con quelli di default (persistence-slotMs)
			assertEquals("["+fase+"] I bucket dell'istogramma di persistenza non coincidono con quelli di default (persistence-slotMs)",
					EXPECTED_LE, after.labelValues(METRIC_PERSISTENCE_BUCKET, "le", filtro));

			// 4c) Label: insieme esatto delle label esposte. L'istogramma totale ha sempre la sola 'phase';
			//     i componenti, quando presenti, hanno 'phase'+'component' (in IN/OUT, dove non viene misurato
			//     alcun componente, l'insieme e' legittimamente vuoto).
			assertEquals("["+fase+"] Label esposte da '"+METRIC_PERSISTENCE_COUNT+"' diverse da quelle attese",
					Set.of(Set.of("phase")), after.labelKeySets(METRIC_PERSISTENCE_COUNT, filtro));
			assertLabelComponentiValide(after, fase, METRIC_PERSISTENCE_COMPONENTS_COUNT);
			assertLabelComponentiValide(after, fase, METRIC_PERSISTENCE_COMPONENTS_DETAILS_COUNT);

			// 4d) Validita' (regressione #1861): nessun componente registra tempi non validi, ovvero
			//     nessun nuovo campione supera l'ultimo bucket finito (delta 'le=+Inf' == delta 'le=10.0').
			assertComponentiSenzaTempiNonValidi(before, after, fase, METRIC_PERSISTENCE_COMPONENTS_COUNT, METRIC_PERSISTENCE_COMPONENTS_BUCKET);
			assertComponentiSenzaTempiNonValidi(before, after, fase, METRIC_PERSISTENCE_COMPONENTS_DETAILS_COUNT, METRIC_PERSISTENCE_COMPONENTS_DETAILS_BUCKET);
		}
	}

	/**
	 * Verifica le label di una metrica di persistenza per componente: l'insieme delle chiavi-label
	 * deve essere vuoto (nessun componente misurato nella fase) oppure esattamente {@code phase+component}.
	 */
	private void assertLabelComponentiValide(PrometheusMetricsUtils after, String fase, String countMetric) {
		Set<Set<String>> labelKeySets = after.labelKeySets(countMetric, Map.of("phase", fase));
		assertTrue("["+fase+"] Label esposte da '"+countMetric+"' diverse da quelle attese: "+labelKeySets,
				labelKeySets.isEmpty()
				|| labelKeySets.equals(Set.of(new TreeSet<>(Arrays.asList("phase", "component")))));
	}

	/**
	 * Verifica che, nella fase indicata, nessun componente dell'istogramma abbia prodotto campioni
	 * oltre l'ultimo bucket finito ({@value #LE_ULTIMO_FINITO}s): per ogni componente il delta dei
	 * campioni in 'le=+Inf' deve coincidere con quello in 'le={@value #LE_ULTIMO_FINITO}'.
	 */
	private void assertComponentiSenzaTempiNonValidi(PrometheusMetricsUtils before, PrometheusMetricsUtils after,
			String fase, String countMetric, String bucketMetric) {
		for (String component : after.labelValues(countMetric, "component", Map.of("phase", fase))) {
			double deltaInf = PrometheusMetricsUtils.delta(before, after, bucketMetric,
					Map.of("phase", fase, "component", component, "le", "+Inf"));
			double deltaFinito = PrometheusMetricsUtils.delta(before, after, bucketMetric,
					Map.of("phase", fase, "component", component, "le", LE_ULTIMO_FINITO));
			assertEquals("["+fase+"] componente '"+component+"' ("+bucketMetric+"): campioni oltre l'ultimo bucket finito ("
					+LE_ULTIMO_FINITO+"s), tempo non valido registrato (regressione #1861). "
					+ "delta('le=+Inf')="+deltaInf+" delta('le="+LE_ULTIMO_FINITO+"')="+deltaFinito,
					deltaFinito, deltaInf, 0.0);
		}
	}
}
