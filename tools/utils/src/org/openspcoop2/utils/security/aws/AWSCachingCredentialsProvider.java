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

import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.date.DateManager;
import org.slf4j.Logger;

/**
 * Cache thread-safe delle credenziali di un altro provider.
 * <ul>
 *   <li>Credenziali senza scadenza: lette una volta.</li>
 *   <li>Credenziali temporanee: rinnovate quando mancano meno di {@code refreshMarginSeconds} alla
 *       scadenza. Un solo thread rinnova, gli altri attendono e ricevono il risultato.</li>
 *   <li>Se il rinnovo fallisce e le credenziali in cache non sono ancora scadute, si continua a usarle
 *       (con un avviso nel log): un disservizio breve di IMDS o STS non blocca le richieste.</li>
 *   <li>Se la sorgente restituisce credenziali già dentro il margine (IMDS le ruota solo pochi minuti
 *       prima della scadenza), il rinnovo successivo si tenta al più ogni {@value #MIN_REFRESH_INTERVAL_MS} ms,
 *       per non interrogare la sorgente a ogni richiesta.</li>
 * </ul>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSCachingCredentialsProvider implements IAWSCredentialsProvider {

	static final long MIN_REFRESH_INTERVAL_MS = 30000L;

	private final IAWSCredentialsProvider delegate;
	private final long refreshMarginMs;
	private final LongSupplier clock;
	private final Logger log;

	private final ReentrantLock lock = new ReentrantLock();
	private final AtomicReference<AWSCredentials> cached = new AtomicReference<>();
	private volatile long lastRefreshAttemptMs;

	public AWSCachingCredentialsProvider(IAWSCredentialsProvider delegate) {
		this(delegate, AWSCostanti.CREDENTIALS_REFRESH_MARGIN_SECONDS_DEFAULT, null, null);
	}

	/**
	 * @param delegate             sorgente delle credenziali
	 * @param refreshMarginSeconds anticipo del rinnovo rispetto alla scadenza
	 * @param log                  logger (facoltativo)
	 * @param clock                orologio in millisecondi (null: {@link DateManager#getTimeMillis()})
	 */
	public AWSCachingCredentialsProvider(IAWSCredentialsProvider delegate, int refreshMarginSeconds, Logger log, LongSupplier clock) {
		if (delegate == null) {
			throw new IllegalArgumentException("AWS credentials provider undefined");
		}
		if (refreshMarginSeconds < 0) {
			throw new IllegalArgumentException("Invalid refresh margin " + refreshMarginSeconds);
		}
		this.delegate = delegate;
		this.refreshMarginMs = refreshMarginSeconds * 1000L;
		this.log = log;
		this.clock = clock == null ? DateManager::getTimeMillis : clock;
	}

	public IAWSCredentialsProvider getDelegate() {
		return this.delegate;
	}

	@Override
	public String getDescription() {
		return this.delegate.getDescription();
	}

	@Override
	public AWSCredentials getCredentials() throws UtilsException {
		AWSCredentials c = this.cached.get();
		if (isUsable(c, this.clock.getAsLong())) {
			return c;
		}
		this.lock.lock();
		try {
			return refreshLocked();
		} finally {
			this.lock.unlock();
		}
	}

	/** Rinnovo eseguito con il lock: un altro thread potrebbe averlo già fatto. */
	private AWSCredentials refreshLocked() throws UtilsException {
		AWSCredentials c = this.cached.get();
		long now = this.clock.getAsLong();
		if (isUsable(c, now)) {
			return c;
		}
		this.lastRefreshAttemptMs = now;
		try {
			AWSCredentials fresh = readFresh(now);
			this.cached.set(fresh);
			return fresh;
		} catch (UtilsException e) {
			return fallbackToCached(c, now, e);
		}
	}

	private AWSCredentials readFresh(long now) throws UtilsException {
		AWSCredentials fresh = this.delegate.getCredentials();
		if (fresh == null) {
			throw new UtilsException("No AWS credentials returned by " + this.delegate.getDescription());
		}
		if (fresh.isExpiringWithin(now, 0)) {
			throw new UtilsException("Expired AWS credentials returned by " + this.delegate.getDescription() +
					" (expiration " + fresh.expiration() + ")");
		}
		return fresh;
	}

	/** Rinnovo fallito: si usano le credenziali in cache se non ancora scadute, altrimenti si propaga l'errore. */
	private AWSCredentials fallbackToCached(AWSCredentials c, long now, UtilsException e) throws UtilsException {
		if (c == null || c.isExpiringWithin(now, 0)) {
			throw e;
		}
		if (this.log != null && this.log.isWarnEnabled()) {
			this.log.warn("AWS credentials refresh from {} failed, still using the cached ones until {}: {}",
					this.delegate.getDescription(), c.expiration() == null ? "-" : c.expiration(), e.getMessage());
		}
		return c;
	}

	/** Svuota la cache: la prossima richiesta interroga la sorgente. */
	public void invalidate() {
		this.lock.lock();
		try {
			this.cached.set(null);
			this.lastRefreshAttemptMs = 0;
		} finally {
			this.lock.unlock();
		}
	}

	private boolean isUsable(AWSCredentials c, long now) {
		if (c == null) {
			return false;
		}
		if (!c.isExpiringWithin(now, this.refreshMarginMs)) {
			return true;
		}
		// dentro il margine ma non scadute: si rinnova al più ogni MIN_REFRESH_INTERVAL_MS
		return !c.isExpiringWithin(now, 0) && (now - this.lastRefreshAttemptMs) < MIN_REFRESH_INTERVAL_MS;
	}

}
