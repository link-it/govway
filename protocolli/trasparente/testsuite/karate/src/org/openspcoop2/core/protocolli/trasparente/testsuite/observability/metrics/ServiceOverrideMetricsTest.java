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

import java.util.Map;
import java.util.Set;

import org.junit.Test;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.observability.ErogazioneTestMetricsUtils;
import org.openspcoop2.core.protocolli.trasparente.testsuite.observability.PrometheusMetricsUtils;
import org.openspcoop2.core.protocolli.trasparente.testsuite.rate_limiting.TipoServizio;
import org.openspcoop2.utils.Utilities;

/**
 * ServiceOverrideMetricsTest
 *
 * Verifica la ridefinizione della configurazione delle metriche per-servizio tramite le Proprietà della porta
 * dell'erogazione e della fruizione 'TestMetricsOverride' (extraTestBundle.zip), che oltre a
 * 'observability.metrics.details=true' riportano:
 * <ul>
 *   <li>{@code family.size.service.enabled=false}: nessuna metrica di dimensione per il servizio,
 *       mentre l'aggregata continua ad essere aggiornata;</li>
 *   <li>sul contatore, il filtro di default ('action' azzerata) viene annullato sull'erogazione con
 *       {@code family.requests.service.labels.exclude=none} ('action' e 'tags' valorizzate) e sostituito sulla
 *       fruizione con {@code family.requests.service.labels.exclude=tags} ('action' valorizzata, 'tags' azzerata);</li>
 *   <li>{@code family.duration.service.labels.phase.exclude-value=gateway,service}: latenza per il servizio
 *       solo per la fase 'total' (default: 'total' e 'service'); la label 'action' resta azzerata dal default;</li>
 *   <li>{@code family.duration.service.type=histogram}: il tipo non è ridefinibile per servizio, viene
 *       segnalato nel log e ignorato (la latenza per il servizio resta un summary, senza bucket);</li>
 *   <li>{@code family.requests.service.labels.result_class.exclude-value=KO}: 'result_class' non è
 *       enumerabile, la chiave viene ignorata da sola senza invalidare le altre (le richieste KO sono contate).</li>
 * </ul>
 * Per annullare un filtro tra le Proprietà di una porta si usa il valore 'none': il valore vuoto, ammesso nel file
 * di configurazione, non è utilizzabile perché il valore della proprietà è obbligatorio (e su Oracle una stringa vuota
 * equivale a NULL).
 *
 * @author Poli Andrea (poli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ServiceOverrideMetricsTest extends ConfigLoader {

	// Metriche aggregate (testsuite: 'size' esposta con tre tipi, verificata la variante '_histogram')
	private static final String METRIC_REQUEST_SIZE_COUNT = "govway_request_size_bytes_histogram_count";
	// Metriche per-servizio
	private static final String METRIC_SERVICE_REQUESTS_TOTAL = "govway_service_requests_total";
	private static final String METRIC_SERVICE_REQUEST_DURATION = "govway_service_request_duration_seconds";
	private static final String METRIC_SERVICE_REQUEST_SIZE = "govway_service_request_size_bytes";

	private static final String SERVICE = "TestMetricsOverride";
	private static final String SERVICE_VERSION = "1";
	private static final String OPERAZIONE = "info1";
	private static final String RESULT_CLASS = "result_class";
	private static final String OK = "OK";
	private static final String KO = "KO";
	// Tag dell'API TestMetrics, esposti in ordine alfabetico separati da virgola
	private static final String API_TAGS = "Metrics,Observability";

	private static final int CALLS = 2;

	// Polling: fino a ~15s con backoff, le metriche sono registrate in PostOutResponse
	private static final int[] POLL_BACKOFF_MS = { 200, 300, 500, 1000, 1000, 2000, 2000, 3000, 5000 };

	@Test
	public void overrideErogazione() throws Exception {
		verificaOverride(TipoServizio.EROGAZIONE);
	}
	@Test
	public void overrideFruizione() throws Exception {
		verificaOverride(TipoServizio.FRUIZIONE);
	}

	private void verificaOverride(TipoServizio tipo) throws Exception {
		String metricsUrl = ErogazioneTestMetricsUtils.metricsUrl();
		String role = ErogazioneTestMetricsUtils.pddRole(tipo);
		Map<String,String> servizio = Map.of("interface_id", interfaceId(tipo));
		Map<String,String> servizioOk = Map.of("interface_id", interfaceId(tipo), RESULT_CLASS, OK);
		Map<String,String> servizioKo = Map.of("interface_id", interfaceId(tipo), RESULT_CLASS, KO);
		Map<String,String> aggregatoOk = Map.of("role", role, "protocol", "trasparente", RESULT_CLASS, OK);

		PrometheusMetricsUtils before = PrometheusMetricsUtils.scrape(metricsUrl);
		ErogazioneTestMetricsUtils.invokeUrl(url(tipo), CALLS, 200, getLoggerCore());
		ErogazioneTestMetricsUtils.invokeUrl(url(tipo)+"?returnCode=500", CALLS, 500, getLoggerCore());

		PrometheusMetricsUtils after = null;
		double deltaOk = 0;
		double deltaKo = 0;
		for (int i = 0; i < POLL_BACKOFF_MS.length && (deltaOk < CALLS || deltaKo < CALLS); i++) {
			Utilities.sleep(POLL_BACKOFF_MS[i]);
			after = PrometheusMetricsUtils.scrape(metricsUrl);
			deltaOk = PrometheusMetricsUtils.delta(before, after, METRIC_SERVICE_REQUESTS_TOTAL, servizioOk);
			deltaKo = PrometheusMetricsUtils.delta(before, after, METRIC_SERVICE_REQUESTS_TOTAL, servizioKo);
		}
		String tag = "["+tipo+" "+SERVICE+"] ";

		// requests: il default ('action' azzerata) e' annullato sull'erogazione ('none') e sostituito sulla fruizione ('tags')
		boolean erogazione = TipoServizio.EROGAZIONE.equals(tipo);
		String filtro = erogazione ? "labels.exclude=none" : "labels.exclude=tags";
		assertEquals(tag+"Le richieste OK devono essere contate sul contatore per-servizio", CALLS, deltaOk, 0.0001);
		assertEquals(tag+"Con '"+filtro+"' la label 'action' del contatore deve essere valorizzata",
				Set.of(OPERAZIONE), after.labelValues(METRIC_SERVICE_REQUESTS_TOTAL, "action", servizio));
		assertEquals(tag+"Con '"+filtro+"' la label 'tags' del contatore deve essere "+(erogazione ? "valorizzata" : "azzerata"),
				Set.of(erogazione ? API_TAGS : ""), after.labelValues(METRIC_SERVICE_REQUESTS_TOTAL, "tags", servizio));

		// requests: 'result_class.exclude-value' non ammesso, ignorato senza invalidare le altre chiavi
		assertEquals(tag+"La chiave non valida 'labels.result_class.exclude-value=KO' deve essere ignorata: le richieste KO vanno contate",
				CALLS, deltaKo, 0.0001);

		// size: famiglia disabilitata per il servizio, aggregata invariata
		assertTrue(tag+"Le richieste devono essere contabilizzate nella dimensione aggregata",
				PrometheusMetricsUtils.delta(before, after, METRIC_REQUEST_SIZE_COUNT, aggregatoOk) >= CALLS);
		for (String nome : after.names()) {
			if(nome.startsWith(METRIC_SERVICE_REQUEST_SIZE)) {
				assertEquals(tag+"Con 'family.size.service.enabled=false' non deve essere prodotta la metrica '"+nome+"'",
						0, after.countSamples(nome, servizio));
			}
		}

		// duration: solo la fase 'total', 'action' azzerata dal default, tipo non ridefinibile (summary)
		assertEquals(tag+"Con 'labels.phase.exclude-value=gateway,service' la latenza per-servizio deve avere la sola fase 'total'",
				Set.of("total"), after.labelValues(METRIC_SERVICE_REQUEST_DURATION+"_count", "phase", servizio));
		assertEquals(tag+"Sulla latenza per-servizio la label 'action' deve restare azzerata (default non ridefinito)",
				Set.of(""), after.labelValues(METRIC_SERVICE_REQUEST_DURATION+"_count", "action", servizio));
		assertEquals(tag+"Il tipo non è ridefinibile per servizio: la latenza per-servizio deve restare un summary (senza bucket)",
				0, after.countSamples(METRIC_SERVICE_REQUEST_DURATION+"_bucket", servizio));
		assertEquals(tag+"Il tipo non è ridefinibile per servizio: non deve essere esposta la variante '_histogram'",
				0, after.countSamples(METRIC_SERVICE_REQUEST_DURATION+"_histogram_count", servizio));
	}

	private static String interfaceId(TipoServizio tipo) {
		if(TipoServizio.FRUIZIONE.equals(tipo)) {
			return ErogazioneTestMetricsUtils.SOGGETTO_INTERNO + "/" + ErogazioneTestMetricsUtils.SOGGETTO_ESTERNO + "/" + SERVICE + "/v" + SERVICE_VERSION;
		}
		return ErogazioneTestMetricsUtils.SOGGETTO_INTERNO + "/" + SERVICE + "/v" + SERVICE_VERSION;
	}
	private static String url(TipoServizio tipo) {
		String base = System.getProperty("govway_base_path");
		if(TipoServizio.FRUIZIONE.equals(tipo)) {
			return base + "/out/" + interfaceId(tipo) + "/" + OPERAZIONE;
		}
		return base + "/" + interfaceId(tipo) + "/" + OPERAZIONE;
	}
}
