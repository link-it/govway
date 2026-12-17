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

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.io.HexBinaryUtilities;
import org.openspcoop2.utils.security.aws.AWSAssumeRoleCredentialsProvider;
import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSCredentialsConfig;
import org.openspcoop2.utils.security.aws.AWSSecretMasker;
import org.openspcoop2.utils.security.aws.AWSSignatureV4;
import org.openspcoop2.utils.security.aws.AWSSignatureV4Trace;
import org.openspcoop2.utils.security.aws.AWSStaticCredentialsProvider;
import org.openspcoop2.utils.security.aws.IAWSCredentialsProvider;

/**
 * Test di {@link AWSSignatureV4}.
 * <p>
 * Valori attesi da due fonti indipendenti dal codice di GovWay:
 * </p>
 * <ul>
 *   <li>test vector ufficiale della documentazione AWS (IAM ListUsers, 2015-08-30);</li>
 *   <li>{@link AWSSignatureV4Vectors}, generata con botocore (vedi {@code vectors/README.md}).</li>
 * </ul>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSSignatureV4Test {

	private static final String REGION = "eu-west-1";
	private static final String SERVICE_KMS = "kms";
	private static final String POST = "POST";

	/* Test vector ufficiale AWS: https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv-create-signed-request.html */
	private static final String DOC_AK = "AKIDEXAMPLE";
	private static final String DOC_SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
	private static final String DOC_DATE = "20150830T123600Z";
	private static final String DOC_SIGNING_KEY_HEX = "c4afb1cc5771d871763a393e44b703571b55cc28424d1a5e86da6ed3c154a4b9";
	private static final String DOC_SIGNATURE = "5d672d79c15b13162d9279b0855cfba6789a8edb4c82c400e06b5924a6f2b5d7";

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("AWSSignatureV4Test",
				"firma AWS Signature V4 (test vector AWS e vettori generati con botocore)");
		r.run("testSigningKeyDerivation", "derivazione della chiave di firma (test vector AWS)", AWSSignatureV4Test::testSigningKeyDerivation);
		r.run("testOfficialIamListUsers", "firma completa della richiesta IAM ListUsers (test vector AWS)", AWSSignatureV4Test::testOfficialIamListUsers);
		r.run("testBotocoreVectors", AWSSignatureV4Vectors.VECTORS.length + " vettori botocore: canonical request, string to sign e Authorization",
				AWSSignatureV4Test::testBotocoreVectors);
		r.run("testAssumeRoleFormBody", "corpo della richiesta AssumeRole identico a quello firmato da botocore", AWSSignatureV4Test::testAssumeRoleFormBody);
		r.run("testStreamMatchesByteArray", "corpo da stream e da array producono la stessa firma", AWSSignatureV4Test::testStreamMatchesByteArray);
		r.run("testTraceMasksSessionToken", "la traccia non contiene la secret key e mostra il session token mascherato",
				AWSSignatureV4Test::testTraceMasksSessionToken);
		r.run("testCredentialsReadAtSignTime", "credenziali chieste al provider a ogni firma: un rinnovo è usato subito",
				AWSSignatureV4Test::testCredentialsReadAtSignTime);
		r.run("testReservedHeadersIgnored", "header gestiti dal firmatario, se passati dal chiamante, non alterano la firma",
				AWSSignatureV4Test::testReservedHeadersIgnored);
		r.run("testContentSha256Header", "X-Amz-Content-Sha256 aggiunto di default, disattivabile, mai firmato", AWSSignatureV4Test::testContentSha256Header);
		r.end();
	}

	/** Derivazione della chiave di firma (test vector AWS). */
	public static void testSigningKeyDerivation() throws Exception {
		byte[] key = AWSSignatureV4.deriveSigningKey(DOC_SK, "20150830", "us-east-1", "iam");
		assertEquals("signing key", DOC_SIGNING_KEY_HEX, HexBinaryUtilities.encodeAsString(key));
	}

	/** Firma completa della richiesta IAM ListUsers (test vector AWS). */
	public static void testOfficialIamListUsers() throws Exception {
		AWSSignatureV4 signer = new AWSSignatureV4(DOC_AK, DOC_SK, "us-east-1", "iam");
		Map<String, String> h = new LinkedHashMap<>();
		h.put("Content-Type", "application/x-www-form-urlencoded; charset=utf-8");
		Map<String, String> out = signer.sign("GET", URI.create("https://iam.amazonaws.com/?Action=ListUsers&Version=2010-05-08"),
				h, (byte[]) null, AWSSignatureV4.parseAmzDate(DOC_DATE), null);
		assertEquals("Authorization",
				"AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20150830/us-east-1/iam/aws4_request, " +
				"SignedHeaders=content-type;host;x-amz-date, Signature=" + DOC_SIGNATURE,
				out.get(AWSSignatureV4.HEADER_AUTHORIZATION));
		assertEquals("X-Amz-Date", DOC_DATE, out.get(AWSSignatureV4.HEADER_X_AMZ_DATE));
	}

	/**
	 * Ogni vettore di {@link AWSSignatureV4Vectors}: canonical request, string to sign e Authorization devono
	 * coincidere con quelli di botocore.
	 */
	public static void testBotocoreVectors() throws Exception {
		Instant date = AWSSignatureV4.parseAmzDate(AWSSignatureV4Vectors.SIGNING_DATE);
		for (AWSSignatureV4Vectors.Vector v : AWSSignatureV4Vectors.VECTORS) {
			AWSCredentials c = v.temporary
					? new AWSCredentials(AWSSignatureV4Vectors.AK_TEMP, AWSSignatureV4Vectors.SK, AWSSignatureV4Vectors.ST, null, null)
					: new AWSCredentials(AWSSignatureV4Vectors.AK, AWSSignatureV4Vectors.SK);
			AWSSignatureV4 signer = new AWSSignatureV4(c, v.region, v.service);
			Map<String, String> h = new LinkedHashMap<>();
			for (String[] kv : v.headers) {
				h.put(kv[0], kv[1]);
			}
			AWSSignatureV4Trace trace = new AWSSignatureV4Trace();
			Map<String, String> out = signer.sign(v.method, URI.create(v.url), h, v.body.getBytes(StandardCharsets.UTF_8), date, trace);

			String expectedCanonical = v.expectedCanonicalRequest;
			if (v.temporary) {
				// nella traccia il session token è mascherato
				expectedCanonical = expectedCanonical.replace(AWSSignatureV4Vectors.ST, AWSSecretMasker.mask(AWSSignatureV4Vectors.ST));
			}
			assertEquals(v.name + " canonical request", expectedCanonical, trace.getCanonicalRequest());
			assertEquals(v.name + " string to sign", v.expectedStringToSign, trace.getStringToSign());
			assertEquals(v.name + " Authorization", v.expectedAuthorization, out.get(AWSSignatureV4.HEADER_AUTHORIZATION));
			if (v.temporary) {
				assertEquals(v.name + " X-Amz-Security-Token", AWSSignatureV4Vectors.ST, out.get(AWSSignatureV4.HEADER_X_AMZ_SECURITY_TOKEN));
			} else {
				assertTrue(v.name + " X-Amz-Security-Token assente", !out.containsKey(AWSSignatureV4.HEADER_X_AMZ_SECURITY_TOKEN));
			}
		}
	}

	/** Il corpo della richiesta AssumeRole di GovWay coincide con quello del vettore STS firmato da botocore. */
	public static void testAssumeRoleFormBody() throws Exception {
		AWSSignatureV4Vectors.Vector sts = null;
		for (AWSSignatureV4Vectors.Vector v : AWSSignatureV4Vectors.VECTORS) {
			if ("stsAssumeRole".equals(v.name)) {
				sts = v;
			}
		}
		assertTrue("vettore stsAssumeRole presente", sts != null);
		AWSCredentialsConfig c = new AWSCredentialsConfig();
		c.setAssumeRoleArn("arn:aws:iam::123456789012:role/govway-test-role");
		c.setAssumeRoleSessionName("govway");
		c.setAssumeRoleDurationSeconds(3600);
		c.setAssumeRoleExternalId("ext-id+1");
		AWSAssumeRoleCredentialsProvider p = new AWSAssumeRoleCredentialsProvider(
				new AWSStaticCredentialsProvider(new AWSCredentials(AWSSignatureV4Vectors.AK, AWSSignatureV4Vectors.SK)),
				c, REGION, null, null);
		assertEquals("AssumeRole form body", sts.body, p.buildFormBody());
	}

	/** Corpo da stream e da array producono la stessa firma (anche oltre il buffer di lettura). */
	public static void testStreamMatchesByteArray() throws Exception {
		AWSSignatureV4 signer = new AWSSignatureV4(DOC_AK, DOC_SK, REGION, SERVICE_KMS);
		byte[] body = new byte[100000];
		for (int i = 0; i < body.length; i++) {
			body[i] = (byte) (i % 251);
		}
		URI uri = URI.create("https://kms.eu-west-1.amazonaws.com/");
		Instant d = AWSSignatureV4.parseAmzDate(AWSSignatureV4Vectors.SIGNING_DATE);
		Map<String, String> a = signer.sign(POST, uri, null, body, d, null);
		Map<String, String> b = signer.sign(POST, uri, null, new ByteArrayInputStream(body), d, null);
		assertEquals("Authorization stream/array", a.get(AWSSignatureV4.HEADER_AUTHORIZATION), b.get(AWSSignatureV4.HEADER_AUTHORIZATION));
		assertEquals("payload hash", AWSSignatureV4.sha256Hex(body), a.get(AWSSignatureV4.HEADER_X_AMZ_CONTENT_SHA256));
	}

	/** La traccia non contiene mai la secret key, e il session token solo mascherato. */
	public static void testTraceMasksSessionToken() throws Exception {
		AWSSignatureV4 signer = new AWSSignatureV4(AWSSignatureV4Vectors.AK_TEMP, AWSSignatureV4Vectors.SK, REGION, SERVICE_KMS, AWSSignatureV4Vectors.ST);
		AWSSignatureV4Trace trace = new AWSSignatureV4Trace();
		signer.sign(POST, URI.create("https://kms.eu-west-1.amazonaws.com/"), null, "{}".getBytes(StandardCharsets.UTF_8), Instant.ofEpochMilli(DateManager.getTimeMillis()), trace);
		String t = trace.toString();
		assertTrue("secret key assente dalla traccia", !t.contains(AWSSignatureV4Vectors.SK));
		assertTrue("session token in chiaro assente dalla traccia", !t.contains(AWSSignatureV4Vectors.ST));
		assertEquals("session token mascherato", AWSSecretMasker.mask(AWSSignatureV4Vectors.ST), trace.getSessionTokenMasked());
		assertTrue("canonical request con token mascherato", trace.getCanonicalRequest().contains("x-amz-security-token:" + trace.getSessionTokenMasked()));
	}

	/** Le credenziali sono chieste al provider a ogni firma: un rinnovo è usato subito. */
	public static void testCredentialsReadAtSignTime() throws Exception {
		AtomicInteger calls = new AtomicInteger();
		IAWSCredentialsProvider rotating = new IAWSCredentialsProvider() {
			@Override
			public AWSCredentials getCredentials() {
				int n = calls.incrementAndGet();
				return new AWSCredentials("ASIAROTATING000" + n, DOC_SK, "token-" + n, null, "test");
			}
			@Override
			public String getDescription() {
				return "rotating";
			}
		};
		AWSSignatureV4 signer = new AWSSignatureV4(rotating, REGION, SERVICE_KMS);
		URI uri = URI.create("https://kms.eu-west-1.amazonaws.com/");
		Map<String, String> a = signer.sign(POST, uri, null, new byte[0]);
		Map<String, String> b = signer.sign(POST, uri, null, new byte[0]);
		assertTrue("prima firma con credenziali 1", a.get(AWSSignatureV4.HEADER_AUTHORIZATION).contains("ASIAROTATING0001/"));
		assertTrue("seconda firma con credenziali 2", b.get(AWSSignatureV4.HEADER_AUTHORIZATION).contains("ASIAROTATING0002/"));
		assertEquals("token della seconda firma", "token-2", b.get(AWSSignatureV4.HEADER_X_AMZ_SECURITY_TOKEN));
	}

	/** Header gestiti dal firmatario, se passati dal chiamante, non alterano la firma. */
	public static void testReservedHeadersIgnored() throws Exception {
		AWSSignatureV4 signer = new AWSSignatureV4(DOC_AK, DOC_SK, REGION, SERVICE_KMS);
		URI uri = URI.create("https://kms.eu-west-1.amazonaws.com/");
		Instant d = AWSSignatureV4.parseAmzDate(AWSSignatureV4Vectors.SIGNING_DATE);
		Map<String, String> h = new LinkedHashMap<>();
		h.put("Content-Type", "application/x-amz-json-1.1");
		Map<String, String> clean = signer.sign(POST, uri, h, new byte[0], d, null);
		h.put("Authorization", "Bearer x");
		h.put("X-Amz-Date", "20000101T000000Z");
		h.put("Host", "attacker.example");
		h.put("X-Amz-Security-Token", "forged");
		Map<String, String> dirty = signer.sign(POST, uri, h, new byte[0], d, null);
		assertEquals("Authorization invariata", clean.get(AWSSignatureV4.HEADER_AUTHORIZATION), dirty.get(AWSSignatureV4.HEADER_AUTHORIZATION));
	}

	/** X-Amz-Content-Sha256 aggiunto di default e disattivabile; mai firmato. */
	public static void testContentSha256Header() throws Exception {
		AWSSignatureV4 signer = new AWSSignatureV4(DOC_AK, DOC_SK, REGION, SERVICE_KMS);
		URI uri = URI.create("https://kms.eu-west-1.amazonaws.com/");
		Map<String, String> on = signer.sign(POST, uri, null, new byte[0]);
		assertEquals("hash corpo vuoto", AWSSignatureV4.EMPTY_PAYLOAD_SHA256, on.get(AWSSignatureV4.HEADER_X_AMZ_CONTENT_SHA256));
		assertTrue("x-amz-content-sha256 non firmato", !on.get(AWSSignatureV4.HEADER_AUTHORIZATION).contains("x-amz-content-sha256"));
		signer.setAddContentSha256Header(false);
		Map<String, String> off = signer.sign(POST, uri, null, new byte[0]);
		assertTrue("header disattivato", !off.containsKey(AWSSignatureV4.HEADER_X_AMZ_CONTENT_SHA256));
	}


	public static void assertEquals(String label, Object expected, Object actual) throws UtilsException {
		if (expected == null ? actual != null : !expected.equals(actual)) {
			throw new UtilsException("[" + label + "] atteso:\n" + expected + "\nottenuto:\n" + actual);
		}
	}

	public static void assertTrue(String label, boolean condition) throws UtilsException {
		if (!condition) {
			throw new UtilsException("[" + label + "] condizione non verificata");
		}
	}

}
