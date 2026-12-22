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
package org.openspcoop2.core.protocolli.trasparente.testsuite.connettori.tls;

import static org.openspcoop2.core.protocolli.trasparente.testsuite.Utils.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;
import org.openspcoop2.core.config.Connettore;
import org.openspcoop2.core.config.GenericProperties;
import org.openspcoop2.core.protocolli.trasparente.testsuite.ConfigLoader;
import org.openspcoop2.core.registry.AccordoServizioParteSpecifica;
import org.openspcoop2.pdd.config.ConfigurazioneNodiRuntime;
import org.openspcoop2.pdd.config.InvokerNodiRuntime;

/**
 * Verifica dei certificati su più nodi (aggregazione degli esiti effettuata dalla console e dagli allarmi): NodoA e NodoB interrogano
 * il GovWay della testsuite, NodoKo una porta su cui non risponde nessuno. Se alcuni nodi riportano un errore e altri un warning,
 * l'esito deve contenere entrambi, ciascuno con i propri nodi, e non solo l'errore.
 * La configurazione dei nodi viene caricata solamente nella JVM della testsuite: GovWay non viene riconfigurato.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
public class CheckCertificatiNodiMultipliTest extends ConfigLoader {

	private static final String NODO_A = "NodoA";
	private static final String NODO_B = "NodoB";
	private static final String NODO_KO = "NodoKo";
	private static final String URL_NODO_KO = "http://127.0.0.1:1/govway/check";
	private static final int SOGLIA = Integer.parseInt(SOGLIA_WARNING_GIORNI);
	private static final String MSG_DINAMICO = "contiene parti dinamiche risolte a runtime: la verifica non è effettuabile";

	private static Path configNodi;
	private static ConfigurazioneNodiRuntime config;
	private static InvokerNodiRuntime invoker;

	@BeforeClass
	public static void initNodi() throws Exception {
		StringBuilder sb = new StringBuilder();
		sb.append("tipoAccesso=govway\n");
		sb.append("aliases=").append(NODO_A).append(",").append(NODO_B).append(",").append(NODO_KO).append("\n");
		for (String nodo : new String[] {NODO_A, NODO_B, NODO_KO}) {
			String url = NODO_KO.equals(nodo) ? URL_NODO_KO : System.getProperty("govway_base_path") + "/check";
			sb.append(nodo).append(".descrizione=").append(nodo).append("\n");
			sb.append(nodo).append(".remoteAccess.url=").append(url).append("\n");
			sb.append(nodo).append(".remoteAccess.username=").append(System.getProperty("jmx_username")).append("\n");
			sb.append(nodo).append(".remoteAccess.password=").append(System.getProperty("jmx_password")).append("\n");
		}
		configNodi = Files.createTempFile("govway-testsuite-nodirun", ".properties");
		Files.writeString(configNodi, sb.toString(), StandardCharsets.UTF_8);
		ConfigurazioneNodiRuntime.initialize(configNodi.toString());
		config = ConfigurazioneNodiRuntime.getConfigurazioneNodiRuntime();
		invoker = new InvokerNodiRuntime(getLoggerCore(), config);
	}
	@AfterClass
	public static void deleteNodi() throws Exception {
		if(configNodi!=null) {
			Files.deleteIfExists(configNodi);
		}
	}

	private static NodiMultipliConfigChecker checker(String ... nodi) {
		return new NodiMultipliConfigChecker(getLoggerCore(), invoker, config, List.of(nodi));
	}
	private static Connettore connettore(String nomeApplicativo) {
		Connettore c = new Connettore();
		c.setId(Long.valueOf(readIdConnettoreApplicativo(nomeApplicativo)));
		return c;
	}
	private static final String APPLICATIVO = "__gw_SoggettoInternoTest/gw_TestConnettoreHttpsRisoluzioneDinamica/v1__";

	/** Errore del nodo non raggiungibile e warning degli altri nodi, ciascuno con i propri nodi */
	private static void verificaErroreEWarning(StringBuilder sbError, StringBuilder sbWarning, String valoreDinamico) {
		String esito = sbError.toString();
		Assert.assertTrue("Errore del nodo non raggiungibile atteso: "+esito, esito.contains("("+NODO_KO+") ") && esito.contains("127.0.0.1:1"));
		Assert.assertTrue("Warning degli altri nodi atteso: "+esito, esito.contains("("+NODO_A+", "+NODO_B+") ") && esito.contains(MSG_DINAMICO));
		Assert.assertTrue("Valore '"+valoreDinamico+"' non presente: "+esito, esito.contains(valoreDinamico));
		Assert.assertTrue("Nessun warning separato atteso: "+sbWarning, sbWarning.length()==0);
	}

	@Test
	public void connettoreErroreEWarning() throws Exception {
		StringBuilder sbError = new StringBuilder();
		StringBuilder sbWarning = new StringBuilder();
		checker(NODO_A, NODO_B, NODO_KO).checkErogazione(sbError, sbWarning, true, connettore(APPLICATIVO+"Specific1"), false, false, null, SOGLIA);
		verificaErroreEWarning(sbError, sbWarning, "${header:govway-testsuite-rd-ssl-location}");
	}

	@Test
	public void connettoreSoloWarning() throws Exception {
		// tutti i nodi raggiungibili: solo il warning, senza indicazione dei nodi
		StringBuilder sbError = new StringBuilder();
		StringBuilder sbWarning = new StringBuilder();
		checker(NODO_A, NODO_B).checkErogazione(sbError, sbWarning, true, connettore(APPLICATIVO+"Specific1"), false, false, null, SOGLIA);
		Assert.assertTrue("Nessun errore atteso: "+sbError, sbError.length()==0);
		Assert.assertTrue("Warning atteso: "+sbWarning, sbWarning.toString().contains(MSG_DINAMICO) && !sbWarning.toString().contains("("+NODO_A));
	}

	@Test
	public void connettoreErroreEOk() throws Exception {
		// connettore statico: gli altri nodi danno OK, l'esito contiene solo l'errore del nodo non raggiungibile
		StringBuilder sbError = new StringBuilder();
		StringBuilder sbWarning = new StringBuilder();
		checker(NODO_A, NODO_B, NODO_KO).checkErogazione(sbError, sbWarning, true, connettore(APPLICATIVO+"Specific6"), false, false, null, SOGLIA);
		String esito = sbError.toString();
		Assert.assertTrue("Errore del nodo non raggiungibile atteso: "+esito, esito.startsWith("("+NODO_KO+") "));
		Assert.assertFalse("Nessun warning atteso: "+esito, esito.contains(NODO_A) || esito.contains(MSG_DINAMICO));
		Assert.assertTrue("Nessun warning separato atteso: "+sbWarning, sbWarning.length()==0);
	}

	@Test
	public void messageSecurityErroreEWarning() throws Exception {
		AccordoServizioParteSpecifica asps = new AccordoServizioParteSpecifica();
		asps.setId(Long.valueOf(readIdServizio("TestMessageSecurityRisoluzioneDinamicaWSS")));
		StringBuilder sbError = new StringBuilder();
		StringBuilder sbWarning = new StringBuilder();
		checker(NODO_A, NODO_B, NODO_KO).checkErogazione(sbError, sbWarning, false, (List<Connettore>) null, false, true, asps, SOGLIA);
		verificaErroreEWarning(sbError, sbWarning, "${header:govway-testsuite-ms-dir}/");
	}

	@Test
	public void tokenPolicyErroreEWarning() throws Exception {
		GenericProperties gp = new GenericProperties();
		gp.setNome("RD-Negoziazione-Https");
		StringBuilder sbError = new StringBuilder();
		StringBuilder sbWarning = new StringBuilder();
		checker(NODO_A, NODO_B, NODO_KO).checkTokenPolicyNegoziazione(sbError, sbWarning, true, false, false, gp, SOGLIA);
		verificaErroreEWarning(sbError, sbWarning, "${header:govway-testsuite-rd-ssl-location}");
	}

}
