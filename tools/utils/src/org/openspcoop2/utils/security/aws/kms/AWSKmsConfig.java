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

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.certificate.ArchiveLoader;
import org.openspcoop2.utils.certificate.CertificateInfo;
import org.openspcoop2.utils.resources.FileSystemUtilities;
import org.openspcoop2.utils.security.aws.AWSCredentialsConfig;
import org.openspcoop2.utils.security.aws.AWSRetryPolicy;

/**
 * Configurazione di un'istanza del provider AWS KMS: regione ed endpoint, credenziali, comunicazione e chiavi del
 * keystore (alias, chiave KMS, certificato).
 * <p>
 * Si indica in 'hsm.properties' come file ({@code hsm.<id>.provider.configFile}) o come testo
 * ({@code hsm.<id>.provider.config}, che inizia con {@code --} e separa le righe con {@code \n}, come SunPKCS11).
 * Esempio:
 * </p>
 * <pre>
 * name=pdnd
 * aws.region=eu-west-1
 * aws.credentials.source=instanceProfile
 * key.pdnd-client.keyId=alias/govway-pdnd-sign
 * key.pdnd-client.certificate=/etc/govway/kms/pdnd-client.pem
 * </pre>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSKmsConfig {

	/** Momento in cui le chiavi vengono lette da KMS. */
	public enum KeysLoad { LAZY, EAGER }

	/** Chiave del keystore. */
	public record KeyEntry(String alias, String keyId, List<X509Certificate> chain, boolean verifyCertificate) {}

	private static final String INLINE_PREFIX = "--";
	private static final String PROPERTY_MSG = AWSKmsCostanti.PROVIDER_NAME + ": property '";

	private String name;
	private List<AWSKmsClient.Endpoint> endpoints;
	private AWSKmsClient.Options options;
	private AWSCredentialsConfig credentials;
	private KeysLoad keysLoad = KeysLoad.LAZY;
	private final Map<String, KeyEntry> keys = new LinkedHashMap<>();

	private AWSKmsConfig() {}

	/** Configurazione da file o, se l'argomento inizia con '--', dal testo che segue. */
	public static AWSKmsConfig parse(String arg) throws UtilsException {
		if (arg == null || arg.isBlank()) {
			throw new UtilsException(AWSKmsCostanti.PROVIDER_NAME + ": configuration undefined");
		}
		if (arg.startsWith(INLINE_PREFIX)) {
			return read(load(new StringReader(arg.substring(INLINE_PREFIX.length()).replace("\\n", "\n"))), null);
		}
		File f = new File(arg.trim());
		if (!f.isFile() || !f.canRead()) {
			throw new UtilsException(AWSKmsCostanti.PROVIDER_NAME + ": configuration file '" + f.getAbsolutePath() + "' not readable");
		}
		try {
			return read(load(new StringReader(FileSystemUtilities.readFile(f, StandardCharsets.UTF_8))), f.getAbsoluteFile().getParentFile());
		} catch (FileNotFoundException e) {
			throw new UtilsException(AWSKmsCostanti.PROVIDER_NAME + ": configuration file '" + f.getAbsolutePath() + "' not found", e);
		}
	}

	private static Properties load(Reader reader) throws UtilsException {
		try (Reader r = reader) {
			Properties p = new Properties();
			p.load(r);
			return p;
		} catch (IOException | IllegalArgumentException e) {
			throw new UtilsException(AWSKmsCostanti.PROVIDER_NAME + ": invalid configuration: " + e.getMessage(), e);
		}
	}

	/**
	 * Configurazione dalle proprietà; i percorsi relativi dei certificati sono risolti rispetto a {@code baseDir}
	 * (null: directory corrente).
	 */
	public static AWSKmsConfig read(Properties p, File baseDir) throws UtilsException {
		AWSKmsConfig c = new AWSKmsConfig();
		c.name = trim(p.getProperty(AWSKmsCostanti.PROPERTY_NAME));
		c.endpoints = readEndpoints(p);
		c.options = readOptions(p);
		c.credentials = AWSCredentialsConfig.read(p, AWSKmsCostanti.PROPERTY_CREDENTIALS_PREFIX);
		c.keysLoad = readKeysLoad(p);
		readKeys(c, p, baseDir);
		if (c.keys.isEmpty()) {
			throw new UtilsException(AWSKmsCostanti.PROVIDER_NAME + ": no key defined ('" + AWSKmsCostanti.PROPERTY_KEY_PREFIX + "<alias>"
					+ AWSKmsCostanti.PROPERTY_KEY_SUFFIX_KEY_ID + "')");
		}
		return c;
	}

	/** Timeout e nuovo tentativo ('aws.kms.connectTimeout', 'aws.kms.readTimeout', 'aws.kms.retry*'). */
	public static AWSKmsClient.Options readOptions(Properties p) throws UtilsException {
		return new AWSKmsClient.Options(
				getInt(p, AWSKmsCostanti.PROPERTY_CONNECT_TIMEOUT, AWSKmsCostanti.DEFAULT_CONNECT_TIMEOUT_MS),
				getInt(p, AWSKmsCostanti.PROPERTY_READ_TIMEOUT, AWSKmsCostanti.DEFAULT_READ_TIMEOUT_MS),
				getBoolean(p, AWSKmsCostanti.PROPERTY_RETRY, true),
				getInt(p, AWSKmsCostanti.PROPERTY_RETRY_WAIT_MS, AWSRetryPolicy.DEFAULT_WAIT_MS),
				getInt(p, AWSKmsCostanti.PROPERTY_RETRY_THROTTLING_WAIT_MS, AWSRetryPolicy.DEFAULT_THROTTLING_WAIT_MS));
	}

	/** Regioni in ordine di failover ('aws.region', 'aws.kms.endpoint', 'aws.kms.endpoint.&lt;regione&gt;'). */
	public static List<AWSKmsClient.Endpoint> readEndpoints(Properties p) throws UtilsException {
		String v = trim(p.getProperty(AWSKmsCostanti.PROPERTY_REGION));
		if (v == null) {
			throw new UtilsException(PROPERTY_MSG + AWSKmsCostanti.PROPERTY_REGION + "' undefined");
		}
		List<AWSKmsClient.Endpoint> l = new ArrayList<>();
		Set<String> regions = new LinkedHashSet<>();
		for (String r : v.split(AWSKmsCostanti.PROPERTY_REGION_LIST_SEPARATOR, -1)) {
			String region = r.trim();
			if (region.isEmpty() || !regions.add(region)) {
				throw new UtilsException(PROPERTY_MSG + AWSKmsCostanti.PROPERTY_REGION + "': empty or duplicated region in '" + v + "'");
			}
			String endpoint = trim(p.getProperty(AWSKmsCostanti.PROPERTY_ENDPOINT + "." + region));
			if (endpoint == null && l.isEmpty()) {
				endpoint = trim(p.getProperty(AWSKmsCostanti.PROPERTY_ENDPOINT));
			}
			l.add(AWSKmsClient.Endpoint.of(region, endpoint));
		}
		return List.copyOf(l);
	}

	private static KeysLoad readKeysLoad(Properties p) throws UtilsException {
		String v = trim(p.getProperty(AWSKmsCostanti.PROPERTY_KEYS_LOAD));
		if (v == null || AWSKmsCostanti.KEYS_LOAD_LAZY.equalsIgnoreCase(v)) {
			return KeysLoad.LAZY;
		}
		if (AWSKmsCostanti.KEYS_LOAD_EAGER.equalsIgnoreCase(v)) {
			return KeysLoad.EAGER;
		}
		throw new UtilsException(PROPERTY_MSG + AWSKmsCostanti.PROPERTY_KEYS_LOAD + "': '" + AWSKmsCostanti.KEYS_LOAD_LAZY + "' or '"
				+ AWSKmsCostanti.KEYS_LOAD_EAGER + "' expected");
	}

	private static void readKeys(AWSKmsConfig c, Properties p, File baseDir) throws UtilsException {
		for (String n : new TreeSet<>(p.stringPropertyNames())) {
			if (!n.startsWith(AWSKmsCostanti.PROPERTY_KEY_PREFIX) || !n.endsWith(AWSKmsCostanti.PROPERTY_KEY_SUFFIX_KEY_ID)) {
				continue;
			}
			String alias = n.substring(AWSKmsCostanti.PROPERTY_KEY_PREFIX.length(), n.length() - AWSKmsCostanti.PROPERTY_KEY_SUFFIX_KEY_ID.length());
			String keyId = trim(p.getProperty(n));
			if (alias.isEmpty() || keyId == null) {
				throw new UtilsException(AWSKmsCostanti.PROVIDER_NAME + ": invalid key definition '" + n + "'");
			}
			String base = AWSKmsCostanti.PROPERTY_KEY_PREFIX + alias;
			String certificate = trim(p.getProperty(base + AWSKmsCostanti.PROPERTY_KEY_SUFFIX_CERTIFICATE));
			List<X509Certificate> chain = certificate == null ? List.of() : readChain(alias, resolve(baseDir, certificate));
			boolean verify = getBoolean(p, base + AWSKmsCostanti.PROPERTY_KEY_SUFFIX_VERIFY_CERTIFICATE, true);
			c.keys.put(alias, new KeyEntry(alias, keyId, chain, verify));
		}
	}

	private static File resolve(File baseDir, String path) {
		File f = new File(path);
		return f.isAbsolute() || baseDir == null ? f : new File(baseDir, path);
	}

	/** Certificati X.509 (PEM o DER) del file, a partire da quello della chiave. */
	static List<X509Certificate> readChain(String alias, File f) throws UtilsException {
		try {
			org.openspcoop2.utils.certificate.Certificate c = ArchiveLoader.loadChain(FileSystemUtilities.readBytesFromFile(f));
			List<X509Certificate> chain = new ArrayList<>();
			chain.add(c.getCertificate().getCertificate());
			for (CertificateInfo ci : c.getChain()) {
				chain.add(ci.getCertificate());
			}
			return Collections.unmodifiableList(chain);
		} catch (UtilsException | FileNotFoundException e) {
			throw new UtilsException(AWSKmsCostanti.PROVIDER_NAME + ": key '" + alias + "': certificate file '" + f.getAbsolutePath() + "': " + e.getMessage(), e);
		}
	}

	private static String trim(String v) {
		return v == null || v.isBlank() ? null : v.trim();
	}

	private static int getInt(Properties p, String name, int defaultValue) throws UtilsException {
		String v = trim(p.getProperty(name));
		if (v == null) {
			return defaultValue;
		}
		try {
			int i = Integer.parseInt(v);
			if (i < 0) {
				throw new NumberFormatException("negative value");
			}
			return i;
		} catch (NumberFormatException e) {
			throw new UtilsException(PROPERTY_MSG + name + "': non-negative integer expected", e);
		}
	}

	private static boolean getBoolean(Properties p, String name, boolean defaultValue) throws UtilsException {
		String v = trim(p.getProperty(name));
		if (v == null) {
			return defaultValue;
		}
		if ("true".equalsIgnoreCase(v) || "false".equalsIgnoreCase(v)) {
			return Boolean.parseBoolean(v);
		}
		throw new UtilsException(PROPERTY_MSG + name + "': true or false expected");
	}

	public String getName() {
		return this.name;
	}
	/** Prima regione (anche per STS e per le credenziali). */
	public String getRegion() {
		return this.endpoints.get(0).region();
	}
	/** Regioni in ordine di failover, con gli endpoint. */
	public List<AWSKmsClient.Endpoint> getEndpoints() {
		return this.endpoints;
	}
	public AWSKmsClient.Options getOptions() {
		return this.options;
	}
	public AWSCredentialsConfig getCredentials() {
		return this.credentials;
	}
	public KeysLoad getKeysLoad() {
		return this.keysLoad;
	}
	public Map<String, KeyEntry> getKeys() {
		return Collections.unmodifiableMap(this.keys);
	}

}
