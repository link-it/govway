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

/**
 * Vettori di riferimento AWS Signature V4 calcolati con botocore 1.44.4.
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

	private static final String CONTENT_TYPE = "Content-Type";
	private static final String REGION = "eu-west-1";
	private static final String SERVICE_KMS = "kms";
	private static final String POST = "POST";
	private static final String AMZ_JSON = "application/x-amz-json-1.1";
	private static final String X_AMZ_TARGET = "X-Amz-Target";

	private AWSSignatureV4Vectors() {
		// classe generata
	}

	public static final String SIGNING_DATE = "20261207T103000Z";
	public static final String AK = "AKIDEXAMPLE";
	public static final String AK_TEMP = "ASIATEMPEXAMPLE";
	public static final String SK = "wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY";
	public static final String ST = "IQoJb3JpZ2luX2VjEXAMPLE//////////wEaCWV1LXdlc3QtMSJHMEUCIQDexampleSessionToken+With/Special=Chars";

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
		new Vector("iamListUsers",
				"GET con query string, test vector ufficiale AWS (IAM ListUsers) ricalcolato con botocore",
				"us-east-1", "iam", "GET",
				"https://iam.amazonaws.com/?Action=ListUsers&Version=2010-05-08",
				new String[][] {{CONTENT_TYPE, "application/x-www-form-urlencoded; charset=utf-8"}},
				"",
				false,
				"GET\n/\nAction=ListUsers&Version=2010-05-08\ncontent-type:application/x-www-form-urlencoded; charset=utf-8\nhost:iam.amazonaws.com\nx-amz-date:20261207T103000Z\n\ncontent-type;host;x-amz-date\ne3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/us-east-1/iam/aws4_request\nedd3207dc226d5c4dd9cba116974cdf95bda15d05ccfe97268532373b8042578",
				"AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20261207/us-east-1/iam/aws4_request, SignedHeaders=content-type;host;x-amz-date, Signature=3860174e112109aaa00e007d9d81b0c82824d10f4a64e624dd6ab21899e35b88"),
		new Vector("kmsEncrypt",
				"KMS Encrypt (wrap BYOK) con encryption context, credenziali permanenti",
				REGION, SERVICE_KMS, POST,
				"https://kms.eu-west-1.amazonaws.com/",
				new String[][] {{CONTENT_TYPE, AMZ_JSON}, {X_AMZ_TARGET, "TrentService.Encrypt"}},
				"{\"KeyId\":\"alias/govway-test-byok\",\"Plaintext\":\"LS0tLS1CRUdJTiBQUklWQVRFIEtFWS0tLS0t\",\"EncryptionContext\":{\"ente\":\"test\",\"uso\":\"pdnd-interop\"}}",
				false,
				"POST\n/\n\ncontent-type:application/x-amz-json-1.1\nhost:kms.eu-west-1.amazonaws.com\nx-amz-date:20261207T103000Z\nx-amz-target:TrentService.Encrypt\n\ncontent-type;host;x-amz-date;x-amz-target\nf3d36ef760f3dee5b0ec27d1f2dcb7860d8aa095c4242673da97b7394d8d2d44",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/eu-west-1/kms/aws4_request\ncc15dca39d72f4cb48780324cbdbf0c2d269711508b62c7c391c16b9c7f3f52a",
				"AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20261207/eu-west-1/kms/aws4_request, SignedHeaders=content-type;host;x-amz-date;x-amz-target, Signature=e17c3c7f52a015314fa9139c661f9028c06204fd5dceb6e4ef9bbd97e57f0556"),
		new Vector("kmsDecryptTemporary",
				"KMS Decrypt (unwrap BYOK) con credenziali temporanee (instance profile)",
				REGION, SERVICE_KMS, POST,
				"https://kms.eu-west-1.amazonaws.com/",
				new String[][] {{CONTENT_TYPE, AMZ_JSON}, {X_AMZ_TARGET, "TrentService.Decrypt"}},
				"{\"CiphertextBlob\":\"AQICAHhEXAMPLE+ciphertext/blob==\",\"KeyId\":\"alias/govway-test-byok\",\"EncryptionContext\":{\"ente\":\"test\",\"uso\":\"pdnd-interop\"}}",
				true,
				"POST\n/\n\ncontent-type:application/x-amz-json-1.1\nhost:kms.eu-west-1.amazonaws.com\nx-amz-date:20261207T103000Z\nx-amz-security-token:IQoJb3JpZ2luX2VjEXAMPLE//////////wEaCWV1LXdlc3QtMSJHMEUCIQDexampleSessionToken+With/Special=Chars\nx-amz-target:TrentService.Decrypt\n\ncontent-type;host;x-amz-date;x-amz-security-token;x-amz-target\neb1c487eb4de7492649d6432a28ef68f18c944ce326f0b2a0fb42ec50c6569ff",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/eu-west-1/kms/aws4_request\n293056aece7581df2e52a22b229e7258c8b213bc1c1ae1e32b5e79b737d9fba7",
				"AWS4-HMAC-SHA256 Credential=ASIATEMPEXAMPLE/20261207/eu-west-1/kms/aws4_request, SignedHeaders=content-type;host;x-amz-date;x-amz-security-token;x-amz-target, Signature=193cd143380715edc96dd6925b05a0b54bbe42084db069b421784f58127cd51c"),
		new Vector("kmsGenerateDataKey",
				"KMS GenerateDataKey AES_256 (envelope oltre 4 KB)",
				REGION, SERVICE_KMS, POST,
				"https://kms.eu-west-1.amazonaws.com/",
				new String[][] {{CONTENT_TYPE, AMZ_JSON}, {X_AMZ_TARGET, "TrentService.GenerateDataKey"}},
				"{\"KeyId\":\"alias/govway-test-byok\",\"KeySpec\":\"AES_256\",\"EncryptionContext\":{\"ente\":\"test\",\"uso\":\"pdnd-interop\"}}",
				true,
				"POST\n/\n\ncontent-type:application/x-amz-json-1.1\nhost:kms.eu-west-1.amazonaws.com\nx-amz-date:20261207T103000Z\nx-amz-security-token:IQoJb3JpZ2luX2VjEXAMPLE//////////wEaCWV1LXdlc3QtMSJHMEUCIQDexampleSessionToken+With/Special=Chars\nx-amz-target:TrentService.GenerateDataKey\n\ncontent-type;host;x-amz-date;x-amz-security-token;x-amz-target\n9be8e48bb1ffe8399ba841f882651e08f7af888055010dcacf37e03fec7b6bca",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/eu-west-1/kms/aws4_request\nf43392aeba6652b1118aa0ee4dd6ea5964ff224b74057157c2cf83e9f350edd7",
				"AWS4-HMAC-SHA256 Credential=ASIATEMPEXAMPLE/20261207/eu-west-1/kms/aws4_request, SignedHeaders=content-type;host;x-amz-date;x-amz-security-token;x-amz-target, Signature=88712ebc78239cebf5fe532264be8eda69df5e7f441e4c031c3f9ae89743612b"),
		new Vector("kmsSignDigest",
				"KMS Sign con MessageType DIGEST (opzione A)",
				REGION, SERVICE_KMS, POST,
				"https://kms.eu-west-1.amazonaws.com/",
				new String[][] {{CONTENT_TYPE, AMZ_JSON}, {X_AMZ_TARGET, "TrentService.Sign"}},
				"{\"KeyId\":\"alias/govway-test-sign-rsa\",\"Message\":\"n4bQgYhMfWWaL+qgxVrQFaO/TxsrC4Is0V1sFbDwCgg=\",\"MessageType\":\"DIGEST\",\"SigningAlgorithm\":\"RSASSA_PKCS1_V1_5_SHA_256\"}",
				true,
				"POST\n/\n\ncontent-type:application/x-amz-json-1.1\nhost:kms.eu-west-1.amazonaws.com\nx-amz-date:20261207T103000Z\nx-amz-security-token:IQoJb3JpZ2luX2VjEXAMPLE//////////wEaCWV1LXdlc3QtMSJHMEUCIQDexampleSessionToken+With/Special=Chars\nx-amz-target:TrentService.Sign\n\ncontent-type;host;x-amz-date;x-amz-security-token;x-amz-target\n0737b1ea9de784db3195122c3ca445c221fcb742a1d724aec97b0b4df5982f0d",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/eu-west-1/kms/aws4_request\n20f176400dbc2a8a3913bef7fb86340a917337f77534d6aea9e807367b33d2a8",
				"AWS4-HMAC-SHA256 Credential=ASIATEMPEXAMPLE/20261207/eu-west-1/kms/aws4_request, SignedHeaders=content-type;host;x-amz-date;x-amz-security-token;x-amz-target, Signature=966428f06b59cfdeedba2943adcadd19b474141588e64eced78acf9ebececd66"),
		new Vector("kmsGetPublicKeyVpce",
				"KMS GetPublicKey verso il nome DNS di un VPC endpoint",
				REGION, SERVICE_KMS, POST,
				"https://vpce-0123456789abcdef0-abcdefgh.kms.eu-west-1.vpce.amazonaws.com/",
				new String[][] {{CONTENT_TYPE, AMZ_JSON}, {X_AMZ_TARGET, "TrentService.GetPublicKey"}},
				"{\"KeyId\":\"alias/govway-test-sign-ec\"}",
				true,
				"POST\n/\n\ncontent-type:application/x-amz-json-1.1\nhost:vpce-0123456789abcdef0-abcdefgh.kms.eu-west-1.vpce.amazonaws.com\nx-amz-date:20261207T103000Z\nx-amz-security-token:IQoJb3JpZ2luX2VjEXAMPLE//////////wEaCWV1LXdlc3QtMSJHMEUCIQDexampleSessionToken+With/Special=Chars\nx-amz-target:TrentService.GetPublicKey\n\ncontent-type;host;x-amz-date;x-amz-security-token;x-amz-target\n088b52239b6019c032e5e62ae7223aac520a83034dcec03a2fb999a679ab9095",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/eu-west-1/kms/aws4_request\n680fac75c1d42a09df6737ffdd53dd65c1a874a07c52d1450b346f7c026fcae5",
				"AWS4-HMAC-SHA256 Credential=ASIATEMPEXAMPLE/20261207/eu-west-1/kms/aws4_request, SignedHeaders=content-type;host;x-amz-date;x-amz-security-token;x-amz-target, Signature=62456a9281911244120a057a26acd3ac6235bbd3c95f2fe6138f21732ae54604"),
		new Vector("stsAssumeRole",
				"STS AssumeRole (POST form), corpo identico a AWSAssumeRoleCredentialsProvider.buildFormBody()",
				REGION, "sts", POST,
				"https://sts.eu-west-1.amazonaws.com/",
				new String[][] {{CONTENT_TYPE, "application/x-www-form-urlencoded; charset=utf-8"}},
				"Action=AssumeRole&Version=2011-06-15&RoleArn=arn%3Aaws%3Aiam%3A%3A123456789012%3Arole%2Fgovway-test-role&RoleSessionName=govway&DurationSeconds=3600&ExternalId=ext-id%2B1",
				true,
				"POST\n/\n\ncontent-type:application/x-www-form-urlencoded; charset=utf-8\nhost:sts.eu-west-1.amazonaws.com\nx-amz-date:20261207T103000Z\nx-amz-security-token:IQoJb3JpZ2luX2VjEXAMPLE//////////wEaCWV1LXdlc3QtMSJHMEUCIQDexampleSessionToken+With/Special=Chars\n\ncontent-type;host;x-amz-date;x-amz-security-token\ndbda90ef02b3e82b6748d7c0f3e34e56d4e6f1381804d84a16ead43173ac3d97",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/eu-west-1/sts/aws4_request\nd8ce8021aaebd880d23cf758f403d5d0e2627aefcddade3a39c09f340de3939d",
				"AWS4-HMAC-SHA256 Credential=ASIATEMPEXAMPLE/20261207/eu-west-1/sts/aws4_request, SignedHeaders=content-type;host;x-amz-date;x-amz-security-token, Signature=48be49d5865015588fe9895175f1a775268a577801f6ad7f3ac419e6a8658bdc"),
		new Vector("pathDoubleEncoded",
				"Path con ':' codificato (es. modelId Bedrock): nella canonical request va codificato due volte",
				REGION, "bedrock", POST,
				"https://bedrock-runtime.eu-west-1.amazonaws.com/model/anthropic.claude-3-5-haiku-20241022-v1%3A0/converse",
				new String[][] {{CONTENT_TYPE, "application/json"}},
				"{\"messages\":[{\"role\":\"user\",\"content\":[{\"text\":\"ciao\"}]}]}",
				false,
				"POST\n/model/anthropic.claude-3-5-haiku-20241022-v1%253A0/converse\n\ncontent-type:application/json\nhost:bedrock-runtime.eu-west-1.amazonaws.com\nx-amz-date:20261207T103000Z\n\ncontent-type;host;x-amz-date\n8335d172cff2993bbac1ea8c0ec6ecf3e41c4ab49ac71d88f9240449acf05a94",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/eu-west-1/bedrock/aws4_request\n7b252722553b2a24af87e2006194c412b089683238a1e01f09144f9136d54676",
				"AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20261207/eu-west-1/bedrock/aws4_request, SignedHeaders=content-type;host;x-amz-date, Signature=c573c0a6f4b288435a5bc8590e854e6811145e2a07e1e963e89e8ac07790ddd6"),
		new Vector("queryNormalized",
				"Query non ordinata, parametri ripetuti, spazio e caratteri riservati",
				REGION, "execute-api", "GET",
				"https://example.execute-api.eu-west-1.amazonaws.com/stage/res?b=2&a=x%20y&a=1&c=%2F%3D",
				new String[][] {},
				"",
				false,
				"GET\n/stage/res\na=1&a=x%20y&b=2&c=%2F%3D\nhost:example.execute-api.eu-west-1.amazonaws.com\nx-amz-date:20261207T103000Z\n\nhost;x-amz-date\ne3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
				"AWS4-HMAC-SHA256\n20261207T103000Z\n20261207/eu-west-1/execute-api/aws4_request\n84ba71e320c6914661f46df4058baa7f94d0bd1c0aebc6e55e823460d3bfb9a7",
				"AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/20261207/eu-west-1/execute-api/aws4_request, SignedHeaders=host;x-amz-date, Signature=596b00c6d819a41e9a42cde43f1e756b1d7236e80989f03e62c03d824fac8e5a")
	};

}
