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
package org.openspcoop2.utils.certificate.byok.test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.openspcoop2.utils.DynamicStringReplace;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.byok.BYOKShortFormVariables;

/**
 * Test della traduzione della forma breve delle variabili nei valori BYOK ({@link BYOKShortFormVariables}).
 * I lettori di proprietà sono simulati con {@link Reader}, che espone gli stessi metodi pubblici dei lettori del core;
 * la verifica sui lettori reali (getter senza parametri) è nel test del core DriverBYOKAwsKmsTest.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKShortFormVariablesTest {

	public static final String TEST_TRANSLATE = "translate";
	public static final String TEST_UNCHANGED = "unchanged";
	public static final String TEST_RESOLVE = "resolve";

	private static final String NOME = "govway.test.nome";
	private static final String VALORE = "valore-di-prova";

	public static void main(String[] args) throws Exception {
		String test = args != null && args.length > 0 ? args[0] : null;
		if (test == null || TEST_TRANSLATE.equals(test)) {
			testTranslate();
		}
		if (test == null || TEST_UNCHANGED.equals(test)) {
			testUnchanged();
		}
		if (test == null || TEST_RESOLVE.equals(test)) {
			testResolve();
		}
		System.out.println("Test '" + (test == null ? "all" : test) + "' ok");
	}

	/** Lettore di proprietà simulato: stessi metodi pubblici dei lettori del core (PropertiesReader). */
	public static class Reader {
		private final Map<String, String> values;
		public Reader(Map<String, String> values) {
			this.values = values;
		}
		public String read(String nome) {
			return this.values.get(nome);
		}
		public boolean exists(String nome) {
			return read(nome) != null;
		}
		public boolean isExists(String nome) {
			return exists(nome);
		}
		public boolean isEmpty(String nome) {
			String v = read(nome);
			return v != null && v.isEmpty();
		}
		public boolean isNotEmpty(String nome) {
			String v = read(nome);
			return v != null && !v.isEmpty();
		}
	}

	private static Map<String, Object> dynamicMap() {
		Reader reader = new Reader(Map.of(NOME, VALORE, "PATH", "/usr/bin", "class", "variabile-class"));
		Map<String, Object> map = new HashMap<>();
		for (String key : BYOKShortFormVariables.READER_KEYS) {
			map.put(key, reader);
		}
		map.put("kms", Map.of("ente", "ente-1"));
		return map;
	}

	/** Forma breve tradotta per i quattro lettori, anche con più variabili e con la chiave in maiuscolo. */
	public static void testTranslate() throws UtilsException {
		Map<String, Object> map = dynamicMap();
		for (String key : BYOKShortFormVariables.READER_KEYS) {
			assertEquals(key, "${" + key + ":read(" + NOME + ")}", BYOKShortFormVariables.translate("${" + key + ":" + NOME + "}", map));
		}
		assertEquals("più variabili", "a-${env:read(PATH)}-b-${java:read(" + NOME + ")}-c",
				BYOKShortFormVariables.translate("a-${env:PATH}-b-${java:" + NOME + "}-c", map));
		assertEquals("forma breve e read nello stesso valore", "${env:read(PATH)}/${envj:read(" + NOME + ")}",
				BYOKShortFormVariables.translate("${env:PATH}/${envj:read(" + NOME + ")}", map));
		assertEquals("chiave in maiuscolo (DynamicStringReplace la cerca senza distinzione)", "${ENV:read(PATH)}",
				BYOKShortFormVariables.translate("${ENV:PATH}", map));
		assertEquals("costante senza ':' prima della variabile", "${kms-key}-${env:read(PATH)}",
				BYOKShortFormVariables.translate("${kms-key}-${env:PATH}", map));
		assertEquals("nome in maiuscolo diverso da un getter", "${env:read(CLASS)}",
				BYOKShortFormVariables.translate("${env:CLASS}", map));
	}

	/** Valori che non vanno tradotti: restano identici. */
	public static void testUnchanged() throws UtilsException {
		Map<String, Object> map = dynamicMap();
		List<String> unchanged = List.of(
				"testo senza variabili",
				"${env:read(PATH)}",
				"${env:read(\"PATH\")}",
				"${java:exists(" + NOME + ")}",
				"${java:isExists(" + NOME + ")}",
				"${env:isEmpty(PATH)}",
				"${env:isNotEmpty(PATH)}",
				"${env:class}",
				"${env:Class}",
				"${env:class.simpleName}",
				"${env:class[0]}",
				"${kms:ente}",
				"${altro:PATH}",
				"${env:}",
				"${env:PATH",
				"prefisso ${kms-key}");
		for (String value : unchanged) {
			assertEquals(value, value, BYOKShortFormVariables.translate(value, map));
		}
		// chiave che nella mappa non contiene un lettore: assente, mappa, lista o array
		Map<String, Object> other = new HashMap<>();
		other.put("env", Map.of("PATH", "dalla-mappa"));
		other.put("java", List.of("a"));
		other.put("envj", new String[] { "a" });
		for (String value : List.of("${env:PATH}", "${java:0}", "${envj:0}", "${system:" + NOME + "}")) {
			assertEquals("senza lettore: " + value, value, BYOKShortFormVariables.translate(value, other));
		}
		assertEquals("mappa dinamica assente", "${env:PATH}", BYOKShortFormVariables.translate("${env:PATH}", null));
		assertEquals("valore assente", null, BYOKShortFormVariables.translate(null, map));
	}

	/** Risoluzione con DynamicStringReplace: la forma breve dà lo stesso valore di read(..); senza traduzione fallisce. */
	public static void testResolve() throws UtilsException {
		Map<String, Object> map = dynamicMap();
		for (String key : BYOKShortFormVariables.READER_KEYS) {
			String shortForm = "${" + key + ":" + NOME + "}";
			assertEquals(key, VALORE, DynamicStringReplace.replace(BYOKShortFormVariables.translate(shortForm, map), map, true));
			assertEquals(key + " read", VALORE, DynamicStringReplace.replace("${" + key + ":read(" + NOME + ")}", map, true));
			try {
				DynamicStringReplace.replace(shortForm, map, true);
				throw new UtilsException("forma breve risolta senza traduzione: il presupposto della traduzione non vale più");
			} catch (UtilsException e) {
				assertTrue("senza traduzione il metodo non esiste: " + e.getMessage(), e.getMessage().contains("not found"));
			}
		}
		assertEquals("exists invariato", "true", DynamicStringReplace.replace(BYOKShortFormVariables.translate("${env:exists(PATH)}", map), map, true));
		assertEquals("getter class invariato", Reader.class.getSimpleName(),
				DynamicStringReplace.replace(BYOKShortFormVariables.translate("${env:class.simpleName}", map), map, true));
		assertEquals("variabile chiamata 'class' con read", "variabile-class", DynamicStringReplace.replace("${env:read(class)}", map, true));
		assertEquals("kms invariato", "ente-1", DynamicStringReplace.replace(BYOKShortFormVariables.translate("${kms:ente}", map), map, true));
		Map<String, Object> withMap = new HashMap<>();
		withMap.put("env", Map.of("PATH", "dalla-mappa"));
		assertEquals("mappa al posto del lettore invariata", "dalla-mappa",
				DynamicStringReplace.replace(BYOKShortFormVariables.translate("${env:PATH}", withMap), withMap, true));
	}

	private static void assertEquals(String msg, Object expected, Object actual) throws UtilsException {
		if (!Objects.equals(expected, actual)) {
			throw new UtilsException(msg + ": atteso [" + expected + "], ottenuto [" + actual + "]");
		}
	}

	private static void assertTrue(String msg, boolean condition) throws UtilsException {
		if (!condition) {
			throw new UtilsException(msg);
		}
	}
}
