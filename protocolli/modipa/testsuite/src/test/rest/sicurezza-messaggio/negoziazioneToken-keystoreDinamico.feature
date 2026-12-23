Feature: Testing negoziazione token con keystore della token policy definito con parti dinamiche

# La fruizione 'DemoNegoziazioneTokenKeystoreDinamico' utilizza il keystore della token policy 'MODI-NegoziazioneTokenPDND-KeystoreDinamico'
# sia per firmare la client assertion (negoziazione) sia per la sicurezza messaggio ModI (ModIImbustamento).
# Il path del keystore è definito tramite l'header 'govway-testsuite-modi-keystore' e viene risolto per ogni richiesta.

Background:
    * def basic = read('classpath:utils/basic-auth.js')
    * def get_diagnostici = read('classpath:utils/get_diagnostici.js')
    * def credenziali = ({ username: jmx_username, password: jmx_password })

    * def result = callonce read('classpath:utils/jmx-enable-error-disclosure.feature')

    # copie del keystore ExampleClient1.p12 riferite tramite l'header
    * def keystoreA = '/tmp/govway-testsuite-modi-keystore-a.p12'
    * def keystoreB = '/tmp/govway-testsuite-modi-keystore-b.p12'
    * def keystoreInesistente = '/tmp/govway-testsuite-modi-keystore-inesistente.p12'
    * def copia =
    """
    function(dest) {
        var Files = Java.type('java.nio.file.Files');
        var Paths = Java.type('java.nio.file.Paths');
        var StandardCopyOption = Java.type('java.nio.file.StandardCopyOption');
        Files.copy(Paths.get('/etc/govway/keys/xca/ExampleClient1.p12'), Paths.get(dest), StandardCopyOption.REPLACE_EXISTING);
        // GovWay potrebbe essere eseguito con un utente diverso da quello della testsuite
        Paths.get(dest).toFile().setReadable(true, false);
    }
    """
    * eval copia(keystoreA)
    * eval copia(keystoreB)
    * configure afterFeature =
    """
    function() {
        var Files = Java.type('java.nio.file.Files');
        var Paths = Java.type('java.nio.file.Paths');
        Files.deleteIfExists(Paths.get('/tmp/govway-testsuite-modi-keystore-a.p12'));
        Files.deleteIfExists(Paths.get('/tmp/govway-testsuite-modi-keystore-b.p12'));
        karate.call('classpath:utils/jmx-disable-error-disclosure.feature');
    }
    """

    * def check = function(risorsa, metodo, id){ return karate.call('classpath:test/rest/sicurezza-messaggio/negoziazioneToken-keystoreDinamico-check.feature', { risorsa: risorsa, metodo: metodo, id: id }).esito }
    * def db = function(query){ var DbUtils = Java.type('org.openspcoop2.core.protocolli.modipa.testsuite.DbUtils'); return new DbUtils({ username: karate.properties['db_username'], password: karate.properties['db_password'], url: karate.properties['db_url'], driverClassName: karate.properties['db_driverClassName'] }).readValue(query) + '' }
    * def idFruizione = function(servizio){ return db("select f.id from servizi_fruitori f, servizi s, soggetti sog where f.id_servizio=s.id and f.id_soggetto=sog.id and s.nome_servizio='" + servizio + "' and sog.nome_soggetto='DemoSoggettoFruitore'") }


@keystoreDinamicoOk
Scenario Outline: Negoziazione e sicurezza messaggio ModI con il keystore della token policy risolto dall'header (<keystore>)

* call read('classpath:utils/reset-cache-token.feature')

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/DemoNegoziazioneTokenKeystoreDinamico/v1"
And path 'test'
And request read('request.json')
And header govway-testsuite-role = 'undefined'
And header tiponegoziazionetest = 'Fruizione03ViaTokenPolicy'
And header govway-testsuite-modi-keystore = <keystore>
When method post
Then status 200
And match response == read('request.json')

# la cache dei keystore contiene il path risolto e non il template
Given url govway_base_path + "/check?resourceName=Keystore&methodName=listKeysCache"
And header Authorization = call basic (credenziali)
When method get
Then status 200
And match response contains <keystore>
And match response !contains '${header:'

Examples:
| keystore |
| keystoreA |
| keystoreB |


@keystoreDinamicoKo
Scenario: Keystore della token policy risolto dall'header su un path inesistente

* call read('classpath:utils/reset-cache-token.feature')

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/DemoNegoziazioneTokenKeystoreDinamico/v1"
And path 'test'
And request read('request.json')
And header govway-testsuite-role = 'undefined'
And header tiponegoziazionetest = 'Fruizione03ViaTokenPolicy'
And header govway-testsuite-modi-keystore = keystoreInesistente
When method post
Then match responseStatus != 200

* def tid = responseHeaders['GovWay-Transaction-ID'][0]
* def result = get_diagnostici(tid)
* def messaggi = karate.map(result, function(r){ return r.MESSAGGIO + '' })
* def trovati = karate.filter(messaggi, function(m){ return m.indexOf(keystoreInesistente) >= 0 })
* assert trovati.length > 0


@verificaCertificati
Scenario: Verifica dei certificati (operazioni JMX utilizzate dalla console e dagli allarmi) delle configurazioni ModI con la token policy

# keystore della token policy definito con parti dinamiche: non verificabile
* def esito = check('ConfigurazionePdD', 'checkCertificatiSignedJwtTokenPolicyNegoziazione', 'MODI-NegoziazioneTokenPDND-KeystoreDinamico')
* match esito contains 'WARN'
* match esito contains '${header:govway-testsuite-modi-keystore}'
* match esito contains 'contiene parti dinamiche risolte a runtime: la verifica non è effettuabile'

# keystore dell'applicativo e della fruizione ModI: la verifica viene effettuata sull'applicativo e sulla fruizione
* def esito = check('ConfigurazionePdD', 'checkCertificatiSignedJwtTokenPolicyNegoziazione', 'MODI-NegoziazioneTokenPDND-KeystoreDinamico-Applicativo')
* match esito contains "la validazione dei certificati verrà effettuata su ogni singolo applicativo"
* def esito = check('ConfigurazionePdD', 'checkCertificatiSignedJwtTokenPolicyNegoziazione', 'MODI-NegoziazioneTokenPDND-KeystoreDinamico-Fruizione')
* match esito contains "la validazione dei certificati verrà effettuata sulla fruizione"

# fruizione con il keystore definito nella token policy: nessun keystore ModI da verificare sulla fruizione
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIFruizioneById', idFruizione('DemoNegoziazioneTokenKeystoreDinamico'))
* match esito == 'OK'

# keystore ModI statici dell'applicativo e della fruizione (regressione)
* def idApplicativo = db("select id from servizi_applicativi where nome='ApplicativoBlockingIDA01-CredenzialePrincipal'")
* def esito = check('ConfigurazionePdD', 'checkCertificatoModIApplicativoById', idApplicativo)
* match esito == 'OK'
* def esito = check('AccessoRegistroServizi', 'checkCertificatiModIFruizioneById', idFruizione('DemoNegoziazioneTokenFruizioneKeystoreRidefinitoSicurezzaMessaggio_policy2'))
* match esito == 'OK'
