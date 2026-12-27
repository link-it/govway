Feature: Recupero delle chiavi dalla PDND (API v3) con un remote store multitenant

# Remote store 'PDNDSimulatoRecuperoInfoClientApiV3Multitenant':
# - soggetto principale: http://localhost:8080/govway/rest/in/DemoSoggettoErogatore/simulazione-api-pdnd/v3/keys
# - tenant DemoSoggettoErogatore2: http://localhost:8080/govway/rest/in/DemoSoggettoErogatore2/simulazione-api-pdnd/v3/keys
#   L'erogazione 'simulazione-api-pdnd' v3 del tenant accetta solo le invocazioni con gli header e i parametri della url del tenant.
#
# Le chiavi vengono richieste dall'erogazione 'TestRecuperoInformazioniPDNDIntegrity' v3 di DemoSoggettoErogatore2 (tenant)
# per validare il token di integrità firmato dall'applicativo fruitore.
#
# Comportamento del simulatore PDND v3 del tenant:
# - /keys/{kid} risponde con '{"clientId":..., "jwk":{...}}', come la PDND v3;
# - /keys/KID-MultitenantApplicativoBlockingIDA01ExampleClient3 e /keys/KID-MultitenantApplicativoBlockingJWK falliscono: la chiave va cercata tra le chiavi server (/producerKeys);
# - /producerKeys/KID-MultitenantApplicativoBlockingJWK fallisce: la chiave non esiste;
# - /keys/KID-ApplicativoBlockingIDA01 risponde con un campo 'jwk' che non contiene una chiave pubblica (mancano 'kty', 'n' ed 'e').
# Lo scenario @chiaveSalvataConWrapper sostituisce sul database una chiave già salvata con l'intera risposta della PDND v3, per verificare che venga recuperata nuovamente.
# Il simulatore PDND v3 del soggetto principale non restituisce da /producerKeys le chiavi 'KID-Multitenant*', come la PDND quando è invocata da un ente diverso.

Background:
    * def basic = read('classpath:utils/basic-auth.js')

    * def result = callonce read('classpath:utils/jmx-enable-error-disclosure.feature')
    * configure afterFeature = function(){ karate.call('classpath:utils/jmx-disable-error-disclosure.feature'); }

    # informazioni PDND (client e organizzazioni) lasciate da feature o esecuzioni precedenti: vedi utils/pulizia-informazioni-pdnd.feature
    * def pulizia_informazioni_pdnd = callonce read('classpath:utils/pulizia-informazioni-pdnd.feature')

    * def clean_remote_store_key_store = read('classpath:utils/clean_remote_store_key_store.js')
    * def get_remote_store_key_store = read('classpath:utils/get_remote_store_key_store.js')
    * def count_transazioni_pdnd_producer_keys = read('classpath:utils/count_transazioni_pdnd_producer_keys.js')
    * def set_remote_store_key_store = read('classpath:utils/set_remote_store_key_store.js')
    * def get_diagnostico = read('classpath:utils/get_diagnostico.js')
    * def reset_cache = read('classpath:utils/reset-cache.feature')

    * def store = 'PDNDSimulatoRecuperoInfoClientApiV3Multitenant'
    * def url_fruizione = govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore2/TestRecuperoInformazioniPDNDIntegrity/v3"
    * def audience = 'DemoSoggettoErogatore2/TestRecuperoInformazioniPDNDIntegrity/v3'



@chiaveClientTenant
Scenario: La chiave recuperata da /keys del tenant deve essere salvata senza il wrapper 'clientId'/'jwk' della PDND v3

* def kid = 'KID-MultitenantApplicativoBlockingIDA01'
* eval clean_remote_store_key_store(kid, store)
* eval clean_remote_store_key_store('KID-ExampleServer', store)
* call reset_cache { cache_name: 'Keystore' }

Given url url_fruizione
And path 'test'
And request read('request.json')
And header Authorization = call basic ({ username: 'MultitenantApplicativoBlockingIDA01', password: 'MultitenantApplicativoBlockingIDA01' })
And header simulazionepdnd-username = 'MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-password = 'MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-purposeId = 'purposeId-MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-audience = audience
When method post
* karate.log("Risposta: ", response)

# La chiave del client salvata nella cache PDND deve essere la JWK estratta con '$.jwk', non l'intera risposta della PDND
* def chiave = get_remote_store_key_store(kid, store)
* match chiave !contains '"jwk"'
* match chiave contains '"kty"'

* match responseStatus == 200
* match response == read('request.json')

# Anche la chiave del server (KID-ExampleServer), usata dalla fruizione per validare la risposta, deve essere salvata senza wrapper
* def chiaveServer = get_remote_store_key_store('KID-ExampleServer', store)
* match chiaveServer !contains '"jwk"'
* match chiaveServer contains '"kty"'



@chiaveServerTenant
Scenario: Se la chiave non è tra quelle dei client del tenant, il fallback su /producerKeys deve usare la PDND e le credenziali del tenant

* def kid = 'KID-MultitenantApplicativoBlockingIDA01ExampleClient3'
* eval clean_remote_store_key_store(kid, store)
* call reset_cache { cache_name: 'Keystore' }

* def producerKeysTenantPrima = count_transazioni_pdnd_producer_keys('DemoSoggettoErogatore2', kid, null)
* def producerKeysPrincipalePrima = count_transazioni_pdnd_producer_keys('DemoSoggettoErogatore', kid, null)

Given url url_fruizione
And path 'test'
And request read('request.json')
And header Authorization = call basic ({ username: 'MultitenantApplicativoBlockingIDA01ExampleClient3', password: 'MultitenantApplicativoBlockingIDA01ExampleClient3' })
And header simulazionepdnd-username = 'MultitenantApplicativoBlockingIDA01ExampleClient3'
And header simulazionepdnd-password = 'MultitenantApplicativoBlockingIDA01ExampleClient3'
And header simulazionepdnd-purposeId = 'purposeId-MultitenantApplicativoBlockingIDA01ExampleClient3'
And header simulazionepdnd-audience = audience
When method post
* karate.log("Risposta: ", response)

# /producerKeys deve essere invocato sulla PDND del tenant e non su quella del soggetto principale
* def producerKeysTenantAttese = producerKeysTenantPrima + 1
* def producerKeysTenantDopo = count_transazioni_pdnd_producer_keys('DemoSoggettoErogatore2', kid, producerKeysTenantAttese)
# confronto numerico JavaScript: il conteggio letto dal DB è un intero, il valore atteso calcolato in JavaScript un decimale
* assert producerKeysTenantDopo == producerKeysTenantAttese
* def producerKeysPrincipaleDopo = count_transazioni_pdnd_producer_keys('DemoSoggettoErogatore', kid, null)
* match producerKeysPrincipaleDopo == producerKeysPrincipalePrima

* def chiave = get_remote_store_key_store(kid, store)
* match chiave !contains '"jwk"'
* match chiave contains '"kty"'

* match responseStatus == 200
* match response == read('request.json')



@chiaveNonTrovataTenant
Scenario: Se la chiave non si trova né su /keys né su /producerKeys, l'errore deve riportare l'esito di entrambe le chiamate

* def kid = 'KID-MultitenantApplicativoBlockingJWK'
* eval clean_remote_store_key_store(kid, store)
* call reset_cache { cache_name: 'Keystore' }

Given url url_fruizione
And path 'test'
And request read('request.json')
And header Authorization = call basic ({ username: 'MultitenantApplicativoBlockingJWK', password: 'MultitenantApplicativoBlockingJWK' })
And header simulazionepdnd-username = 'MultitenantApplicativoBlockingJWK'
And header simulazionepdnd-password = 'MultitenantApplicativoBlockingJWK'
And header simulazionepdnd-purposeId = 'purposeId-MultitenantApplicativoBlockingJWK'
And header simulazionepdnd-audience = audience
When method post
* karate.log("Risposta: ", response)
* match responseStatus == 400

* def tid = responseHeaders['GovWay-Transaction-ID-EROGAZIONE'][0]
* def result = get_diagnostico(tid, 'producerKeys/'+kid)
* karate.log("Diagnostico: ", result[0].MESSAGGIO)
# l'errore della chiamata a /keys non deve essere perso
* match result[0].MESSAGGIO contains '/DemoSoggettoErogatore2/simulazione-api-pdnd/v3/keys/'+kid
* match result[0].MESSAGGIO contains '/DemoSoggettoErogatore2/simulazione-api-pdnd/v3/producerKeys/'+kid

* def chiave = get_remote_store_key_store(kid, store)
* match chiave == ''



@chiaveNonValidaTenant
Scenario: Una risposta della PDND che non contiene una chiave pubblica valida deve produrre un errore chiaro e non deve essere salvata

* def kid = 'KID-ApplicativoBlockingIDA01'
* eval clean_remote_store_key_store(kid, store)
* call reset_cache { cache_name: 'Keystore' }

Given url url_fruizione
And path 'test'
And request read('request.json')
And header Authorization = call basic ({ username: 'ApplicativoBlockingIDA01', password: 'ApplicativoBlockingIDA01' })
And header simulazionepdnd-username = 'ApplicativoBlockingIDA01'
And header simulazionepdnd-password = 'ApplicativoBlockingIDA01'
And header simulazionepdnd-purposeId = 'purposeId-ApplicativoBlockingIDA01'
And header simulazionepdnd-audience = audience
When method post
* karate.log("Risposta: ", response)

# la chiave non valida non deve finire nella cache PDND
* def chiave = get_remote_store_key_store(kid, store)
* match chiave == ''

* match responseStatus == 400
* def tid = responseHeaders['GovWay-Transaction-ID-EROGAZIONE'][0]
* def result = get_diagnostico(tid, 'INTEGRITY%della richiesta fallita')
* karate.log("Diagnostico: ", result[0].MESSAGGIO)
* match result[0].MESSAGGIO !contains 'getAlgorithm'
* match result[0].MESSAGGIO !contains 'error: null'
* match result[0].MESSAGGIO contains kid



@chiaveSalvataConWrapper
Scenario: Una chiave salvata sul database con il wrapper 'clientId'/'jwk' (es. prima della correzione) deve essere recuperata nuovamente e corretta

* def kid = 'KID-MultitenantApplicativoBlockingIDA01'
* eval clean_remote_store_key_store(kid, store)
* call reset_cache { cache_name: 'Keystore' }

# prima invocazione: la chiave viene recuperata e salvata correttamente
Given url url_fruizione
And path 'test'
And request read('request.json')
And header Authorization = call basic ({ username: 'MultitenantApplicativoBlockingIDA01', password: 'MultitenantApplicativoBlockingIDA01' })
And header simulazionepdnd-username = 'MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-password = 'MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-purposeId = 'purposeId-MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-audience = audience
When method post
Then status 200
* def chiave = get_remote_store_key_store(kid, store)
* match chiave !contains '"jwk"'
* match chiave contains '"kty"'

# la chiave salvata viene sostituita con l'intera risposta della PDND v3, come avveniva prima della correzione;
# viene svuotata anche la cache in memoria, in modo che la chiave venga letta dal database
* def chiaveConWrapper = '{"clientId":"client-id-non-disponibile-in-questa-trasformazione","jwk":' + chiave + '}'
* def righe = set_remote_store_key_store(kid, store, chiaveConWrapper)
* match righe == 1
* def chiaveSalvata = get_remote_store_key_store(kid, store)
* match chiaveSalvata contains '"jwk"'
* call reset_cache { cache_name: 'Keystore' }

# seconda invocazione: la chiave salvata non è utilizzabile, deve essere recuperata nuovamente e aggiornata sul database
Given url url_fruizione
And path 'test'
And request read('request.json')
And header Authorization = call basic ({ username: 'MultitenantApplicativoBlockingIDA01', password: 'MultitenantApplicativoBlockingIDA01' })
And header simulazionepdnd-username = 'MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-password = 'MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-purposeId = 'purposeId-MultitenantApplicativoBlockingIDA01'
And header simulazionepdnd-audience = audience
When method post
* karate.log("Risposta: ", response)

* def chiaveCorretta = get_remote_store_key_store(kid, store)
* match chiaveCorretta !contains '"jwk"'
* match chiaveCorretta contains '"kty"'

* match responseStatus == 200
* match response == read('request.json')
