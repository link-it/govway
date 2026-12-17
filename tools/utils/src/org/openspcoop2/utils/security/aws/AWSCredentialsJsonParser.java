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

import java.time.Instant;
import java.time.format.DateTimeParseException;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.json.JSONUtils;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Lettura delle credenziali nel formato JSON restituito da IMDS e dagli endpoint dei container:
 * <pre>
 * {"Code":"Success","AccessKeyId":"ASIA...","SecretAccessKey":"...","Token":"...","Expiration":"2026-12-07T12:00:00Z"}
 * </pre>
 * Il campo {@code Code} è presente solo nella risposta IMDS.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
final class AWSCredentialsJsonParser {

	private AWSCredentialsJsonParser() {
		// utility class
	}

	static AWSCredentials parse(String json, String source) throws UtilsException {
		if (json == null || json.isBlank()) {
			throw new UtilsException("Empty credentials response from " + source);
		}
		JsonNode node;
		try {
			node = JSONUtils.getInstance().getAsNode(json);
		} catch (Exception e) {
			throw new UtilsException("Invalid credentials response from " + source + ": " + e.getMessage(), e);
		}
		if (node == null || !node.isObject()) {
			throw new UtilsException("Invalid credentials response from " + source + ": JSON object expected");
		}
		String code = text(node, AWSCostanti.JSON_CODE);
		if (code != null && !AWSCostanti.JSON_CODE_SUCCESS.equals(code)) {
			String message = text(node, AWSCostanti.JSON_MESSAGE);
			throw new UtilsException("Credentials not available from " + source + " (Code: " + code +
					(message == null ? "" : ", Message: " + message) + ")");
		}
		String accessKeyId = text(node, AWSCostanti.JSON_ACCESS_KEY_ID);
		String secretAccessKey = text(node, AWSCostanti.JSON_SECRET_ACCESS_KEY);
		String token = text(node, AWSCostanti.JSON_TOKEN);
		String expiration = text(node, AWSCostanti.JSON_EXPIRATION);
		if (accessKeyId == null || secretAccessKey == null) {
			throw new UtilsException("Incomplete credentials response from " + source + ": " +
					AWSCostanti.JSON_ACCESS_KEY_ID + " and " + AWSCostanti.JSON_SECRET_ACCESS_KEY + " required");
		}
		return new AWSCredentials(accessKeyId, secretAccessKey, token, parseTimestamp(expiration, source), source);
	}

	static Instant parseTimestamp(String value, String source) throws UtilsException {
		if (value == null) {
			return null;
		}
		try {
			return Instant.parse(value.trim());
		} catch (DateTimeParseException e) {
			throw new UtilsException("Invalid credentials expiration '" + value + "' from " + source, e);
		}
	}

	private static String text(JsonNode node, String field) {
		JsonNode n = node.get(field);
		if (n == null || n.isNull()) {
			return null;
		}
		String s = n.asText();
		return (s == null || s.isBlank()) ? null : s.trim();
	}

}
