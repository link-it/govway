Feature: Testing DPOP con prova DPoP firmata tramite AWS KMS (simulatore sulla porta 8098)

Background:
    * def basic = read('classpath:utils/basic-auth.js')
    * def check_traccia = read('check-tracce/check-traccia.feature')
    * def check_traccia_sub_iss_client_notpresent = read('check-tracce/check-traccia_sub_iss_clientid_notpresent.feature')
    * def decode_token = read('classpath:utils/decode-token.js')

    * def reset_cache_token = read('classpath:utils/reset-cache-token.feature')

    * def result = callonce read('classpath:utils/jmx-enable-error-disclosure.feature')
    * configure afterFeature = function(){ karate.call('classpath:utils/jmx-disable-error-disclosure.feature'); }
    
    * def get_diagnostico = read('classpath:utils/get_diagnostico.js')

    * def kms = Java.type('org.openspcoop2.core.protocolli.modipa.testsuite.AWSKmsMock')


@applicativoAWSKMS
Scenario Outline: Test negoziazione ok; chiave DPoP dell'applicativo in AWS KMS (RS256 con la chiave 'client1', ES256 con la chiave EC 'es256')

* call reset_cache_token ({ })

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/<tipo-test>/v1"
And path '<azione>'
And request read('request.json')
And header Authorization = call basic ({ username: '<username>', password: '<password>' })
And header Content-Type = 'application/json; charset=UTF-8'
* eval kms.reset()
When method post
Then status 200
* eval kms.verificaFirma()
And match response == read('request.json')
And match header Authorization == '#notpresent'
And match header Agid-JWT-Signature == '#notpresent'

* def tidfruizione = responseHeaders['GovWay-Transaction-ID'][0]
* def result = get_diagnostico(tidfruizione, "DPoP backend proof generato") 
* match result[0].MESSAGGIO contains "DPoP backend proof generato"

* def tiderogazione = responseHeaders['GovWay-Peer-Transaction-ID'][0]
* def result = get_diagnostico(tiderogazione, "Validazione del DPoP token effettuata con successo") 
* match result[0].MESSAGGIO contains "Validazione del DPoP token effettuata con successo"

Examples:
| tipo-test | azione | username | password |
| DemoNegoziazioneTokenDPoP-RS256-DefinitoApplicativo-AWSKMS | base | Fruitore-DPoP-RS256-UnicaChiaveDPoP-AWSKMS | 123456 |
| DemoNegoziazioneTokenDPoP-ES256-DefinitoApplicativo-AWSKMS | base | Fruitore-DPoP-ES256-UnicaChiaveDPoP-AWSKMS | 123456 |



@fruizioneAWSKMS
Scenario Outline: Test negoziazione ok; chiave DPoP della fruizione in AWS KMS (RS256 con la chiave 'client1', ES256 con la chiave EC 'es256')

* call reset_cache_token ({ })

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/<tipo-test>/v1"
And path '<azione>'
And request read('request.json')
And header Content-Type = 'application/json; charset=UTF-8'
* eval kms.reset()
When method post
Then status 200
* eval kms.verificaFirma()
And match response == read('request.json')
And match header Authorization == '#notpresent'
And match header Agid-JWT-Signature == '#notpresent'

* def tidfruizione = responseHeaders['GovWay-Transaction-ID'][0]
* def result = get_diagnostico(tidfruizione, "DPoP backend proof generato") 
* match result[0].MESSAGGIO contains "DPoP backend proof generato"

* def tiderogazione = responseHeaders['GovWay-Peer-Transaction-ID'][0]
* def result = get_diagnostico(tiderogazione, "Validazione del DPoP token effettuata con successo") 
* match result[0].MESSAGGIO contains "Validazione del DPoP token effettuata con successo"

Examples:
| tipo-test | azione |
| DemoNegoziazioneTokenDPoP-RS256-DefinitoFruizioneRidefinito-AWSKMS | base |
| DemoNegoziazioneTokenDPoP-ES256-DefinitoFruizioneRidefinito-AWSKMS | base |



@fruizioneAWSKMSChiaveDisabilitata
Scenario: Chiave DPoP EC disabilitata in AWS KMS: la generazione della prova DPoP fallisce e il diagnostico riporta l'errore KMS

* call reset_cache_token ({ })

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/DemoNegoziazioneTokenDPoP-ES256-DefinitoFruizioneRidefinito-AWSKMS/v1"
And path 'base'
And request read('request.json')
And header Content-Type = 'application/json; charset=UTF-8'
* eval kms.setChiaveDisabilitata(kms.KEY_ES256, true)
When method post
* eval kms.setChiaveDisabilitata(kms.KEY_ES256, false)
Then match responseStatus != 200

* def tidfruizione = responseHeaders['GovWay-Transaction-ID'][0]
* def result = get_diagnostico(tidfruizione, "DisabledException")
* match result[0].MESSAGGIO contains "alias/govway-test-es256"
