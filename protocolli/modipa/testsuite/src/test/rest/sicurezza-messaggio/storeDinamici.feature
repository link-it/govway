Feature: Testing keystore e truststore ModI definiti con parti dinamiche

# Keystore e truststore ModI definiti nell'applicativo o ridefiniti nella fruizione/erogazione con il path indicato tramite header:
# - RestModIStoreDinamici: keystore della fruizione (firma della richiesta) e dell'erogazione (firma della risposta);
# - RestModIStoreDinamiciApplicativo: keystore dell'applicativo (firma della richiesta), truststore della fruizione (verifica della risposta)
#   e dell'erogazione (verifica della richiesta);
# - DemoNegoziazioneTokenFruizioneStoreDinamico: keystore della fruizione ModI utilizzato dalla negoziazione del token e dalla firma ModI;
# - DemoNegoziazioneTokenDPoP-ES256-StoreDinamico: keystore DPoP ridefinito nella fruizione.

Background:
    * def basic = read('classpath:utils/basic-auth.js')
    * def get_diagnostici = read('classpath:utils/get_diagnostici.js')
    * def get_diagnostico = read('classpath:utils/get_diagnostico.js')
    * def credenziali = ({ username: jmx_username, password: jmx_password })

    * def result = callonce read('classpath:utils/jmx-enable-error-disclosure.feature')

    # copie dei keystore e truststore riferite tramite gli header
    * def dir = '/tmp/govway-testsuite-modi-store-'
    * def copia =
    """
    function(src, dest) {
        var Files = Java.type('java.nio.file.Files');
        var Paths = Java.type('java.nio.file.Paths');
        var StandardCopyOption = Java.type('java.nio.file.StandardCopyOption');
        Files.copy(Paths.get(src), Paths.get(dest), StandardCopyOption.REPLACE_EXISTING);
        // GovWay potrebbe essere eseguito con un utente diverso da quello della testsuite
        Paths.get(dest).toFile().setReadable(true, false);
        return dest;
    }
    """
    * def clientA = copia('/etc/govway/keys/xca/ExampleClient1.p12', dir + 'client-a.p12')
    * def clientB = copia('/etc/govway/keys/xca/ExampleClient1.p12', dir + 'client-b.p12')
    * def serverA = copia('/etc/govway/keys/xca/ExampleServer.p12', dir + 'server-a.p12')
    * def serverB = copia('/etc/govway/keys/xca/ExampleServer.p12', dir + 'server-b.p12')
    * def trustA = copia('/etc/govway/keys/xca/trustStore_ca.jks', dir + 'trust-a.jks')
    * def trustB = copia('/etc/govway/keys/xca/trustStore_ca.jks', dir + 'trust-b.jks')
    * def dpopA = copia('/etc/govway/keys/keyPair-test-es256_pkcs8_encrypted_private.pem', dir + 'dpop-a.pem')
    * def dpopB = copia('/etc/govway/keys/keyPair-test-es256_pkcs8_encrypted_private.pem', dir + 'dpop-b.pem')
    * def inesistente = function(nome){ return dir + 'inesistente-' + nome }
    * configure afterFeature =
    """
    function() {
        var Files = Java.type('java.nio.file.Files');
        var Paths = Java.type('java.nio.file.Paths');
        var nomi = ['client-a.p12','client-b.p12','server-a.p12','server-b.p12','trust-a.jks','trust-b.jks','dpop-a.pem','dpop-b.pem'];
        for (var i = 0; i < nomi.length; i++) {
            Files.deleteIfExists(Paths.get('/tmp/govway-testsuite-modi-store-' + nomi[i]));
        }
        karate.call('classpath:utils/jmx-disable-error-disclosure.feature');
    }
    """

    * def check = function(risorsa, metodo, id){ return karate.call('classpath:test/rest/sicurezza-messaggio/negoziazioneToken-keystoreDinamico-check.feature', { risorsa: risorsa, metodo: metodo, id: id }).esito }
    * def db = function(query){ var DbUtils = Java.type('org.openspcoop2.core.protocolli.modipa.testsuite.DbUtils'); return new DbUtils({ username: karate.properties['db_username'], password: karate.properties['db_password'], url: karate.properties['db_url'], driverClassName: karate.properties['db_driverClassName'] }).readValue(query) + '' }
    * def idFruizione = function(servizio){ return db("select f.id from servizi_fruitori f, servizi s, soggetti sog where f.id_servizio=s.id and f.id_soggetto=sog.id and s.nome_servizio='" + servizio + "' and sog.nome_soggetto='DemoSoggettoFruitore'") }
    * def idErogazione = function(servizio){ return db("select s.id from servizi s, soggetti sog where s.id_soggetto=sog.id and s.nome_servizio='" + servizio + "' and sog.nome_soggetto='DemoSoggettoErogatore'") }
    * def idApplicativo = function(nome){ return db("select id from servizi_applicativi where nome='" + nome + "'") }

    # diagnostici di errore della fruizione e dell'erogazione (peer) che riportano il path risolto
    * def diagnosticoConPath =
    """
    function(headers, path) {
        var ids = [ headers['GovWay-Transaction-ID'][0] ];
        if (headers['GovWay-Peer-Transaction-ID']) {
            ids.push(headers['GovWay-Peer-Transaction-ID'][0]);
        }
        for (var i = 0; i < ids.length; i++) {
            var rows = get_diagnostici(ids[i]);
            for (var j = 0; j < rows.size(); j++) {
                if ((rows.get(j).MESSAGGIO + '').indexOf(path) >= 0) {
                    return true;
                }
            }
        }
        return false;
    }
    """
    # la cache dei keystore contiene i path risolti e nessun template
    * def chiaviKeystore = function(){ return karate.call('classpath:test/rest/sicurezza-messaggio/storeDinamici-cache.feature').chiavi }


@keystoreFruizioneErogazione
Scenario Outline: Keystore della fruizione (firma della richiesta) e dell'erogazione (firma della risposta) risolti dagli header (<client>, <server>)

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/RestModIStoreDinamici/v1"
And path 'sempre'
And header govway-testsuite-modi-fruizione-keystore = <client>
And header govway-testsuite-modi-erogazione-keystore = <server>
When method get
Then status 200

* def chiavi = chiaviKeystore()
* match chiavi contains <client>
* match chiavi contains <server>
* match chiavi !contains '${header:'

Examples:
| client | server |
| clientA | serverA |
| clientB | serverB |


@keystoreFruizioneErogazioneInesistente
Scenario Outline: Keystore <tipo> risolto dall'header su un path inesistente

* def path = inesistente('<tipo>.p12')
Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/RestModIStoreDinamici/v1"
And path 'sempre'
And header govway-testsuite-modi-fruizione-keystore = '<tipo>' == 'fruizione' ? path : clientA
And header govway-testsuite-modi-erogazione-keystore = '<tipo>' == 'erogazione' ? path : serverA
When method get
Then match responseStatus != 200
* assert diagnosticoConPath(responseHeaders, path)

Examples:
| tipo |
| fruizione |
| erogazione |


@applicativoTruststore
Scenario Outline: Keystore dell'applicativo e truststore di fruizione ed erogazione risolti dagli header (<client>, <trust>)

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/RestModIStoreDinamiciApplicativo/v1"
And path 'sempre'
And header Authorization = call basic ({ username: 'ApplicativoModIStoreDinamici', password: 'ApplicativoBlockingIDA01' })
And header govway-testsuite-modi-applicativo-keystore = <client>
And header govway-testsuite-modi-fruizione-truststore = <trust>
And header govway-testsuite-modi-erogazione-truststore = <trust>
When method get
Then status 200

* def chiavi = chiaviKeystore()
* match chiavi contains <client>
* match chiavi contains <trust>
* match chiavi !contains '${header:'

Examples:
| client | trust |
| clientA | trustA |
| clientB | trustB |


@applicativoTruststoreInesistente
Scenario Outline: <descrizione> risolto dall'header su un path inesistente

* def path = inesistente('<tipo>')
Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/RestModIStoreDinamiciApplicativo/v1"
And path 'sempre'
And header Authorization = call basic ({ username: 'ApplicativoModIStoreDinamici', password: 'ApplicativoBlockingIDA01' })
And header govway-testsuite-modi-applicativo-keystore = '<tipo>' == 'applicativo-keystore.p12' ? path : clientA
And header govway-testsuite-modi-fruizione-truststore = '<tipo>' == 'fruizione-truststore.jks' ? path : trustA
And header govway-testsuite-modi-erogazione-truststore = '<tipo>' == 'erogazione-truststore.jks' ? path : trustA
When method get
Then match responseStatus != 200
* assert diagnosticoConPath(responseHeaders, path)

Examples:
| tipo | descrizione |
| applicativo-keystore.p12 | Keystore dell'applicativo |
| erogazione-truststore.jks | Truststore dell'erogazione (verifica della richiesta) |
| fruizione-truststore.jks | Truststore della fruizione (verifica della risposta) |


@negoziazioneKeystoreFruizione
Scenario Outline: Keystore della fruizione ModI utilizzato dalla negoziazione e dalla firma ModI risolto dall'header (<keystore>)

* call read('classpath:utils/reset-cache-token.feature')

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/DemoNegoziazioneTokenFruizioneStoreDinamico/v1"
And path 'test'
And request read('request.json')
And header govway-testsuite-role = 'undefined'
And header tiponegoziazionetest = 'FruizioneKeystoreRidefinitoSicurezzaMessaggio'
And header govway-testsuite-modi-fruizione-keystore = <keystore>
When method post
Then status 200
And match response == read('request.json')

* def chiavi = chiaviKeystore()
* match chiavi contains <keystore>
* match chiavi !contains '${header:'

Examples:
| keystore |
| clientA |
| clientB |


@negoziazioneKeystoreFruizioneInesistente
Scenario: Keystore della fruizione ModI utilizzato dalla negoziazione risolto dall'header su un path inesistente

* call read('classpath:utils/reset-cache-token.feature')
* def path = inesistente('negoziazione-fruizione.p12')

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/DemoNegoziazioneTokenFruizioneStoreDinamico/v1"
And path 'test'
And request read('request.json')
And header govway-testsuite-role = 'undefined'
And header tiponegoziazionetest = 'FruizioneKeystoreRidefinitoSicurezzaMessaggio'
And header govway-testsuite-modi-fruizione-keystore = path
When method post
Then match responseStatus != 200
* assert diagnosticoConPath(responseHeaders, path)


@dpopKeystoreFruizione
Scenario Outline: Keystore DPoP ridefinito nella fruizione risolto dall'header (<keystore>)

* call read('classpath:utils/reset-cache-token.feature')

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/DemoNegoziazioneTokenDPoP-ES256-StoreDinamico/v1"
And path 'base'
And request read('request.json')
And header Content-Type = 'application/json; charset=UTF-8'
And header govway-testsuite-modi-dpop-keystore = <keystore>
When method post
Then status 200
And match response == read('request.json')

* def tidfruizione = responseHeaders['GovWay-Transaction-ID'][0]
* def result = get_diagnostico(tidfruizione, "DPoP backend proof generato")
* match result[0].MESSAGGIO contains "DPoP backend proof generato"
* def tiderogazione = responseHeaders['GovWay-Peer-Transaction-ID'][0]
* def result = get_diagnostico(tiderogazione, "Validazione del DPoP token effettuata con successo")
* match result[0].MESSAGGIO contains "Validazione del DPoP token effettuata con successo"

* def chiavi = chiaviKeystore()
* match chiavi contains <keystore>
* match chiavi !contains '${header:'

Examples:
| keystore |
| dpopA |
| dpopB |


@dpopKeystoreFruizioneInesistente
Scenario: Keystore DPoP ridefinito nella fruizione risolto dall'header su un path inesistente

* call read('classpath:utils/reset-cache-token.feature')
* def path = inesistente('dpop.pem')

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/DemoNegoziazioneTokenDPoP-ES256-StoreDinamico/v1"
And path 'base'
And request read('request.json')
And header Content-Type = 'application/json; charset=UTF-8'
And header govway-testsuite-modi-dpop-keystore = path
When method post
Then match responseStatus != 200
* assert diagnosticoConPath(responseHeaders, path)


@verificaCertificati
Scenario: Verifica dei certificati (operazioni JMX utilizzate dalla console e dagli allarmi) dei keystore e truststore ModI con parti dinamiche

* def dinamico = 'contiene parti dinamiche risolte a runtime: la verifica non è effettuabile'

# keystore della fruizione (firma della richiesta)
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIFruizioneById', idFruizione('RestModIStoreDinamici'))
* match esito contains 'WARN'
* match esito contains '${header:govway-testsuite-modi-fruizione-keystore}'
* match esito contains dinamico

# keystore dell'erogazione (firma della risposta)
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIErogazioneById', idErogazione('RestModIStoreDinamici'))
* match esito contains 'WARN'
* match esito contains '${header:govway-testsuite-modi-erogazione-keystore}'
* match esito contains dinamico

# truststore della fruizione (verifica della risposta); il keystore è quello dell'applicativo
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIFruizioneById', idFruizione('RestModIStoreDinamiciApplicativo'))
* match esito contains 'WARN'
* match esito contains '${header:govway-testsuite-modi-fruizione-truststore}'
* match esito contains dinamico

# truststore dell'erogazione (verifica della richiesta); il keystore dell'erogazione è statico
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIErogazioneById', idErogazione('RestModIStoreDinamiciApplicativo'))
* match esito contains 'WARN'
* match esito contains '${header:govway-testsuite-modi-erogazione-truststore}'
* match esito contains dinamico

# keystore dell'applicativo
* def esito = check('ConfigurazionePdD', 'checkCertificatoModIApplicativoById', idApplicativo('ApplicativoModIStoreDinamici'))
* match esito contains 'WARN'
* match esito contains '${header:govway-testsuite-modi-applicativo-keystore}'
* match esito contains dinamico

# keystore della fruizione ModI utilizzato dalla negoziazione
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIFruizioneById', idFruizione('DemoNegoziazioneTokenFruizioneStoreDinamico'))
* match esito contains 'WARN'
* match esito contains '${header:govway-testsuite-modi-fruizione-keystore}'

# keystore DPoP ridefinito nella fruizione
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIFruizioneById', idFruizione('DemoNegoziazioneTokenDPoP-ES256-StoreDinamico'))
* match esito contains 'WARN'
* match esito contains '${header:govway-testsuite-modi-dpop-keystore}'

# stesse configurazioni con keystore e truststore statici (regressione)
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIFruizioneById', idFruizione('RestBlockingIDAR03IntegrityPayloadVuoto'))
* match esito == 'OK'
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIErogazioneById', idErogazione('RestBlockingIDAR03IntegrityPayloadVuoto'))
* match esito == 'OK'
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIFruizioneById', idFruizione('DemoNegoziazioneTokenFruizioneKeystoreRidefinitoSicurezzaMessaggio'))
* match esito == 'OK'
* def esito = check('ConfigurazionePdD', 'checkCertificatoModIApplicativoById', idApplicativo('ApplicativoBlockingIDA01-CredenzialePrincipal'))
* match esito == 'OK'
