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

import java.util.Locale;

import org.openspcoop2.core.observability.MeterType;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.config.NamingConvention;
import io.micrometer.prometheusmetrics.PrometheusNamingConvention;

/**
 * GovwayPrometheusNamingConvention
 *
 * Convenzione di naming Prometheus di Micrometer, con un'unica differenza: per le metriche esposte con
 * piu' tipi ({@code <nome>_<tipo>}, cfr. {@code MeterSpec#meterName}) l'unita' di misura non viene
 * accodata di nuovo. Senza questa eccezione {@code govway_request_duration_seconds_histogram}
 * verrebbe esposta come {@code govway_request_duration_seconds_histogram_seconds}.
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class GovwayPrometheusNamingConvention implements NamingConvention {

	private static final String[] TYPE_SUFFIXES;
	static {
		MeterType[] types = MeterType.values();
		TYPE_SUFFIXES = new String[types.length];
		for (int i = 0; i < types.length; i++) {
			TYPE_SUFFIXES[i] = "_" + types[i].name().toLowerCase(Locale.ROOT);
		}
	}

	private final NamingConvention delegate = new PrometheusNamingConvention();

	@Override
	public String name(String name, Meter.Type type, String baseUnit) {
		String conventional = this.delegate.name(name, type, baseUnit);
		if(name==null) {
			return conventional;
		}
		for (String suffix : TYPE_SUFFIXES) {
			if(name.endsWith(suffix)) {
				int idx = conventional.lastIndexOf(suffix + "_");
				if(idx>0) {
					// rimuove l'unita' accodata dopo il suffisso di tipo
					return conventional.substring(0, idx + suffix.length());
				}
				return conventional;
			}
		}
		return conventional;
	}

	@Override
	public String tagKey(String key) {
		return this.delegate.tagKey(key);
	}

	@Override
	public String tagValue(String value) {
		return this.delegate.tagValue(value);
	}
}
