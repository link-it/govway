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

/**
 * Dettaglio dei passaggi di una firma AWS Signature Version 4, valorizzato da
 * {@link AWSSignatureV4} quando il chiamante ne passa un'istanza. Serve a diagnosticare le firme rifiutate
 * da AWS ({@code SignatureDoesNotMatch}, {@code InvalidSignatureException}) confrontandole con quelle di
 * AWS CLI ({@code --debug}).
 * <p>
 * Non contiene mai la secret access key. Il session token compare solo mascherato, anche dentro la
 * canonical request (dove AWS lo firma in chiaro): la canonical request della traccia è quindi identica a
 * quella firmata solo per credenziali permanenti.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSSignatureV4Trace {

	private String accessKeyId;
	private String credentialsSource;
	private String sessionTokenMasked;
	private String amzDate;
	private String credentialScope;
	private String payloadHash;
	private String signedHeaders;
	private String canonicalRequest;
	private String stringToSign;
	private String signature;
	private String authorization;

	public String getAccessKeyId() {
		return this.accessKeyId;
	}
	public void setAccessKeyId(String accessKeyId) {
		this.accessKeyId = accessKeyId;
	}
	public String getCredentialsSource() {
		return this.credentialsSource;
	}
	public void setCredentialsSource(String credentialsSource) {
		this.credentialsSource = credentialsSource;
	}
	public String getSessionTokenMasked() {
		return this.sessionTokenMasked;
	}
	public void setSessionTokenMasked(String sessionTokenMasked) {
		this.sessionTokenMasked = sessionTokenMasked;
	}
	public String getAmzDate() {
		return this.amzDate;
	}
	public void setAmzDate(String amzDate) {
		this.amzDate = amzDate;
	}
	public String getCredentialScope() {
		return this.credentialScope;
	}
	public void setCredentialScope(String credentialScope) {
		this.credentialScope = credentialScope;
	}
	public String getPayloadHash() {
		return this.payloadHash;
	}
	public void setPayloadHash(String payloadHash) {
		this.payloadHash = payloadHash;
	}
	public String getSignedHeaders() {
		return this.signedHeaders;
	}
	public void setSignedHeaders(String signedHeaders) {
		this.signedHeaders = signedHeaders;
	}
	public String getCanonicalRequest() {
		return this.canonicalRequest;
	}
	public void setCanonicalRequest(String canonicalRequest) {
		this.canonicalRequest = canonicalRequest;
	}
	public String getStringToSign() {
		return this.stringToSign;
	}
	public void setStringToSign(String stringToSign) {
		this.stringToSign = stringToSign;
	}
	public String getSignature() {
		return this.signature;
	}
	public void setSignature(String signature) {
		this.signature = signature;
	}
	public String getAuthorization() {
		return this.authorization;
	}
	public void setAuthorization(String authorization) {
		this.authorization = authorization;
	}

	@Override
	public String toString() {
		StringBuilder sb = new StringBuilder();
		sb.append("accessKeyId: ").append(this.accessKeyId).append('\n');
		if (this.credentialsSource != null) {
			sb.append("credentialsSource: ").append(this.credentialsSource).append('\n');
		}
		if (this.sessionTokenMasked != null) {
			sb.append("sessionToken (masked): ").append(this.sessionTokenMasked).append('\n');
		}
		sb.append("amzDate: ").append(this.amzDate).append('\n');
		sb.append("credentialScope: ").append(this.credentialScope).append('\n');
		sb.append("payloadHash: ").append(this.payloadHash).append('\n');
		sb.append("signedHeaders: ").append(this.signedHeaders).append('\n');
		sb.append("--- canonical request ---\n").append(this.canonicalRequest).append('\n');
		sb.append("--- string to sign ---\n").append(this.stringToSign).append('\n');
		sb.append("--- signature ---\n").append(this.signature).append('\n');
		sb.append("--- authorization ---\n").append(this.authorization).append('\n');
		return sb.toString();
	}

}
