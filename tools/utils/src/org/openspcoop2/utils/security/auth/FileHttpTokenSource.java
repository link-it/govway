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
package org.openspcoop2.utils.security.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.openspcoop2.utils.UtilsException;
import org.openspcoop2.utils.resources.FileSystemUtilities;

/**
 * Token letto da file a ogni richiesta (spazi e a capo iniziali e finali ignorati), così da seguire i token che
 * ruotano senza riavvii (es. Vault Agent, token proiettati di Kubernetes).
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class FileHttpTokenSource implements IHttpTokenSource {

	/** Dimensione massima del file del token. */
	static final long MAX_TOKEN_FILE_SIZE = 65536;

	private final Path path;

	public FileHttpTokenSource(String path) throws UtilsException {
		if (path == null || path.isBlank()) {
			throw new UtilsException("Token file path undefined");
		}
		this.path = Paths.get(path.trim());
	}

	@Override
	public String getToken() throws UtilsException {
		try {
			if (Files.size(this.path) > MAX_TOKEN_FILE_SIZE) {
				throw new UtilsException("Token file '" + this.path + "' exceeds " + MAX_TOKEN_FILE_SIZE + " bytes");
			}
			String token = FileSystemUtilities.readFile(this.path.toFile(), StandardCharsets.UTF_8).trim();
			return HttpAuthenticationUtils.checkHeaderValue("token file '" + this.path + "'", token);
		} catch (IOException e) {
			throw new UtilsException("Unable to read token file '" + this.path + "': " + e.getMessage(), e);
		}
	}

	@Override
	public String getDescription() {
		return HttpTokenSourceType.FILE.getValue() + " token (" + this.path + ")";
	}

}
