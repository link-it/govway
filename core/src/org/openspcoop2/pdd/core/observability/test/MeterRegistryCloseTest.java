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
package org.openspcoop2.pdd.core.observability.test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

import org.openspcoop2.pdd.core.observability.GovwayMeterRegistry;
import org.openspcoop2.pdd.core.observability.GovwayOtlpConfig;
import org.openspcoop2.pdd.core.observability.GovwayOtlpMeterRegistry;
import org.openspcoop2.utils.LoggerWrapperFactory;
import org.openspcoop2.utils.UtilsException;
import org.slf4j.Logger;

import io.micrometer.core.instrument.Clock;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.core.instrument.push.PushMeterRegistry;
import io.micrometer.registry.otlp.OtlpMeterRegistry;

/**
 * Verifica che {@link GovwayMeterRegistry#close()} termini anche se, durante lo shutdown, è in corso una pubblicazione
 * OTLP: la pubblicazione invoca {@link GovwayMeterRegistry#refresh()}, che acquisisce il lock del registry, mentre la
 * chiusura del registry OTLP attende la fine della pubblicazione in corso. Con la chiusura eseguita tenendo il lock i due
 * thread restavano in attesa reciproca e l'application server non si arrestava.
 *
 * @author Poli Andrea (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class MeterRegistryCloseTest {

	private static final String TEST = "test";

	public static void main(String[] args) throws Exception {
		test();
	}

	private static final Logger LOG = LoggerWrapperFactory.getLogger(MeterRegistryCloseTest.class);

	private static final long TIMEOUT_SECONDS = 15;
	/** Endpoint non raggiungibile: l'invio OTLP fallisce subito (connessione rifiutata) senza effetti sul test. */
	private static final String OTLP_URL = "http://127.0.0.1:9/v1/metrics";

	/** Contatore aggiornato anche dai thread del test: atomico per non perdere incrementi. */
	private static final AtomicInteger VERIFICHE = new AtomicInteger();

	public static void test() throws Exception {
		VERIFICHE.set(0);

		GovwayMeterRegistry gmr = newGovwayMeterRegistry();
		CountDownLatch publishStarted = new CountDownLatch(1);
		CountDownLatch publishProceed = new CountDownLatch(1);
		// step di un'ora: lo scheduler non pubblica da solo durante il test, la pubblicazione viene avviata dal test
		BlockingOtlpMeterRegistry otlp = new BlockingOtlpMeterRegistry(gmr, daemon("test-otlp"), publishStarted, publishProceed);
		otlpRegistries(gmr).add(otlp);

		AtomicReference<Thread> closeThread = new AtomicReference<>();
		ExecutorService publishExecutor = Executors.newSingleThreadExecutor(daemon("test-publish"));
		ExecutorService closeExecutor = Executors.newSingleThreadExecutor(r -> {
			Thread t = daemon("test-close").newThread(r);
			closeThread.set(t);
			return t;
		});
		try {
			// 1) pubblicazione periodica in corso (semaforo del PushMeterRegistry acquisito), ferma prima di refresh()
			Future<?> publishing = publishExecutor.submit(() -> invokeScheduledPublish(otlp));
			check("pubblicazione avviata", "true", String.valueOf(publishStarted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)));

			// 2) shutdown: close() deve arrivare ad attendere la pubblicazione in corso
			Future<?> closing = closeExecutor.submit(gmr::close);
			waitWaiting(closeThread, closing);

			// 3) la pubblicazione prosegue e invoca refresh(): non deve trovare il lock occupato da close()
			publishProceed.countDown();
			awaitClose(closing);
			publishing.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
			VERIFICHE.incrementAndGet();

			check("registry non attivo dopo close()", "false", String.valueOf(isActive(gmr)));
			check("registry OTLP rimossi", "0", String.valueOf(otlpRegistries(gmr).size()));
			check("refresh() durante la pubblicazione", "true", String.valueOf(otlp.refreshInvoked));

			// 4) refresh() dopo close() non deve fallire (es. scrape '/metrics' o pubblicazione ritardataria)
			gmr.refresh();
			VERIFICHE.incrementAndGet();
		}finally {
			publishProceed.countDown();
			publishExecutor.shutdownNow();
			closeExecutor.shutdownNow();
		}

		LOG.info("Test chiusura del registry delle metriche completato: {} verifiche effettuate", VERIFICHE.get());
	}

	/** Registry OTLP che segnala l'inizio della pubblicazione e attende il via libera prima di invocare refresh(). */
	private static class BlockingOtlpMeterRegistry extends GovwayOtlpMeterRegistry {
		private final CountDownLatch started;
		private final CountDownLatch proceed;
		private volatile boolean refreshInvoked = false;
		BlockingOtlpMeterRegistry(GovwayMeterRegistry owner, ThreadFactory tf, CountDownLatch started, CountDownLatch proceed) {
			super(new GovwayOtlpConfig(OTLP_URL, Duration.ofHours(1), new HashMap<>(), "govway-test", TEST, TEST),
					Clock.SYSTEM, tf, owner, TEST, OTLP_URL, LOG);
			this.started = started;
			this.proceed = proceed;
		}
		@Override
		protected void publish() {
			this.started.countDown();
			try {
				if(!this.proceed.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
					LOG.error("Via libera alla pubblicazione non ricevuto");
				}
			}catch(InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
			this.refreshInvoked = true;
			super.publish();
		}
	}

	/** Pubblicazione come quella dello scheduler: acquisisce il semaforo atteso da close(). */
	private static void invokeScheduledPublish(PushMeterRegistry registry) {
		try {
			Method m = PushMeterRegistry.class.getDeclaredMethod("publishSafelyOrSkipIfInProgress");
			m.setAccessible(true);
			m.invoke(registry);
		}catch(Exception e) {
			throw new IllegalStateException(e.getMessage(), e);
		}
	}

	/** Attende che il thread di close() sia in attesa (della pubblicazione in corso, o del lock) o che close() sia terminato. */
	private static void waitWaiting(AtomicReference<Thread> threadRef, Future<?> future) throws Exception {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
		while (System.nanoTime() < deadline) {
			Thread t = threadRef.get();
			if(future.isDone() || (t!=null && (t.getState()==Thread.State.WAITING || t.getState()==Thread.State.TIMED_WAITING || t.getState()==Thread.State.BLOCKED))) {
				return;
			}
			LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));
		}
		throw new Exception("close() non ha raggiunto l'attesa della pubblicazione entro "+TIMEOUT_SECONDS+" secondi");
	}

	private static ThreadFactory daemon(String name) {
		return r -> {
			Thread t = new Thread(r, name);
			t.setDaemon(true);
			return t;
		};
	}

	private static void check(String nome, String atteso, String ottenuto) throws Exception {
		if(!atteso.equals(ottenuto)) {
			throw new Exception("Verifica '"+nome+"' fallita: atteso '"+atteso+"', ottenuto '"+ottenuto+"'");
		}
		VERIFICHE.incrementAndGet();
	}

	private static void awaitClose(Future<?> closing) throws InterruptedException, ExecutionException, UtilsException {
		try {
			closing.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
		}catch(TimeoutException e) {
			throw new UtilsException("close() non terminato entro "+TIMEOUT_SECONDS+" secondi: deadlock con la pubblicazione OTLP in corso", e);
		}
	}

	/** Istanza attiva, senza la configurazione di GovWay (proprietà e collettori). */
	private static GovwayMeterRegistry newGovwayMeterRegistry() throws Exception {
		Constructor<GovwayMeterRegistry> c = GovwayMeterRegistry.class.getDeclaredConstructor(Logger.class);
		c.setAccessible(true);
		GovwayMeterRegistry gmr = c.newInstance(LOG);
		setField(gmr, "registry", new CompositeMeterRegistry(Clock.SYSTEM));
		setField(gmr, "active", true);
		return gmr;
	}
	@SuppressWarnings("unchecked")
	private static List<OtlpMeterRegistry> otlpRegistries(GovwayMeterRegistry gmr) throws Exception {
		Field f = GovwayMeterRegistry.class.getDeclaredField("otlpRegistries");
		f.setAccessible(true);
		return (List<OtlpMeterRegistry>) f.get(gmr);
	}
	private static boolean isActive(GovwayMeterRegistry gmr) throws Exception {
		Field f = GovwayMeterRegistry.class.getDeclaredField("active");
		f.setAccessible(true);
		return f.getBoolean(gmr);
	}
	private static void setField(Object o, String name, Object value) throws Exception {
		Field f = GovwayMeterRegistry.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, value);
	}

}
