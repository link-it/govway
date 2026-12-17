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
package org.openspcoop2.utils.security.aws.test;


import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.security.aws.AWSRetryPolicy;
import org.openspcoop2.utils.security.aws.AWSRetryPolicy.Reason;

/**
 * Test di {@link AWSRetryPolicy}: quali errori dei servizi AWS provocano un nuovo tentativo.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSRetryPolicyTest {

	private static final String INVALID_SIGNATURE = "InvalidSignatureException";

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("AWSRetryPolicyTest", "errori dei servizi AWS da ripetere con un nuovo tentativo");
		r.run("testRetryReason", "limitazione del traffico, errori interni e firma non riconosciuta ripetuti; errori della richiesta e firma scaduta no",
				AWSRetryPolicyTest::testRetryReason);
		r.run("testNetworkAndWait", "errori di comunicazione tra le cause dell'eccezione; attesa casuale entro la base indicata",
				AWSRetryPolicyTest::testNetworkAndWait);
		r.end();
	}

	public static void testRetryReason() throws Exception {
		AWSSignatureV4Test.assertEquals("JSON KMS throttling", Reason.THROTTLING, reason(400, json("ThrottlingException", "Rate exceeded")));
		AWSSignatureV4Test.assertEquals("tipo qualificato", Reason.THROTTLING, reason(400, json("com.amazonaws.kms#ThrottlingException", "x")));
		AWSSignatureV4Test.assertEquals("HTTP 429", Reason.THROTTLING, reason(429, ""));
		AWSSignatureV4Test.assertEquals("XML STS throttling", Reason.THROTTLING, reason(400, xml("Throttling", "Rate exceeded")));
		AWSSignatureV4Test.assertEquals("KMSInternalException", Reason.TRANSIENT, reason(500, json("KMSInternalException", "x")));
		AWSSignatureV4Test.assertEquals("HTTP 503 senza corpo", Reason.TRANSIENT, reason(503, ""));
		AWSSignatureV4Test.assertEquals("DependencyTimeoutException", Reason.TRANSIENT, reason(503, json("DependencyTimeoutException", "x")));
		AWSSignatureV4Test.assertEquals("firma non riconosciuta", Reason.SIGNATURE,
				reason(400, json(INVALID_SIGNATURE, "The request signature we calculated does not match the signature you provided.")));
		AWSSignatureV4Test.assertEquals("XML SignatureDoesNotMatch", Reason.SIGNATURE, reason(403, xml("SignatureDoesNotMatch", "does not match")));
		AWSSignatureV4Test.assertEquals("firma scaduta", null,
				reason(400, json(INVALID_SIGNATURE, "Signature expired: 20261209T073716Z is now earlier than 20261209T075216Z")));
		AWSSignatureV4Test.assertEquals("firma futura", null, reason(400, json(INVALID_SIGNATURE, "Signature not yet current: x")));
		AWSSignatureV4Test.assertEquals("AccessDenied", null, reason(400, json("AccessDeniedException", "not authorized")));
		AWSSignatureV4Test.assertEquals("XML AccessDenied", null, reason(403, xml("AccessDenied", "not authorized")));
		AWSSignatureV4Test.assertEquals("chiave disabilitata", null, reason(400, json("DisabledException", "disabled")));
		AWSSignatureV4Test.assertEquals("context errato", null, reason(400, json("InvalidCiphertextException", "")));
		AWSSignatureV4Test.assertEquals("404", null, reason(404, "not found"));
		AWSSignatureV4Test.assertEquals("200", null, reason(200, json("ThrottlingException", "x")));
	}

	public static void testNetworkAndWait() throws Exception {
		AWSSignatureV4Test.assertEquals("IOException tra le cause", Reason.NETWORK,
				AWSRetryPolicy.getRetryReason(new UtilsException("invoke failed", new SocketTimeoutException("Read timed out"))));
		AWSSignatureV4Test.assertEquals("IOException diretta", Reason.NETWORK, AWSRetryPolicy.getRetryReason(new IOException("reset")));
		AWSSignatureV4Test.assertEquals("altra eccezione", null, AWSRetryPolicy.getRetryReason(new UtilsException("config")));
		for (int i = 0; i < 200; i++) {
			long w = AWSRetryPolicy.getWaitMillis(Reason.TRANSIENT, 100, 500);
			AWSSignatureV4Test.assertTrue("attesa entro 100 ms: " + w, w >= 0 && w <= 100);
			long t = AWSRetryPolicy.getWaitMillis(Reason.THROTTLING, 100, 500);
			AWSSignatureV4Test.assertTrue("attesa entro 500 ms: " + t, t >= 0 && t <= 500);
		}
		AWSSignatureV4Test.assertEquals("base zero", 0L, AWSRetryPolicy.getWaitMillis(Reason.SIGNATURE, 0, 0));
	}

	private static Reason reason(int status, String body) {
		return AWSRetryPolicy.getRetryReason(status, body.getBytes(StandardCharsets.UTF_8));
	}

	private static String json(String type, String message) {
		return "{\"__type\":\"" + type + "\",\"message\":\"" + message + "\"}";
	}

	private static String xml(String code, String message) {
		return "<ErrorResponse><Error><Type>Sender</Type><Code>" + code + "</Code><Message>" + message + "</Message></Error></ErrorResponse>";
	}

}
