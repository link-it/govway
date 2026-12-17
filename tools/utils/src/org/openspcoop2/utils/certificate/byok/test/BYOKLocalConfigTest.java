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
package org.openspcoop2.utils.certificate.byok.test;

import java.util.Properties;

import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.KeystoreType;
import org.openspcoop2.utils.certificate.byok.BYOKConfig;
import org.openspcoop2.utils.certificate.byok.BYOKCostanti;
import org.openspcoop2.utils.certificate.byok.BYOKLocalConfig;
import org.openspcoop2.utils.security.aws.test.AWSTestRunner;
import org.slf4j.Logger;

/**
 * Validazione della configurazione dei KMS locali ('encryptionMode=local'): il motore 'openssl' supporta solo la
 * derivazione della chiave da password ('local.keystore.type=pass'); gli altri tipi di keystore vanno rifiutati alla
 * lettura della configurazione.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class BYOKLocalConfigTest {

	private static final String OPENSSL = "openssl";

	private static final Logger LOG = LoggerWrapperFactory.getLogger(BYOKLocalConfigTest.class);
	private static final String ID = "local-test";
	private static final String UNSUPPORTED = "Unsupported keystore";

	public static void main(String[] args) throws Exception {
		AWSTestRunner r = new AWSTestRunner("BYOKLocalConfigTest", "validazione dei KMS locali");
		r.run("testOpensslPassword", "openssl con derivazione della chiave da password: configurazione valida",
				BYOKLocalConfigTest::testOpensslPassword);
		r.run("testOpensslKeystoreRejected", "openssl con keystore JKS, PKCS12, JWK o JCEKS: configurazione rifiutata",
				BYOKLocalConfigTest::testOpensslKeystoreRejected);
		r.run("testOpensslKeyRejected", "openssl con chiave pubblica, coppia di chiavi o chiave simmetrica: configurazione rifiutata",
				BYOKLocalConfigTest::testOpensslKeyRejected);
		r.run("testJavaKeystore", "java con keystore JKS: configurazione valida (nessuna regressione)",
				BYOKLocalConfigTest::testJavaKeystore);
		r.end();
	}

	public static void testOpensslPassword() throws Exception {
		Properties p = base(OPENSSL, "pass");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_PW, "changeme");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_PW_TYPE, "openssl-pbkdf2-aes-256-cbc");
		BYOKLocalConfig c = new TestBYOKConfig(p).getLocalConfig();
		assertTrue("motore openssl", c.isOpenSSLEngine());
		assertTrue("tipo pass", KeystoreType.PASSWORD_KEY_DERIVATION.equals(c.getKeystoreType()));
	}

	public static void testOpensslKeystoreRejected() throws Exception {
		for (String type : new String[] { "jks", "pkcs12", "jwk", "jceks" }) {
			Properties p = keystore(base(OPENSSL, type));
			expectError("openssl con " + type, p, UNSUPPORTED);
		}
	}

	public static void testOpensslKeyRejected() throws Exception {
		for (String type : new String[] { "public", "keys", "symm" }) {
			Properties p = base(OPENSSL, type);
			p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_INLINE, "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA");
			p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_ALGORITHM, "RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
			expectError("openssl con " + type, p, UNSUPPORTED);
		}
	}

	public static void testJavaKeystore() throws Exception {
		Properties p = keystore(base("java", "jks"));
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_CONTENT_ALGORITHM, "AES/GCM/NoPadding");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_ALGORITHM, "RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_ENCODING, BYOKCostanti.PROPERTY_LOCAL_ENCODING_BASE64);
		BYOKLocalConfig c = new TestBYOKConfig(p).getLocalConfig();
		assertTrue("motore java", !c.isOpenSSLEngine());
		assertTrue("tipo jks", KeystoreType.JKS.equals(c.getKeystoreType()));
	}


	private static Properties base(String impl, String keystoreType) {
		Properties p = new Properties();
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_TYPE, ID);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LABEL, ID);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_MODE, "wrap");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_ENCRYPTION_MODE, "local");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_IMPL, impl);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEYSTORE_TYPE, keystoreType);
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_ENCODING, BYOKCostanti.PROPERTY_LOCAL_ENCODING_BASE64);
		return p;
	}

	private static Properties keystore(Properties p) {
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEYSTORE_PATH, "/etc/govway/keys/keystore.jks");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEYSTORE_PASSWORD, "changeme");
		p.setProperty(BYOKCostanti.PROPERTY_SUFFIX_LOCAL_KEY_ALIAS, "govway");
		return p;
	}

	private static void expectError(String label, Properties p, String expectedFragment) throws UtilsException {
		try {
			new TestBYOKConfig(p);
		} catch (UtilsException e) {
			if (e.getMessage() == null || !e.getMessage().contains(expectedFragment)) {
				throw new UtilsException("[" + label + "] messaggio inatteso: " + e.getMessage(), e);
			}
			return;
		}
		throw new UtilsException("[" + label + "] attesa eccezione contenente '" + expectedFragment + "'");
	}

	private static void assertTrue(String label, boolean condition) throws UtilsException {
		if (!condition) {
			throw new UtilsException("[" + label + "] condizione non verificata");
		}
	}

	/** Configurazione BYOK costruita direttamente dalle proprietà (il costruttore di BYOKConfig è protected). */
	private static class TestBYOKConfig extends BYOKConfig {
		private static final long serialVersionUID = 1L;
		TestBYOKConfig(Properties p) throws UtilsException {
			super(ID, p, LOG, BYOKCostanti.PROPERTY_PREFIX_KMS);
		}
	}

}
