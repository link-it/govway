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

import java.io.Serializable;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * MeterSpec
 *
 * Specifica immutabile della forma di una metrica a distribuzione, per una data coppia
 * (famiglia, scope): tipo (o tipi) di esposizione, bucket SLO, percentili e parametri della statistica di
 * distribuzione di Micrometer (finestra, numero di sotto-finestre, precisione). Questi parametri sono
 * proprieta' del nome-metrica e quindi <b>globali</b>: non sono ridefinibili per singolo
 * servizio (nomi-metrica distinti per aggregata e per-servizio possono invece avere spec
 * diverse). I bucket sono numerici generici: l'interpretazione (millisecondi o byte)
 * dipende dall'{@link MetricFamily.Unit} della famiglia.
 *
 * Una spec puo' indicare piu' tipi (es. {@code histogram,summary,quantile}): in tal caso viene
 * registrato un meter per ciascun tipo e il nome di ognuno e' {@code <nome>_<tipo>}
 * ({@link #meterName(String, MeterType)}); con un solo tipo il nome resta invariato.
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class MeterSpec implements Serializable {

	private static final long serialVersionUID = 1L;

	private final List<MeterType> types;
	private final double[] buckets;
	private final double[] percentiles;
	/** Durata (secondi) della finestra della statistica di distribuzione; {@code null} = default Micrometer (120s). */
	private final Integer expirySeconds;
	/** Numero di sotto-finestre in rotazione della statistica; {@code null} = default Micrometer (3). */
	private final Integer bufferLength;
	/** Cifre significative di precisione dei percentili; {@code null} = default Micrometer (1). */
	private final Integer percentilePrecision;

	/**
	 * @param type tipo di esposizione (non {@code null})
	 * @param buckets confini SLO (ms o byte secondo la famiglia); {@code null} equivale a nessun bucket
	 * @param percentiles percentili client-side in (0,1); {@code null} equivale a nessun percentile
	 */
	public MeterSpec(MeterType type, double[] buckets, double[] percentiles) {
		this(Collections.singletonList(type), buckets, percentiles, null, null, null);
	}

	/**
	 * @param type tipo di esposizione (non {@code null})
	 * @see #MeterSpec(List, double[], double[], Integer, Integer, Integer)
	 */
	public MeterSpec(MeterType type, double[] buckets, double[] percentiles,
			Integer expirySeconds, Integer bufferLength, Integer percentilePrecision) {
		this(Collections.singletonList(type), buckets, percentiles, expirySeconds, bufferLength, percentilePrecision);
	}

	/**
	 * @param types tipi di esposizione, senza duplicati (almeno uno)
	 * @param buckets confini SLO (ms o byte secondo la famiglia); {@code null} equivale a nessun bucket
	 * @param percentiles percentili client-side in (0,1); {@code null} equivale a nessun percentile
	 * @param expirySeconds finestra (secondi) della statistica di distribuzione, per percentili e {@code _max}; {@code null} = default
	 * @param bufferLength numero di sotto-finestre in rotazione della statistica; {@code null} = default
	 * @param percentilePrecision cifre significative di precisione dei percentili; {@code null} = default
	 */
	public MeterSpec(List<MeterType> types, double[] buckets, double[] percentiles,
			Integer expirySeconds, Integer bufferLength, Integer percentilePrecision) {
		this.types = Collections.unmodifiableList(new java.util.ArrayList<>(types));
		this.buckets = (buckets!=null) ? buckets.clone() : new double[0];
		this.percentiles = (percentiles!=null) ? percentiles.clone() : new double[0];
		this.expirySeconds = expirySeconds;
		this.bufferLength = bufferLength;
		this.percentilePrecision = percentilePrecision;
	}

	/** Il (primo) tipo di esposizione. */
	public MeterType getType() {
		return this.types.get(0);
	}

	/** Tutti i tipi di esposizione, nell'ordine configurato. */
	public List<MeterType> getTypes() {
		return this.types;
	}

	/** {@code true} se la metrica e' esposta con piu' tipi (un meter per tipo, con il tipo come suffisso del nome). */
	public boolean isMultiType() {
		return this.types.size() > 1;
	}

	/**
	 * Nome del meter per il tipo indicato: il nome originale se la spec ha un solo tipo,
	 * altrimenti {@code <nome>_<tipo>} (es. {@code govway_request_duration_seconds_histogram}).
	 */
	public String meterName(String baseName, MeterType type) {
		if(!isMultiType()) {
			return baseName;
		}
		return baseName + "_" + type.name().toLowerCase(Locale.ROOT);
	}

	/** Copia difensiva dei bucket (array vuoto se non configurati). */
	public double[] getBuckets() {
		return this.buckets.clone();
	}

	/** Copia difensiva dei percentili (array vuoto se non configurati). */
	public double[] getPercentiles() {
		return this.percentiles.clone();
	}

	public boolean hasBuckets() {
		return this.buckets.length > 0;
	}

	public boolean hasPercentiles() {
		return this.percentiles.length > 0;
	}

	/** Finestra (secondi) della statistica di distribuzione; {@code null} se non configurata (default Micrometer). */
	public Integer getExpirySeconds() {
		return this.expirySeconds;
	}

	/** Numero di sotto-finestre della statistica; {@code null} se non configurato (default Micrometer). */
	public Integer getBufferLength() {
		return this.bufferLength;
	}

	/** Precisione (cifre significative) dei percentili; {@code null} se non configurata (default Micrometer). */
	public Integer getPercentilePrecision() {
		return this.percentilePrecision;
	}

	@Override
	public String toString() {
		return "MeterSpec[types=" + this.types
				+ ", buckets=" + Arrays.toString(this.buckets)
				+ ", percentiles=" + Arrays.toString(this.percentiles)
				+ ", expirySeconds=" + this.expirySeconds
				+ ", bufferLength=" + this.bufferLength
				+ ", percentilePrecision=" + this.percentilePrecision + "]";
	}
}
