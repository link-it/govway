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
package org.openspcoop2.utils.certificate.byok;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Forma breve delle variabili di GovWay nei valori BYOK.
 *
 * <p>Le variabili <code>${env:NOME}</code>, <code>${java:NOME}</code>, <code>${envj:NOME}</code> e <code>${system:NOME}</code>
 * vengono tradotte in <code>${...:read(NOME)}</code>, la forma che {@link org.openspcoop2.utils.DynamicStringReplace}
 * risolve sui lettori di proprietà inseriti dal core nella mappa dinamica.</p>
 *
 * <p>La traduzione non cambia alcun valore risolto prima della sua introduzione: <code>DynamicStringReplace</code>
 * risolve <code>${env:X}</code> invocando per riflessione il metodo pubblico <code>getX()</code> (o <code>isX()</code>) del lettore,
 * oppure, se X contiene parentesi, il metodo con un parametro stringa (<code>read(..)</code>, <code>exists(..)</code>, ...).
 * Per questo non vengono tradotte:</p>
 * <ul>
 * <li>le X con parentesi tonde (la forma <code>read(NOME)</code> e gli altri metodi con parametro);</li>
 * <li>le X il cui primo elemento è risolto da un getter pubblico senza parametri dei lettori ({@link #READER_GETTERS});</li>
 * <li>le variabili la cui chiave, nella mappa dinamica, non contiene un lettore (assente, mappa, lista o array).</li>
 * </ul>
 * Tutte le altre X oggi producono l'errore 'method getX() not found': la traduzione trasforma solo errori in valori.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class BYOKShortFormVariables {

	private BYOKShortFormVariables() {}

	/** Chiavi della mappa dinamica che contengono i lettori di proprietà (corrispondono alle costanti MAP_*_PROPERTY del core). */
	public static final List<String> READER_KEYS = List.of("env", "java", "envj", "system");

	/**
	 * Nomi (con l'iniziale minuscola) risolti dai getter pubblici senza parametri dei lettori di proprietà
	 * ('class' da Object.getClass()): una X che inizia con uno di questi nomi non viene tradotta.
	 * Un test del core verifica che i lettori non espongano altri getter senza parametri.
	 */
	public static final Set<String> READER_GETTERS = Set.of("class");

	private static final String START = "${";
	private static final String READ_METHOD = "read";

	/** Traduce in <code>${chiave:read(X)}</code> le variabili in forma breve dei lettori di proprietà presenti in value. */
	public static String translate(String value, Map<String, Object> dynamicMap) {
		if (value == null || dynamicMap == null || !value.contains(START)) {
			return value;
		}
		StringBuilder sb = new StringBuilder();
		int from = 0;
		int start = value.indexOf(START);
		while (start >= 0) {
			int end = value.indexOf('}', start + START.length());
			if (end < 0) {
				break; // variabile senza chiusura: il resto del valore resta invariato
			}
			sb.append(value, from, start);
			sb.append(translateVariable(value.substring(start, end + 1), dynamicMap));
			from = end + 1;
			start = value.indexOf(START, from);
		}
		sb.append(value.substring(from));
		return sb.toString();
	}

	/** Traduce una singola variabile '${chiave:X}', o la restituisce invariata. */
	private static String translateVariable(String variable, Map<String, Object> dynamicMap) {
		int colon = variable.indexOf(':');
		if (colon < 0) {
			return variable; // es. costanti '${kms-key}'
		}
		String key = variable.substring(START.length(), colon);
		String x = variable.substring(colon + 1, variable.length() - 1);
		if (!isTranslatable(key, x, dynamicMap)) {
			return variable;
		}
		return START + key + ':' + READ_METHOD + '(' + x + ")}";
	}

	/** Restituisce il nome con l'iniziale minuscola, come lo ricava DynamicStringReplace dal nome del getter. */
	public static String decapitalize(String name) {
		if (name == null || name.isEmpty()) {
			return name;
		}
		return Character.toLowerCase(name.charAt(0)) + name.substring(1);
	}

	private static boolean isTranslatable(String key, String x, Map<String, Object> dynamicMap) {
		return isReaderKey(key) && isShortFormName(x) && !isReaderGetter(x) && isReader(lookup(dynamicMap, key));
	}

	private static boolean isReaderKey(String key) {
		for (String k : READER_KEYS) {
			if (k.equalsIgnoreCase(key)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isShortFormName(String x) {
		return !x.trim().isEmpty() && x.indexOf('(') < 0 && x.indexOf(')') < 0 && x.indexOf('{') < 0 && x.indexOf('$') < 0;
	}

	private static boolean isReaderGetter(String x) {
		// DynamicStringReplace usa come nome del metodo il primo elemento, fino al primo '.' o '['
		int endHead = x.length();
		int point = x.indexOf('.');
		if (point >= 0) {
			endHead = point;
		}
		int bracket = x.indexOf('[');
		if (bracket >= 0 && bracket < endHead) {
			endHead = bracket;
		}
		return READER_GETTERS.contains(decapitalize(x.substring(0, endHead)));
	}

	private static Object lookup(Map<String, Object> dynamicMap, String key) {
		// stessa ricerca di DynamicStringReplace: chiave esatta, minuscola, maiuscola e infine senza distinzione di maiuscole
		for (String k : new String[] { key, key.toLowerCase(), key.toUpperCase() }) {
			if (dynamicMap.containsKey(k)) {
				return dynamicMap.get(k);
			}
		}
		for (Map.Entry<String, Object> entry : dynamicMap.entrySet()) {
			if (key.equalsIgnoreCase(entry.getKey())) {
				return entry.getValue();
			}
		}
		return null;
	}

	private static boolean isReader(Object o) {
		return o != null && !(o instanceof Map<?, ?>) && !(o instanceof Collection<?>) && !o.getClass().isArray();
	}
}
