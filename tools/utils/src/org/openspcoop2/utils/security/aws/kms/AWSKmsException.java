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
package org.openspcoop2.utils.security.aws.kms;

import org.openspcoop2.utils.UtilsException;

/**
 * Errore restituito da AWS KMS (o di comunicazione con KMS): stato HTTP, tipo d'errore AWS (es.
 * {@code AccessDeniedException}) e identificativo della richiesta, da cercare in CloudTrail.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSKmsException extends UtilsException {

	private static final long serialVersionUID = 1L;

	private final int status;
	private final String errorType;
	private final String requestId;

	public AWSKmsException(String message, int status, String errorType, String requestId) {
		super(message);
		this.status = status;
		this.errorType = errorType;
		this.requestId = requestId;
	}

	public AWSKmsException(String message, Throwable cause) {
		super(message, cause);
		this.status = 0;
		this.errorType = null;
		this.requestId = null;
	}

	/** Stato HTTP (0: errore di comunicazione). */
	public int getStatus() {
		return this.status;
	}
	public String getErrorType() {
		return this.errorType;
	}
	public String getRequestId() {
		return this.requestId;
	}

}
