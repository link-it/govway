Feature: Testing negoziazione token PDND con client assertion firmata tramite AWS KMS (simulatore sulla porta 8098)

Background:
    * def basic = read('classpath:utils/basic-auth.js')

    * def result = callonce read('classpath:utils/jmx-enable-error-disclosure.feature')
    * configure afterFeature = function(){ karate.call('classpath:utils/jmx-disable-error-disclosure.feature'); }

    * def reset_cache_token = read('classpath:utils/reset-cache-token.feature')

    * def kms = Java.type('org.openspcoop2.core.protocolli.modipa.testsuite.AWSKmsMock')


@negoziazionePdndAWSKMS
Scenario: Test negoziazione PDND ok; keystore dell'applicativo ModI in AWS KMS (chiave 'exampleclient1' con certificato emesso da ExampleCA)

# la token policy 'MODI-NegoziazioneTokenPDND' firma la client assertion con il keystore definito nell'applicativo ModI;
# l'authorization server di test la valida (firma tramite x5c, client_id, iss, sub, aud, purposeId) prima di rilasciare il token
* call reset_cache_token ({ })

Given url govway_base_path + "/rest/out/DemoSoggettoFruitore/DemoSoggettoErogatore/DemoNegoziazioneToken/v1"
And path 'test'
And request read('request.json')
And header Authorization = call basic ({ username: 'AWSKMS-PDND', password: '123456' })
And header govway-testsuite-role = 'undefined'
* eval kms.reset()
When method post
Then status 200
* eval kms.verificaFirma()
And match response == read('request.json')
And match header Authorization == '#notpresent'
And match header Agid-JWT-Signature == '#notpresent'
