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

package org.openspcoop2.core.observability;

import java.util.HashMap;
import java.util.Map;

/**
 * MetricLabel
 *
 * Registro, unico, dei nomi delle etichette (tag) delle metriche di GovWay. Elimina le stringhe
 * magiche sparse tra {@code ServiceMetricsLabels} e {@code GovwayMeterRegistry} e permette alla
 * configurazione di validare {@code labels.exclude} e {@code labels.<label>.exclude-value} contro
 * etichette realmente esistenti.
 *
 * Le etichette sono solo nomi: quali valori assumono, e quindi quali si possono escludere con
 * {@code labels.<label>.exclude-value}, dipende dalla famiglia che le usa ed e' descritto in
 * {@link MetricFamily#getAllowedValues(MetricLabel)} (es. {@code phase} vale total/service/gateway in
 * {@code duration}, le 33 fasi funzionali in {@code processing}, le fasi del tracciamento in
 * {@code persistence}).
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public enum MetricLabel {

	// --- Etichette identitarie per-servizio (valore libero) ---
	INTERFACE_ID("interface_id"),
	GROUP("group"),
	PROVIDER_TYPE("provider_type"),
	PROVIDER("provider"),
	SENDER_TYPE("sender_type"),
	SENDER("sender"),
	SERVICE_TYPE("service_type"),
	SERVICE("service"),
	SERVICE_VERSION("service_version"),
	ACTION("action"),
	API("api"),
	API_VERSION("api_version"),
	API_PROVIDER_TYPE("api_provider_type"),
	API_PROVIDER("api_provider"),
	TAGS("tags"),

	// --- Etichette dell'aggregata e di dettaglio (valore libero) ---
	ROLE("role"),
	RESULT_CLASS("result_class"),
	RESULT_CODE("result_code"),
	HTTP_STATUS("http_status"),
	PROTOCOL("protocol"),
	COMPONENT("component"),

	// --- Etichette degli eventi (valore libero) ---
	EVENT_TYPE("type"),
	EVENT_CODE("code"),
	SEVERITY("severity"),
	CLUSTER_ID("cluster_id"),

	// --- Etichette con dominio enumerabile (valori ammessi definiti per famiglia in MetricFamily) ---
	PHASE("phase"),
	DIRECTION("direction");

	private final String name;

	MetricLabel(String name) {
		this.name = name;
	}

	public String getName() {
		return this.name;
	}

	/** Indice nome -&gt; etichetta per una risoluzione O(1) nel percorso di emissione. */
	private static final Map<String, MetricLabel> BY_NAME = new HashMap<>();
	static {
		for (MetricLabel label : values()) {
			BY_NAME.put(label.name, label);
		}
	}

	/**
	 * Risolve un'etichetta dal suo nome (match esatto sul nome normalizzato).
	 *
	 * @return l'etichetta, oppure {@code null} se il nome non e' noto.
	 */
	public static MetricLabel fromName(String name) {
		return (name!=null) ? BY_NAME.get(name.trim()) : null;
	}
}
