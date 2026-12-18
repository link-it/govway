Feature: Fruizioni ModI con sicurezza messaggio applicabile solo alla richiesta, solo alla risposta o secondo criteri personalizzati

# Issue #1878: la console e l'API di configurazione salvano solamente le proprietà delle sezioni (richiesta, risposta)
# a cui è applicabile la sicurezza messaggio dell'API: la lettura (GET .../modi) deve restituire solo quelle sezioni
# e la scrittura non deve richiedere le altre.
# Combinazioni coperte: REST con applicabilità 'qualsiasi', 'richiesta', 'risposta' e 'custom' (richiesta e risposta
# abilitato/disabilitato/custom, dove 'custom' equivale ad applicabile), sia con token locale (riferimento X509 richiesto)
# sia con token PDND; SOAP con applicabilità 'qualsiasi', 'richiesta', 'risposta' con e senza firma degli allegati.
# Le tabelle sono generate a partire dalla matrice delle combinazioni: 'rimuovi' elenca le sezioni non applicabili.

Background:

* call read('classpath:crud_commons.feature')

* def query_param_profilo_modi = {'profilo': 'ModI'}

* def header_firmare_default = read('api_modi_header_firmare_default.json')

* def messaggioSezioneMancante =
"""
function(sezione) {
  return "La sicurezza messaggio dell'API risulta applicabile alla " + sezione + ": è necessario specificare l'elemento '" + sezione + "'";
}
"""

* def rimuoviSezioni =
"""
function(variabile, prefisso, sezioni) {
  karate.forEach(sezioni, function(s) { karate.remove(variabile, prefisso + s); });
}
"""

* def getExpected =
"""
function(protocollo, modi, x509, httpHeaderDefault) {
var expected = modi;
var ric = expected.richiesta != null ? expected.richiesta.sicurezza_messaggio : null;
var ris = expected.risposta != null ? expected.risposta.sicurezza_messaggio : null;
if (protocollo == 'soap') {
  if (ric != null) {
    ric.certificate_chain = ric.certificate_chain != null ? ric.certificate_chain : false
    ric.includi_signature_token = ric.includi_signature_token != null ? ric.includi_signature_token : false
    ric.riferimento_x509 = ric.riferimento_x509 != null ? ric.riferimento_x509 : 'binary-security-token'
    ric.time_to_live = ric.time_to_live != null ? ric.time_to_live : 300
    ric.forma_canonica_xml = ric.forma_canonica_xml != null ? ric.forma_canonica_xml : 'exclusive-canonical-xml-10'
    ric.algoritmo = ric.algoritmo != null ? ric.algoritmo : 'ECDSA-SHA-256'
  }
  if (ris != null) {
    ris.verifica_wsa_to = ris.verifica_wsa_to != null ? ris.verifica_wsa_to : true
  }
}
else {
  if (ric != null) {
    if (x509) {
      ric.riferimento_x509 = ric.riferimento_x509 != null ? ric.riferimento_x509 : 'richiesta'
      ric.certificate_chain = ric.certificate_chain != null ? ric.certificate_chain : false
    }
    ric.time_to_live = ric.time_to_live != null ? ric.time_to_live : 300
    ric.algoritmo = ric.algoritmo != null ? ric.algoritmo : 'RS256'
    ric.header_http_firmare = ric.header_http_firmare != null ? ric.header_http_firmare : httpHeaderDefault.header_http_firmare
  }
  if (ris != null) {
    if (x509) {
      ris.riferimento_x509 = ris.riferimento_x509 != null ? ris.riferimento_x509 : 'richiesta'
    }
    ris.verifica_audience = ris.verifica_audience != null ? ris.verifica_audience : true
  }
}
return expected;
}
"""

# Pulizia eseguita anche quando lo scenario si interrompe: evita residui che farebbero fallire i test successivi
* configure afterScenario =
"""
function() {
  var q = karate.get('query_param_profilo_modi');
  var fk = karate.get('fruizione_key');
  if (fk != null) karate.call('classpath:delete_senza_verifica.feature', { resourcePath: 'fruizioni/' + fk, query_params: q });
  var e = karate.get('erogatore');
  if (e != null) karate.call('classpath:delete_senza_verifica.feature', { resourcePath: 'soggetti/' + e.nome, query_params: q });
  var a = karate.get('api_path');
  if (a != null) karate.call('classpath:delete_senza_verifica.feature', { resourcePath: a, query_params: q });
}
"""



@FruizioneModI_applicabilita_creazione_body_completo
Scenario Outline: Fruizione ModI <protocollo> '<applicabilita>': creazione con entrambe le sezioni, vengono salvate e restituite solo quelle applicabili

	* def api = read('<api>')
	* eval randomize(api, ["nome"])
	* eval api.referente = soggettoDefault
	* def api_path = 'api/' + api.nome + '/' + api.versione
	* def erogatore = read('soggetto_erogatore.json')
	* eval randomize (erogatore, ["nome", "credenziali.username"])

	* def fruizione = read('<fruizione>')
	* eval fruizione.api_nome = api.nome
	* eval fruizione.fruizione_nome = api.nome
	* eval fruizione.api_versione = api.versione
	* eval fruizione.erogatore = erogatore.nome
	* eval fruizione.api_referente = api.referente

	* call create ({ resourcePath: 'api', body: api, query_params: query_param_profilo_modi })
	* call create ({ resourcePath: 'soggetti', body: erogatore })
	* def fruizione_key = fruizione.erogatore + '/' + fruizione.fruizione_nome + '/' + fruizione.api_versione
	* call create ( { resourcePath: 'fruizioni', body: fruizione, key: fruizione_key, query_params: query_param_profilo_modi } )

	* call get ( { resourcePath: 'fruizioni', key: fruizione_key + '/modi', query_params: query_param_profilo_modi } )
	* copy modi = fruizione.modi
	* eval rimuoviSezioni('modi', '$.', <rimuovi>)
	* def expected = getExpected('<protocollo>', modi, <x509>, header_firmare_default)
	* match response.modi == expected

Examples:
|protocollo|applicabilita|api|fruizione|rimuovi|x509|
|rest|locale x509, qualsiasi|api_modi_rest_applicabilita_qualsiasi.json|fruizione_modi_rest.json|[]|true|
|rest|locale x509, richiesta|api_modi_rest_applicabilita_richiesta.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|locale x509, risposta|api_modi_rest_applicabilita_risposta.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric abilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_abilitato.json|fruizione_modi_rest.json|[]|true|
|rest|locale x509, custom ric abilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_disabilitato.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|locale x509, custom ric abilitato ris custom|api_modi_rest_applicabilita_custom_ric_abilitato_ris_custom.json|fruizione_modi_rest.json|[]|true|
|rest|locale x509, custom ric disabilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_abilitato.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric disabilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|fruizione_modi_rest.json|["richiesta","risposta"]|true|
|rest|locale x509, custom ric disabilitato ris custom|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_custom.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric custom ris abilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_abilitato.json|fruizione_modi_rest.json|[]|true|
|rest|locale x509, custom ric custom ris disabilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_disabilitato.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|locale x509, custom ric custom ris custom|api_modi_rest_applicabilita_custom_ric_custom_ris_custom.json|fruizione_modi_rest.json|[]|true|
|rest|pdnd, qualsiasi|api_modi_rest_pdnd_applicabilita_qualsiasi.json|fruizione_modi_rest_apiOAuth.json|[]|false|
|rest|pdnd, richiesta|api_modi_rest_pdnd_applicabilita_richiesta.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, risposta|api_modi_rest_pdnd_applicabilita_risposta.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric abilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|[]|false|
|rest|pdnd, custom ric abilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, custom ric abilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_custom.json|fruizione_modi_rest_apiOAuth.json|[]|false|
|rest|pdnd, custom ric disabilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric disabilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["richiesta","risposta"]|false|
|rest|pdnd, custom ric disabilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_custom.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric custom ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|[]|false|
|rest|pdnd, custom ric custom ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, custom ric custom ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_custom.json|fruizione_modi_rest_apiOAuth.json|[]|false|
|soap|qualsiasi|api_modi_soap_applicabilita_qualsiasi.json|fruizione_modi_soap.json|[]|true|
|soap|qualsiasi firma allegati|api_modi_soap_applicabilita_qualsiasi_firma_allegati.json|fruizione_modi_soap.json|[]|true|
|soap|richiesta|api_modi_soap_applicabilita_richiesta.json|fruizione_modi_soap.json|["risposta"]|true|
|soap|richiesta firma allegati|api_modi_soap_applicabilita_richiesta_firma_allegati.json|fruizione_modi_soap.json|["risposta"]|true|
|soap|risposta|api_modi_soap_applicabilita_risposta.json|fruizione_modi_soap.json|["richiesta"]|true|
|soap|risposta firma allegati|api_modi_soap_applicabilita_risposta_firma_allegati.json|fruizione_modi_soap.json|["richiesta"]|true|
|rest|cliente #1878: pdnd, audit02, keystore token policy, richiesta|api_modi_rest_pdnd_audit02_applicabilita_richiesta.json|fruizione_modi_rest_pdnd_audit02_keystore_token_policy.json|["risposta"]|false|



@FruizioneModI_applicabilita_creazione_body_parziale
Scenario Outline: Fruizione ModI <protocollo> '<applicabilita>': creazione senza le sezioni non applicabili <rimuovi>

	* def api = read('<api>')
	* eval randomize(api, ["nome"])
	* eval api.referente = soggettoDefault
	* def api_path = 'api/' + api.nome + '/' + api.versione
	* def erogatore = read('soggetto_erogatore.json')
	* eval randomize (erogatore, ["nome", "credenziali.username"])

	* def fruizione = read('<fruizione>')
	* eval fruizione.api_nome = api.nome
	* eval fruizione.fruizione_nome = api.nome
	* eval fruizione.api_versione = api.versione
	* eval fruizione.erogatore = erogatore.nome
	* eval fruizione.api_referente = api.referente
	* eval rimuoviSezioni('fruizione', '$.modi.', <rimuovi>)

	* call create ({ resourcePath: 'api', body: api, query_params: query_param_profilo_modi })
	* call create ({ resourcePath: 'soggetti', body: erogatore })
	* def fruizione_key = fruizione.erogatore + '/' + fruizione.fruizione_nome + '/' + fruizione.api_versione
	* call create ( { resourcePath: 'fruizioni', body: fruizione, key: fruizione_key, query_params: query_param_profilo_modi } )

	* call get ( { resourcePath: 'fruizioni', key: fruizione_key + '/modi', query_params: query_param_profilo_modi } )
	* copy modi = fruizione.modi
	* def expected = getExpected('<protocollo>', modi, <x509>, header_firmare_default)
	* match response.modi == expected

Examples:
|protocollo|applicabilita|api|fruizione|rimuovi|x509|
|rest|locale x509, richiesta|api_modi_rest_applicabilita_richiesta.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|locale x509, risposta|api_modi_rest_applicabilita_risposta.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric abilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_disabilitato.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|locale x509, custom ric disabilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_abilitato.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric disabilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|fruizione_modi_rest.json|["richiesta","risposta"]|true|
|rest|locale x509, custom ric disabilitato ris custom|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_custom.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric custom ris disabilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_disabilitato.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|pdnd, richiesta|api_modi_rest_pdnd_applicabilita_richiesta.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, risposta|api_modi_rest_pdnd_applicabilita_risposta.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric abilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, custom ric disabilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric disabilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["richiesta","risposta"]|false|
|rest|pdnd, custom ric disabilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_custom.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric custom ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|soap|richiesta|api_modi_soap_applicabilita_richiesta.json|fruizione_modi_soap.json|["risposta"]|true|
|soap|richiesta firma allegati|api_modi_soap_applicabilita_richiesta_firma_allegati.json|fruizione_modi_soap.json|["risposta"]|true|
|soap|risposta|api_modi_soap_applicabilita_risposta.json|fruizione_modi_soap.json|["richiesta"]|true|
|soap|risposta firma allegati|api_modi_soap_applicabilita_risposta_firma_allegati.json|fruizione_modi_soap.json|["richiesta"]|true|
|rest|cliente #1878: pdnd, audit02, keystore token policy, richiesta|api_modi_rest_pdnd_audit02_applicabilita_richiesta.json|fruizione_modi_rest_pdnd_audit02_keystore_token_policy.json|["risposta"]|false|



@FruizioneModI_applicabilita_aggiornamento_body_parziale
Scenario Outline: Fruizione ModI <protocollo> '<applicabilita>': aggiornamento senza le sezioni non applicabili <rimuovi>

	* def api = read('<api>')
	* eval randomize(api, ["nome"])
	* eval api.referente = soggettoDefault
	* def api_path = 'api/' + api.nome + '/' + api.versione
	* def erogatore = read('soggetto_erogatore.json')
	* eval randomize (erogatore, ["nome", "credenziali.username"])

	* def fruizione = read('<fruizione>')
	* eval fruizione.api_nome = api.nome
	* eval fruizione.fruizione_nome = api.nome
	* eval fruizione.api_versione = api.versione
	* eval fruizione.erogatore = erogatore.nome
	* eval fruizione.api_referente = api.referente

	* call create ({ resourcePath: 'api', body: api, query_params: query_param_profilo_modi })
	* call create ({ resourcePath: 'soggetti', body: erogatore })
	* def fruizione_key = fruizione.erogatore + '/' + fruizione.fruizione_nome + '/' + fruizione.api_versione
	* call create ( { resourcePath: 'fruizioni', body: fruizione, key: fruizione_key, query_params: query_param_profilo_modi } )

	* copy modi_update = fruizione.modi
	* eval rimuoviSezioni('modi_update', '$.', <rimuovi>)
	* call put ( { resourcePath: 'fruizioni/' + fruizione_key + '/modi', body: { modi: modi_update }, query_params: query_param_profilo_modi } )

	* call get ( { resourcePath: 'fruizioni', key: fruizione_key + '/modi', query_params: query_param_profilo_modi } )
	* def expected = getExpected('<protocollo>', modi_update, <x509>, header_firmare_default)
	* match response.modi == expected

Examples:
|protocollo|applicabilita|api|fruizione|rimuovi|x509|
|rest|locale x509, richiesta|api_modi_rest_applicabilita_richiesta.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|locale x509, risposta|api_modi_rest_applicabilita_risposta.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric abilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_disabilitato.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|locale x509, custom ric disabilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_abilitato.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric disabilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|fruizione_modi_rest.json|["richiesta","risposta"]|true|
|rest|locale x509, custom ric disabilitato ris custom|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_custom.json|fruizione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric custom ris disabilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_disabilitato.json|fruizione_modi_rest.json|["risposta"]|true|
|rest|pdnd, richiesta|api_modi_rest_pdnd_applicabilita_richiesta.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, risposta|api_modi_rest_pdnd_applicabilita_risposta.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric abilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, custom ric disabilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric disabilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["richiesta","risposta"]|false|
|rest|pdnd, custom ric disabilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_custom.json|fruizione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric custom ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|["risposta"]|false|
|soap|richiesta|api_modi_soap_applicabilita_richiesta.json|fruizione_modi_soap.json|["risposta"]|true|
|soap|richiesta firma allegati|api_modi_soap_applicabilita_richiesta_firma_allegati.json|fruizione_modi_soap.json|["risposta"]|true|
|soap|risposta|api_modi_soap_applicabilita_risposta.json|fruizione_modi_soap.json|["richiesta"]|true|
|soap|risposta firma allegati|api_modi_soap_applicabilita_risposta_firma_allegati.json|fruizione_modi_soap.json|["richiesta"]|true|
|rest|cliente #1878: pdnd, audit02, keystore token policy, richiesta|api_modi_rest_pdnd_audit02_applicabilita_richiesta.json|fruizione_modi_rest_pdnd_audit02_keystore_token_policy.json|["risposta"]|false|



@FruizioneModI_applicabilita_sezione_applicabile_assente
Scenario Outline: Fruizione ModI <protocollo> '<applicabilita>': creazione senza la sezione applicabile '<sezione_applicabile>' rifiutata

	* def api = read('<api>')
	* eval randomize(api, ["nome"])
	* eval api.referente = soggettoDefault
	* def api_path = 'api/' + api.nome + '/' + api.versione
	* def erogatore = read('soggetto_erogatore.json')
	* eval randomize (erogatore, ["nome", "credenziali.username"])

	* def fruizione = read('<fruizione>')
	* eval fruizione.api_nome = api.nome
	* eval fruizione.fruizione_nome = api.nome
	* eval fruizione.api_versione = api.versione
	* eval fruizione.erogatore = erogatore.nome
	* eval fruizione.api_referente = api.referente
	* remove fruizione $.modi.<sezione_applicabile>

	* call create ({ resourcePath: 'api', body: api, query_params: query_param_profilo_modi })
	* call create ({ resourcePath: 'soggetti', body: erogatore })
	* def fruizione_key = fruizione.erogatore + '/' + fruizione.fruizione_nome + '/' + fruizione.api_versione
	* call create_400 ( { resourcePath: 'fruizioni', body: fruizione, key: fruizione_key, query_params: query_param_profilo_modi } )
	* match response.detail == messaggioSezioneMancante('<sezione_applicabile>')

Examples:
|protocollo|applicabilita|api|fruizione|sezione_applicabile|
|rest|locale x509, qualsiasi|api_modi_rest_applicabilita_qualsiasi.json|fruizione_modi_rest.json|richiesta|
|rest|locale x509, qualsiasi|api_modi_rest_applicabilita_qualsiasi.json|fruizione_modi_rest.json|risposta|
|rest|locale x509, richiesta|api_modi_rest_applicabilita_richiesta.json|fruizione_modi_rest.json|richiesta|
|rest|locale x509, risposta|api_modi_rest_applicabilita_risposta.json|fruizione_modi_rest.json|risposta|
|rest|locale x509, custom ric abilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_abilitato.json|fruizione_modi_rest.json|richiesta|
|rest|locale x509, custom ric abilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_abilitato.json|fruizione_modi_rest.json|risposta|
|rest|locale x509, custom ric abilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_disabilitato.json|fruizione_modi_rest.json|richiesta|
|rest|locale x509, custom ric abilitato ris custom|api_modi_rest_applicabilita_custom_ric_abilitato_ris_custom.json|fruizione_modi_rest.json|richiesta|
|rest|locale x509, custom ric abilitato ris custom|api_modi_rest_applicabilita_custom_ric_abilitato_ris_custom.json|fruizione_modi_rest.json|risposta|
|rest|locale x509, custom ric disabilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_abilitato.json|fruizione_modi_rest.json|risposta|
|rest|locale x509, custom ric disabilitato ris custom|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_custom.json|fruizione_modi_rest.json|risposta|
|rest|locale x509, custom ric custom ris abilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_abilitato.json|fruizione_modi_rest.json|richiesta|
|rest|locale x509, custom ric custom ris abilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_abilitato.json|fruizione_modi_rest.json|risposta|
|rest|locale x509, custom ric custom ris disabilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_disabilitato.json|fruizione_modi_rest.json|richiesta|
|rest|locale x509, custom ric custom ris custom|api_modi_rest_applicabilita_custom_ric_custom_ris_custom.json|fruizione_modi_rest.json|richiesta|
|rest|locale x509, custom ric custom ris custom|api_modi_rest_applicabilita_custom_ric_custom_ris_custom.json|fruizione_modi_rest.json|risposta|
|rest|pdnd, qualsiasi|api_modi_rest_pdnd_applicabilita_qualsiasi.json|fruizione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, qualsiasi|api_modi_rest_pdnd_applicabilita_qualsiasi.json|fruizione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, richiesta|api_modi_rest_pdnd_applicabilita_richiesta.json|fruizione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, risposta|api_modi_rest_pdnd_applicabilita_risposta.json|fruizione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric abilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric abilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric abilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric abilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_custom.json|fruizione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric abilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_custom.json|fruizione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric disabilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric disabilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_custom.json|fruizione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric custom ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric custom ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_abilitato.json|fruizione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric custom ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_disabilitato.json|fruizione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric custom ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_custom.json|fruizione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric custom ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_custom.json|fruizione_modi_rest_apiOAuth.json|risposta|
|soap|qualsiasi|api_modi_soap_applicabilita_qualsiasi.json|fruizione_modi_soap.json|richiesta|
|soap|qualsiasi|api_modi_soap_applicabilita_qualsiasi.json|fruizione_modi_soap.json|risposta|
|soap|qualsiasi firma allegati|api_modi_soap_applicabilita_qualsiasi_firma_allegati.json|fruizione_modi_soap.json|richiesta|
|soap|qualsiasi firma allegati|api_modi_soap_applicabilita_qualsiasi_firma_allegati.json|fruizione_modi_soap.json|risposta|
|soap|richiesta|api_modi_soap_applicabilita_richiesta.json|fruizione_modi_soap.json|richiesta|
|soap|richiesta firma allegati|api_modi_soap_applicabilita_richiesta_firma_allegati.json|fruizione_modi_soap.json|richiesta|
|soap|risposta|api_modi_soap_applicabilita_risposta.json|fruizione_modi_soap.json|risposta|
|soap|risposta firma allegati|api_modi_soap_applicabilita_risposta_firma_allegati.json|fruizione_modi_soap.json|risposta|
|rest|cliente #1878: pdnd, audit02, keystore token policy, richiesta|api_modi_rest_pdnd_audit02_applicabilita_richiesta.json|fruizione_modi_rest_pdnd_audit02_keystore_token_policy.json|richiesta|
