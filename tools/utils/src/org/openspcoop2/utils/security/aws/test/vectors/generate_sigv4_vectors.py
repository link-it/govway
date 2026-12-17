#!/usr/bin/env python3
#
# GovWay - A customizable API Gateway
# https://govway.org
#
# Copyright (c) 2005-2026 Link.it srl (https://link.it).
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License version 3, as published by
# the Free Software Foundation.
#
# This program is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
# GNU General Public License for more details.
#
# You should have received a copy of the GNU General Public License
# along with this program.  If not, see <http://www.gnu.org/licenses/>.
#
"""
Genera i vettori di riferimento AWS Signature V4 usati da AWSSignatureV4Test.

Le firme sono calcolate da botocore (la libreria con cui firma AWS CLI) con credenziali
fittizie e data fissa: nessuna chiamata di rete, nessuna credenziale reale.
L'output è la classe Java AWSSignatureV4Vectors (vedi README.md nella stessa directory).

Uso:
    python3 -I generate_sigv4_vectors.py ../AWSSignatureV4Vectors.java
"""

import datetime
import sys

import botocore
import botocore.auth
from botocore.awsrequest import AWSRequest
from botocore.credentials import Credentials

# Data di firma fissa: tutte le firme sono riproducibili.
SIGNING_DATE = datetime.datetime(2026, 12, 7, 10, 30, 0)

# Credenziali d'esempio della documentazione AWS: non sono credenziali reali.
AK = "AKIDEXAMPLE"
AK_TEMP = "ASIATEMPEXAMPLE"
SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY"
ST = ("IQoJb3JpZ2luX2VjEXAMPLE//////////wEaCWV1LXdlc3QtMSJHMEUCIQDexampleSessionToken"
      "+With/Special=Chars")

EU = "eu-west-1"
KMS_SERVICE = "kms"
POST = "POST"
GET = "GET"
KMS = "https://kms.eu-west-1.amazonaws.com/"
KMS_VPCE = "https://vpce-0123456789abcdef0-abcdefgh.kms.eu-west-1.vpce.amazonaws.com/"
KMS_CT = "application/x-amz-json-1.1"
FORM_CT = "application/x-www-form-urlencoded; charset=utf-8"
CONTENT_TYPE = "Content-Type"
X_AMZ_TARGET = "X-Amz-Target"
CONTEXT = '"EncryptionContext":{"ente":"test","uso":"pdnd-interop"}'


class Case:
    """Una richiesta da firmare.

    name/description: identificativo e descrizione; region/service: ambito della firma;
    method/url: richiesta; headers: header firmati oltre a host, x-amz-date e x-amz-security-token;
    body: corpo esatto, byte per byte; temporary: True per firmare con session token.
    """

    def __init__(self, name, description, region, service, method, url, headers, body, temporary):
        self.name = name
        self.description = description
        self.region = region
        self.service = service
        self.method = method
        self.url = url
        self.headers = headers
        self.body = body
        self.temporary = temporary


def kms(name, description, target, body, temporary=True, url=KMS):
    """Richiesta KMS (API JSON TrentService)."""
    return Case(name, description, EU, KMS_SERVICE, POST, url,
                [(CONTENT_TYPE, KMS_CT), (X_AMZ_TARGET, "TrentService." + target)], body, temporary)


# Per aggiungere un caso: aggiungere una voce qui e rigenerare (vedi README.md). Tutti i casi sono
# verificati da AWSSignatureV4Test.testBotocoreVectors.
CASES = [
    Case("iamListUsers",
         "GET con query string, test vector ufficiale AWS (IAM ListUsers) ricalcolato con botocore",
         "us-east-1", "iam", GET, "https://iam.amazonaws.com/?Action=ListUsers&Version=2010-05-08",
         [(CONTENT_TYPE, FORM_CT)], "", False),
    kms("kmsEncrypt", "KMS Encrypt (wrap BYOK) con encryption context, credenziali permanenti", "Encrypt",
        '{"KeyId":"alias/govway-test-byok","Plaintext":"LS0tLS1CRUdJTiBQUklWQVRFIEtFWS0tLS0t",' + CONTEXT + '}',
        temporary=False),
    kms("kmsDecryptTemporary", "KMS Decrypt (unwrap BYOK) con credenziali temporanee (instance profile)", "Decrypt",
        '{"CiphertextBlob":"AQICAHhEXAMPLE+ciphertext/blob==","KeyId":"alias/govway-test-byok",' + CONTEXT + '}'),
    kms("kmsGenerateDataKey", "KMS GenerateDataKey AES_256 (envelope oltre 4 KB)", "GenerateDataKey",
        '{"KeyId":"alias/govway-test-byok","KeySpec":"AES_256",' + CONTEXT + '}'),
    kms("kmsSignDigest", "KMS Sign con MessageType DIGEST (opzione A)", "Sign",
        '{"KeyId":"alias/govway-test-sign-rsa","Message":"n4bQgYhMfWWaL+qgxVrQFaO/TxsrC4Is0V1sFbDwCgg=",'
        '"MessageType":"DIGEST","SigningAlgorithm":"RSASSA_PKCS1_V1_5_SHA_256"}'),
    kms("kmsGetPublicKeyVpce", "KMS GetPublicKey verso il nome DNS di un VPC endpoint", "GetPublicKey",
        '{"KeyId":"alias/govway-test-sign-ec"}', url=KMS_VPCE),
    Case("stsAssumeRole",
         "STS AssumeRole (POST form), corpo identico a AWSAssumeRoleCredentialsProvider.buildFormBody()",
         EU, "sts", POST, "https://sts.eu-west-1.amazonaws.com/", [(CONTENT_TYPE, FORM_CT)],
         "Action=AssumeRole&Version=2011-06-15"
         "&RoleArn=arn%3Aaws%3Aiam%3A%3A123456789012%3Arole%2Fgovway-test-role"
         "&RoleSessionName=govway&DurationSeconds=3600&ExternalId=ext-id%2B1", True),
    Case("pathDoubleEncoded",
         "Path con ':' codificato (es. modelId Bedrock): nella canonical request va codificato due volte",
         EU, "bedrock", POST,
         "https://bedrock-runtime.eu-west-1.amazonaws.com/model/anthropic.claude-3-5-haiku-20241022-v1%3A0/converse",
         [(CONTENT_TYPE, "application/json")], '{"messages":[{"role":"user","content":[{"text":"ciao"}]}]}', False),
    Case("queryNormalized", "Query non ordinata, parametri ripetuti, spazio e caratteri riservati",
         EU, "execute-api", GET,
         "https://example.execute-api.eu-west-1.amazonaws.com/stage/res?b=2&a=x%20y&a=1&c=%2F%3D",
         [], "", False),
]


class RecordingSigV4Auth(botocore.auth.SigV4Auth):
    """SigV4Auth che registra canonical request e string to sign calcolate durante add_auth
    (ricalcolarle dopo includerebbe l'header Authorization appena aggiunto)."""
    canonical = None
    string_to_sign_value = None

    def canonical_request(self, request):
        self.canonical = super().canonical_request(request)
        return self.canonical

    def string_to_sign(self, request, canonical_request):
        self.string_to_sign_value = super().string_to_sign(request, canonical_request)
        return self.string_to_sign_value


class FixedDate:
    """Sostituisce botocore.auth.get_current_datetime per fissare la data di firma."""
    @staticmethod
    def now():
        return SIGNING_DATE


def sign(case):
    creds = Credentials(AK_TEMP if case.temporary else AK, SK, ST if case.temporary else None)
    request = AWSRequest(method=case.method, url=case.url, data=case.body.encode("utf-8"))
    for name, value in case.headers:
        request.headers[name] = value
    auth = RecordingSigV4Auth(creds, case.service, case.region)
    botocore.auth.get_current_datetime = FixedDate.now
    auth.add_auth(request)
    return {
        "canonical": auth.canonical,
        "stringToSign": auth.string_to_sign_value,
        "authorization": request.headers["Authorization"],
        "amzDate": request.headers["X-Amz-Date"],
    }


def jstr(s):
    out = ['"']
    for ch in s:
        if ch == '\\':
            out.append('\\\\')
        elif ch == '"':
            out.append('\\"')
        elif ch == '\n':
            out.append('\\n')
        elif ord(ch) < 0x20 or ord(ch) > 0x7e:
            out.append('\\u%04x' % ord(ch))
        else:
            out.append(ch)
    out.append('"')
    return "".join(out)


HEADER = """/*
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

/**
 * Vettori di riferimento AWS Signature V4 calcolati con botocore %(botocore)s.
 * <p>
 * CLASSE GENERATA: non modificarla a mano. Per rigenerarla o aggiungere casi vedi
 * {@code vectors/README.md} e lo script {@code vectors/generate_sigv4_vectors.py}.
 * Le credenziali sono quelle fittizie della documentazione AWS.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSSignatureV4Vectors {

	private AWSSignatureV4Vectors() {
		// classe generata
	}

	public static final String SIGNING_DATE = %(date)s;
	public static final String AK = %(ak)s;
	public static final String AK_TEMP = %(ak_temp)s;
	public static final String SK = %(sk)s;
	public static final String ST = %(st)s;

	public static final class Vector {
		public final String name;
		public final String description;
		public final String region;
		public final String service;
		public final String method;
		public final String url;
		public final String[][] headers;
		public final String body;
		public final boolean temporary;
		public final String expectedCanonicalRequest;
		public final String expectedStringToSign;
		public final String expectedAuthorization;
		Vector(String name, String description, String region, String service, String method, String url, String[][] headers,
				String body, boolean temporary, String expectedCanonicalRequest, String expectedStringToSign, String expectedAuthorization) {
			this.name = name;
			this.description = description;
			this.region = region;
			this.service = service;
			this.method = method;
			this.url = url;
			this.headers = headers;
			this.body = body;
			this.temporary = temporary;
			this.expectedCanonicalRequest = expectedCanonicalRequest;
			this.expectedStringToSign = expectedStringToSign;
			this.expectedAuthorization = expectedAuthorization;
		}
	}

	public static final Vector[] VECTORS = new Vector[] {
"""


def main():
    if len(sys.argv) != 2:
        sys.stderr.write("Uso: python3 -I generate_sigv4_vectors.py <AWSSignatureV4Vectors.java>\n")
        sys.exit(2)
    parts = []
    date = None
    for case in CASES:
        r = sign(case)
        date = r["amzDate"]
        headers = ", ".join("{%s, %s}" % (jstr(n), jstr(v)) for n, v in case.headers)
        parts.append(
            "\t\tnew Vector(%s,\n\t\t\t\t%s,\n\t\t\t\t%s, %s, %s,\n\t\t\t\t%s,\n\t\t\t\tnew String[][] {%s},\n"
            "\t\t\t\t%s,\n\t\t\t\t%s,\n\t\t\t\t%s,\n\t\t\t\t%s,\n\t\t\t\t%s)" % (
                jstr(case.name), jstr(case.description), jstr(case.region), jstr(case.service),
                jstr(case.method), jstr(case.url), headers, jstr(case.body),
                "true" if case.temporary else "false",
                jstr(r["canonical"]), jstr(r["stringToSign"]), jstr(r["authorization"])))
    java = HEADER % {"botocore": botocore.__version__, "date": jstr(date), "ak": jstr(AK), "ak_temp": jstr(AK_TEMP),
                     "sk": jstr(SK), "st": jstr(ST)}
    java += ",\n".join(parts) + "\n\t};\n\n}\n"
    with open(sys.argv[1], "w", encoding="utf-8") as f:
        f.write(java)
    print("Generati %d vettori (botocore %s, data %s) in %s" % (len(CASES), botocore.__version__, date, sys.argv[1]))


if __name__ == "__main__":
    main()
