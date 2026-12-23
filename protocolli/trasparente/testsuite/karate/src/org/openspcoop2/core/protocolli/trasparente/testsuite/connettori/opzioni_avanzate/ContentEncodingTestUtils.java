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
package org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.opzioni_avanzate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import org.openspcoop2.core.constants.CostantiDB;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.utils.DBVerifier;
import org.openspcoop2.core.protocolli.trasparente.testsuite.rate_limiting.TipoServizio;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.sql.ISQLQueryObject;
import org.openspcoop2.utils.sql.SQLObjectFactory;
import org.openspcoop2.utils.transport.http.HttpConstants;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.openspcoop2.utils.transport.http.HttpResponse;

/**
 * Utilità comuni alle batterie di test sulla gestione del Content-Encoding
 * ({@link ProblemContentEncodingEngine}, {@link ContentTypeContentEncodingEngine},
 * {@link SoapContentEncodingEngine}, {@link FunzionalitaContentEncodingEngine}).
 *
 * <p>Gli encoding sono descritti dalla codifica realmente applicata ai byte e dal valore dichiarato
 * nell'header Content-Encoding, con la stessa semantica di {@link ContentEncodingMockServer} per la
 * risposta e di {@link #encodeForRequest(byte[], Enc)} per la richiesta.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ContentEncodingTestUtils {

	private ContentEncodingTestUtils() {}

	/** Esito atteso lato interpretazione del contenuto. */
	public enum Kind {
		/** Contenuto in chiaro o con un encoding supportato e byte validi. */
		PARSED,
		/** Content-Encoding noto ma non gestito dalla decompressione (byte opachi). */
		UNSUPPORTED,
		/** Content-Encoding supportato ma byte non decomprimibili. */
		DECOMPRESSION_FAILED,
		/** Più codifiche nell'header (separate da virgola o su più righe): non supportate. */
		MULTIPLE,
		/** Valore che non è una codifica nota. */
		INVALID,
		/** Valore che indica un set di caratteri (es. 'UTF-8'): da indicare nel Content-Type. */
		CHARSET
	}

	/**
	 * Encoding: codifica realmente applicata ai byte (valori di {@link ContentEncodingMockServer}),
	 * eventuale valore dichiarato nell'header Content-Encoding diverso da quello standard, esito atteso.
	 */
	public enum Enc {
		NONE(ContentEncodingMockServer.REPLY_ENCODING_NONE, null, Kind.PARSED),
		IDENTITY(ContentEncodingMockServer.REPLY_ENCODING_IDENTITY, null, Kind.PARSED),
		GZIP(ContentEncodingMockServer.REPLY_ENCODING_GZIP, null, Kind.PARSED),
		X_GZIP(ContentEncodingMockServer.REPLY_ENCODING_X_GZIP, null, Kind.PARSED),
		DEFLATE_ZLIB(ContentEncodingMockServer.REPLY_ENCODING_DEFLATE_ZLIB, null, Kind.PARSED),
		DEFLATE_RAW(ContentEncodingMockServer.REPLY_ENCODING_DEFLATE_RAW, null, Kind.PARSED),
		/** Il match dell'encoding è case-insensitive. */
		GZIP_UPPERCASE(ContentEncodingMockServer.REPLY_ENCODING_GZIP, "GZIP", Kind.PARSED),
		/* Encoding noti ma non gestiti: byte opachi (gzip) dichiarati con l'encoding non gestito. */
		BR(ContentEncodingMockServer.REPLY_ENCODING_GZIP, "br", Kind.UNSUPPORTED),
		/** Il riconoscimento delle codifiche note è case-insensitive. */
		BR_UPPERCASE(ContentEncodingMockServer.REPLY_ENCODING_GZIP, "BR", Kind.UNSUPPORTED),
		ZSTD(ContentEncodingMockServer.REPLY_ENCODING_GZIP, "zstd", Kind.UNSUPPORTED),
		COMPRESS(ContentEncodingMockServer.REPLY_ENCODING_GZIP, "compress", Kind.UNSUPPORTED),
		X_COMPRESS(ContentEncodingMockServer.REPLY_ENCODING_GZIP, "x-compress", Kind.UNSUPPORTED),
		/** Doppia codifica reale 'deflate, gzip' su una sola riga: codifiche multiple non supportate. */
		DEFLATE_GZIP(ContentEncodingMockServer.REPLY_ENCODING_DEFLATE_GZIP, null, Kind.MULTIPLE),
		/** Doppia codifica reale 'deflate' e 'gzip' dichiarata su due righe distinte dell'header. */
		MULTIPLE_HEADERS(ContentEncodingMockServer.REPLY_ENCODING_DEFLATE_GZIP,
				"deflate" + ContentEncodingMockServer.REPLY_CONTENT_ENCODING_LINE_SEPARATOR + "gzip", Kind.MULTIPLE),
		/** Codifiche multiple con un valore non valido: prevale la segnalazione delle codifiche multiple. */
		MULTIPLE_INVALID(ContentEncodingMockServer.REPLY_ENCODING_NONE, "gzip, UTF-8", Kind.MULTIPLE),
		/* Valori non validi: byte in chiaro o opachi dichiarati con un valore che non è una codifica. */
		UNKNOWN(ContentEncodingMockServer.REPLY_ENCODING_GZIP, "govway-unknown", Kind.INVALID),
		/** Set di caratteri indicato erroneamente come Content-Encoding (contenuto in chiaro). */
		CHARSET(ContentEncodingMockServer.REPLY_ENCODING_NONE, "UTF-8", Kind.CHARSET),
		/** Set di caratteri con prefisso 'charset=', parametro e senza trattino. */
		CHARSET_PARAM(ContentEncodingMockServer.REPLY_ENCODING_NONE, "charset=utf8; q=1", Kind.CHARSET),
		/** Set di caratteri con il carattere '_' al posto del '-'. */
		CHARSET_ISO(ContentEncodingMockServer.REPLY_ENCODING_NONE, "ISO_8859_1", Kind.CHARSET),
		/** Set di caratteri senza separatori. */
		CHARSET_ASCII(ContentEncodingMockServer.REPLY_ENCODING_NONE, "usascii", Kind.CHARSET),
		/* Encoding supportato ma byte non validi. */
		GZIP_INVALID(ContentEncodingMockServer.REPLY_ENCODING_NONE, "gzip", Kind.DECOMPRESSION_FAILED),
		GZIP_TRUNCATED(ContentEncodingMockServer.REPLY_ENCODING_GZIP_TRUNCATED, null, Kind.DECOMPRESSION_FAILED);

		public final String replyEncoding;
		public final String declaredOverride;
		public final Kind kind;
		Enc(String replyEncoding, String declaredOverride, Kind kind) {
			this.replyEncoding = replyEncoding;
			this.declaredOverride = declaredOverride;
			this.kind = kind;
		}
		/** true se i byte sono decodificabili lato test con {@link ContentEncodingTestUtils#clientDecode}. */
		public boolean isClientDecodable() {
			return this.kind == Kind.PARSED;
		}
		/** true se il contenuto è in chiaro (nessuna codifica effettiva). */
		public boolean isPlain() {
			return this == NONE || this == IDENTITY;
		}
		/** true se l'header Content-Encoding viene inviato su più righe. */
		public boolean isMultipleLines() {
			return this.declaredOverride != null && this.declaredOverride.contains(ContentEncodingMockServer.REPLY_CONTENT_ENCODING_LINE_SEPARATOR);
		}
	}

	public static String buildUrl(TipoServizio tipo, String api, String resource) {
		String base = System.getProperty("govway_base_path");
		if (TipoServizio.EROGAZIONE.equals(tipo)) {
			return base + "/in/SoggettoInternoTest/" + api + "/v1/" + resource;
		}
		return base + "/out/SoggettoInternoTestFruitore/SoggettoInternoTest/" + api + "/v1/" + resource;
	}

	/** Valore dell'header Content-Encoding dichiarato dal mock per l'encoding indicato ("" = nessun header). */
	public static String declaredEncoding(Enc enc) {
		if (enc.isMultipleLines()) {
			/* le righe dell'header vengono riportate unite da virgola (come compattate da GovWay) */
			return String.join(",", contentEncodingLines(enc));
		}
		if (enc.declaredOverride != null) {
			return enc.declaredOverride;
		}
		switch (enc) {
		case NONE:
			return "";
		case DEFLATE_ZLIB:
		case DEFLATE_RAW:
			return HttpConstants.CONTENT_ENCODING_VALUE_DEFLATE;
		case DEFLATE_GZIP:
			return "deflate, gzip";
		case GZIP_TRUNCATED:
			return HttpConstants.CONTENT_ENCODING_VALUE_GZIP;
		default:
			return enc.replyEncoding;
		}
	}

	/** Content-Encoding dichiarato dal client per la richiesta ("" = nessun header). */
	public static String requestDeclaredEncoding(Enc enc) {
		return declaredEncoding(enc);
	}

	/** Codifica lato client del body di richiesta, con la stessa semantica del mock per la risposta. */
	public static byte[] encodeForRequest(byte[] plain, Enc enc) throws IOException {
		return switch (enc.replyEncoding) {
		case ContentEncodingMockServer.REPLY_ENCODING_NONE, ContentEncodingMockServer.REPLY_ENCODING_IDENTITY -> plain;
		case ContentEncodingMockServer.REPLY_ENCODING_DEFLATE_ZLIB -> deflate(plain, false);
		case ContentEncodingMockServer.REPLY_ENCODING_DEFLATE_RAW -> deflate(plain, true);
		case ContentEncodingMockServer.REPLY_ENCODING_DEFLATE_GZIP -> gzip(deflate(plain, false));
		case ContentEncodingMockServer.REPLY_ENCODING_GZIP_TRUNCATED -> {
			byte[] gz = gzip(plain);
			yield Arrays.copyOf(gz, gz.length / 2);
		}
		/* gzip, x-gzip, GZIP e gli encoding non gestiti (byte gzip opachi) */
		default -> gzip(plain);
		};
	}

	/** Righe dell'header Content-Encoding da inviare per l'encoding indicato (vuota = nessun header). */
	public static List<String> contentEncodingLines(Enc enc) {
		if (enc.isMultipleLines()) {
			return Arrays.asList(enc.declaredOverride.split(java.util.regex.Pattern.quote(ContentEncodingMockServer.REPLY_CONTENT_ENCODING_LINE_SEPARATOR)));
		}
		String ce = declaredEncoding(enc);
		return ce.isEmpty() ? List.of() : List.of(ce);
	}

	/** Aggiunge alla richiesta l'header Content-Encoding dichiarato dal client (anche su più righe). */
	public static void addRequestContentEncoding(HttpRequest request, Enc enc) {
		for (String line : contentEncodingLines(enc)) {
			request.addHeader(HttpConstants.CONTENT_ENCODING, line);
		}
	}

	/** Chiede al mock di rispondere con i byte e l'header Content-Encoding dell'encoding indicato. */
	public static void addReplyContentEncoding(HttpRequest request, Enc enc) {
		request.addHeader(ContentEncodingMockServer.HEADER_REPLY_ENCODING, enc.replyEncoding);
		if (enc.declaredOverride != null) {
			request.addHeader(ContentEncodingMockServer.HEADER_REPLY_CONTENT_ENCODING, enc.declaredOverride);
		}
	}

	/**
	 * Normalizza un valore di Content-Encoding per il confronto: le righe multiple vengono unite da GovWay e dai client
	 * con separatori diversi (',' o ', ') e alcuni client le restituiscono in ordine inverso.
	 */
	public static String normalizeContentEncoding(String ce) {
		if (ce == null) {
			return "";
		}
		if (!ce.contains(",")) {
			return ce.trim();
		}
		List<String> l = new ArrayList<>();
		for (String v : ce.split(",")) {
			l.add(v.trim());
		}
		Collections.sort(l);
		return String.join(",", l);
	}

	public static byte[] gzip(byte[] input) throws IOException {
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try (GZIPOutputStream gz = new GZIPOutputStream(baos)) {
			gz.write(input);
		}
		return baos.toByteArray();
	}

	public static byte[] deflate(byte[] input, boolean raw) throws IOException {
		Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, raw);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try (DeflaterOutputStream d = new DeflaterOutputStream(baos, deflater)) {
			d.write(input);
		} finally {
			deflater.end();
		}
		return baos.toByteArray();
	}

	public static byte[] clientDecode(byte[] encoded, Enc enc) throws IOException {
		switch (enc) {
		case GZIP:
		case X_GZIP:
		case GZIP_UPPERCASE:
			try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(encoded))) {
				return gz.readAllBytes();
			}
		case DEFLATE_ZLIB:
			try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(encoded))) {
				return in.readAllBytes();
			}
		case DEFLATE_RAW:
			try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(encoded), new Inflater(true))) {
				return in.readAllBytes();
			}
		default:
			return encoded;
		}
	}

	public static String toHex(byte[] buf, int maxBytes) {
		StringBuilder sb = new StringBuilder();
		if (buf == null) {
			return "";
		}
		for (int i = 0; i < Math.min(maxBytes, buf.length); i++) {
			if (i > 0) {
				sb.append(' ');
			}
			sb.append(String.format("%02x", buf[i] & 0xff));
		}
		return sb.toString();
	}

	/** Il body ricevuto dal client deve coincidere byte per byte con quello inviato dal mock, Content-Encoding compreso. */
	public static void verifyBodyIdentico(HttpResponse response, String label) {
		verifyBodyIdentico(response, true, label);
	}
	/**
	 * @param contentEncodingPropagato false quando la configurazione non propaga gli header HTTP (es. SOAP nella testsuite):
	 *        per un contenuto in chiaro il Content-Encoding (es. 'identity') può quindi non essere presente
	 */
	public static void verifyBodyIdentico(HttpResponse response, boolean contentEncodingPropagato, String label) {
		byte[] body = response.getContent() != null ? response.getContent() : new byte[0];
		String sentSha = response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_SENT_BODY_SHA256);
		String sentBytes = response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_SENT_BODY_BYTES);
		String sentCE = response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_SENT_CONTENT_ENCODING);
		assertNotNull(label + " manca header " + ContentEncodingMockServer.HEADER_SENT_BODY_SHA256, sentSha);
		assertEquals(label + " dimensione del body alterata (inviati dal backend " + sentBytes + " bytes)",
				sentBytes, String.valueOf(body.length));
		assertEquals(label + " body alterato rispetto a quello inviato dal backend (primi byte ricevuti: " + toHex(body, 8) + ")",
				sentSha, ContentEncodingMockServer.sha256Hex(body));
		String ce = response.getHeader_compactMultipleValues(HttpConstants.CONTENT_ENCODING);
		if (sentCE == null || sentCE.isEmpty()) {
			assertTrue(label + " Content-Encoding inatteso: " + ce, ce == null || ce.isEmpty());
		} else if (!contentEncodingPropagato && HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY.equalsIgnoreCase(sentCE)) {
			assertTrue(label + " Content-Encoding inatteso: " + ce, ce == null || ce.isEmpty() || HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY.equalsIgnoreCase(ce));
		} else {
			assertEquals(label + " Content-Encoding non preservato", normalizeContentEncoding(sentCE), normalizeContentEncoding(ce));
		}
	}

	public static void verifyNoContentEncoding(HttpResponse response, String label) {
		String ce = response.getHeaderFirstValue(HttpConstants.CONTENT_ENCODING);
		assertTrue(label + " atteso nessun Content-Encoding nella risposta al client, ricevuto: " + ce,
				ce == null || ce.isEmpty() || HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY.equalsIgnoreCase(ce));
	}

	/**
	 * Verifica, tramite gli header di echo del mock, che il backend abbia ricevuto esattamente i byte e il
	 * Content-Encoding inviati dal client.
	 */
	public static void verifyBackendRicevutoIdentico(HttpResponse response, byte[] onWire, Enc enc, String label) {
		verifyBackendRicevutoIdentico(response, onWire, enc, true, label);
	}
	/**
	 * @param contentEncodingPropagato false quando la configurazione non propaga gli header HTTP (es. SOAP nella testsuite):
	 *        per un contenuto in chiaro il Content-Encoding (es. 'identity') può quindi non arrivare al backend
	 */
	public static void verifyBackendRicevutoIdentico(HttpResponse response, byte[] onWire, Enc enc, boolean contentEncodingPropagato, String label) {
		String receivedCE = valueOrEmpty(response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_RECEIVED_CONTENT_ENCODING));
		if (!contentEncodingPropagato && enc.isPlain()) {
			assertTrue(label + " Content-Encoding ricevuto dal backend inatteso: " + receivedCE,
					receivedCE.isEmpty() || HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY.equalsIgnoreCase(receivedCE));
		}
		else {
			assertEquals(label + " Content-Encoding ricevuto dal backend", normalizeContentEncoding(requestDeclaredEncoding(enc)), normalizeContentEncoding(receivedCE));
		}
		assertEquals(label + " dimensione del body ricevuto dal backend", String.valueOf(onWire.length),
				response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_RECEIVED_BODY_BYTES));
		assertEquals(label + " primi byte del body ricevuto dal backend", toHex(onWire, 8),
				valueOrEmpty(response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_RECEIVED_BODY_MAGIC)));
		assertEquals(label + " body ricevuto dal backend alterato rispetto a quello inviato dal client (sha256)",
				ContentEncodingMockServer.sha256Hex(onWire), response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_RECEIVED_BODY_SHA256));
	}

	/** Verifica che il backend abbia ricevuto il contenuto in chiaro, senza Content-Encoding. */
	public static void verifyBackendRicevutoInChiaro(HttpResponse response, byte[] plain, String label) {
		String receivedCE = response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_RECEIVED_CONTENT_ENCODING);
		assertTrue(label + " atteso nessun Content-Encoding ricevuto dal backend; ricevuto: " + receivedCE,
				receivedCE == null || receivedCE.isEmpty());
		assertEquals(label + " dimensione del body in chiaro ricevuto dal backend", String.valueOf(plain.length),
				response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_RECEIVED_BODY_BYTES));
		assertEquals(label + " primi byte del body in chiaro ricevuto dal backend", toHex(plain, 8),
				valueOrEmpty(response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_RECEIVED_BODY_MAGIC)));
		assertEquals(label + " body in chiaro ricevuto dal backend diverso dall'originale (sha256)",
				ContentEncodingMockServer.sha256Hex(plain), response.getHeaderFirstValue(ContentEncodingMockServer.HEADER_RECEIVED_BODY_SHA256));
	}

	/* Nuovo diagnostico (analisi, sez. 13 D5 e sez. 14 S2): accesso al contenuto compresso senza decompressione abilitata.
	 * I frammenti devono restare allineati a MessageContentCompressedException. */
	public static final String DIAG_CONTENUTO_NON_ACCESSIBILE = "content is not accessible because ";
	public static final String DIAG_CONTENUTO_COMPRESSO_PREFIX = "content is not accessible because it is compressed (Content-Encoding: ";
	public static final String DIAG_ABILITARE_DECOMPRESSIONE = "enable decompression of the ";
	public static final String DIAG_CONTENUTO_CODIFICA_NON_GESTITA_PREFIX = "content is not accessible because it is compressed with a content coding not supported by the gateway (Content-Encoding: ";
	public static final String DIAG_CONTENUTO_CODIFICHE_MULTIPLE_PREFIX = "content is not accessible because multiple content codings are not supported (Content-Encoding: ";
	public static final String DIAG_CONTENUTO_VALORE_NON_VALIDO_PREFIX = "content is not accessible because the Content-Encoding header value is not valid (Content-Encoding: ";
	public static final String DIAG_CONTENUTO_CHARSET = "the character encoding must be specified with the 'charset' parameter of the Content-Type header";

	/* Diagnostici emessi con la decompressione abilitata; i frammenti devono restare allineati a govway.msgDiagnostici.properties. */
	public static final String DIAG_DECOMPRESSED = "applicata decompressione automatica";
	public static final String DIAG_UNSUPPORTED = "non gestibile dalla decompressione automatica";
	public static final String DIAG_MULTIPLE = "codifiche multiple non supportate";
	public static final String DIAG_INVALID = "valore dell'header non valido";
	public static final String DIAG_CHARSET = "il set di caratteri va indicato con il parametro 'charset' del Content-Type";

	/**
	 * Verifica la presenza del diagnostico che segnala il contenuto compresso non accessibile e suggerisce
	 * di abilitare la decompressione.
	 */
	public static void verifyDiagnosticoContenutoCompresso(String idTransazione, String contentEncoding) throws Exception {
		DBVerifier.existsDiagnostico(idTransazione,
				DIAG_CONTENUTO_COMPRESSO_PREFIX + contentEncoding + ")");
		DBVerifier.existsDiagnostico(idTransazione,
				DIAG_ABILITARE_DECOMPRESSIONE);
	}

	/**
	 * Verifica il diagnostico che segnala il contenuto non accessibile senza decompressione, specifico per il tipo di
	 * Content-Encoding ricevuto: il suggerimento di abilitare la decompressione è presente solo per le codifiche gestite.
	 */
	public static void verifyDiagnosticoContenutoNonAccessibile(String idTransazione, Enc enc, String contentEncoding) throws Exception {
		/* con le righe multiple l'ordine con cui vengono unite dipende dalla libreria: si verifica solo il prefisso */
		String ce = enc.isMultipleLines() ? "" : contentEncoding + ")";
		switch (enc.kind) {
		case UNSUPPORTED -> DBVerifier.existsDiagnostico(idTransazione, DIAG_CONTENUTO_CODIFICA_NON_GESTITA_PREFIX + ce);
		case MULTIPLE -> DBVerifier.existsDiagnostico(idTransazione, DIAG_CONTENUTO_CODIFICHE_MULTIPLE_PREFIX + ce);
		case INVALID -> {
			DBVerifier.existsDiagnostico(idTransazione, DIAG_CONTENUTO_VALORE_NON_VALIDO_PREFIX + ce);
			DBVerifier.notExistsDiagnostico(idTransazione, DIAG_CONTENUTO_CHARSET);
		}
		case CHARSET -> {
			DBVerifier.existsDiagnostico(idTransazione, DIAG_CONTENUTO_VALORE_NON_VALIDO_PREFIX + ce);
			DBVerifier.existsDiagnostico(idTransazione, DIAG_CONTENUTO_CHARSET);
		}
		default -> {
			verifyDiagnosticoContenutoCompresso(idTransazione, contentEncoding);
			return;
		}
		}
		if (enc.isMultipleLines()) {
			/* l'ordine con cui vengono unite le righe dipende dalla libreria: si verifica la presenza di entrambi i valori */
			DBVerifier.existsDiagnosticoFrammenti(idTransazione, DIAG_CONTENUTO_NON_ACCESSIBILE, "deflate");
			DBVerifier.existsDiagnosticoFrammenti(idTransazione, DIAG_CONTENUTO_NON_ACCESSIBILE, "gzip");
		}
		DBVerifier.notExistsDiagnostico(idTransazione, DIAG_CONTENUTO_COMPRESSO_PREFIX);
		DBVerifier.notExistsDiagnostico(idTransazione, DIAG_ABILITARE_DECOMPRESSIONE);
	}

	/** Severità dei diagnostici con livello 20000 (errorIntegration) e 40000 (infoIntegration). */
	public static final int SEVERITA_ERROR_INTEGRATION = 2;
	public static final int SEVERITA_INFO_INTEGRATION = 4;

	/* Codici (modulo + diagnostico) dei diagnostici emessi dalla decompressione abilitata, nell'ordine:
	 * contentEncoding.unsupported, .multiple, .invalid, .charset (vedi govway.msgDiagnostici.properties). */
	private static final List<String> CODICI_RICHIESTA_EROGAZIONE = List.of("004192", "004194", "004195", "004196"); // ricezioneBuste
	private static final List<String> CODICI_RICHIESTA_FRUIZIONE = List.of("001164", "001166", "001167", "001168"); // ricezioneContenutiApplicativi
	private static final List<String> CODICI_RISPOSTA_EROGAZIONE = List.of("007082", "007085", "007086", "007087"); // consegnaContenutiApplicativi
	private static final List<String> CODICI_RISPOSTA_FRUIZIONE = List.of("003073", "003076", "003077", "003078"); // inoltroBuste

	/* Registrazione dei messaggi con payload-parsing di un contenuto non decompresso (tracciamento). */
	public static final String CODICE_REGISTRAZIONE_CONTENUTO_COMPRESSO = "009024";
	public static final String CODICE_REGISTRAZIONE_CODIFICA_NON_GESTITA = "009025";
	public static final String DIAG_REGISTRAZIONE_CODIFICA_NON_GESTITA = "non gestito dal gateway (Content-Encoding: ";

	/**
	 * @return codice del diagnostico emesso, con la decompressione abilitata, per un Content-Encoding non gestibile del tipo indicato
	 */
	public static String codiceDiagnosticoDecompressione(TipoServizio tipo, boolean richiesta, Kind kind) {
		List<String> codici;
		if (richiesta) {
			codici = TipoServizio.EROGAZIONE.equals(tipo) ? CODICI_RICHIESTA_EROGAZIONE : CODICI_RICHIESTA_FRUIZIONE;
		}
		else {
			codici = TipoServizio.EROGAZIONE.equals(tipo) ? CODICI_RISPOSTA_EROGAZIONE : CODICI_RISPOSTA_FRUIZIONE;
		}
		return switch (kind) {
		case UNSUPPORTED -> codici.get(0);
		case MULTIPLE -> codici.get(1);
		case INVALID -> codici.get(2);
		case CHARSET -> codici.get(3);
		default -> null;
		};
	}

	/** Frammento del diagnostico specifico emesso con la decompressione abilitata. */
	private static String diagnosticoDecompressione(Kind kind) {
		return switch (kind) {
		case MULTIPLE -> DIAG_MULTIPLE;
		case INVALID -> DIAG_INVALID;
		case CHARSET -> DIAG_CHARSET;
		default -> DIAG_UNSUPPORTED;
		};
	}

	/**
	 * Verifica il diagnostico emesso quando, con la decompressione abilitata, il Content-Encoding ricevuto non è gestibile:
	 * testo, valore dell'header, codice del modulo (erogazione/fruizione, richiesta/risposta) e severità.
	 * Per i byte non decomprimibili (codifica gestita) non viene emesso alcun diagnostico specifico.
	 */
	public static void verifyDiagnosticoDecompressioneNonApplicabile(String idTransazione, Enc enc, TipoServizio tipo, boolean richiesta) throws Exception {
		String codice = codiceDiagnosticoDecompressione(tipo, richiesta, enc.kind);
		if (codice == null) {
			/* byte non decomprimibili: nessun diagnostico specifico */
			return;
		}
		String tipoBody = richiesta ? "Body della richiesta con 'Content-Encoding: " : "Body della risposta con 'Content-Encoding: ";
		if (enc.isMultipleLines()) {
			/* l'ordine con cui vengono unite le righe dipende dalla libreria: si verifica la presenza di entrambi i valori */
			existsDiagnosticoCodice(idTransazione, SEVERITA_ERROR_INTEGRATION, codice,
					tipoBody, diagnosticoDecompressione(enc.kind), "deflate", "gzip");
		}
		else {
			existsDiagnosticoCodice(idTransazione, SEVERITA_ERROR_INTEGRATION, codice,
					tipoBody + declaredEncoding(enc) + "' non gestibile", diagnosticoDecompressione(enc.kind));
		}
		if (Kind.INVALID.equals(enc.kind)) {
			DBVerifier.notExistsDiagnostico(idTransazione, DIAG_CHARSET);
		}
		if (!Kind.UNSUPPORTED.equals(enc.kind)) {
			DBVerifier.notExistsDiagnostico(idTransazione, DIAG_UNSUPPORTED);
		}
		DBVerifier.notExistsDiagnostico(idTransazione, DIAG_DECOMPRESSED);
	}

	/**
	 * Verifica il diagnostico della registrazione dei messaggi di un contenuto non decompresso: con una codifica gestita
	 * viene suggerito di abilitare la decompressione, altrimenti no.
	 */
	public static void verifyDiagnosticoRegistrazione(String idTransazione, Enc enc, String contentEncoding) throws Exception {
		if (Kind.PARSED.equals(enc.kind) || Kind.DECOMPRESSION_FAILED.equals(enc.kind)) {
			existsDiagnosticoCodice(idTransazione, SEVERITA_INFO_INTEGRATION, CODICE_REGISTRAZIONE_CONTENUTO_COMPRESSO,
					"compresso (Content-Encoding: " + contentEncoding + ")", DIAG_REGISTRAZIONE_ABILITARE_DECOMPRESSIONE);
			DBVerifier.notExistsDiagnostico(idTransazione, DIAG_REGISTRAZIONE_CODIFICA_NON_GESTITA);
		}
		else {
			String ce = enc.isMultipleLines() ? "" : contentEncoding + ")";
			existsDiagnosticoCodice(idTransazione, SEVERITA_INFO_INTEGRATION, CODICE_REGISTRAZIONE_CODIFICA_NON_GESTITA,
					DIAG_REGISTRAZIONE_CODIFICA_NON_GESTITA + ce);
			DBVerifier.notExistsDiagnostico(idTransazione, DIAG_REGISTRAZIONE_ABILITARE_DECOMPRESSIONE);
		}
	}
	public static final String DIAG_REGISTRAZIONE_ABILITARE_DECOMPRESSIONE = "per registrarlo in chiaro abilitare la decompressione";

	/**
	 * Verifica l'esistenza di un diagnostico con severità e codice indicati, il cui messaggio contiene tutti i frammenti (in qualsiasi ordine).
	 */
	public static void existsDiagnosticoCodice(String idTransazione, int severita, String codice, String... frammenti) throws Exception {
		ISQLQueryObject query = SQLObjectFactory.createSQLQueryObject(ConfigLoader.getDbUtils().tipoDatabase);
		query.addFromTable(CostantiDB.MSG_DIAGNOSTICI);
		query.addSelectCountField(CostantiDB.MSG_DIAGNOSTICI_COLUMN_ID, "cont");
		query.addWhereCondition(CostantiDB.MSG_DIAGNOSTICI_COLUMN_ID_TRANSAZIONE + " = ?");
		query.addWhereCondition(CostantiDB.MSG_DIAGNOSTICI_COLUMN_SEVERITA + " = ?");
		query.addWhereCondition(CostantiDB.MSG_DIAGNOSTICI_COLUMN_CODICE + " = ?");
		List<Object> params = new ArrayList<>(List.of(idTransazione, severita, codice));
		for (String frammento : frammenti) {
			query.addWhereCondition(CostantiDB.MSG_DIAGNOSTICI_COLUMN_MESSAGGIO + " LIKE ?");
			params.add("%" + frammento + "%");
		}
		query.setANDLogicOperator(true);
		String sql = query.createSQLQuery();
		int count = 0;
		for (int attesa : ATTESE_DB) {
			Utilities.sleep(attesa);
			count = ConfigLoader.getDbUtils().readValue(sql, Integer.class, params.toArray());
			if (count > 0) {
				return;
			}
		}
		assertTrue("IdTransazione: " + idTransazione + " cerco diagnostico con severità " + severita + " e codice " + codice
				+ " contenente " + Arrays.toString(frammenti) + "; trovati: " + count, count > 0);
	}
	private static final int[] ATTESE_DB = {100, 500, 2000, 5000};

	/* Frammenti di tutti i diagnostici e messaggi d'errore relativi a un Content-Encoding non accessibile o non gestibile. */
	private static final List<String> DIAG_CONTENT_ENCODING_NON_GESTIBILE = List.of(
			DIAG_CONTENUTO_NON_ACCESSIBILE, DIAG_UNSUPPORTED, DIAG_MULTIPLE, DIAG_INVALID, DIAG_REGISTRAZIONE_CODIFICA_NON_GESTITA);

	/**
	 * Verifica, con un'unica interrogazione, che la transazione non contenga alcun diagnostico relativo a un Content-Encoding
	 * non accessibile o non gestibile (es. passthrough, accesso binario, decompressione riuscita). Da invocare dopo aver
	 * verificato la registrazione della transazione.
	 */
	public static void verifyNessunDiagnosticoContentEncodingNonGestibile(String idTransazione) throws Exception {
		ISQLQueryObject query = SQLObjectFactory.createSQLQueryObject(ConfigLoader.getDbUtils().tipoDatabase);
		query.addFromTable(CostantiDB.MSG_DIAGNOSTICI);
		query.addSelectCountField(CostantiDB.MSG_DIAGNOSTICI_COLUMN_ID, "cont");
		query.addWhereCondition(CostantiDB.MSG_DIAGNOSTICI_COLUMN_ID_TRANSAZIONE + " = ?");
		String [] like = new String[DIAG_CONTENT_ENCODING_NON_GESTIBILE.size()];
		List<Object> params = new ArrayList<>();
		params.add(idTransazione);
		for (int i = 0; i < like.length; i++) {
			like[i] = CostantiDB.MSG_DIAGNOSTICI_COLUMN_MESSAGGIO + " LIKE ?";
			params.add("%" + DIAG_CONTENT_ENCODING_NON_GESTIBILE.get(i) + "%");
		}
		query.addWhereCondition(false, like);
		query.setANDLogicOperator(true);
		/* la scrittura su database avviene dopo aver risposto al client */
		Utilities.sleep(ATTESE_DB[0]);
		int count = ConfigLoader.getDbUtils().readValue(query.createSQLQuery(), Integer.class, params.toArray());
		assertEquals("IdTransazione: " + idTransazione + " atteso nessun diagnostico su un Content-Encoding non gestibile " + DIAG_CONTENT_ENCODING_NON_GESTIBILE, 0, count);
	}

	public static String valueOrEmpty(String v) {
		return v != null ? v : "";
	}
}
