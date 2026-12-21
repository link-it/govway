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

import java.time.Instant;

import org.openspcoop2.utils.security.aws.AWSCredentials;
import org.openspcoop2.utils.security.aws.AWSSecretMasker;

/**
 * Test di {@link AWSSecretMasker} e del {@code toString()} di {@link AWSCredentials}.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSSecretMaskerTest {

	private static final String NESSUN_SEGRETO = "nessun segreto";

	private static final String SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
	private static final String ST = "IQoJb3JpZ2luX2VjEXAMPLEsessionToken0123456789";

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("AWSSecretMaskerTest", "mascheramento dei segreti AWS nei log e nelle tracce");
		r.run("testMask", "valori null, vuoti, corti (***) e lunghi (primi e ultimi 3 caratteri)", AWSSecretMaskerTest::testMask);
		r.run("testMaskXml", "risposta XML di STS: SecretAccessKey e SessionToken mascherati, access key e scadenza invariate",
				AWSSecretMaskerTest::testMaskXml);
		r.run("testMaskJson", "risposta JSON di IMDS e dei container: SecretAccessKey e Token mascherati, access key invariata",
				AWSSecretMaskerTest::testMaskJson);
		r.run("testMaskText", "errori di firma AWS (canonical request in JSON, XML, query string, esadecimale S3): session token sostituito da un segnaposto evidente",
				AWSSecretMaskerTest::testMaskText);
		r.run("testCredentialsToString", "toString delle credenziali con access key e senza segreti", AWSSecretMaskerTest::testCredentialsToString);
		r.end();
	}

	public static void testMask() throws Exception {
		AWSSignatureV4Test.assertEquals("null", null, AWSSecretMasker.mask(null));
		AWSSignatureV4Test.assertEquals("vuoto", "", AWSSecretMasker.mask(""));
		AWSSignatureV4Test.assertEquals("corto", "***", AWSSecretMasker.mask("123456789012"));
		AWSSignatureV4Test.assertEquals("lungo", "wJa...KEY", AWSSecretMasker.mask(SK));
	}

	public static void testMaskXml() throws Exception {
		String xml = "<Credentials><AccessKeyId>ASIAEXAMPLE</AccessKeyId><SecretAccessKey>" + SK +
				"</SecretAccessKey><SessionToken>" + ST + "</SessionToken><Expiration>2026-12-07T12:00:00Z</Expiration></Credentials>";
		String m = AWSSecretMasker.maskXmlSecrets(xml);
		AWSSignatureV4Test.assertTrue("secret mascherato", !m.contains(SK) && m.contains("<SecretAccessKey>wJa...KEY</SecretAccessKey>"));
		AWSSignatureV4Test.assertTrue("token mascherato", !m.contains(ST) && m.contains("<SessionToken>IQo...789</SessionToken>"));
		AWSSignatureV4Test.assertTrue("access key e scadenza invariati", m.contains("<AccessKeyId>ASIAEXAMPLE</AccessKeyId>") && m.contains("2026-12-07T12:00:00Z"));
	}

	public static void testMaskJson() throws Exception {
		String json = "{\"Code\":\"Success\",\"AccessKeyId\":\"ASIAEXAMPLE\",\"SecretAccessKey\" : \"" + SK +
				"\",\"Token\":\"" + ST + "\",\"Expiration\":\"2026-12-07T12:00:00Z\"}";
		String m = AWSSecretMasker.maskJsonSecrets(json);
		AWSSignatureV4Test.assertTrue("secret mascherato", !m.contains(SK) && m.contains("\"wJa...KEY\""));
		AWSSignatureV4Test.assertTrue("token mascherato", !m.contains(ST) && m.contains("\"Token\":\"IQo...789\""));
		AWSSignatureV4Test.assertTrue("access key invariata", m.contains("\"AccessKeyId\":\"ASIAEXAMPLE\""));

		// valore lungo con escape: nessun StackOverflowError
		String lungo = tokenLungo();
		m = AWSSecretMasker.maskJsonSecrets("{\"SessionToken\":\"" + lungo + "\",\"AccessKeyId\":\"ASIAEXAMPLE\"}");
		AWSSignatureV4Test.assertTrue("token lungo mascherato", !m.contains(lungo) && m.contains("\"AccessKeyId\":\"ASIAEXAMPLE\""));
	}

	/** Token di 100.000 caratteri con barre con escape JSON. */
	private static String tokenLungo() {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < 100000; i++) {
			sb.append(i % 50 == 0 ? "\\/" : "A");
		}
		return sb.toString();
	}

	public static void testMaskText() throws Exception {
		AWSSignatureV4Test.assertEquals("null", null, AWSSecretMasker.maskTextSecrets((String) null));
		AWSSignatureV4Test.assertEquals("senza token", NESSUN_SEGRETO, AWSSecretMasker.maskTextSecrets(NESSUN_SEGRETO));

		// messaggio di InvalidSignatureException di KMS (JSON): la canonical request ha gli a capo con escape
		String tokenConBarra = "IQoJb3JpZ2lu/VO2zU8u6r4+TuNjG5Hb==";
		String kms = "{\"__type\":\"InvalidSignatureException\",\"message\":\"The request signature we calculated does not match ..." +
				"\\nx-amz-date:20261207T165244Z\\nx-amz-security-token:" + tokenConBarra.replace("/", "\\/") +
				"\\nx-amz-target:TrentService.DescribeKey\\n\\ncontent-type;host;x-amz-date;x-amz-security-token;x-amz-target\"}";
		String m = AWSSecretMasker.maskTextSecrets(kms);
		AWSSignatureV4Test.assertTrue("JSON: token rimosso anche con la barra con escape", !m.contains("IQoJ") && !m.contains("TuNjG5Hb"));
		AWSSignatureV4Test.assertTrue("JSON: segnaposto evidente",
				m.contains("x-amz-security-token:" + AWSSecretMasker.SESSION_TOKEN_MASKED + "\\nx-amz-target"));
		AWSSignatureV4Test.assertTrue("JSON: elenco degli header firmati invariato", m.contains("x-amz-security-token;x-amz-target"));

		// stesso messaggio già decodificato (a capo reali), come nei diagnostici
		m = AWSSecretMasker.maskTextSecrets("POST\n/\nx-amz-security-token:" + ST + "\nx-amz-target:T");
		AWSSignatureV4Test.assertEquals("testo", "POST\n/\nx-amz-security-token:" + AWSSecretMasker.SESSION_TOKEN_MASKED + "\nx-amz-target:T", m);

		// token lungo: nessun StackOverflowError
		m = AWSSecretMasker.maskTextSecrets("POST\n/\nx-amz-security-token:" + tokenLungo() + "\nx-amz-target:T");
		AWSSignatureV4Test.assertEquals("testo con token lungo", "POST\n/\nx-amz-security-token:" + AWSSecretMasker.SESSION_TOKEN_MASKED + "\nx-amz-target:T", m);

		// errore XML (STS, S3) con canonical request, parametro di query e canonical request in esadecimale
		String xml = "<Error><Code>SignatureDoesNotMatch</Code><CanonicalRequest>GET\n/b\nX-Amz-Security-Token=" + ST +
				"&amp;X-Amz-Date=20261207T165244Z\nx-amz-security-token:" + ST + "\n</CanonicalRequest>" +
				"<CanonicalRequestBytes>47 45 54 0a 2f 62</CanonicalRequestBytes><StringToSign>AWS4-HMAC-SHA256</StringToSign></Error>";
		m = AWSSecretMasker.maskTextSecrets(xml);
		AWSSignatureV4Test.assertTrue("XML: token rimosso", !m.contains(ST));
		AWSSignatureV4Test.assertTrue("XML: parametro di query", m.contains("X-Amz-Security-Token=" + AWSSecretMasker.SESSION_TOKEN_MASKED + "&amp;X-Amz-Date"));
		AWSSignatureV4Test.assertTrue("XML: canonical request in esadecimale",
				m.contains("<CanonicalRequestBytes>" + AWSSecretMasker.CANONICAL_REQUEST_BYTES_MASKED + "</CanonicalRequestBytes>"));
		AWSSignatureV4Test.assertTrue("XML: resto invariato", m.contains("<StringToSign>AWS4-HMAC-SHA256</StringToSign>"));

		// corpo binario: i byte non ASCII (UTF-8) restano invariati, senza segreti si ottiene lo stesso array
		byte[] utf8 = ("città x-amz-security-token:" + ST + " fine").getBytes(java.nio.charset.StandardCharsets.UTF_8);
		String mb = new String(AWSSecretMasker.maskTextSecrets(utf8), java.nio.charset.StandardCharsets.UTF_8);
		AWSSignatureV4Test.assertEquals("binario", "città x-amz-security-token:" + AWSSecretMasker.SESSION_TOKEN_MASKED + " fine", mb);
		byte[] pulito = NESSUN_SEGRETO.getBytes(java.nio.charset.StandardCharsets.UTF_8);
		AWSSignatureV4Test.assertTrue("binario senza segreti: stesso array", AWSSecretMasker.maskTextSecrets(pulito) == pulito);
	}

	public static void testCredentialsToString() throws Exception {
		String s = new AWSCredentials("ASIAEXAMPLE", SK, ST, Instant.EPOCH, "test").toString();
		AWSSignatureV4Test.assertTrue("toString senza segreti", !s.contains(SK) && !s.contains(ST));
		AWSSignatureV4Test.assertTrue("toString con access key", s.contains("ASIAEXAMPLE"));
	}

}
