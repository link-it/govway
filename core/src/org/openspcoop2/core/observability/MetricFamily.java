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

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * MetricFamily
 *
 * Catalogo delle famiglie di metriche di GovWay e dei loro metadati (sorgente di verita'
 * per la configurazione {@link MetricsConfig}). Per ogni famiglia descrive:
 * <ul>
 *   <li>la {@link Kind} (counter / distribution / gauge);</li>
 *   <li>gli {@link Scope} supportati (aggregata {@code GLOBAL} e/o per-servizio {@code SERVICE}):
 *       aggregata e per-servizio sono nomi-metrica distinti, quindi possono avere tipo/bucket
 *       diversi senza violare il vincolo "stesso nome = stesso tipo";</li>
 *   <li>l'{@link Unit} dei bucket (ms / byte / nessuna).</li>
 * </ul>
 *
 * Le fasi e le altre dimensioni sono modellate come valori di una {@link MetricLabel}
 * (es. {@code phase}); la famiglia dichiara quali delle sue etichette hanno un dominio finito e
 * quali valori ammettono ({@link #getAllowedValues(MetricLabel)}): sono le sole su cui si puo'
 * configurare {@code labels.<label>.exclude-value}, validato per famiglia.
 *
 * @author Burlon Tommaso (tommaso.burlon@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public enum MetricFamily {

	/** Numero di richieste (counter). */
	REQUESTS("requests", Kind.COUNTER, EnumSet.of(Scope.GLOBAL, Scope.SERVICE), Unit.NONE),

	/** Durata delle richieste (distribution). Fasi (label {@code phase}): total/service/gateway. */
	DURATION("duration", Kind.DISTRIBUTION, EnumSet.of(Scope.GLOBAL, Scope.SERVICE), Unit.MS),

	/** Dimensione dei messaggi (distribution). La direzione e' la label {@code direction}. */
	SIZE("size", Kind.DISTRIBUTION, EnumSet.of(Scope.GLOBAL, Scope.SERVICE), Unit.BYTE),

	/** Tempi di elaborazione per fase (distribution, solo per-servizio). Fasi (label {@code phase}): le 33. */
	PROCESSING("processing", Kind.DISTRIBUTION, EnumSet.of(Scope.SERVICE), Unit.MS),

	/** Tempi di persistenza del tracciamento (distribution, solo aggregata). Fasi (label {@code phase}): le fasi
	 *  del tracciamento; componenti (label {@code component}): le componenti misurate della persistenza. */
	PERSISTENCE("persistence", Kind.DISTRIBUTION, EnumSet.of(Scope.GLOBAL), Unit.MS),

	/** Metriche JVM (gauge, solo aggregata). */
	JVM("jvm", Kind.GAUGE, EnumSet.of(Scope.GLOBAL), Unit.NONE),

	/** Metriche interne del gateway (gauge, solo aggregata). */
	GATEWAY("gateway", Kind.GAUGE, EnumSet.of(Scope.GLOBAL), Unit.NONE),

	/** Eventi (counter, solo aggregata). */
	EVENTS("events", Kind.COUNTER, EnumSet.of(Scope.GLOBAL), Unit.NONE);

	/** Natura della metrica. */
	public enum Kind {
		COUNTER,
		DISTRIBUTION,
		GAUGE
	}

	/** Ambito di emissione: aggregata o per-servizio (nomi-metrica distinti). */
	public enum Scope {
		GLOBAL("global"),
		SERVICE("service");

		private final String token;

		Scope(String token) {
			this.token = token;
		}

		/** Token usato nei nomi di proprieta' con scope (es. {@code duration.service-slotMs}). */
		public String getToken() {
			return this.token;
		}
	}

	/** Unita' di misura dei bucket; determina il suffisso delle proprieta' ({@code -slotMs}/{@code -slotByte}). */
	public enum Unit {
		NONE(null, null),
		MS("-slotMs", "-percentileMs"),
		BYTE("-slotByte", "-percentileByte");

		private final String slotSuffix;
		private final String percentileSuffix;

		Unit(String slotSuffix, String percentileSuffix) {
			this.slotSuffix = slotSuffix;
			this.percentileSuffix = percentileSuffix;
		}

		/** Suffisso della proprieta' dei bucket ({@code null} per {@link #NONE}). */
		public String getSlotSuffix() {
			return this.slotSuffix;
		}

		/** Suffisso della proprieta' dei percentili ({@code null} per {@link #NONE}). */
		public String getPercentileSuffix() {
			return this.percentileSuffix;
		}
	}

	private final String key;
	private final Kind kind;
	private final EnumSet<Scope> scopes;
	private final Unit unit;

	MetricFamily(String key, Kind kind, EnumSet<Scope> scopes, Unit unit) {
		this.key = key;
		this.kind = kind;
		this.scopes = scopes;
		this.unit = unit;
	}

	/** Chiave usata nei nomi di proprieta' (es. {@code duration}). */
	public String getKey() {
		return this.key;
	}

	public Kind getKind() {
		return this.kind;
	}

	/** Copia degli scope supportati. */
	public EnumSet<Scope> getScopes() {
		return EnumSet.copyOf(this.scopes);
	}

	public boolean supportsScope(Scope scope) {
		return this.scopes.contains(scope);
	}

	public Unit getUnit() {
		return this.unit;
	}

	/** {@code true} se la famiglia e' a distribuzione (ammette tipo/bucket/percentili). */
	public boolean isDistribution() {
		return this.kind == Kind.DISTRIBUTION;
	}

	/** Tipo di default per le famiglie a distribuzione ({@code null} per le altre). */
	public MeterType getDefaultType() {
		return isDistribution() ? MeterType.HISTOGRAM : null;
	}

	/**
	 * Valori ammessi per un'etichetta di questa famiglia, ovvero quelli escludibili con
	 * {@code labels.<label>.exclude-value}.
	 *
	 * @return l'insieme (immutabile) dei valori; vuoto se l'etichetta non e' usata dalla famiglia
	 *         oppure se il suo dominio e' aperto (valori non enumerabili).
	 */
	public Set<String> getAllowedValues(MetricLabel label) {
		if(label==MetricLabel.PHASE) {
			switch (this) {
			case DURATION:
				return Domain.PHASE_DURATION;
			case PROCESSING:
				return Domain.PHASE_PROCESSING;
			case PERSISTENCE:
				return Domain.PHASE_PERSISTENCE;
			default:
				return Collections.emptySet();
			}
		}
		if(label==MetricLabel.DIRECTION && this==SIZE) {
			return Domain.DIRECTION_SIZE;
		}
		if(label==MetricLabel.COMPONENT && this==PERSISTENCE) {
			return Domain.COMPONENT_PERSISTENCE;
		}
		return Collections.emptySet();
	}

	/** {@code true} se l'etichetta ha, in questa famiglia, un dominio finito (ammette {@code exclude-value}). */
	public boolean isEnumerable(MetricLabel label) {
		return !getAllowedValues(label).isEmpty();
	}

	/** Domini delle etichette enumerabili, per famiglia (classe annidata per evitare forward reference). */
	private static final class Domain {
		private Domain() {}

		/** duration: tempo complessivo, latenza del servizio, latenza del gateway. */
		static final Set<String> PHASE_DURATION = set("total", "service", "gateway");

		/** processing: le 33 fasi funzionali dei tempi di elaborazione. */
		static final Set<String> PHASE_PROCESSING = set(
				"token", "authentication", "tokenAuthentication", "tokenApplicationAuthentication",
				"authorization", "contentAuthorization", "requestValidation", "responseValidation",
				"trafficControl_maxRequests", "trafficControl_rateLimiting",
				"requestMessageSecurity", "responseMessageSecurity",
				"requestAttachmentsHandling", "responseAttachmentsHandling",
				"requestApplicationCorrelation", "responseApplicationCorrelation",
				"requestTracing", "responseTracing",
				"dumpRequestInbound", "dumpRequestOutbound", "dumpResponseInbound", "dumpResponseOutbound",
				"dumpBinaryRequestInbound", "dumpBinaryRequestOutbound",
				"dumpBinaryResponseInbound", "dumpBinaryResponseOutbound",
				"dumpIntegrationManager",
				"responseCachingDigestComputation", "responseCachingReadFromCache", "responseCachingSaveInCache",
				"requestTransformation", "responseTransformation",
				"attributeAuthority");

		/** persistence: le fasi del tracciamento (FaseTracciamento). */
		static final Set<String> PHASE_PERSISTENCE = set("IN_REQUEST", "OUT_REQUEST", "OUT_RESPONSE", "POST_OUT_RESPONSE");

		/** size: direzione del messaggio. */
		static final Set<String> DIRECTION_SIZE = set("in_req", "out_req", "in_resp", "out_resp");

		/** persistence: componenti aggregate (fillTransaction, checkTraffic, writeDatabase) e di dettaglio (TransazioniProcessTimes). */
		static final Set<String> COMPONENT_PERSISTENCE = set(
				"fillTransaction", "checkTraffic", "writeDatabase",
				"checkTrafficRemoveThread", "checkTrafficPreparePolicy", "fileTrace", "processTransactionInfo",
				"getConnection", "insertTransaction", "insertDiagnostics", "insertTrace", "insertContents",
				"insertResources", "commit");

		private static Set<String> set(String... values) {
			return Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(values)));
		}
	}

	/**
	 * Risolve una famiglia dalla sua chiave (case-insensitive).
	 *
	 * @param key chiave della famiglia (es. {@code duration})
	 * @return la famiglia corrispondente, oppure {@code null} se la chiave non e' valida.
	 */
	public static MetricFamily fromKey(String key) {
		if(key==null) {
			return null;
		}
		String normalized = key.trim().toLowerCase(Locale.ROOT);
		for (MetricFamily family : values()) {
			if(family.key.equals(normalized)) {
				return family;
			}
		}
		return null;
	}
}
