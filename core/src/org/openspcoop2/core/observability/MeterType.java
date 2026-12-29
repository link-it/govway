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

import java.util.Locale;

/**
 * MeterType
 *
 * Tipo con cui una famiglia di metriche a distribuzione viene esposta:
 * <ul>
 *   <li>{@code HISTOGRAM}: istogramma con bucket SLO ({@code _bucket{le}}+count+sum),
 *       aggregabile a query-time tramite {@code histogram_quantile()};</li>
 *   <li>{@code SUMMARY}: solo count+sum (non aggregabile tra istanze);</li>
 *   <li>{@code QUANTILE}: summary con percentili calcolati lato client ({@code {quantile}}),
 *       richiede la configurazione dei percentili.</li>
 * </ul>
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public enum MeterType {

	HISTOGRAM,
	SUMMARY,
	QUANTILE;

	/**
	 * Converte il valore di una proprieta' nel tipo corrispondente (case-insensitive).
	 *
	 * @param value valore testuale della proprieta' (es. {@code histogram})
	 * @return il {@link MeterType} corrispondente, oppure {@code null} se il valore non e' valido
	 *         (la gestione dell'errore e' lasciata al chiamante: fail-fast nel globale,
	 *         warn+skip negli override di servizio).
	 */
	public static MeterType fromProperty(String value) {
		if(value==null) {
			return null;
		}
		String normalized = value.trim().toLowerCase(Locale.ROOT);
		for (MeterType type : values()) {
			if(type.name().toLowerCase(Locale.ROOT).equals(normalized)) {
				return type;
			}
		}
		return null;
	}
}
