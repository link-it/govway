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
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

import org.openspcoop2.core.observability.MetricFamily.Scope;
import org.openspcoop2.utils.UtilsException;
import org.slf4j.Logger;

/**
 * MetricsConfig
 *
 * Configurazione, immutabile, delle famiglie di metriche: per ogni coppia (famiglia, scope) tiene
 * l'abilitazione, il {@link LabelFilter} con le etichette da azzerare e i valori da non registrare e -
 * per le famiglie a distribuzione - la {@link MeterSpec} (tipo/bucket/percentili e parametri della
 * statistica di distribuzione di Micrometer).
 *
 * L'abilitazione si risolve come le altre proprieta' per scope: {@code family.<fam>.<scope>.enabled}
 * se valorizzata, altrimenti {@code family.<fam>.enabled}, altrimenti {@code true}.
 *
 * Due sole modalita' di costruzione, con lo stesso parser ma politiche d'errore opposte:
 * <ul>
 *   <li>{@link #fromGlobal(Logger, UnaryOperator)}: base globale (file di configurazione);
 *       un errore viene loggato a livello {@code error} e propagato come {@link UtilsException}
 *       (fail-fast: l'avvio si interrompe).</li>
 *   <li>{@link #withOverrides(Logger, UnaryOperator)}: deriva una variante per-servizio a partire
 *       da {@code this} (copy-on-write); un errore viene loggato a livello {@code warn} e il
 *       valore globale e' mantenuto (mai eccezione: non si interrompe mai il traffico).</li>
 * </ul>
 *
 * Risoluzione delle esclusioni per (famiglia, scope), senza livello globale e con sostituzione
 * completa (nessun merge tra livelli): vince il livello {@code family.scope} se presente, altrimenti
 * {@code family}. Una chiave presente ma vuota azzera il livello sottostante.
 * <pre>
 *   observability.metrics.family.&lt;fam&gt;.labels.exclude=&lt;label&gt;,...
 *   observability.metrics.family.&lt;fam&gt;.&lt;scope&gt;.labels.exclude=&lt;label&gt;,...
 *   observability.metrics.family.&lt;fam&gt;.labels.&lt;label&gt;.exclude-value=&lt;v&gt;,...
 *   observability.metrics.family.&lt;fam&gt;.&lt;scope&gt;.labels.&lt;label&gt;.exclude-value=&lt;v&gt;,...
 * </pre>
 *
 * Nella derivazione per-servizio sono ridefinibili {@code enabled} e i {@link LabelFilter}:
 * tipo/bucket/percentili e parametri della statistica sono proprieta' del nome-metrica (globali) e non vengono mai toccati
 * (eventuali proprieta' di questo tipo sulla porta vengono segnalate e ignorate).
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class MetricsConfig implements Serializable {

	private static final long serialVersionUID = 1L;

	// ---- Prefissi e nomi delle proprieta' ----

	static final String PREFIX = "observability.metrics.";
	static final String FAMILY_PREFIX = PREFIX + "family.";
	/**
	 * Abilitazione delle metriche di dettaglio per servizio. Sulla porta (erogazione/fruizione) abilita il servizio;
	 * nel file globale e' il default per le porte che non la definiscono (default: false).
	 */
	public static final String KEY_DETAILS = PREFIX + "details";
	/**
	 * Valore dei filtri delle etichette ({@code labels.exclude} e {@code labels.<label>.exclude-value}) che annulla
	 * il filtro ereditato, equivalente al valore vuoto. A differenza del vuoto e' utilizzabile anche tra le Proprieta'
	 * di una porta, dove il valore e' obbligatorio.
	 */
	public static final String NESSUN_FILTRO = "none";

	// ---- Stato immutabile ----

	/** Per ogni (famiglia, scope) l'abilitazione. */
	private final Map<MetricFamily, Map<Scope, Boolean>> enabled;
	/** Solo famiglie a distribuzione; per ciascuna, la spec di ogni scope supportato. */
	private final Map<MetricFamily, Map<Scope, MeterSpec>> specs;
	/** Per ogni (famiglia, scope) il filtro delle etichette. */
	private final Map<MetricFamily, Map<Scope, LabelFilter>> labelFilters;
	/** Default delle metriche di dettaglio per le porte che non definiscono {@link #KEY_DETAILS}. */
	private final boolean detailsDefault;

	private MetricsConfig(Builder builder) {
		this.detailsDefault = builder.details;
		Map<MetricFamily, Map<Scope, Boolean>> en = new EnumMap<>(MetricFamily.class);
		for (Map.Entry<MetricFamily, Map<Scope, Boolean>> e : builder.enabled.entrySet()) {
			en.put(e.getKey(), Collections.unmodifiableMap(new EnumMap<>(e.getValue())));
		}
		this.enabled = Collections.unmodifiableMap(en);
		this.specs = Collections.unmodifiableMap(builder.specs);

		Map<MetricFamily, Map<Scope, LabelFilter>> filters = new EnumMap<>(MetricFamily.class);
		for (MetricFamily family : MetricFamily.values()) {
			Map<Scope, LabelFilter> perScope = new EnumMap<>(Scope.class);
			for (Scope scope : family.getScopes()) {
				Set<MetricLabel> blanked = builder.blanked.get(family).get(scope);
				Map<MetricLabel, Set<String>> dropped = builder.dropped.get(family).get(scope);
				perScope.put(scope, LabelFilter.of(blanked, dropped));
			}
			filters.put(family, Collections.unmodifiableMap(perScope));
		}
		this.labelFilters = Collections.unmodifiableMap(filters);
	}

	// ---- Factory ----

	/**
	 * Costruisce la configurazione globale a partire dalla sorgente di proprieta' (tipicamente
	 * il file {@code govway.observability.properties}). Fail-fast: su errore logga {@code error}
	 * e lancia {@link UtilsException}.
	 *
	 * @param log logger (puo' essere {@code null})
	 * @param source risolutore chiave -&gt; valore ({@code null} se la chiave non e' valorizzata)
	 */
	public static MetricsConfig fromGlobal(Logger log, UnaryOperator<String> source) throws UtilsException {
		if(source==null) {
			throw new UtilsException("Sorgente delle proprieta' di observability non disponibile");
		}
		Builder builder = Builder.defaults();
		try {
			applyOverridable(builder, source, true, log);
			applyGlobalOnly(builder, source);
		}catch(InvalidMetricsConfigException e) {
			if(log!=null) {
				log.error("Observability: configurazione delle metriche non valida: {}", e.getMessage());
			}
			throw new UtilsException("Configurazione delle metriche non valida: "+e.getMessage(), e);
		}
		return new MetricsConfig(builder);
	}

	/**
	 * Deriva una variante per-servizio applicando gli override letti dalle proprieta' della porta.
	 * Non lancia mai: un override non valido viene loggato a livello {@code warn} e si mantiene il
	 * valore globale. Tipo/bucket/percentili (globali) non vengono toccati e, se presenti sulla
	 * porta, vengono segnalati e ignorati.
	 *
	 * @param log logger (puo' essere {@code null})
	 * @param source risolutore chiave -&gt; valore sulle proprieta' della porta
	 * @return una nuova configurazione; {@code this} se {@code source} e' {@code null}
	 */
	public MetricsConfig withOverrides(Logger log, UnaryOperator<String> source) {
		if(source==null) {
			return this;
		}
		Builder builder = Builder.from(this);
		try {
			applyOverridable(builder, source, false, log);
		}catch(InvalidMetricsConfigException e) {
			// Non accade con failFast=false (report() non rilancia), gestito per robustezza.
			if(log!=null) {
				log.warn("Observability: override di servizio ignorato: {}", e.getMessage());
			}
		}
		warnIfGlobalOnlyPresent(log, source);
		return new MetricsConfig(builder);
	}

	// ---- API di interrogazione ----

	/**
	 * Abilitazione della famiglia per lo scope indicato (aggregata o per-servizio).
	 *
	 * @return {@code true} se la variante (famiglia, scope) va emessa; {@code false} anche se lo scope
	 *         non e' supportato dalla famiglia.
	 */
	public boolean isEnabled(MetricFamily family, Scope scope) {
		if(family==null || scope==null || !family.supportsScope(scope)) {
			return false;
		}
		Map<Scope, Boolean> perScope = this.enabled.get(family);
		Boolean v = (perScope!=null) ? perScope.get(scope) : null;
		return v==null || v.booleanValue();
	}

	/**
	 * Abilitazione di una famiglia per almeno uno dei suoi scope. Per le famiglie a variante singola
	 * ({@code processing}, {@code persistence}, {@code jvm}, {@code gateway}, {@code events}) coincide
	 * con {@link #isEnabled(MetricFamily, Scope)} sul loro unico scope.
	 */
	public boolean isEnabled(MetricFamily family) {
		if(family==null) {
			return false;
		}
		for (Scope scope : family.getScopes()) {
			if(isEnabled(family, scope)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Valore globale di {@link #KEY_DETAILS}: se {@code true} le metriche di dettaglio sono prodotte da tutte le
	 * erogazioni/fruizioni, salvo quelle che definiscono la proprieta' sulla porta con valore {@code false}.
	 */
	public boolean isDetailsDefault() {
		return this.detailsDefault;
	}

	/** Spec della coppia (famiglia, scope), oppure {@code null} se non applicabile. */
	public MeterSpec getSpec(MetricFamily family, Scope scope) {
		Map<Scope, MeterSpec> perScope = this.specs.get(family);
		return (perScope!=null) ? perScope.get(scope) : null;
	}

	/** Filtro delle etichette per (famiglia, scope); mai {@code null} ({@link LabelFilter#EMPTY} se assente). */
	public LabelFilter getLabelFilter(MetricFamily family, Scope scope) {
		Map<Scope, LabelFilter> perScope = this.labelFilters.get(family);
		if(perScope==null) {
			return LabelFilter.EMPTY;
		}
		LabelFilter filter = perScope.get(scope);
		return (filter!=null) ? filter : LabelFilter.EMPTY;
	}

	// ---- Parser condiviso ----

	/**
	 * Applica le proprieta' ridefinibili (enabled e filtri delle etichette). In modalita'
	 * fail-fast un errore viene rilanciato; altrimenti viene loggato come warning e la chiave
	 * viene saltata (si mantiene il valore gia' presente nel builder).
	 */
	private static void applyOverridable(Builder builder, UnaryOperator<String> source, boolean failFast, Logger log) {
		for (MetricFamily family : MetricFamily.values()) {

			for (Scope scope : family.getScopes()) {
				// enabled: livello scope poi family (il vuoto equivale all'assenza)
				String enabledKey = keyEnabledScoped(family, scope);
				String enabledValue = source.apply(enabledKey);
				if(!nonEmpty(enabledValue)) {
					enabledKey = keyEnabled(family);
					enabledValue = source.apply(enabledKey);
				}
				if(nonEmpty(enabledValue)) {
					try {
						builder.enabled.get(family).put(scope, parseBoolean(enabledValue, enabledKey));
					}catch(InvalidMetricsConfigException e) {
						report(e, failFast, log);
					}
				}

				applyLabelFilter(builder, source, failFast, log, family, scope);
			}
		}
	}

	/** Risolve e applica, per una coppia (famiglia, scope), le etichette azzerate e i valori esclusi. */
	private static void applyLabelFilter(Builder builder, UnaryOperator<String> source, boolean failFast, Logger log,
			MetricFamily family, Scope scope) {

		// labels.exclude (azzeramento): livello scope poi family
		String blankedKey = presentKey(source, keyBlankedScoped(family, scope), keyBlankedFamily(family));
		String blankedValue = source.apply(blankedKey);
		if(blankedValue!=null) {
			try {
				builder.blanked.get(family).put(scope, parseBlankedLabels(blankedValue, blankedKey, family, scope));
			}catch(InvalidMetricsConfigException e) {
				report(e, failFast, log);
			}
		}

		// labels.<label>.exclude-value (esclusione valori): per ciascuna etichetta
		for (MetricLabel label : MetricLabel.values()) {
			String droppedKey = presentKey(source, keyDropScoped(family, scope, label), keyDropFamily(family, label));
			String droppedValue = source.apply(droppedKey);
			if(droppedValue==null) {
				continue;
			}
			try {
				if(!family.isEnumerable(label)) {
					throw new InvalidMetricsConfigException("Proprieta' '"+droppedKey
							+"': la label '"+label.getName()+"' non e' enumerabile per la famiglia '"+family.getKey()+"' (exclude-value non ammesso)");
				}
				builder.dropped.get(family).get(scope).put(label, parseExcludedValues(droppedValue, droppedKey, family, label));
			}catch(InvalidMetricsConfigException e) {
				report(e, failFast, log);
			}
		}
	}

	/**
	 * Applica le proprieta' globali (tipo/bucket/percentili) alle sole famiglie a distribuzione,
	 * costruendo le {@link MeterSpec} per ogni scope. Usato solo in {@link #fromGlobal}: sempre
	 * fail-fast.
	 */
	private static void applyGlobalOnly(Builder builder, UnaryOperator<String> source) {
		String details = source.apply(KEY_DETAILS);
		if(nonEmpty(details)) {
			builder.details = parseBoolean(details, KEY_DETAILS).booleanValue();
		}
		for (MetricFamily family : MetricFamily.values()) {

			if(!family.isDistribution()) {
				for (String key : new String[] {keyType(family), keyExpiry(family), keyBufferLength(family), keyPercentilePrecision(family)}) {
					if(nonEmpty(source.apply(key))) {
						throw new InvalidMetricsConfigException("Proprieta' '"+key
								+"': non ammessa per la famiglia '"+family.getKey()+"' (non a distribuzione)");
					}
				}
				continue;
			}

			Map<Scope, MeterSpec> perScope = new EnumMap<>(Scope.class);
			for (Scope scope : family.getScopes()) {
				List<MeterType> types = resolveTypes(source, family, scope);
				double[] buckets = resolveBuckets(source, family, scope);
				double[] percentiles = resolvePercentiles(source, family, scope);
				if(types.contains(MeterType.QUANTILE) && percentiles.length==0) {
					throw new InvalidMetricsConfigException("Famiglia '"+family.getKey()+"' scope '"+scope.getToken()
							+"': type=quantile richiede i percentili (proprieta' '"+keyPercentiles(family)+"')");
				}
				Integer expiry = resolveInt(source, keyExpiryScoped(family, scope), keyExpiry(family), 1, Integer.MAX_VALUE);
				Integer bufferLength = resolveInt(source, keyBufferLengthScoped(family, scope), keyBufferLength(family), 1, Integer.MAX_VALUE);
				Integer precision = resolveInt(source, keyPercentilePrecisionScoped(family, scope), keyPercentilePrecision(family), 0, 5);
				perScope.put(scope, new MeterSpec(types, buckets, percentiles, expiry, bufferLength, precision));
			}
			builder.specs.put(family, perScope);
		}
	}

	/** Segnala (warn) le proprieta' globali (tipo/bucket/percentili) presenti sulla porta, che vengono ignorate. */
	private void warnIfGlobalOnlyPresent(Logger log, UnaryOperator<String> source) {
		if(log==null) {
			return;
		}
		for (MetricFamily family : MetricFamily.values()) {
			if(!family.isDistribution()) {
				continue;
			}
			warnIfPresent(log, source, keyType(family), family);
			warnIfPresent(log, source, keyBuckets(family), family);
			warnIfPresent(log, source, keyPercentiles(family), family);
			warnIfPresent(log, source, keyExpiry(family), family);
			warnIfPresent(log, source, keyBufferLength(family), family);
			warnIfPresent(log, source, keyPercentilePrecision(family), family);
			for (Scope scope : family.getScopes()) {
				warnIfPresent(log, source, keyTypeScoped(family, scope), family);
				warnIfPresent(log, source, keyBucketsScoped(family, scope), family);
				warnIfPresent(log, source, keyPercentilesScoped(family, scope), family);
				warnIfPresent(log, source, keyExpiryScoped(family, scope), family);
				warnIfPresent(log, source, keyBufferLengthScoped(family, scope), family);
				warnIfPresent(log, source, keyPercentilePrecisionScoped(family, scope), family);
			}
		}
	}

	private static void warnIfPresent(Logger log, UnaryOperator<String> source, String key, MetricFamily family) {
		if(nonEmpty(source.apply(key))) {
			log.warn("Observability: la proprieta' '{}' (tipo/bucket/percentili/statistica della famiglia '{}') e' globale "
					+ "e non puo' essere ridefinita per servizio: ignorata", key, family.getKey());
		}
	}

	// ---- Risoluzione override+default dei parametri globali ----

	/**
	 * Tipi di esposizione (lista separata da virgola, es. {@code histogram,summary,quantile}): con piu' tipi
	 * viene registrato un meter per tipo, con il tipo come suffisso del nome.
	 */
	private static List<MeterType> resolveTypes(UnaryOperator<String> source, MetricFamily family, Scope scope) {
		String value = firstNonEmpty(source.apply(keyTypeScoped(family, scope)), source.apply(keyType(family)));
		if(value==null) {
			return Collections.singletonList(family.getDefaultType());
		}
		List<MeterType> types = new ArrayList<>();
		for (String token : splitCsv(value)) {
			MeterType type = MeterType.fromProperty(token);
			if(type==null) {
				throw new InvalidMetricsConfigException("Proprieta' di tipo della famiglia '"+family.getKey()
						+"': valore non valido '"+token+"' (ammessi: histogram|summary|quantile)");
			}
			if(types.contains(type)) {
				throw new InvalidMetricsConfigException("Proprieta' di tipo della famiglia '"+family.getKey()
						+"': tipo '"+token+"' indicato piu' volte");
			}
			types.add(type);
		}
		if(types.isEmpty()) {
			return Collections.singletonList(family.getDefaultType());
		}
		return types;
	}

	private static double[] resolveBuckets(UnaryOperator<String> source, MetricFamily family, Scope scope) {
		String value = firstNonEmpty(source.apply(keyBucketsScoped(family, scope)), source.apply(keyBuckets(family)));
		return parsePositiveList(value, keyBuckets(family));
	}

	private static double[] resolvePercentiles(UnaryOperator<String> source, MetricFamily family, Scope scope) {
		String value = firstNonEmpty(source.apply(keyPercentilesScoped(family, scope)), source.apply(keyPercentiles(family)));
		return parsePercentiles(value, keyPercentiles(family));
	}

	/** Intero in [min,max] risolto scope poi famiglia; {@code null} se non valorizzato (si usa il default di Micrometer). */
	private static Integer resolveInt(UnaryOperator<String> source, String scopedKey, String familyKey, int min, int max) {
		String key = scopedKey;
		String value = source.apply(scopedKey);
		if(!nonEmpty(value)) {
			key = familyKey;
			value = source.apply(familyKey);
		}
		if(!nonEmpty(value)) {
			return null;
		}
		int n;
		try {
			n = Integer.parseInt(value.trim());
		}catch(NumberFormatException e) {
			throw new InvalidMetricsConfigException("Proprieta' '"+key+"': valore non intero '"+value+"'");
		}
		if(n<min || n>max) {
			throw new InvalidMetricsConfigException("Proprieta' '"+key+"': valore "+n+" fuori dall'intervallo ammesso ["+min+","
					+(max==Integer.MAX_VALUE ? "..." : String.valueOf(max))+"]");
		}
		return Integer.valueOf(n);
	}

	// ---- Nomi delle proprieta' ----

	static String keyEnabled(MetricFamily family) {
		return FAMILY_PREFIX + family.getKey() + ".enabled";
	}

	static String keyEnabledScoped(MetricFamily family, Scope scope) {
		return FAMILY_PREFIX + family.getKey() + "." + scope.getToken() + ".enabled";
	}

	static String keyExpiry(MetricFamily family) {
		return FAMILY_PREFIX + family.getKey() + ".expiryS";
	}

	static String keyExpiryScoped(MetricFamily family, Scope scope) {
		return FAMILY_PREFIX + family.getKey() + "." + scope.getToken() + ".expiryS";
	}

	static String keyBufferLength(MetricFamily family) {
		return FAMILY_PREFIX + family.getKey() + ".bufferLength";
	}

	static String keyBufferLengthScoped(MetricFamily family, Scope scope) {
		return FAMILY_PREFIX + family.getKey() + "." + scope.getToken() + ".bufferLength";
	}

	static String keyPercentilePrecision(MetricFamily family) {
		return FAMILY_PREFIX + family.getKey() + ".percentilePrecision";
	}

	static String keyPercentilePrecisionScoped(MetricFamily family, Scope scope) {
		return FAMILY_PREFIX + family.getKey() + "." + scope.getToken() + ".percentilePrecision";
	}

	static String keyType(MetricFamily family) {
		return FAMILY_PREFIX + family.getKey() + ".type";
	}

	static String keyTypeScoped(MetricFamily family, Scope scope) {
		return FAMILY_PREFIX + family.getKey() + "." + scope.getToken() + ".type";
	}

	static String keyBuckets(MetricFamily family) {
		return PREFIX + family.getKey() + family.getUnit().getSlotSuffix();
	}

	static String keyBucketsScoped(MetricFamily family, Scope scope) {
		return PREFIX + family.getKey() + "." + scope.getToken() + family.getUnit().getSlotSuffix();
	}

	static String keyPercentiles(MetricFamily family) {
		return PREFIX + family.getKey() + family.getUnit().getPercentileSuffix();
	}

	static String keyPercentilesScoped(MetricFamily family, Scope scope) {
		return PREFIX + family.getKey() + "." + scope.getToken() + family.getUnit().getPercentileSuffix();
	}

	static String keyBlankedFamily(MetricFamily family) {
		return FAMILY_PREFIX + family.getKey() + ".labels.exclude";
	}

	static String keyBlankedScoped(MetricFamily family, Scope scope) {
		return FAMILY_PREFIX + family.getKey() + "." + scope.getToken() + ".labels.exclude";
	}

	static String keyDropFamily(MetricFamily family, MetricLabel label) {
		return FAMILY_PREFIX + family.getKey() + ".labels." + label.getName() + ".exclude-value";
	}

	static String keyDropScoped(MetricFamily family, Scope scope, MetricLabel label) {
		return FAMILY_PREFIX + family.getKey() + "." + scope.getToken() + ".labels." + label.getName() + ".exclude-value";
	}

	// ---- Helper di parsing ----

	private static Boolean parseBoolean(String value, String key) {
		String t = value.trim();
		if("true".equalsIgnoreCase(t)) {
			return Boolean.TRUE;
		}
		if("false".equalsIgnoreCase(t)) {
			return Boolean.FALSE;
		}
		throw new InvalidMetricsConfigException("Proprieta' '"+key+"': valore booleano non valido '"+value+"' (ammessi: true|false)");
	}

	private static Set<MetricLabel> parseBlankedLabels(String value, String key, MetricFamily family, Scope scope) {
		Set<MetricLabel> result = new LinkedHashSet<>();
		for (String token : filterTokens(value, key)) {
			MetricLabel label = MetricLabel.fromName(token);
			if(label==null) {
				throw new InvalidMetricsConfigException("Proprieta' '"+key
						+"' (famiglia '"+family.getKey()+"', scope '"+scope.getToken()+"'): etichetta sconosciuta '"+token+"'");
			}
			result.add(label);
		}
		return result;
	}

	private static Set<String> parseExcludedValues(String value, String key, MetricFamily family, MetricLabel label) {
		Set<String> allowed = family.getAllowedValues(label);
		Set<String> result = new LinkedHashSet<>();
		for (String token : filterTokens(value, key)) {
			if(!allowed.contains(token)) {
				throw new InvalidMetricsConfigException("Proprieta' '"+key+"': valore '"+token
						+"' non valido per la label '"+label.getName()+"' della famiglia '"+family.getKey()+"' (ammessi: "+allowed+")");
			}
			result.add(token);
		}
		return result;
	}

	/**
	 * Valori di un filtro delle etichette: il valore vuoto o {@value #NESSUN_FILTRO} (maiuscole e spazi ammessi)
	 * annullano il filtro e producono una lista vuota; {@value #NESSUN_FILTRO} non puo' essere combinato con altri valori.
	 */
	private static List<String> filterTokens(String value, String key) {
		List<String> tokens = splitCsv(value);
		for (String token : tokens) {
			if(NESSUN_FILTRO.equalsIgnoreCase(token)) {
				if(tokens.size()>1) {
					throw new InvalidMetricsConfigException("Proprieta' '"+key+"': il valore '"+NESSUN_FILTRO
							+"' annulla il filtro e non puo' essere indicato insieme ad altri valori");
				}
				return new ArrayList<>();
			}
		}
		return tokens;
	}

	private static List<String> splitCsv(String value) {
		List<String> result = new ArrayList<>();
		for (String s : value.split(",")) {
			String t = s.trim();
			if(!t.isEmpty()) {
				result.add(t);
			}
		}
		return result;
	}

	private static double[] parsePositiveList(String value, String key) {
		if(!nonEmpty(value)) {
			return new double[0];
		}
		List<Double> values = new ArrayList<>();
		for (String token : splitCsv(value)) {
			double n = parseDouble(token, key);
			if(n<=0) {
				throw new InvalidMetricsConfigException("Proprieta' '"+key+"': i valori devono essere > 0 (valore: "+token+")");
			}
			values.add(n);
		}
		return toArray(values);
	}

	private static double[] parsePercentiles(String value, String key) {
		if(!nonEmpty(value)) {
			return new double[0];
		}
		List<Double> values = new ArrayList<>();
		for (String token : splitCsv(value)) {
			double n = parseDouble(token, key);
			if(n<=0 || n>=1) {
				throw new InvalidMetricsConfigException("Proprieta' '"+key+"': i percentili devono essere compresi tra 0 e 1 esclusi (valore: "+token+")");
			}
			values.add(n);
		}
		return toArray(values);
	}

	private static double parseDouble(String token, String key) {
		try {
			return Double.parseDouble(token);
		}catch(NumberFormatException e) {
			throw new InvalidMetricsConfigException("Proprieta' '"+key+"': valore non numerico '"+token+"'");
		}
	}

	private static double[] toArray(List<Double> values) {
		double[] result = new double[values.size()];
		for (int i=0; i<result.length; i++) {
			result[i] = values.get(i);
		}
		return result;
	}

	private static boolean nonEmpty(String value) {
		return value!=null && !value.trim().isEmpty();
	}

	/**
	 * Chiave da cui leggere il valore: quella con scope se presente (la presenza, anche se vuota, vince:
	 * consente allo scope di azzerare la famiglia), altrimenti quella di famiglia. I messaggi di errore
	 * citano cosi' la proprieta' effettivamente configurata.
	 */
	private static String presentKey(UnaryOperator<String> source, String scopedKey, String familyKey) {
		return (source.apply(scopedKey)!=null) ? scopedKey : familyKey;
	}

	/** Primo valore non vuoto (usato per i parametri globali, dove il vuoto equivale all'assenza). */
	private static String firstNonEmpty(String a, String b) {
		if(nonEmpty(a)) {
			return a;
		}
		return nonEmpty(b) ? b : null;
	}

	/** In modalita' fail-fast rilancia; altrimenti logga un warning e prosegue. */
	private static void report(InvalidMetricsConfigException e, boolean failFast, Logger log) {
		if(failFast) {
			throw e;
		}
		if(log!=null) {
			log.warn("Observability: override di servizio non valido: {} (ignorato, mantengo la configurazione globale)", e.getMessage());
		}
	}

	// ---- Filtro delle etichette per (famiglia, scope) ----

	/**
	 * LabelFilter
	 *
	 * Filtro immutabile delle etichette di una coppia (famiglia, scope): etichette da azzerare
	 * (valore a {@code ""}) e, per le etichette enumerabili, i valori le cui serie non vanno
	 * registrate.
	 */
	public static final class LabelFilter implements Serializable {

		private static final long serialVersionUID = 1L;

		/** Filtro vuoto condiviso (nessun azzeramento, nessun valore escluso). */
		public static final LabelFilter EMPTY = new LabelFilter(null, null);

		private final Set<MetricLabel> blankedLabels;
		private final Map<MetricLabel, Set<String>> droppedValues;

		private LabelFilter(Set<MetricLabel> blankedLabels, Map<MetricLabel, Set<String>> droppedValues) {
			if(blankedLabels==null || blankedLabels.isEmpty()) {
				this.blankedLabels = Collections.emptySet();
			}else {
				this.blankedLabels = Collections.unmodifiableSet(new LinkedHashSet<>(blankedLabels));
			}
			Map<MetricLabel, Set<String>> dropped = new EnumMap<>(MetricLabel.class);
			if(droppedValues!=null) {
				for (Map.Entry<MetricLabel, Set<String>> e : droppedValues.entrySet()) {
					if(e.getValue()!=null && !e.getValue().isEmpty()) {
						dropped.put(e.getKey(), Collections.unmodifiableSet(new LinkedHashSet<>(e.getValue())));
					}
				}
			}
			this.droppedValues = Collections.unmodifiableMap(dropped);
		}

		/** Filtro per gli insiemi indicati: l'istanza condivisa {@link #EMPTY} se non c'e' nulla da filtrare. */
		static LabelFilter of(Set<MetricLabel> blankedLabels, Map<MetricLabel, Set<String>> droppedValues) {
			LabelFilter f = new LabelFilter(blankedLabels, droppedValues);
			return f.isEmpty() ? EMPTY : f;
		}

		private boolean isEmpty() {
			return this.blankedLabels.isEmpty() && this.droppedValues.isEmpty();
		}

		/** Dopo la deserializzazione un filtro vuoto torna l'istanza condivisa (il data plane la riconosce per identita'). */
		private Object readResolve() {
			return isEmpty() ? EMPTY : this;
		}

		/** {@code true} se l'etichetta va azzerata (valore a {@code ""}). */
		public boolean isLabelBlanked(MetricLabel label) {
			return this.blankedLabels.contains(label);
		}

		/** {@code true} se la serie con quel valore dell'etichetta non va registrata. */
		public boolean isValueDropped(MetricLabel label, String value) {
			Set<String> values = this.droppedValues.get(label);
			return values!=null && values.contains(value);
		}

		/** Etichette azzerate (immutabile). */
		public Set<MetricLabel> getBlankedLabels() {
			return this.blankedLabels;
		}

		/** Valori esclusi per l'etichetta (immutabile, vuoto se nessuno). */
		public Set<String> getDroppedValues(MetricLabel label) {
			Set<String> values = this.droppedValues.get(label);
			return (values!=null) ? values : Collections.emptySet();
		}
	}

	// ---- Builder mutabile interno ----

	private static final class Builder {

		private final Map<MetricFamily, Map<Scope, Boolean>> enabled;
		private final Map<MetricFamily, Map<Scope, MeterSpec>> specs;
		private final Map<MetricFamily, Map<Scope, Set<MetricLabel>>> blanked;
		private final Map<MetricFamily, Map<Scope, Map<MetricLabel, Set<String>>>> dropped;
		private boolean details = false;

		private Builder() {
			this.enabled = new EnumMap<>(MetricFamily.class);
			this.specs = new EnumMap<>(MetricFamily.class);
			this.blanked = new EnumMap<>(MetricFamily.class);
			this.dropped = new EnumMap<>(MetricFamily.class);
			// Scheletro dei filtri: per ogni famiglia e scope, insiemi/mappe vuoti pronti a essere valorizzati.
			for (MetricFamily family : MetricFamily.values()) {
				this.enabled.put(family, new EnumMap<>(Scope.class));
				Map<Scope, Set<MetricLabel>> blankedScopes = new EnumMap<>(Scope.class);
				Map<Scope, Map<MetricLabel, Set<String>>> droppedScopes = new EnumMap<>(Scope.class);
				for (Scope scope : family.getScopes()) {
					blankedScopes.put(scope, new LinkedHashSet<>());
					droppedScopes.put(scope, new EnumMap<>(MetricLabel.class));
				}
				this.blanked.put(family, blankedScopes);
				this.dropped.put(family, droppedScopes);
			}
		}

		/** Builder con i default: tutte le famiglie abilitate, tipo di default, nessun bucket/filtro. */
		static Builder defaults() {
			Builder builder = new Builder();
			for (MetricFamily family : MetricFamily.values()) {
				for (Scope scope : family.getScopes()) {
					builder.enabled.get(family).put(scope, Boolean.TRUE);
				}
				if(family.isDistribution()) {
					Map<Scope, MeterSpec> perScope = new EnumMap<>(Scope.class);
					for (Scope scope : family.getScopes()) {
						perScope.put(scope, new MeterSpec(family.getDefaultType(), null, null));
					}
					builder.specs.put(family, perScope);
				}
			}
			return builder;
		}

		/** Builder inizializzato da una configurazione esistente (copy-on-write). */
		static Builder from(MetricsConfig config) {
			Builder builder = new Builder();
			builder.details = config.detailsDefault;
			for (Map.Entry<MetricFamily, Map<Scope, Boolean>> e : config.enabled.entrySet()) {
				builder.enabled.get(e.getKey()).putAll(e.getValue());
			}
			for (Map.Entry<MetricFamily, Map<Scope, MeterSpec>> e : config.specs.entrySet()) {
				// MeterSpec e' immutabile: la mappa interna puo' essere copiata senza clonare le spec.
				builder.specs.put(e.getKey(), new EnumMap<>(e.getValue()));
			}
			for (MetricFamily family : MetricFamily.values()) {
				for (Scope scope : family.getScopes()) {
					LabelFilter filter = config.getLabelFilter(family, scope);
					builder.blanked.get(family).get(scope).addAll(filter.getBlankedLabels());
					Map<MetricLabel, Set<String>> droppedScope = builder.dropped.get(family).get(scope);
					for (Map.Entry<MetricLabel, Set<String>> e : filter.droppedValues.entrySet()) {
						droppedScope.put(e.getKey(), new LinkedHashSet<>(e.getValue()));
					}
				}
			}
			return builder;
		}
	}

	/** Errore di configurazione; unchecked per non inquinare le firme del parser. */
	private static final class InvalidMetricsConfigException extends RuntimeException {
		private static final long serialVersionUID = 1L;

		InvalidMetricsConfigException(String message) {
			super(message);
		}
	}
}
