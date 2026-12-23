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

package org.openspcoop2.message.exception;

/**
 * Eccezione sollevata quando la copia decompressa di un contenuto ricevuto compresso (Content-Encoding) non può essere
 * prodotta; il motivo è indicato da {@link Reason}.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class MessageContentDecompressionException extends MessageException {

	/**
	 * serialVersionUID
	 */
	private static final long serialVersionUID = 1L;

	public enum Reason {
		/** codifica nota ma non gestita dalla decompressione (es. br, zstd) */
		UNSUPPORTED_ENCODING,
		/** più codifiche (separate da virgola o su più righe dell'header) */
		MULTIPLE_ENCODINGS,
		/** valore dell'header che non è una codifica nota */
		INVALID_ENCODING,
		/** valore dell'header che indica un set di caratteri (da indicare nel parametro 'charset' del Content-Type) */
		CHARSET_ENCODING,
		/** byte non validi per l'encoding dichiarato */
		DECOMPRESSION_FAILED,
		/** dimensione decompressa superiore alla soglia */
		THRESHOLD_EXCEEDED
	}

	private final Reason reason;
	private final String contentEncoding;
	private final long maxBytes;

	public MessageContentDecompressionException(Reason reason, String contentEncoding, String msg) {
		this(reason, contentEncoding, -1, msg);
	}
	public MessageContentDecompressionException(Reason reason, String contentEncoding, long maxBytes, String msg) {
		super(msg);
		this.reason = reason;
		this.contentEncoding = contentEncoding;
		this.maxBytes = maxBytes;
	}
	public MessageContentDecompressionException(Reason reason, String contentEncoding, String msg, Throwable cause) {
		super(msg, cause);
		this.reason = reason;
		this.contentEncoding = contentEncoding;
		this.maxBytes = -1;
	}

	public Reason getReason() {
		return this.reason;
	}
	public String getContentEncoding() {
		return this.contentEncoding;
	}
	/** soglia superata (in byte) per il motivo {@link Reason#THRESHOLD_EXCEEDED}, -1 altrimenti */
	public long getMaxBytes() {
		return this.maxBytes;
	}
}
