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

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

import org.openspcoop2.core.config.PortaApplicativa;
import org.openspcoop2.core.config.PortaDelegata;
import org.openspcoop2.core.config.Proprieta;
import org.openspcoop2.pdd.core.observability.GovwayMeterRegistry;
import org.openspcoop2.pdd.core.observability.ServiceMetricsLabels;
import org.openspcoop2.protocol.sdk.state.RequestConfig;
import org.openspcoop2.protocol.sdk.state.RequestInfo;

/**
 * Verifica l'abilitazione delle metriche di dettaglio per servizio ({@link ServiceMetricsLabels#isEnabled}) rispetto al
 * default globale 'observability.metrics.details': con il default a true un'erogazione o fruizione senza la proprietà
 * produce le metriche per servizio e la proprietà a false la esclude; con il default a false le produce solo con la
 * proprietà a true. La proprietà della porta prevale sempre sul default, che non viene letto se la proprietà è presente.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ServiceMetricsDetailsTest {

	public static void main(String[] args) throws Exception {
		test();
	}

	private static int verifiche = 0;

	private static final BooleanSupplier DEFAULT_TRUE = () -> true;
	private static final BooleanSupplier DEFAULT_FALSE = () -> false;
	/** Default che non deve essere letto: la proprietà della porta prevale. */
	private static final BooleanSupplier DEFAULT_NON_LETTO = () -> {
		throw new IllegalStateException("Il default globale non deve essere letto se la porta definisce la proprietà");
	};

	public static void test() throws Exception {
		verifiche = 0;

		// 1) default globale true: dettaglio su tutti i servizi, escluso solo chi imposta la proprietà a false
		check("default true, erogazione senza proprietà", true, isEnabled(erogazione(null), DEFAULT_TRUE));
		check("default true, fruizione senza proprietà", true, isEnabled(fruizione(null), DEFAULT_TRUE));
		check("default true, erogazione con proprietà false", false, isEnabled(erogazione("false"), DEFAULT_TRUE));
		check("default true, fruizione con proprietà false", false, isEnabled(fruizione("false"), DEFAULT_TRUE));
		check("default true, erogazione con proprietà true", true, isEnabled(erogazione("true"), DEFAULT_TRUE));

		// 2) default globale false: dettaglio solo sui servizi con la proprietà a true
		check("default false, erogazione senza proprietà", false, isEnabled(erogazione(null), DEFAULT_FALSE));
		check("default false, fruizione senza proprietà", false, isEnabled(fruizione(null), DEFAULT_FALSE));
		check("default false, erogazione con proprietà true", true, isEnabled(erogazione("true"), DEFAULT_FALSE));
		check("default false, fruizione con proprietà true", true, isEnabled(fruizione("true"), DEFAULT_FALSE));

		// 3) proprietà presente: prevale sul default, che non viene letto; abilita solo 'true' (maiuscole e spazi ammessi)
		check("proprietà ' TRUE ' (default non letto)", true, isEnabled(erogazione(" TRUE "), DEFAULT_NON_LETTO));
		check("proprietà false (default non letto)", false, isEnabled(fruizione("false"), DEFAULT_NON_LETTO));
		check("proprietà con valore non booleano (default non letto)", false, isEnabled(erogazione("si"), DEFAULT_NON_LETTO));

		// 4) richiesta non associata a un'erogazione o fruizione: nessuna label di servizio, anche con default true
		check("default true, nessuna porta", false, isEnabled(new RequestConfig(), DEFAULT_TRUE));
		check("RequestInfo null", false, ServiceMetricsLabels.isEnabled(null));
		check("RequestInfo senza RequestConfig", false, ServiceMetricsLabels.isEnabled(new RequestInfo()));

		System.out.println("Test abilitazione delle metriche di dettaglio completato: "+verifiche+" verifiche effettuate");
	}

	private static RequestConfig erogazione(String details) {
		PortaApplicativa pa = new PortaApplicativa();
		pa.setNome("gw_ENTE/gw_TestMetrics/v1");
		if(details!=null) {
			pa.addProprieta(proprieta(details));
		}
		RequestConfig rc = new RequestConfig();
		rc.setPortaApplicativa(pa);
		return rc;
	}
	private static RequestConfig fruizione(String details) {
		PortaDelegata pd = new PortaDelegata();
		pd.setNome("gw_ENTE/gw_ENTE/gw_TestMetrics/v1");
		if(details!=null) {
			pd.addProprieta(proprieta(details));
		}
		RequestConfig rc = new RequestConfig();
		rc.setPortaDelegata(pd);
		return rc;
	}
	private static Proprieta proprieta(String valore) {
		Proprieta p = new Proprieta();
		p.setNome(GovwayMeterRegistry.PROPRIETA_METRICHE_DETAILS);
		p.setValore(valore);
		return p;
	}

	private static boolean isEnabled(RequestConfig rc, BooleanSupplier detailsDefault) throws Exception {
		Method m = ServiceMetricsLabels.class.getDeclaredMethod("isEnabled", RequestConfig.class, BooleanSupplier.class);
		m.setAccessible(true);
		return (Boolean) m.invoke(null, rc, detailsDefault);
	}
	private static void check(String nome, boolean atteso, boolean ottenuto) throws Exception {
		if(atteso!=ottenuto) {
			throw new Exception("Verifica '"+nome+"' fallita: atteso ["+atteso+"] ottenuto ["+ottenuto+"]");
		}
		verifiche++;
	}
}
