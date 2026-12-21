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

package org.openspcoop2.utils.security.test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.apache.cxf.rs.security.jose.jwa.AlgorithmUtils;
import org.apache.cxf.rs.security.jose.jwa.ContentAlgorithm;
import org.apache.cxf.rs.security.jose.jwa.KeyAlgorithm;
import org.apache.cxf.rs.security.jose.jwa.SignatureAlgorithm;
import org.apache.cxf.rs.security.jose.jwe.JweCompactConsumer;
import org.apache.cxf.rs.security.jose.jwe.JweHeaders;
import org.apache.cxf.rs.security.jose.jwk.JsonWebKey;
import org.apache.cxf.rs.security.jose.jwk.JwkUtils;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.openspcoop2.utils.BouncyCastleUtilities;
import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.openspcoop2.utils.random.RandomUtilities;
import org.openspcoop2.utils.security.JOSESerialization;
import org.openspcoop2.utils.security.JWEOptions;
import org.openspcoop2.utils.security.JWSOptions;
import org.openspcoop2.utils.security.JWTOptions;
import org.openspcoop2.utils.security.JsonDecrypt;
import org.openspcoop2.utils.security.JsonEncrypt;
import org.openspcoop2.utils.security.JsonSignature;
import org.openspcoop2.utils.security.JsonVerifySignature;

import com.nimbusds.jose.CompressionAlgorithm;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEDecrypter;
import com.nimbusds.jose.JWEEncrypter;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.JWEObject;
import com.nimbusds.jose.JWEObjectJSON;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.JWSObjectJSON;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.AESDecrypter;
import com.nimbusds.jose.crypto.AESEncrypter;
import com.nimbusds.jose.crypto.DirectDecrypter;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jose.crypto.ECDHDecrypter;
import com.nimbusds.jose.crypto.ECDHEncrypter;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jose.crypto.RSADecrypter;
import com.nimbusds.jose.crypto.RSAEncrypter;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;

/**
 * JoseInteroperabilitaNimbusTest
 *
 * Verifica che i JWE e i JWS prodotti da GovWay (JsonEncrypt, JsonSignature) siano letti da una implementazione JOSE
 * indipendente, Nimbus JOSE+JWT, e che GovWay (JsonDecrypt, JsonVerifySignature) legga quelli prodotti da Nimbus.
 *
 * Vengono esercitate tutte le combinazioni di algoritmo di chiave e algoritmo di contenuto (JWE) e tutti gli algoritmi
 * di firma (JWS), in serializzazione COMPACT e JSON, con ECDH-ES sulle curve P-256, P-384 e P-521, sia con il provider
 * BouncyCastle nella posizione utilizzata a runtime sia alla posizione 2.
 * Per 'ECDH-ES' con accordo di chiave diretto sono esercitati anche tutti i costruttori (keystore, JWK, Properties),
 * con e senza compressione.
 *
 * In serializzazione JSON Nimbus (JWEObjectJSON) presenta due limiti, verificati a ogni esecuzione:
 * - in decifratura considera solo l'header protetto, mentre GovWay inserisce 'alg' nell'header condiviso non protetto
 *   (posizione ammessa da RFC 7516, 7.2.1): i JWE JSON di GovWay vengono quindi verificati rileggendoli con GovWay;
 * - con gli algoritmi che aggiungono parametri all'header del destinatario (A*GCMKW: 'iv' e 'tag'; ECDH-ES: 'epk')
 *   produce JWE JSON che non riesce a rileggere: in quei casi la verifica Nimbus->GovWay non viene eseguita, e
 *   torna automaticamente attiva quando Nimbus rilegge il proprio JWE.
 * I JWE COMPACT e i JWS, in entrambe le serializzazioni, sono verificati in entrambi i versi.
 *
 * Gli algoritmi PBES2 non sono esercitati: le API di GovWay non prevedono una sorgente della password.
 * Chiavi e certificati vengono generati ad ogni esecuzione.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class JoseInteroperabilitaNimbusTest {

	private static final String PAYLOAD = "{\"verifica\":\"interoperabilita JOSE\"}";
	private static final String PS = "123456";
	/** 64 caratteri: Nimbus richiede per HS512 un segreto di almeno 512 bit */
	private static final String SECRET_HMAC = "segreto-di-prova-govway-per-hmac-lungo-sessantaquattro-caratteri";
	private static final String ALIAS_RSA = "rsa";
	private static final String PREFISSO_ALIAS_EC = "ec-";
	private static final String PREFISSO_ALIAS_AES = "aes-";
	private static final String PREFISSO_ALIAS_CEK = "cek-";
	private static final String[] CURVE = {"P-256", "P-384", "P-521"};
	private static final String[] CURVE_JCA = {"secp256r1", "secp384r1", "secp521r1"};
	private static final String GOVWAY_NIMBUS = "GovWay->Nimbus";
	private static final String NIMBUS_GOVWAY = "Nimbus->GovWay";
	private static final String GOVWAY_GOVWAY = "GovWay->GovWay";
	private static final String ZIP_DEFLATE = "DEF";

	private static java.security.KeyStore keystoreAsimmetrico;
	private static java.security.KeyStore keystoreSimmetrico;

	public static void main(String[] args) throws Exception {

		testJwe();

		testJws();

		testEcdhEsDiretto();

		System.out.println("Testsuite terminata");

	}


	// ===== Posizione del provider BouncyCastle =====

	@FunctionalInterface
	private interface Verifica {
		void esegui(Esiti esiti) throws Exception;
	}

	private static void eseguiNellePosizioni(String titolo, Verifica verifica) throws UtilsException {
		System.out.println("========================= "+titolo+" ==============================");
		List<String> errori = new ArrayList<>();
		// stato iniziale di BouncyCastle, ripristinato alla fine: altri test (es. ProviderTest) presuppongono che non sia registrato
		int posizioneIniziale = getPosizioneBouncyCastle();
		try {
			inizializzaMateriale();

			BouncyCastleUtilities.addBouncyCastleAfterSun(true);
			verifica.esegui(new Esiti("dopo SunJCE", errori));

			Security.removeProvider(org.bouncycastle.jce.provider.BouncyCastleProvider.PROVIDER_NAME);
			Security.insertProviderAt(BouncyCastleUtilities.newBouncyCastleProvider(), 2);
			verifica.esegui(new Esiti("alla posizione 2", errori));
		}catch(UtilsException e) {
			throw e;
		}catch(Exception e) {
			throw new UtilsException(e.getMessage(),e);
		}finally {
			ripristinaBouncyCastle(posizioneIniziale);
		}
		if(!errori.isEmpty()) {
			throw new UtilsException("Combinazioni non interoperabili ("+errori.size()+"):\n"+String.join("\n", errori));
		}
	}


	/** Posizione (1..n) del provider BouncyCastle, -1 se non registrato */
	private static int getPosizioneBouncyCastle() {
		Provider[] providers = Security.getProviders();
		for (int i = 0; i < providers.length; i++) {
			if(org.bouncycastle.jce.provider.BouncyCastleProvider.PROVIDER_NAME.equals(providers[i].getName())) {
				return i+1;
			}
		}
		return -1;
	}

	private static void ripristinaBouncyCastle(int posizione) {
		Security.removeProvider(org.bouncycastle.jce.provider.BouncyCastleProvider.PROVIDER_NAME);
		if(posizione>0) {
			Security.insertProviderAt(BouncyCastleUtilities.newBouncyCastleProvider(), posizione);
		}
	}


	// ===== 1) JWE: tutte le combinazioni =====

	public static void testJwe() throws UtilsException {
		eseguiNellePosizioni("Interoperabilità JWE con Nimbus", JoseInteroperabilitaNimbusTest::matriceJwe);
	}

	private static void matriceJwe(Esiti esiti) {
		for (KeyAlgorithm keyAlgorithm : KeyAlgorithm.values()) {
			if(AlgorithmUtils.PBES_HS_SET.contains(keyAlgorithm.getJwaName())) {
				System.out.println("   ["+esiti.posizione+"] "+keyAlgorithm.getJwaName()+": non esercitato, le API di GovWay non prevedono una sorgente della password");
				continue;
			}
			esiti.azzera();
			for (ContentAlgorithm contentAlgorithm : ContentAlgorithm.values()) {
				for (String curva : getCurve(keyAlgorithm)) {
					for (JOSESerialization serialization : new JOSESerialization[] {JOSESerialization.COMPACT, JOSESerialization.JSON}) {
						verificaJwe(new CasoJwe(keyAlgorithm, contentAlgorithm, curva, serialization), esiti);
					}
				}
			}
			esiti.stampa(keyAlgorithm.getJwaName());
		}
	}

	private static String[] getCurve(KeyAlgorithm keyAlgorithm) {
		if(isEcdh(keyAlgorithm)) {
			return CURVE;
		}
		return new String[] {null};
	}

	private static void verificaJwe(CasoJwe caso, Esiti esiti) {
		verificaProduzioneGovWay(caso, esiti, () -> getJsonEncrypt(caso), () -> getJsonDecrypt(caso));
		verificaLetturaGovWay(caso, esiti, () -> getJsonDecrypt(caso));
	}

	@FunctionalInterface
	private interface Fornitore<T> {
		T get() throws Exception;
	}

	/** Il JWE prodotto da GovWay viene letto da Nimbus (COMPACT) o, per i limiti di Nimbus su JSON, da GovWay */
	private static void verificaProduzioneGovWay(CasoJwe caso, Esiti esiti, Fornitore<JsonEncrypt> encrypt, Fornitore<JsonDecrypt> decrypt) {
		boolean compact = JOSESerialization.COMPACT.equals(caso.serialization);
		esiti.eseguite++;
		try {
			String jwe = encrypt.get().encrypt(PAYLOAD);
			if(compact) {
				verificaHeader(caso, jwe);
				verificaContenuto(decifraConNimbus(caso, jwe));
			}
			else {
				JsonDecrypt jsonDecrypt = decrypt.get();
				jsonDecrypt.decrypt(jwe);
				verificaContenuto(jsonDecrypt.getDecodedPayload());
			}
		}catch(Exception e) {
			esiti.errore(caso, compact ? GOVWAY_NIMBUS : GOVWAY_GOVWAY, e);
		}
	}

	/** Il JWE prodotto da Nimbus viene letto da GovWay; in JSON solo se Nimbus è in grado di rileggerlo */
	private static void verificaLetturaGovWay(CasoJwe caso, Esiti esiti, Fornitore<JsonDecrypt> decrypt) {
		String jwe = null;
		try {
			jwe = cifraConNimbus(caso);
			if(JOSESerialization.JSON.equals(caso.serialization) && !nimbusRilegge(caso, jwe)) {
				esiti.limitiNimbus++;
				return;
			}
		}catch(Exception e) {
			esiti.eseguite++;
			esiti.errore(caso, NIMBUS_GOVWAY+" (produzione Nimbus)", e);
			return;
		}
		esiti.eseguite++;
		try {
			JsonDecrypt jsonDecrypt = decrypt.get();
			jsonDecrypt.decrypt(jwe);
			verificaContenuto(jsonDecrypt.getDecodedPayload());
		}catch(Exception e) {
			esiti.errore(caso, NIMBUS_GOVWAY, e);
		}
	}

	private static boolean nimbusRilegge(CasoJwe caso, String jwe) {
		try {
			return PAYLOAD.equals(decifraConNimbus(caso, jwe));
		}catch(Exception e) {
			return false;
		}
	}

	private static JsonEncrypt getJsonEncrypt(CasoJwe caso) throws UtilsException {
		JWEOptions options = new JWEOptions(caso.serialization);
		options.setDeflate(caso.deflate);
		if(isSimmetrico(caso.keyAlgorithm)) {
			return new JsonEncrypt(keystoreSimmetrico, getAliasSimmetrico(caso), PS, caso.keyAlgorithm.getJwaName(), caso.contentAlgorithm.getJwaName(), options);
		}
		return new JsonEncrypt(keystoreAsimmetrico, getAliasAsimmetrico(caso), caso.keyAlgorithm.getJwaName(), caso.contentAlgorithm.getJwaName(), options);
	}

	private static JsonDecrypt getJsonDecrypt(CasoJwe caso) throws UtilsException {
		JWTOptions options = new JWTOptions(caso.serialization);
		if(isSimmetrico(caso.keyAlgorithm)) {
			return new JsonDecrypt(keystoreSimmetrico, true, getAliasSimmetrico(caso), PS, caso.keyAlgorithm.getJwaName(), caso.contentAlgorithm.getJwaName(), options);
		}
		return new JsonDecrypt(keystoreAsimmetrico, getAliasAsimmetrico(caso), PS, caso.keyAlgorithm.getJwaName(), caso.contentAlgorithm.getJwaName(), options);
	}

	private static String cifraConNimbus(CasoJwe caso) throws Exception {
		JWEHeader.Builder builder = new JWEHeader.Builder(JWEAlgorithm.parse(caso.keyAlgorithm.getJwaName()), EncryptionMethod.parse(caso.contentAlgorithm.getJwaName()));
		if(caso.deflate) {
			builder.compressionAlgorithm(CompressionAlgorithm.DEF);
		}
		JWEHeader header = builder.build();
		if(JOSESerialization.JSON.equals(caso.serialization)) {
			JWEObjectJSON jwe = new JWEObjectJSON(header, new Payload(PAYLOAD));
			jwe.encrypt(getNimbusEncrypter(caso));
			return jwe.serializeGeneral();
		}
		JWEObject jwe = new JWEObject(header, new Payload(PAYLOAD));
		jwe.encrypt(getNimbusEncrypter(caso));
		return jwe.serialize();
	}

	private static String decifraConNimbus(CasoJwe caso, String jwe) throws Exception {
		if(JOSESerialization.JSON.equals(caso.serialization)) {
			JWEObjectJSON jweObject = JWEObjectJSON.parse(jwe);
			jweObject.decrypt(getNimbusDecrypter(caso));
			return jweObject.getPayload().toString();
		}
		JWEObject jweObject = JWEObject.parse(jwe);
		jweObject.decrypt(getNimbusDecrypter(caso));
		return jweObject.getPayload().toString();
	}

	private static JWEEncrypter getNimbusEncrypter(CasoJwe caso) throws Exception {
		if(isEcdh(caso.keyAlgorithm)) {
			return new ECDHEncrypter((ECPublicKey) keystoreAsimmetrico.getCertificate(getAliasAsimmetrico(caso)).getPublicKey());
		}
		if(isSimmetrico(caso.keyAlgorithm)) {
			SecretKey secret = (SecretKey) keystoreSimmetrico.getKey(getAliasSimmetrico(caso), PS.toCharArray());
			if(KeyAlgorithm.DIRECT.equals(caso.keyAlgorithm)) {
				return new DirectEncrypter(secret);
			}
			return new AESEncrypter(secret);
		}
		return new RSAEncrypter((RSAPublicKey) keystoreAsimmetrico.getCertificate(ALIAS_RSA).getPublicKey());
	}

	private static JWEDecrypter getNimbusDecrypter(CasoJwe caso) throws Exception {
		if(isEcdh(caso.keyAlgorithm)) {
			return new ECDHDecrypter((ECPrivateKey) keystoreAsimmetrico.getKey(getAliasAsimmetrico(caso), PS.toCharArray()));
		}
		if(isSimmetrico(caso.keyAlgorithm)) {
			SecretKey secret = (SecretKey) keystoreSimmetrico.getKey(getAliasSimmetrico(caso), PS.toCharArray());
			if(KeyAlgorithm.DIRECT.equals(caso.keyAlgorithm)) {
				return new DirectDecrypter(secret);
			}
			return new AESDecrypter(secret);
		}
		return new RSADecrypter((PrivateKey) keystoreAsimmetrico.getKey(ALIAS_RSA, PS.toCharArray()));
	}


	// ===== 2) JWS: tutti gli algoritmi di firma =====

	public static void testJws() throws UtilsException {
		eseguiNellePosizioni("Interoperabilità JWS con Nimbus", JoseInteroperabilitaNimbusTest::matriceJws);
	}

	private static void matriceJws(Esiti esiti) {
		esiti.azzera();
		for (SignatureAlgorithm signatureAlgorithm : SignatureAlgorithm.values()) {
			if(SignatureAlgorithm.NONE.equals(signatureAlgorithm)) {
				continue;
			}
			for (JOSESerialization serialization : new JOSESerialization[] {JOSESerialization.COMPACT, JOSESerialization.JSON}) {
				verificaJws(signatureAlgorithm, serialization, esiti);
			}
		}
		esiti.stampa("JWS");
	}

	private static void verificaJws(SignatureAlgorithm algorithm, JOSESerialization serialization, Esiti esiti) {
		String descrizione = algorithm.getJwaName()+" "+serialization+" ["+esiti.posizione+"] ";
		esiti.eseguite+=2;
		try {
			String jws = getJsonSignature(algorithm, serialization).sign(PAYLOAD);
			if(!verificaConNimbus(algorithm, serialization, jws)) {
				esiti.errori.add(descrizione+GOVWAY_NIMBUS+": firma non valida");
			}
		}catch(Exception e) {
			esiti.errori.add(descrizione+GOVWAY_NIMBUS+": "+e);
		}
		try {
			if(!getJsonVerifySignature(algorithm, serialization).verify(firmaConNimbus(algorithm, serialization))) {
				esiti.errori.add(descrizione+NIMBUS_GOVWAY+": firma non valida");
			}
		}catch(Exception e) {
			esiti.errori.add(descrizione+NIMBUS_GOVWAY+": "+e);
		}
	}

	private static JsonSignature getJsonSignature(SignatureAlgorithm algorithm, JOSESerialization serialization) throws UtilsException {
		JWSOptions options = new JWSOptions(serialization);
		if(AlgorithmUtils.isHmacSign(algorithm)) {
			return new JsonSignature(SECRET_HMAC, algorithm.getJwaName(), options);
		}
		return new JsonSignature(keystoreAsimmetrico, false, getAliasFirma(algorithm), PS, algorithm.getJwaName(), options);
	}

	private static JsonVerifySignature getJsonVerifySignature(SignatureAlgorithm algorithm, JOSESerialization serialization) throws UtilsException {
		JWTOptions options = new JWTOptions(serialization);
		if(AlgorithmUtils.isHmacSign(algorithm)) {
			return new JsonVerifySignature(SECRET_HMAC, algorithm.getJwaName(), options);
		}
		return new JsonVerifySignature(keystoreAsimmetrico, getAliasFirma(algorithm), algorithm.getJwaName(), options);
	}

	private static String firmaConNimbus(SignatureAlgorithm algorithm, JOSESerialization serialization) throws Exception {
		JWSHeader header = new JWSHeader(JWSAlgorithm.parse(algorithm.getJwaName()));
		if(JOSESerialization.JSON.equals(serialization)) {
			JWSObjectJSON jws = new JWSObjectJSON(new Payload(PAYLOAD));
			jws.sign(header, getNimbusSigner(algorithm));
			return jws.serializeGeneral();
		}
		JWSObject jws = new JWSObject(header, new Payload(PAYLOAD));
		jws.sign(getNimbusSigner(algorithm));
		return jws.serialize();
	}

	private static boolean verificaConNimbus(SignatureAlgorithm algorithm, JOSESerialization serialization, String jws) throws Exception {
		if(JOSESerialization.JSON.equals(serialization)) {
			JWSObjectJSON jwsObject = JWSObjectJSON.parse(jws);
			return jwsObject.getSignatures().size()==1 &&
					jwsObject.getSignatures().get(0).verify(getNimbusVerifier(algorithm)) &&
					PAYLOAD.equals(jwsObject.getPayload().toString());
		}
		JWSObject jwsObject = JWSObject.parse(jws);
		return jwsObject.verify(getNimbusVerifier(algorithm)) && PAYLOAD.equals(jwsObject.getPayload().toString());
	}

	private static JWSSigner getNimbusSigner(SignatureAlgorithm algorithm) throws Exception {
		if(AlgorithmUtils.isHmacSign(algorithm)) {
			return new MACSigner(SECRET_HMAC.getBytes());
		}
		PrivateKey privateKey = (PrivateKey) keystoreAsimmetrico.getKey(getAliasFirma(algorithm), PS.toCharArray());
		if(AlgorithmUtils.isEcDsaSign(algorithm.getJwaName())) {
			return new ECDSASigner((ECPrivateKey) privateKey);
		}
		return new RSASSASigner(privateKey);
	}

	private static JWSVerifier getNimbusVerifier(SignatureAlgorithm algorithm) throws Exception {
		if(AlgorithmUtils.isHmacSign(algorithm)) {
			return new MACVerifier(SECRET_HMAC.getBytes());
		}
		Certificate certificate = keystoreAsimmetrico.getCertificate(getAliasFirma(algorithm));
		if(AlgorithmUtils.isEcDsaSign(algorithm.getJwaName())) {
			return new ECDSAVerifier((ECPublicKey) certificate.getPublicKey());
		}
		return new RSASSAVerifier((RSAPublicKey) certificate.getPublicKey());
	}

	private static String getAliasFirma(SignatureAlgorithm algorithm) {
		switch (algorithm) {
		case ES256:
			return PREFISSO_ALIAS_EC+CURVE[0];
		case ES384:
			return PREFISSO_ALIAS_EC+CURVE[1];
		case ES512:
			return PREFISSO_ALIAS_EC+CURVE[2];
		default:
			return ALIAS_RSA;
		}
	}


	// ===== 3) ECDH-ES diretto: tutti i costruttori, serializzazioni e compressione =====

	public static void testEcdhEsDiretto() throws UtilsException {
		eseguiNellePosizioni("ECDH-ES diretto: costruttori GovWay e Nimbus", JoseInteroperabilitaNimbusTest::verificaEcdhEsDiretto);
	}

	private enum Costruttore { KEYSTORE, JWK, PROPERTIES }

	private static void verificaEcdhEsDiretto(Esiti esiti) throws Exception {
		File fileKeystore = File.createTempFile("govway-test-jose-", ".p12");
		try {
			try(OutputStream os = new FileOutputStream(fileKeystore)){
				keystoreAsimmetrico.store(os, PS.toCharArray());
			}
			for (Costruttore costruttore : Costruttore.values()) {
				esiti.azzera();
				for (ContentAlgorithm contentAlgorithm : ContentAlgorithm.values()) {
					for (String curva : CURVE) {
						verificaEcdhEsDiretto(costruttore, contentAlgorithm, curva, fileKeystore, esiti);
					}
				}
				esiti.stampa("ECDH-ES "+costruttore);
			}
		}finally {
			java.nio.file.Files.deleteIfExists(fileKeystore.toPath());
		}
	}

	private static void verificaEcdhEsDiretto(Costruttore costruttore, ContentAlgorithm contentAlgorithm, String curva, File fileKeystore, Esiti esiti) {
		for (JOSESerialization serialization : new JOSESerialization[] {JOSESerialization.COMPACT, JOSESerialization.JSON}) {
			for (boolean deflate : new boolean[] {false, true}) {
				CasoJwe caso = new CasoJwe(KeyAlgorithm.ECDH_ES_DIRECT, contentAlgorithm, curva, serialization);
				caso.deflate = deflate;
				caso.costruttore = costruttore;
				verificaProduzioneGovWay(caso, esiti, () -> getJsonEncryptEcdhEs(caso, fileKeystore), () -> getJsonDecryptEcdhEs(caso, fileKeystore));
				verificaLetturaGovWay(caso, esiti, () -> getJsonDecryptEcdhEs(caso, fileKeystore));
			}
		}
	}

	private static JsonEncrypt getJsonEncryptEcdhEs(CasoJwe caso, File fileKeystore) throws Exception {
		JWEOptions options = new JWEOptions(caso.serialization);
		options.setDeflate(caso.deflate);
		switch (caso.costruttore) {
		case JWK:
			JsonWebKey jwk = JwkUtils.fromECPublicKey((ECPublicKey) keystoreAsimmetrico.getCertificate(getAliasAsimmetrico(caso)).getPublicKey(), caso.curva);
			return new JsonEncrypt(jwk, false, caso.keyAlgorithm.getJwaName(), caso.contentAlgorithm.getJwaName(), options);
		case PROPERTIES:
			Properties props = getProperties(caso, fileKeystore);
			if(caso.deflate) {
				props.put("rs.security.encryption.zip.algorithm", ZIP_DEFLATE);
			}
			return new JsonEncrypt(props, options);
		default:
			return getJsonEncrypt(caso);
		}
	}

	private static JsonDecrypt getJsonDecryptEcdhEs(CasoJwe caso, File fileKeystore) throws Exception {
		JWTOptions options = new JWTOptions(caso.serialization);
		switch (caso.costruttore) {
		case JWK:
			JsonWebKey jwk = JwkUtils.fromECPrivateKey((ECPrivateKey) keystoreAsimmetrico.getKey(getAliasAsimmetrico(caso), PS.toCharArray()), caso.curva);
			return new JsonDecrypt(jwk, false, caso.keyAlgorithm.getJwaName(), caso.contentAlgorithm.getJwaName(), options);
		case PROPERTIES:
			return new JsonDecrypt(getProperties(caso, fileKeystore), options);
		default:
			return getJsonDecrypt(caso);
		}
	}

	private static Properties getProperties(CasoJwe caso, File fileKeystore) {
		Properties props = new Properties();
		props.put("rs.security.keystore.type", "pkcs12");
		props.put("rs.security.keystore.file", fileKeystore.getAbsolutePath());
		props.put("rs.security.keystore.alias", getAliasAsimmetrico(caso));
		props.put("rs.security.keystore.password", PS);
		props.put("rs.security.key.password", PS);
		props.put("rs.security.encryption.key.algorithm", caso.keyAlgorithm.getJwaName());
		props.put("rs.security.encryption.content.algorithm", caso.contentAlgorithm.getJwaName());
		return props;
	}

	/** Header di un JWE COMPACT prodotto da GovWay: compressione richiesta e, per ECDH, chiave effimera sulla curva del destinatario.
	 *  Con l'accordo di chiave diretto la CEK è derivata e non deve essere presente alcuna CEK cifrata. */
	private static void verificaHeader(CasoJwe caso, String jwe) throws UtilsException {
		JweCompactConsumer consumer = new JweCompactConsumer(jwe);
		JweHeaders headers = consumer.getJweHeaders();
		if(caso.deflate != ZIP_DEFLATE.equals(headers.getZipAlgorithm())) {
			throw new UtilsException("Header 'zip' non coerente con la compressione richiesta: "+headers.getZipAlgorithm());
		}
		if(!isEcdh(caso.keyAlgorithm)) {
			return;
		}
		JsonWebKey epk = headers.getJsonWebKey("epk");
		if(epk==null || !caso.curva.equals(epk.getStringProperty(JsonWebKey.EC_CURVE))) {
			throw new UtilsException("Header 'epk' assente o con curva diversa da "+caso.curva);
		}
		if(KeyAlgorithm.ECDH_ES_DIRECT.equals(caso.keyAlgorithm) && consumer.getEncryptedContentEncryptionKey().length>0) {
			throw new UtilsException("Con 'ECDH-ES' non deve essere presente una CEK cifrata");
		}
	}


	// ===== Materiale crittografico =====

	private static synchronized void inizializzaMateriale() throws Exception {
		if(keystoreAsimmetrico!=null) {
			return;
		}
		java.security.KeyStore asimmetrico = java.security.KeyStore.getInstance("PKCS12");
		asimmetrico.load(null, null);
		KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
		rsa.initialize(2048);
		aggiungiChiavePrivata(asimmetrico, ALIAS_RSA, rsa.generateKeyPair(), "SHA256withRSA");
		for (int i = 0; i < CURVE.length; i++) {
			KeyPairGenerator ec = KeyPairGenerator.getInstance("EC");
			ec.initialize(new ECGenParameterSpec(CURVE_JCA[i]));
			aggiungiChiavePrivata(asimmetrico, PREFISSO_ALIAS_EC+CURVE[i], ec.generateKeyPair(), "SHA256withECDSA");
		}

		java.security.KeyStore simmetrico = java.security.KeyStore.getInstance("JCEKS");
		simmetrico.load(null, null);
		for (int bit : new int[] {128, 192, 256}) {
			aggiungiChiaveSegreta(simmetrico, PREFISSO_ALIAS_AES+bit, bit);
		}
		for (ContentAlgorithm contentAlgorithm : ContentAlgorithm.values()) {
			aggiungiChiaveSegreta(simmetrico, PREFISSO_ALIAS_CEK+contentAlgorithm.getJwaName(), getLunghezzaCek(contentAlgorithm));
		}

		keystoreSimmetrico = simmetrico;
		keystoreAsimmetrico = asimmetrico;
	}

	private static void aggiungiChiavePrivata(java.security.KeyStore keystore, String alias, KeyPair keyPair, String algoritmoFirma) throws Exception {
		X500Name dn = new X500Name("CN=govway-test-"+alias+",O=GovWay Test");
		Instant now = Instant.ofEpochMilli(DateManager.getTimeMillis());
		JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(dn, BigInteger.valueOf(now.toEpochMilli()),
				Date.from(now.minus(1, ChronoUnit.DAYS)), Date.from(now.plus(365, ChronoUnit.DAYS)), dn, keyPair.getPublic());
		X509Certificate certificate = new JcaX509CertificateConverter().getCertificate(
				builder.build(new JcaContentSignerBuilder(algoritmoFirma).build(keyPair.getPrivate())));
		keystore.setKeyEntry(alias, keyPair.getPrivate(), PS.toCharArray(), new Certificate[] {certificate});
	}

	private static void aggiungiChiaveSegreta(java.security.KeyStore keystore, String alias, int bit) throws Exception {
		byte[] chiave = new byte[bit/8];
		RandomUtilities.getSecureRandom().nextBytes(chiave);
		keystore.setEntry(alias, new java.security.KeyStore.SecretKeyEntry(new SecretKeySpec(chiave, "AES")),
				new java.security.KeyStore.PasswordProtection(PS.toCharArray()));
	}

	/** Per AES_CBC_HMAC_SHA2 la CEK è la concatenazione di MAC_KEY ed ENC_KEY (RFC 7518, 5.2.2.1) */
	private static int getLunghezzaCek(ContentAlgorithm contentAlgorithm) {
		if(AlgorithmUtils.isAesCbcHmac(contentAlgorithm.getJwaName())) {
			return contentAlgorithm.getKeySizeBits()*2;
		}
		return contentAlgorithm.getKeySizeBits();
	}

	private static String getAliasAsimmetrico(CasoJwe caso) {
		if(isEcdh(caso.keyAlgorithm)) {
			return PREFISSO_ALIAS_EC+caso.curva;
		}
		return ALIAS_RSA;
	}

	private static String getAliasSimmetrico(CasoJwe caso) {
		if(KeyAlgorithm.DIRECT.equals(caso.keyAlgorithm)) {
			return PREFISSO_ALIAS_CEK+caso.contentAlgorithm.getJwaName();
		}
		return PREFISSO_ALIAS_AES+caso.keyAlgorithm.getKeySizeBits();
	}

	private static boolean isEcdh(KeyAlgorithm keyAlgorithm) {
		return keyAlgorithm.getJwaName().startsWith("ECDH-ES");
	}

	private static boolean isSimmetrico(KeyAlgorithm keyAlgorithm) {
		return KeyAlgorithm.DIRECT.equals(keyAlgorithm) ||
				AlgorithmUtils.isAesKeyWrap(keyAlgorithm.getJwaName()) ||
				AlgorithmUtils.isAesGcmKeyWrap(keyAlgorithm.getJwaName());
	}


	// ===== Utilità =====

	private static void verificaContenuto(String letto) throws UtilsException {
		if(!PAYLOAD.equals(letto)) {
			throw new UtilsException("Contenuto letto diverso da quello prodotto: "+letto);
		}
	}

	private static class Esiti {
		private final String posizione;
		private final List<String> errori;
		private int eseguite;
		private int limitiNimbus;
		private int erroriIniziali;

		private Esiti(String posizione, List<String> errori) {
			this.posizione = posizione;
			this.errori = errori;
		}

		private void azzera() {
			this.eseguite = 0;
			this.limitiNimbus = 0;
			this.erroriIniziali = this.errori.size();
		}

		private void errore(CasoJwe caso, String verso, Exception e) {
			Throwable causa = e;
			while(causa.getCause()!=null && causa.getCause()!=causa) {
				causa = causa.getCause();
			}
			this.errori.add(caso+" ["+this.posizione+"] "+verso+": "+e.getMessage()+" (causa: "+causa+")");
		}

		private void stampa(String oggetto) {
			StringBuilder sb = new StringBuilder();
			sb.append("   [").append(this.posizione).append("] ").append(oggetto).append(": ");
			sb.append(this.eseguite-(this.errori.size()-this.erroriIniziali)).append("/").append(this.eseguite).append(" verifiche superate");
			if(this.limitiNimbus>0) {
				sb.append(", ").append(this.limitiNimbus).append(" non eseguibili (JSON non riletto da Nimbus)");
			}
			System.out.println(sb.toString());
		}
	}

	private static class CasoJwe {
		private final KeyAlgorithm keyAlgorithm;
		private final ContentAlgorithm contentAlgorithm;
		private final String curva;
		private final JOSESerialization serialization;
		private boolean deflate = false;
		private Costruttore costruttore = Costruttore.KEYSTORE;

		private CasoJwe(KeyAlgorithm keyAlgorithm, ContentAlgorithm contentAlgorithm, String curva, JOSESerialization serialization) {
			this.keyAlgorithm = keyAlgorithm;
			this.contentAlgorithm = contentAlgorithm;
			this.curva = curva;
			this.serialization = serialization;
		}

		@Override
		public String toString() {
			StringBuilder sb = new StringBuilder();
			sb.append(this.keyAlgorithm.getJwaName()).append(" ").append(this.contentAlgorithm.getJwaName());
			if(this.curva!=null) {
				sb.append(" ").append(this.curva);
			}
			sb.append(" ").append(this.serialization);
			if(this.deflate) {
				sb.append(" deflate");
			}
			if(!Costruttore.KEYSTORE.equals(this.costruttore)) {
				sb.append(" ").append(this.costruttore);
			}
			return sb.toString();
		}
	}
}
