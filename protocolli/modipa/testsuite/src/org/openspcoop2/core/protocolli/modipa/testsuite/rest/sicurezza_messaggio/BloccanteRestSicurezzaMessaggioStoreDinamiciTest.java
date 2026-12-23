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
package org.openspcoop2.core.protocolli.modipa.testsuite.rest.sicurezza_messaggio;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.runner.RunWith;
import org.openspcoop2.core.protocolli.modipa.testsuite.ConfigLoader;

import com.intuit.karate.FileUtils;
import com.intuit.karate.KarateOptions;
import com.intuit.karate.junit4.Karate;
import com.intuit.karate.netty.FeatureServer;

/**
 * Keystore e truststore ModI definiti nell'applicativo o ridefiniti nella fruizione/erogazione con parti dinamiche: firma e verifica
 * di richiesta e risposta, negoziazione del token e DPoP, cache dei keystore e verifica dei certificati.
 *
 * @author Andrea Poli (apoli@link.it)
 * @author $Author$
 * @version $Rev$, $Date$
 */
@RunWith(Karate.class)
@KarateOptions(features = {
    "classpath:test/rest/sicurezza-messaggio/storeDinamici.feature"
    })
public class BloccanteRestSicurezzaMessaggioStoreDinamiciTest extends ConfigLoader {

    private static FeatureServer server;
    private static FeatureServer proxy;

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @BeforeClass
    public static void beforeClass() {
        File file = FileUtils.getFileRelativeTo(BloccanteRestSicurezzaMessaggioStoreDinamiciTest.class, "mock.feature");
        server = FeatureServer.start(file, Integer.valueOf(prop.getProperty("http_mock_port")), false, new HashMap<>((Map) prop));

        file = FileUtils.getFileRelativeTo(BloccanteRestSicurezzaMessaggioStoreDinamiciTest.class, "proxy.feature");
        proxy = FeatureServer.start(file, Integer.valueOf(prop.getProperty("http_port")), false, new HashMap<>((Map) prop));
    }

    @AfterClass
    public static void afterClass() {
        proxy.stop();
        server.stop();
    }

}
