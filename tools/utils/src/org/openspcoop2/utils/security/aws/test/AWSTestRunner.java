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

import java.io.PrintStream;
import java.util.concurrent.TimeUnit;

/**
 * Esecuzione dei test AWS da {@code main}: per ogni test stampa cosa viene verificato, l'esito e la durata,
 * e alla fine il riepilogo. Al primo fallimento si ferma rilanciando l'eccezione.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSTestRunner {

	@FunctionalInterface
	public interface AWSTest {
		void run() throws Exception;
	}

	private final PrintStream out = System.out;
	private final String suite;
	private final long start = System.nanoTime();
	private int count = 0;

	public AWSTestRunner(String suite, String description) {
		this.suite = suite;
		this.out.println("=== " + suite + ": " + description);
	}

	public void run(String name, String description, AWSTest test) throws Exception {
		this.count++;
		long t0 = System.nanoTime();
		try {
			test.run();
		} catch (Exception e) {
			this.out.println(String.format("  [KO] %2d. %s: %s", this.count, name, description));
			this.out.println("       " + e.getMessage());
			throw e;
		}
		this.out.println(String.format("  [OK] %2d. %s (%d ms): %s", this.count, name, elapsedMs(t0), description));
	}

	public void end() {
		this.out.println("=== " + this.suite + ": " + this.count + " test superati in " + elapsedMs(this.start) + " ms");
	}

	private static long elapsedMs(long startNanos) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
	}

}
