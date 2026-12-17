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

import java.util.function.UnaryOperator;

import org.openspcoop2.utils.UtilsException;

/**
 * Credenziali lette dalle variabili d'ambiente standard {@code AWS_ACCESS_KEY_ID},
 * {@code AWS_SECRET_ACCESS_KEY} e, per le credenziali temporanee, {@code AWS_SESSION_TOKEN}.
 * <p>
 * Le variabili sono rilette a ogni richiesta. Dal portatile si possono valorizzare con
 * {@code eval "$(aws configure export-credentials --profile <p> --format env)"}.
 * </p>
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class AWSEnvironmentCredentialsProvider implements IAWSCredentialsProvider {

	private final UnaryOperator<String> environment;

	public AWSEnvironmentCredentialsProvider() {
		this(System::getenv);
	}

	/**
	 * @param environment lettura delle variabili d'ambiente (sostituibile nei test)
	 */
	public AWSEnvironmentCredentialsProvider(UnaryOperator<String> environment) {
		this.environment = environment == null ? System::getenv : environment;
	}

	/** Vero se le variabili minime sono valorizzate. */
	public boolean isAvailable() {
		return !isEmpty(this.environment.apply(AWSCostanti.ENV_ACCESS_KEY_ID))
				&& !isEmpty(this.environment.apply(AWSCostanti.ENV_SECRET_ACCESS_KEY));
	}

	@Override
	public AWSCredentials getCredentials() throws UtilsException {
		String accessKeyId = this.environment.apply(AWSCostanti.ENV_ACCESS_KEY_ID);
		String secretAccessKey = this.environment.apply(AWSCostanti.ENV_SECRET_ACCESS_KEY);
		if (isEmpty(accessKeyId) || isEmpty(secretAccessKey)) {
			throw new UtilsException("AWS credentials not found in environment variables " +
					AWSCostanti.ENV_ACCESS_KEY_ID + " / " + AWSCostanti.ENV_SECRET_ACCESS_KEY);
		}
		return new AWSCredentials(accessKeyId, secretAccessKey, this.environment.apply(AWSCostanti.ENV_SESSION_TOKEN),
				null, AWSCredentialsSource.ENVIRONMENT.getValue());
	}

	@Override
	public String getDescription() {
		return "environment variables";
	}

	private static boolean isEmpty(String s) {
		return s == null || s.isBlank();
	}

}
