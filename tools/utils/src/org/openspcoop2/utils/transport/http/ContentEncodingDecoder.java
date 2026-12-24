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
package org.openspcoop2.utils.transport.http;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.resources.Charset;

/**
 * Utility centralizzata per la gestione dell'header HTTP 'Content-Encoding' lato decompressione
 * automatica del body, condivisa tra:
 * <ul>
 *   <li>connettori in uscita di GovWay (lato response del backend),</li>
 *   <li>HttpUtilities (UrlConnectionConnection + HttpCoreConnection),</li>
 *   <li>moduli server-side di GovWay (lato request in ingresso dal client).</li>
 * </ul>
 *
 * <h2>Encoding gestiti</h2>
 * Allineata al default di Apache HttpClient 5 (ContentCompressionExec):
 * <ul>
 *   <li>gzip (RFC 1952)</li>
 *   <li>x-gzip (alias storico di gzip)</li>
 *   <li>deflate con autodetect zlib-wrapped (RFC 1950) / raw (RFC 1951)</li>
 * </ul>
 * Encoding <em>non</em> gestiti (richiederebbero dipendenze esterne dedicate, idem Apache HC5):
 * br (Brotli), zstd, compress. Quando il chiamante richiede la decompressione e ne incontra uno,
 * {@link #decode(InputStream, String)} solleva {@link UtilsException} con il messaggio
 * "Unsupported Content-Encoding: ...", coerente con il comportamento di Apache HC5.
 *
 * <h2>Cascade close</h2>
 * Gli stream restituiti dai vari wrap propagano correttamente {@code close()} fino allo stream
 * sorgente: GZIPInputStream/InflaterInputStream ereditano da FilterInputStream e invocano
 * {@code in.close()}; il SequenceInputStream usato per la variante deflate raw chiude entrambi
 * gli stream sorgente (ByteArrayInputStream del byte peekato e socket stream originale).
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 *
 */
public class ContentEncodingDecoder {

	private ContentEncodingDecoder() {
		// utility class
	}

	/**
	 * Classificazione del valore dell'header 'Content-Encoding'.
	 */
	public enum ContentEncodingType {
		/** header assente, vuoto o 'identity': nessuna codifica */
		NONE,
		/** codifica gestita dalla decompressione automatica */
		SUPPORTED,
		/** codifica nota ma non gestita dalla decompressione automatica (es. br, zstd) */
		UNSUPPORTED,
		/** più codifiche (separate da virgola o su più righe dell'header): non supportate */
		MULTIPLE,
		/** valore che indica un set di caratteri (es. 'UTF-8'), da indicare invece nel parametro 'charset' del Content-Type */
		CHARSET,
		/** valore che non corrisponde ad alcuna codifica nota */
		INVALID
	}

	/** Codifiche per cui è implementata la decompressione (vedi {@link #decode(InputStream, String)}). */
	public static final List<String> DECOMPRESS_IMPLEMENTED_ENCODINGS = Collections.unmodifiableList(Arrays.asList(
			HttpConstants.CONTENT_ENCODING_VALUE_GZIP,
			HttpConstants.CONTENT_ENCODING_VALUE_X_GZIP,
			HttpConstants.CONTENT_ENCODING_VALUE_DEFLATE));

	/** Codifiche note di default: registro IANA 'HTTP Content Coding Registry' (escluso 'identity'). */
	public static final List<String> DEFAULT_KNOWN_ENCODINGS = Collections.unmodifiableList(Arrays.asList(
			HttpConstants.CONTENT_ENCODING_VALUE_GZIP,
			HttpConstants.CONTENT_ENCODING_VALUE_X_GZIP,
			HttpConstants.CONTENT_ENCODING_VALUE_DEFLATE,
			HttpConstants.CONTENT_ENCODING_VALUE_COMPRESS,
			HttpConstants.CONTENT_ENCODING_VALUE_X_COMPRESS,
			HttpConstants.CONTENT_ENCODING_VALUE_BROTLI,
			HttpConstants.CONTENT_ENCODING_VALUE_ZSTD,
			HttpConstants.CONTENT_ENCODING_VALUE_AES128GCM,
			HttpConstants.CONTENT_ENCODING_VALUE_EXI,
			HttpConstants.CONTENT_ENCODING_VALUE_PACK200_GZIP,
			HttpConstants.CONTENT_ENCODING_VALUE_DCB,
			HttpConstants.CONTENT_ENCODING_VALUE_DCZ));

	private static final String PREFIX_CHARSET = "charset=";
	private static final String CONTENT_ENCODING_PREFIX = "Content-Encoding '";
	private static final String INVALID_VALUE_PREFIX = "Invalid Content-Encoding value '";

	private static final AtomicReference<List<String>> KNOWN_ENCODINGS = new AtomicReference<>(DEFAULT_KNOWN_ENCODINGS);
	private static final AtomicReference<List<String>> SUPPORTED_ENCODINGS = new AtomicReference<>(DECOMPRESS_IMPLEMENTED_ENCODINGS);
	/** Lock privato: la sincronizzazione sulla classe esporrebbe il lock a codice esterno */
	private static final Object INIT_LOCK = new Object();

	/**
	 * Imposta le codifiche note e quelle gestite dalla decompressione automatica (es. all'avvio di GovWay).
	 * Il confronto con i valori dell'header non distingue maiuscole e minuscole.
	 *
	 * @param known codifiche note; una codifica non presente viene considerata un valore non valido
	 * @param supported codifiche gestite dalla decompressione automatica: devono essere tra quelle note e tra quelle implementate
	 * @throws UtilsException se gli elenchi non sono coerenti
	 */
	public static void initEncodings(List<String> known, List<String> supported) throws UtilsException {
		List<String> k = normalize(known);
		List<String> s = normalize(supported);
		if(k.isEmpty()) {
			throw new UtilsException("The list of known Content-Encoding values is empty");
		}
		for (String encoding : s) {
			if(!DECOMPRESS_IMPLEMENTED_ENCODINGS.contains(encoding)) {
				throw new UtilsException(CONTENT_ENCODING_PREFIX+encoding+"' cannot be decompressed (implemented: "+String.join(", ", DECOMPRESS_IMPLEMENTED_ENCODINGS)+")");
			}
			if(!k.contains(encoding)) {
				throw new UtilsException(CONTENT_ENCODING_PREFIX+encoding+"' supported by decompression is not among the known ones ("+String.join(", ", k)+")");
			}
		}
		synchronized (INIT_LOCK) {
			KNOWN_ENCODINGS.set(Collections.unmodifiableList(k));
			SUPPORTED_ENCODINGS.set(Collections.unmodifiableList(s));
		}
	}
	private static List<String> normalize(List<String> list) {
		List<String> l = new ArrayList<>();
		if(list!=null) {
			for (String v : list) {
				String n = v==null ? "" : v.trim().toLowerCase(Locale.ROOT);
				if(!n.isEmpty() && !HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY.equals(n) && !l.contains(n)) {
					l.add(n);
				}
			}
		}
		return l;
	}

	/**
	 * @return codifiche note
	 */
	public static List<String> getKnownEncodings() {
		return KNOWN_ENCODINGS.get();
	}
	/**
	 * @return codifiche gestite dalla decompressione automatica
	 */
	public static List<String> getSupportedEncodings() {
		return SUPPORTED_ENCODINGS.get();
	}

	/**
	 * Lista (CSV human-readable) degli encoding gestiti dalla decompressione automatica, usata nei diagnostici
	 * e nei messaggi di errore per dichiarare quali encoding GovWay sa gestire quando ne rifiuta uno.
	 *
	 * @return elenco delle codifiche gestite
	 */
	public static String getSupportedDecompressList() {
		return String.join(", ", SUPPORTED_ENCODINGS.get());
	}

	/**
	 * Unisce i valori di un header presente su più righe, come previsto da RFC 9110 (sezione 5.3).
	 *
	 * @param values valori dell'header
	 * @return valori separati da virgola, null se assenti
	 */
	public static String toHeaderValue(List<String> values) {
		if(values==null || values.isEmpty()) {
			return null;
		}
		List<String> l = new ArrayList<>();
		for (String v : values) {
			if(v!=null) {
				l.add(v);
			}
		}
		return l.isEmpty() ? null : String.join(",", l);
	}

	/**
	 * Classifica il valore dell'header 'Content-Encoding' (righe multiple già unite da virgola).
	 *
	 * @param contentEncoding valore dell'header
	 * @return tipo di valore
	 */
	public static ContentEncodingType classify(String contentEncoding) {
		if(contentEncoding==null) {
			return ContentEncodingType.NONE;
		}
		String value = null;
		int count = 0;
		for (String token : contentEncoding.split(",")) {
			if(!token.isBlank()) {
				count++;
				value = token.trim();
			}
		}
		if(count==0) {
			return ContentEncodingType.NONE;
		}
		if(count>1) {
			return ContentEncodingType.MULTIPLE;
		}
		String ce = value.toLowerCase(Locale.ROOT);
		if(HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY.equals(ce)) {
			return ContentEncodingType.NONE;
		}
		if(SUPPORTED_ENCODINGS.get().contains(ce)) {
			return ContentEncodingType.SUPPORTED;
		}
		if(KNOWN_ENCODINGS.get().contains(ce)) {
			return ContentEncodingType.UNSUPPORTED;
		}
		if(isCharset(value)) {
			return ContentEncodingType.CHARSET;
		}
		return ContentEncodingType.INVALID;
	}

	/**
	 * Verifica se il valore indica un set di caratteri: i parametri (dopo ';') e un eventuale prefisso 'charset=' vengono
	 * ignorati, il confronto non distingue maiuscole e minuscole e ignora i caratteri '-' e '_' (es. 'utf8', 'ISO_8859_1').
	 */
	private static boolean isCharset(String value) {
		String v = value;
		int index = v.indexOf(';');
		if(index>=0) {
			v = v.substring(0, index);
		}
		v = v.trim();
		if(v.toLowerCase(Locale.ROOT).startsWith(PREFIX_CHARSET)) {
			v = v.substring(PREFIX_CHARSET.length()).trim();
		}
		if(v.length()>1 && v.startsWith("\"") && v.endsWith("\"")) {
			v = v.substring(1, v.length()-1).trim();
		}
		return !v.isEmpty() && Charset.toEnumConstantIgnoreCaseAndSeparators(v)!=null;
	}

	/**
	 * Verifica se il valore di Content-Encoding e' gestito dalla decompressione automatica.
	 * Match case-insensitive. I valori {@code null}, vuoto e {@code identity} sono considerati
	 * "nessuna decompressione necessaria" e ritornano false (non c'e' nulla da decomprimere);
	 * più codifiche non sono gestite.
	 *
	 * @param contentEncoding valore dell'header HTTP 'Content-Encoding'
	 * @return true se la codifica è tra quelle gestite (default: gzip/x-gzip/deflate); false altrimenti
	 */
	public static boolean isSupported(String contentEncoding) {
		return ContentEncodingType.SUPPORTED.equals(classify(contentEncoding));
	}

	/**
	 * Motivo, da riportare nei messaggi di errore, per cui un Content-Encoding non è gestibile dalla decompressione automatica.
	 *
	 * @param contentEncoding valore dell'header
	 * @return messaggio di errore
	 */
	public static String getNotManageableReason(String contentEncoding) {
		switch (classify(contentEncoding)) {
		case MULTIPLE:
			return "Multiple content codings are not supported (Content-Encoding: "+contentEncoding+")";
		case CHARSET:
			return INVALID_VALUE_PREFIX+contentEncoding+"': the character encoding must be specified with the 'charset' parameter of the Content-Type header";
		case INVALID:
			return INVALID_VALUE_PREFIX+contentEncoding+"'";
		default:
			return "Unsupported Content-Encoding: "+contentEncoding;
		}
	}

	/**
	 * Verifica se la decompressione deve essere effettivamente applicata, dato un flag di
	 * abilitazione e il valore di Content-Encoding ricevuto. Ritorna true solo se il flag e'
	 * abilitato e l'encoding e' uno di quelli gestiti.
	 *
	 * @param decompressEnabled flag opt-in lato chiamante
	 * @param contentEncoding valore dell'header 'Content-Encoding' nel body
	 * @return true se occorre decomprimere
	 */
	public static boolean isDecompressionApplicable(boolean decompressEnabled, String contentEncoding) {
		return decompressEnabled && isSupported(contentEncoding);
	}

	/**
	 * Restituisce uno stream decomprimente che wrappa lo stream sorgente in base all'encoding.
	 * <ul>
	 *   <li>{@code gzip} / {@code x-gzip} → {@link GZIPInputStream}</li>
	 *   <li>{@code deflate} → {@link InflaterInputStream} con autodetect zlib/raw</li>
	 *   <li>{@code identity}, null, vuoto → ritorna {@code in} invariato (no-op)</li>
	 *   <li>Encoding non gestito (br, zstd, compress, ...) → {@link UtilsException}</li>
	 * </ul>
	 *
	 * Il chiamante e' responsabile della close: chiudere lo stream restituito propaga la close
	 * fino allo stream sorgente (vedi documentazione di classe).
	 *
	 * @param in stream sorgente raw (es. da socket/pipe)
	 * @param contentEncoding valore dell'header HTTP 'Content-Encoding' del body
	 * @return stream da cui leggere il body decompresso (o {@code in} se nessuna decompressione)
	 * @throws UtilsException se l'encoding e' non null/identity e non e' gestito
	 * @throws IOException se la lettura iniziale dello stream fallisce
	 */
	public static InputStream decode(InputStream in, String contentEncoding) throws UtilsException, IOException {
		if (in == null || contentEncoding == null) {
			return in;
		}
		// eventuali virgole senza valori (es. 'gzip,') non indicano più codifiche
		String ce = stripSeparators(contentEncoding.toLowerCase(Locale.ROOT));
		if (ce.isEmpty() || HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY.equals(ce)) {
			return in;
		}
		if (HttpConstants.CONTENT_ENCODING_VALUE_GZIP.equals(ce)
				|| HttpConstants.CONTENT_ENCODING_VALUE_X_GZIP.equals(ce)) {
			return new GZIPInputStream(in);
		}
		if (HttpConstants.CONTENT_ENCODING_VALUE_DEFLATE.equals(ce)) {
			return wrapDeflate(in);
		}
		throw new UtilsException("Unsupported Content-Encoding: " + contentEncoding);
	}

	private static String stripSeparators(String value) {
		int start = 0;
		int end = value.length();
		while (start < end && isSeparator(value.charAt(start))) {
			start++;
		}
		while (end > start && isSeparator(value.charAt(end - 1))) {
			end--;
		}
		return value.substring(start, end);
	}
	private static boolean isSeparator(char c) {
		return c == ',' || Character.isWhitespace(c);
	}

	/**
	 * Come {@link #decode(InputStream, String)}, calcolando in stream il digest dei byte ricevuti (compressi).
	 * Il digest è disponibile in {@code wireDigest} dopo che lo stream restituito è stato letto fino alla fine
	 * (vedi {@link ContentEncodingWireDigest#isCompleted()}).
	 *
	 * @param in stream sorgente raw (es. da socket/pipe)
	 * @param contentEncoding valore dell'header HTTP 'Content-Encoding' del body
	 * @param wireDigest oggetto su cui calcolare il digest dei byte ricevuti; se null il comportamento è quello di {@link #decode(InputStream, String)}
	 * @return stream da cui leggere il body decompresso (o {@code in} se nessuna decompressione)
	 * @throws UtilsException se l'encoding è non null/identity e non è gestito
	 * @throws IOException se la lettura iniziale dello stream fallisce
	 */
	public static InputStream decode(InputStream in, String contentEncoding, ContentEncodingWireDigest wireDigest) throws UtilsException, IOException {
		if (wireDigest == null || in == null) {
			return decode(in, contentEncoding);
		}
		InputStream received = wireDigest.wrapReceived(in, contentEncoding);
		InputStream decoded = decode(received, contentEncoding);
		return wireDigest.wrapDecoded(decoded, received);
	}

	/**
	 * Wrap di uno stream 'deflate' con autodetect tra zlib-wrapped (RFC 1950) e raw (RFC 1951).
	 * Apache HttpClient 5 fa lo stesso fallback perche' molti server interpretano in modo
	 * incoerente l'encoding 'deflate'. L'autodetect si basa sul primo byte: 0x78 e' il valore
	 * standard del CMF zlib (CINFO=7, CM=8) e copre il 99% dei casi reali di output prodotto
	 * da java.util.zip.DeflaterOutputStream. Tutti gli altri valori vengono trattati come raw
	 * deflate (Inflater con nowrap=true).
	 * <p>
	 * Il byte peekato viene ricomposto in testa allo stream tramite SequenceInputStream
	 * (convenzione del progetto, cfr. Utilities/MultipartRelatedHeuristics) anziche'
	 * PushbackInputStream.
	 */
	private static InputStream wrapDeflate(InputStream in) throws IOException {
		int b0 = in.read();
		if (b0 < 0) {
			// stream vuoto: lascia che sia il chiamante a gestire l'EOF
			return in;
		}
		InputStream reconstructed = new SequenceInputStream(new ByteArrayInputStream(new byte[] { (byte) b0 }), in);
		if (b0 == 0x78) {
			return new InflaterInputStream(reconstructed);
		}
		return new InflaterInputStream(reconstructed, new Inflater(true));
	}
}
