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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.openspcoop2.utils.Utilities;
import org.openspcoop2.utils.random.RandomUtilities;

/**
 * Singolo nuovo tentativo delle chiamate verso i servizi AWS (KMS, STS, servizio dei metadati) in caso di errore
 * transitorio, sul modello della modalità 'standard' degli SDK AWS.
 * <p>
 * Si ripetono solo errori dopo i quali una seconda chiamata non può avere effetti indesiderati: richieste rifiutate
 * prima dell'elaborazione (limitazione del traffico, firma non riconosciuta) ed errori interni del servizio, per
 * operazioni prive di effetti collaterali (Encrypt, Decrypt, Sign, GetPublicKey, AssumeRole, lettura dei metadati).
 * Non si ripetono gli errori della richiesta (permessi, chiave disabilitata o inesistente, encryption context errato)
 * né la firma scaduta per l'orologio sfasato, che un nuovo tentativo non risolverebbe.
 * </p>
 * <p>
 * L'attesa prima del nuovo tentativo è casuale ("full jitter") tra zero e un valore base: più lunga per la
 * limitazione del traffico, così da non contribuire a un picco di richieste.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSRetryPolicy {

	/** Attesa base (millisecondi) prima del nuovo tentativo dopo un errore transitorio. */
	public static final int DEFAULT_WAIT_MS = 100;
	/** Attesa base (millisecondi) prima del nuovo tentativo dopo una limitazione del traffico. */
	public static final int DEFAULT_THROTTLING_WAIT_MS = 500;

	/** Tipo di errore che ha causato il nuovo tentativo. */
	public enum Reason {
		/** limitazione del traffico (es. ThrottlingException, HTTP 429) */
		THROTTLING,
		/** errore interno o momentanea indisponibilità del servizio (es. HTTP 5xx, KMSInternalException) */
		TRANSIENT,
		/** firma non riconosciuta dal servizio (InvalidSignatureException, SignatureDoesNotMatch) */
		SIGNATURE,
		/** errore di comunicazione (connessione rifiutata o interrotta, timeout) */
		NETWORK
	}

	/** Codici di limitazione del traffico riconosciuti dagli SDK AWS. */
	private static final Set<String> THROTTLING_CODES = Set.of(
			"Throttling", "ThrottlingException", "ThrottledException", "RequestThrottledException",
			"TooManyRequestsException", "ProvisionedThroughputExceededException", "TransactionInProgressException",
			"RequestLimitExceeded", "BandwidthLimitExceeded", "LimitExceededException", "RequestThrottled",
			"SlowDown", "EC2ThrottledException");
	/** Codici di errore transitorio (SDK AWS e specifici di KMS). */
	private static final Set<String> TRANSIENT_CODES = Set.of(
			"RequestTimeout", "RequestTimeoutException", "PriorRequestNotComplete", "InternalError",
			"InternalFailure", "ServiceUnavailable", "KMSInternalException", "DependencyTimeoutException");
	/** Codici di firma non riconosciuta. */
	private static final Set<String> SIGNATURE_CODES = Set.of("InvalidSignatureException", "SignatureDoesNotMatch");
	/** Messaggi della firma scaduta o futura (orologio sfasato): un nuovo tentativo non cambierebbe l'esito. */
	private static final String[] CLOCK_SKEW_MESSAGES = { "signature expired", "signature not yet current", "request has expired" };

	private static final int MAX_BODY = 8192;
	private static final Pattern JSON_TYPE = Pattern.compile("\"(?:__type|code|Code)\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern XML_CODE = Pattern.compile("<Code>\\s*([^<\\s]+)\\s*</Code>");


	private AWSRetryPolicy() {
		// utility class
	}

	/**
	 * Indica se una risposta d'errore va ripetuta.
	 *
	 * @param status stato HTTP
	 * @param body corpo della risposta (JSON dei servizi come KMS, XML di STS); può essere null
	 * @return il motivo del nuovo tentativo, oppure null se l'errore non va ripetuto
	 */
	public static Reason getRetryReason(int status, byte[] body) {
		if (status < 400) {
			return null;
		}
		String text = body == null || body.length == 0 ? "" :
			new String(body, 0, Math.min(body.length, MAX_BODY), StandardCharsets.UTF_8);
		String code = getErrorCode(text);
		if (status == 429 || (code != null && THROTTLING_CODES.contains(code))) {
			return Reason.THROTTLING;
		}
		if (code != null && SIGNATURE_CODES.contains(code)) {
			return isClockSkew(text) ? null : Reason.SIGNATURE;
		}
		if ((code != null && TRANSIENT_CODES.contains(code)) || status == 500 || status == 502 || status == 503 || status == 504) {
			return Reason.TRANSIENT;
		}
		return null;
	}

	/**
	 * Indica se un'eccezione di invocazione è un errore di comunicazione da ripetere (presenza di una
	 * {@link IOException} tra le cause: connessione rifiutata o interrotta, timeout).
	 */
	public static Reason getRetryReason(Throwable e) {
		Throwable t = e;
		int depth = 0;
		while (t != null && depth < 10) {
			if (t instanceof IOException) {
				return Reason.NETWORK;
			}
			t = t.getCause();
			depth++;
		}
		return null;
	}

	/**
	 * Codice d'errore AWS: campo {@code __type} delle risposte JSON (senza l'eventuale prefisso
	 * {@code com.amazonaws.kms#}) oppure elemento {@code Code} delle risposte XML.
	 */
	public static String getErrorCode(String body) {
		if (body == null || body.isEmpty()) {
			return null;
		}
		Matcher m = JSON_TYPE.matcher(body);
		if (m.find()) {
			String type = m.group(1);
			return type.substring(type.lastIndexOf('#') + 1);
		}
		m = XML_CODE.matcher(body);
		return m.find() ? m.group(1) : null;
	}

	private static boolean isClockSkew(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		for (String s : CLOCK_SKEW_MESSAGES) {
			if (lower.contains(s)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Attesa prima del nuovo tentativo: valore casuale tra zero e la base indicata per il motivo.
	 *
	 * @param reason motivo del nuovo tentativo
	 * @param waitMs base per gli errori transitori, di firma e di comunicazione
	 * @param throttlingWaitMs base per la limitazione del traffico
	 * @return millisecondi di attesa
	 */
	public static long getWaitMillis(Reason reason, int waitMs, int throttlingWaitMs) {
		int base = reason == Reason.THROTTLING ? throttlingWaitMs : waitMs;
		return base <= 0 ? 0 : RandomUtilities.getSecureRandom().nextInt(base + 1);
	}

	/**
	 * Attende prima del nuovo tentativo.
	 *
	 * @return false se il thread è stato interrotto durante l'attesa (il nuovo tentativo non va eseguito)
	 */
	public static boolean sleep(long millis) {
		if (millis <= 0) {
			return true;
		}
		Utilities.sleep(millis);
		// Utilities.sleep ripristina il flag di interruzione
		return !Thread.currentThread().isInterrupted();
	}

}
