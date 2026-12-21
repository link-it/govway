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
package org.openspcoop2.utils.security.aws;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mascheramento delle credenziali AWS sensibili (secret access key, session token) prima che finiscano
 * in log, tracce o basi dati.
 * <p>
 * La maschera mantiene i primi e gli ultimi {@value #VISIBLE_HEAD} caratteri, così da poter riconoscere
 * quale credenziale è stata usata senza esporla. Sotto i {@value #MIN_LEN_FOR_PARTIAL_MASK} caratteri si
 * usa un segnaposto fisso. La classe non legge proprietà di configurazione: la decisione di disattivare il
 * mascheramento (solo per debug in ambienti non di esercizio) spetta al chiamante.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSSecretMasker {

	private static final int VISIBLE_HEAD = 3;
	private static final int VISIBLE_TAIL = 3;
	private static final int MIN_LEN_FOR_PARTIAL_MASK = 12;
	private static final String FULL_MASK = "***";
	private static final String SEPARATOR = "...";

	/** Elementi sensibili della risposta XML di STS (AssumeRole e simili). */
	private static final Pattern XML_SECRET_ELEMENTS = Pattern.compile(
			"(<(SecretAccessKey|SessionToken)>)([^<]*)(</\\2>)");

	/**
	 * Campi sensibili delle risposte JSON (IMDS, endpoint container, Credentials di STS in JSON).
	 * Il valore (caratteri normali e sequenze di escape) usa quantificatori possessivi: niente backtracking
	 * né ricorsione, anche con valori molto lunghi come i session token.
	 */
	private static final Pattern JSON_SECRET_FIELDS = Pattern.compile(
			"(\"(?:SecretAccessKey|Token|SessionToken|secretAccessKey|sessionToken)\"\\s*:\\s*\")([^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+)(\")");

	/**
	 * Segnaposto che sostituisce il session token nei testi restituiti da AWS: volutamente non somiglia a un
	 * token, così chi lo riceve non lo scambia per un valore valido.
	 */
	public static final String SESSION_TOKEN_MASKED = "***SESSION-TOKEN-MASKED-BY-GOVWAY***";
	/** Segnaposto della rappresentazione esadecimale della canonical request (errori S3), che contiene il session token. */
	public static final String CANONICAL_REQUEST_BYTES_MASKED = "***CANONICAL-REQUEST-BYTES-MASKED-BY-GOVWAY***";

	/**
	 * Session token in un testo libero: riga della canonical request ({@code x-amz-security-token:<token>}) o
	 * parametro di query ({@code X-Amz-Security-Token=<token>}). Il valore termina al primo spazio, fine riga,
	 * apice, tag o separatore di parametri; un {@code \/} (barra con escape JSON) fa parte del valore.
	 * Quantificatori possessivi (il ciclo ripete solo sui {@code \/}): niente ricorsione per ogni carattere, che con
	 * token di qualche migliaio di caratteri causava StackOverflowError.
	 */
	private static final Pattern TEXT_SESSION_TOKEN = Pattern.compile(
			"(?i)(x-amz-security-token[:=])((?=\\\\/|[^\\s\\\\'\"<>&])[^\\s\\\\'\"<>&]*+(?:\\\\/[^\\s\\\\'\"<>&]*+)*+)");
	/** Canonical request in esadecimale riportata dagli errori di firma di S3. */
	private static final Pattern XML_CANONICAL_REQUEST_BYTES = Pattern.compile(
			"(<CanonicalRequestBytes>)([^<]*)(</CanonicalRequestBytes>)");

	private AWSSecretMasker() {
		// utility class
	}

	/**
	 * Maschera un singolo valore segreto.
	 * @param value valore da mascherare
	 * @return valore mascherato; null o vuoto restano invariati
	 */
	public static String mask(String value) {
		if (value == null || value.isEmpty()) {
			return value;
		}
		int len = value.length();
		if (len <= MIN_LEN_FOR_PARTIAL_MASK) {
			return FULL_MASK;
		}
		return value.substring(0, VISIBLE_HEAD) + SEPARATOR + value.substring(len - VISIBLE_TAIL);
	}

	/**
	 * Maschera il contenuto degli elementi {@code SecretAccessKey} e {@code SessionToken} di una risposta
	 * XML di STS, lasciando invariati gli altri (AccessKeyId, Expiration, ...).
	 */
	public static String maskXmlSecrets(String xml) {
		if (xml == null || xml.isEmpty()) {
			return xml;
		}
		Matcher m = XML_SECRET_ELEMENTS.matcher(xml);
		StringBuilder sb = new StringBuilder(xml.length());
		int last = 0;
		while (m.find()) {
			sb.append(xml, last, m.start());
			sb.append(m.group(1)).append(mask(m.group(3))).append(m.group(4));
			last = m.end();
		}
		sb.append(xml, last, xml.length());
		return sb.toString();
	}

	/**
	 * Maschera i valori dei campi {@code SecretAccessKey}, {@code Token} e {@code SessionToken} di una
	 * risposta JSON (IMDS, endpoint delle credenziali dei container).
	 */
	public static String maskJsonSecrets(String json) {
		if (json == null || json.isEmpty()) {
			return json;
		}
		Matcher m = JSON_SECRET_FIELDS.matcher(json);
		StringBuilder sb = new StringBuilder(json.length());
		int last = 0;
		while (m.find()) {
			sb.append(json, last, m.start());
			sb.append(m.group(1)).append(mask(m.group(2))).append(m.group(3));
			last = m.end();
		}
		sb.append(json, last, json.length());
		return sb.toString();
	}


	/**
	 * Maschera il session token nei testi restituiti da AWS: gli errori di firma (es.
	 * {@code InvalidSignatureException}, {@code SignatureDoesNotMatch}) riportano la canonical request completa,
	 * compresa la riga {@code x-amz-security-token}. Il valore è sostituito da {@link #SESSION_TOKEN_MASKED} e la
	 * canonical request in esadecimale degli errori S3 da {@link #CANONICAL_REQUEST_BYTES_MASKED}.
	 *
	 * @param text testo (messaggio d'errore o corpo della risposta)
	 * @return testo mascherato; null o vuoto restano invariati
	 */
	public static String maskTextSecrets(String text) {
		if (text == null || text.isEmpty()) {
			return text;
		}
		String masked = TEXT_SESSION_TOKEN.matcher(text).replaceAll(m -> Matcher.quoteReplacement(m.group(1) + SESSION_TOKEN_MASKED));
		return XML_CANONICAL_REQUEST_BYTES.matcher(masked).replaceAll(m -> Matcher.quoteReplacement(m.group(1) + CANONICAL_REQUEST_BYTES_MASKED + m.group(3)));
	}

	/**
	 * Come {@link #maskTextSecrets(String)} su un corpo binario: i caratteri cercati sono ASCII, quindi il
	 * contenuto viene letto byte per byte (ISO-8859-1) e gli altri byte, anche UTF-8, restano invariati.
	 *
	 * @param content corpo della risposta
	 * @return lo stesso array se non contiene segreti, altrimenti un nuovo array mascherato
	 */
	public static byte[] maskTextSecrets(byte[] content) {
		if (content == null || content.length == 0) {
			return content;
		}
		String text = new String(content, StandardCharsets.ISO_8859_1);
		String masked = maskTextSecrets(text);
		return masked.equals(text) ? content : masked.getBytes(StandardCharsets.ISO_8859_1);
	}

}
