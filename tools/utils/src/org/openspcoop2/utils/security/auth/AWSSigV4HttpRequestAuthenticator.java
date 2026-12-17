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
package org.openspcoop2.utils.security.auth;

import java.io.ByteArrayInputStream;
import java.util.Map;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.security.aws.AWSSignatureV4;

/**
 * Firma AWS Signature Version 4: credenziali e istante di firma sono letti a ogni richiesta.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSSigV4HttpRequestAuthenticator implements IHttpRequestAuthenticator {

	private final AWSSignatureV4 signer;

	public AWSSigV4HttpRequestAuthenticator(AWSSignatureV4 signer) throws UtilsException {
		if (signer == null) {
			throw new UtilsException("AWS signer undefined");
		}
		this.signer = signer;
	}

	public AWSSignatureV4 getSigner() {
		return this.signer;
	}

	@Override
	public Map<String, String> buildHeaders(HttpAuthenticationRequest request) throws UtilsException {
		if (request == null) {
			throw new UtilsException("Request undefined");
		}
		return this.signer.sign(request.method(), request.uri(), request.headers(),
				request.body() == null ? new ByteArrayInputStream(new byte[0]) : request.body());
	}

	/** La firma comprende lo SHA-256 del corpo. */
	@Override
	public boolean requiresBody() {
		return true;
	}

	@Override
	public String getDescription() {
		return HttpAuthenticationType.AWS_SIGV4.getValue() + " (region " + this.signer.getRegion() + ", service " + this.signer.getService() +
				", credentials " + this.signer.getCredentialsProvider().getDescription() + ")";
	}

}
