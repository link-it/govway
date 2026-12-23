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
package org.openspcoop2.pdd.core.connettori;

import org.openspcoop2.utils.transport.http.ContentEncodingDecoder;

/**
 * Diagnostici e motivi relativi ai valori dell'header 'Content-Encoding' non gestibili dalla decompressione automatica:
 * codifiche note ma non gestite, codifiche multiple, valori non validi e set di caratteri indicati al posto di una codifica.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class ContentEncodingUtilities {

	private ContentEncodingUtilities() {}

	public static final String MOTIVO_CODIFICHE_MULTIPLE = "codifiche multiple non supportate";
	public static final String MOTIVO_VALORE_NON_VALIDO = "valore dell'header non valido";
	public static final String MOTIVO_CHARSET = MOTIVO_VALORE_NON_VALIDO+", il set di caratteri va indicato con il parametro 'charset' del Content-Type";

	public static final String DIAGNOSTICO_UNSUPPORTED = "contentEncoding.unsupported";
	public static final String DIAGNOSTICO_MULTIPLE = "contentEncoding.multiple";
	public static final String DIAGNOSTICO_INVALID = "contentEncoding.invalid";
	public static final String DIAGNOSTICO_CHARSET = "contentEncoding.charset";

	/**
	 * Diagnostico da emettere quando, con la decompressione automatica abilitata, il Content-Encoding ricevuto non è gestibile.
	 *
	 * @param contentEncoding valore dell'header (righe multiple unite da virgola)
	 * @return nome del diagnostico personalizzato
	 */
	public static String getDiagnosticoNonGestibile(String contentEncoding) {
		return switch (ContentEncodingDecoder.classify(contentEncoding)) {
		case MULTIPLE -> DIAGNOSTICO_MULTIPLE;
		case INVALID -> DIAGNOSTICO_INVALID;
		case CHARSET -> DIAGNOSTICO_CHARSET;
		default -> DIAGNOSTICO_UNSUPPORTED;
		};
	}

}
