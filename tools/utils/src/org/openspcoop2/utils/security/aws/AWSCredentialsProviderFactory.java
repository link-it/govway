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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.transport.http.HttpRequest;
import org.slf4j.Logger;

/**
 * Costruzione dei provider di credenziali a partire da {@link AWSCredentialsConfig}.
 * <p>
 * Il provider restituito ha sempre la cache ({@link AWSCachingCredentialsProvider}). Con
 * {@link #getProvider(AWSCredentialsConfig, String, Consumer, Logger)} la stessa configurazione restituisce
 * sempre la stessa istanza, così chi ricrea spesso i propri oggetti (ad esempio il BYOK a ogni richiesta)
 * non rilegge le credenziali da IMDS o STS ogni volta.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public final class AWSCredentialsProviderFactory {

	private static final Map<String, AWSCachingCredentialsProvider> PROVIDERS = new ConcurrentHashMap<>();

	private AWSCredentialsProviderFactory() {
		// utility class
	}

	/**
	 * Provider condiviso per la configurazione indicata (creato alla prima richiesta).
	 * @param config                configurazione
	 * @param region                regione usata per STS se la configurazione non ne indica una per l'AssumeRole
	 * @param stsRequestConfigurer  opzioni HTTP per STS (proxy, TLS); non fa parte della chiave di cache
	 * @param log                   logger (facoltativo)
	 */
	public static AWSCachingCredentialsProvider getProvider(AWSCredentialsConfig config, String region,
			Consumer<HttpRequest> stsRequestConfigurer, Logger log) throws UtilsException {
		if (config == null) {
			throw new UtilsException("AWS credentials configuration undefined");
		}
		String key = config.toCacheKey() + "|" + (region == null ? "" : region.trim());
		AWSCachingCredentialsProvider p = PROVIDERS.get(key);
		if (p == null) {
			AWSCachingCredentialsProvider created = newProvider(config, region, stsRequestConfigurer, log);
			p = PROVIDERS.putIfAbsent(key, created);
			if (p == null) {
				p = created;
			}
		}
		return p;
	}

	/** Svuota i provider condivisi (ad esempio dopo una modifica della configurazione). */
	public static void reset() {
		PROVIDERS.clear();
	}

	/**
	 * Nuovo provider, non condiviso.
	 */
	public static AWSCachingCredentialsProvider newProvider(AWSCredentialsConfig config, String region,
			Consumer<HttpRequest> stsRequestConfigurer, Logger log) throws UtilsException {
		if (config == null) {
			throw new UtilsException("AWS credentials configuration undefined");
		}
		config.validate();
		IAWSCredentialsProvider base = newSourceProvider(config, log);
		IAWSCredentialsProvider provider = base;
		if (config.isAssumeRole()) {
			// la sorgente ha una cache propria: l'AssumeRole si rinnova senza rileggere IMDS ogni volta
			IAWSCredentialsProvider cachedBase = new AWSCachingCredentialsProvider(base, config.getRefreshMarginSeconds(), log, null);
			try {
				provider = new AWSAssumeRoleCredentialsProvider(cachedBase, config, region, stsRequestConfigurer, log);
			} catch (IllegalArgumentException e) {
				throw new UtilsException(e.getMessage(), e);
			}
		}
		return new AWSCachingCredentialsProvider(provider, config.getRefreshMarginSeconds(), log, null);
	}

	private static IAWSCredentialsProvider newSourceProvider(AWSCredentialsConfig config, Logger log) throws UtilsException {
		try {
			return switch (config.getSource()) {
			case STATIC -> new AWSStaticCredentialsProvider(config.getAccessKeyId(), config.getSecretAccessKey(), config.getSessionToken());
			case ENVIRONMENT -> new AWSEnvironmentCredentialsProvider();
			case INSTANCE_PROFILE -> newInstanceProfile(config, log);
			case CONTAINER -> newContainer(config, log);
			case DEFAULT_CHAIN -> new AWSDefaultCredentialsProviderChain(new AWSEnvironmentCredentialsProvider(),
					newContainer(config, log), newInstanceProfile(config, log));
			};
		} catch (IllegalArgumentException e) {
			throw new UtilsException(e.getMessage(), e);
		}
	}

	private static AWSContainerCredentialsProvider newContainer(AWSCredentialsConfig config, Logger log) {
		AWSContainerCredentialsProvider p = new AWSContainerCredentialsProvider(null, 0, 0, log);
		p.setRetry(config.isRetry());
		return p;
	}

	private static AWSInstanceProfileCredentialsProvider newInstanceProfile(AWSCredentialsConfig config, Logger log) {
		return new AWSInstanceProfileCredentialsProvider(config, log, null, null);
	}

}
