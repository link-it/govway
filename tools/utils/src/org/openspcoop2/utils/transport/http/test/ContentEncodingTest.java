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
package org.openspcoop2.utils.transport.http.test;

import java.util.Arrays;
import java.util.List;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.resources.Charset;
import org.openspcoop2.utils.transport.http.ContentEncodingDecoder;
import org.openspcoop2.utils.transport.http.ContentEncodingDecoder.ContentEncodingType;
import org.openspcoop2.utils.transport.http.HttpConstants;

/**
 * Verifica della classificazione dei valori dell'header 'Content-Encoding' e della configurazione delle codifiche note
 * e gestite dalla decompressione automatica.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ContentEncodingTest {

	private ContentEncodingTest() {}

	private static final String GZIP = HttpConstants.CONTENT_ENCODING_VALUE_GZIP;
	private static final String DEFLATE = HttpConstants.CONTENT_ENCODING_VALUE_DEFLATE;
	private static final String UTF_8 = Charset.UTF_8.getValue();
	private static final String UTF_8_LOWER = "utf-8";

	public static void main(String[] args) throws Exception {
		System.out.println("Verifica classificazione");
		testClassify();
		System.out.println("\nVerifica riconoscimento set di caratteri");
		testCharset();
		System.out.println("\nVerifica configurazione");
		testInitEncodings();
		System.out.println("\n=== Tutti i test sono passati ===");
	}

	private static void check(String value, ContentEncodingType expected) {
		ContentEncodingType t = ContentEncodingDecoder.classify(value);
		if(!expected.equals(t)) {
			throw new IllegalStateException("Content-Encoding '"+value+"': atteso "+expected+", trovato "+t);
		}
		System.out.println("\t'"+value+"' -> "+t);
	}

	public static void testClassify() throws UtilsException {
		resetDefault();
		check(null, ContentEncodingType.NONE);
		check("", ContentEncodingType.NONE);
		check("  ", ContentEncodingType.NONE);
		check(HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY, ContentEncodingType.NONE);
		check(" IDENTITY ", ContentEncodingType.NONE);
		check(",", ContentEncodingType.NONE);
		for (String v : new String[] {"gzip", "x-gzip", "deflate", "GZIP", " Deflate ", "gzip,"}) {
			check(v, ContentEncodingType.SUPPORTED);
		}
		for (String v : new String[] {"br", "BR", "zstd", "compress", "x-compress", "aes128gcm", "exi", "pack200-gzip", "dcb", "dcz"}) {
			check(v, ContentEncodingType.UNSUPPORTED);
		}
		for (String v : new String[] {"deflate, gzip", "deflate,gzip", "gzip, UTF-8", "identity, gzip", "pippo,pluto"}) {
			check(v, ContentEncodingType.MULTIPLE);
		}
		/* righe multiple unite da virgola */
		check(ContentEncodingDecoder.toHeaderValue(Arrays.asList(DEFLATE, GZIP)), ContentEncodingType.MULTIPLE);
		for (String v : new String[] {UTF_8, UTF_8_LOWER, "utf8", "UTF_8", "charset=UTF-8", "Charset=utf8; q=1", "charset=\"UTF-8\"",
				"ISO-8859-1", "ISO_8859_1", "iso88591", "US-ASCII", "usascii", "UTF-16", "utf16be", "UTF16LE"}) {
			check(v, ContentEncodingType.CHARSET);
		}
		for (String v : new String[] {"govway-unknown", "latin1", "windows-1252", "charset=", "gzip;q=1", "\"\"", "charset=pippo", "UTF-8 x"}) {
			check(v, ContentEncodingType.INVALID);
		}
		if(ContentEncodingDecoder.isSupported("deflate, gzip") || !ContentEncodingDecoder.isSupported("GZIP") || ContentEncodingDecoder.isSupported("br")) {
			throw new IllegalStateException("isSupported non coerente con la classificazione");
		}
		if(ContentEncodingDecoder.toHeaderValue(null)!=null || ContentEncodingDecoder.toHeaderValue(Arrays.asList((String)null))!=null) {
			throw new IllegalStateException("toHeaderValue: atteso null");
		}
	}

	public static void testCharset() {
		String [] ok = {UTF_8, "utf8", "UTF_8", " Utf-8 ", "iso88591", "ISO_8859_1", "us-ascii", "UTF16", "utf-16le", "UTF_16BE"};
		for (String v : ok) {
			if(Charset.toEnumConstantIgnoreCaseAndSeparators(v)==null) {
				throw new IllegalStateException("Set di caratteri '"+v+"' non riconosciuto");
			}
		}
		String [] ko = {null, "", "latin1", "utf-32", "pippo"};
		for (String v : ko) {
			if(Charset.toEnumConstantIgnoreCaseAndSeparators(v)!=null) {
				throw new IllegalStateException("Set di caratteri '"+v+"' riconosciuto inaspettatamente");
			}
		}
		/* il metodo esistente resta case sensitive */
		if(Charset.toEnumConstant(UTF_8_LOWER)!=null || Charset.toEnumConstant(UTF_8)==null) {
			throw new IllegalStateException("toEnumConstant modificato");
		}
	}

	public static void testInitEncodings() throws UtilsException {
		try {
			/* gzip tolto dalle codifiche gestite: resta nota ma non gestita */
			ContentEncodingDecoder.initEncodings(ContentEncodingDecoder.DEFAULT_KNOWN_ENCODINGS, Arrays.asList(DEFLATE, "X-GZIP"));
			check(GZIP, ContentEncodingType.UNSUPPORTED);
			check(HttpConstants.CONTENT_ENCODING_VALUE_X_GZIP, ContentEncodingType.SUPPORTED);
			if(!"deflate, x-gzip".equals(ContentEncodingDecoder.getSupportedDecompressList())) {
				throw new IllegalStateException("Elenco codifiche gestite inatteso: "+ContentEncodingDecoder.getSupportedDecompressList());
			}

			/* gzip tolto anche dalle codifiche note: valore non valido */
			ContentEncodingDecoder.initEncodings(Arrays.asList(DEFLATE, HttpConstants.CONTENT_ENCODING_VALUE_BROTLI, HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY, " ZSTD "), Arrays.asList(DEFLATE));
			check(GZIP, ContentEncodingType.INVALID);
			check(HttpConstants.CONTENT_ENCODING_VALUE_ZSTD, ContentEncodingType.UNSUPPORTED);
			check(HttpConstants.CONTENT_ENCODING_VALUE_IDENTITY, ContentEncodingType.NONE);
			check(UTF_8_LOWER, ContentEncodingType.CHARSET);

			/* nessuna codifica gestita */
			ContentEncodingDecoder.initEncodings(ContentEncodingDecoder.DEFAULT_KNOWN_ENCODINGS, null);
			check(GZIP, ContentEncodingType.UNSUPPORTED);

			/* configurazioni non valide */
			checkInitError(ContentEncodingDecoder.DEFAULT_KNOWN_ENCODINGS, Arrays.asList(HttpConstants.CONTENT_ENCODING_VALUE_BROTLI));
			checkInitError(Arrays.asList(DEFLATE), Arrays.asList(GZIP));
			checkInitError(Arrays.asList(" ", "identity"), null);
			checkInitError(null, null);
		}
		finally {
			resetDefault();
		}
		check(GZIP, ContentEncodingType.SUPPORTED);
	}

	private static void checkInitError(List<String> known, List<String> supported) {
		try {
			ContentEncodingDecoder.initEncodings(known, supported);
		}catch(UtilsException e) {
			System.out.println("\tErrore atteso: "+e.getMessage());
			return;
		}
		throw new IllegalStateException("Attesa configurazione non valida (known: "+known+", supported: "+supported+")");
	}

	private static void resetDefault() throws UtilsException {
		ContentEncodingDecoder.initEncodings(ContentEncodingDecoder.DEFAULT_KNOWN_ENCODINGS, ContentEncodingDecoder.DECOMPRESS_IMPLEMENTED_ENCODINGS);
	}
}
