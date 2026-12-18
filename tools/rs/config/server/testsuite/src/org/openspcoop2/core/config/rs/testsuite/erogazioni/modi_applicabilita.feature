Feature: Erogazioni ModI con sicurezza messaggio applicabile solo alla richiesta, solo alla risposta o secondo criteri personalizzati

# Issue #1878: la console e l'API di configurazione salvano solamente le proprietà delle sezioni (richiesta, risposta)
# a cui è applicabile la sicurezza messaggio dell'API: la lettura (GET .../modi) deve restituire solo quelle sezioni
# e la scrittura non deve richiedere le altre.
# Combinazioni coperte: REST con applicabilità 'qualsiasi', 'richiesta', 'risposta' e 'custom' (richiesta e risposta
# abilitato/disabilitato/custom, dove 'custom' equivale ad applicabile), sia con token locale (riferimento X509 richiesto)
# sia con token PDND; SOAP con applicabilità 'qualsiasi', 'richiesta', 'risposta' con e senza firma degli allegati.
# Le tabelle sono generate a partire dalla matrice delle combinazioni: 'rimuovi' elenca le sezioni non applicabili.
# Il nome dell'erogazione è quello (casuale) dell'API anche per SOAP, per non andare in conflitto con altre erogazioni dello stesso servizio.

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
var ris = expected.risposta != null ? expected.risposta.sicurezza_messaggio : null;
if (ris != null) {
  if (protocollo == 'soap') {
    ris.certificate_chain = ris.certificate_chain != null ? ris.certificate_chain : false
    ris.includi_signature_token = ris.includi_signature_token != null ? ris.includi_signature_token : false
    ris.riferimento_x509 = ris.riferimento_x509 != null ? ris.riferimento_x509 : 'binary-security-token'
    ris.time_to_live = ris.time_to_live != null ? ris.time_to_live : 300
    ris.forma_canonica_xml = ris.forma_canonica_xml != null ? ris.forma_canonica_xml : 'exclusive-canonical-xml-10'
    ris.algoritmo = ris.algoritmo != null ? ris.algoritmo : 'ECDSA-SHA-256'
  }
  else {
    if (x509) {
      ris.riferimento_x509 = ris.riferimento_x509 != null ? ris.riferimento_x509 : 'richiesta'
      ris.certificate_chain = ris.certificate_chain != null ? ris.certificate_chain : false
    }
    ris.time_to_live = ris.time_to_live != null ? ris.time_to_live : 300
    ris.algoritmo = ris.algoritmo != null ? ris.algoritmo : 'RS256'
    ris.header_http_firmare = ris.header_http_firmare != null ? ris.header_http_firmare : httpHeaderDefault.header_http_firmare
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
  var ek = karate.get('erogazione_key');
  if (ek != null) karate.call('classpath:delete_senza_verifica.feature', { resourcePath: 'erogazioni/' + ek, query_params: q });
  var a = karate.get('api_path');
  if (a != null) karate.call('classpath:delete_senza_verifica.feature', { resourcePath: a, query_params: q });
}
"""



@ErogazioneModI_applicabilita_creazione_body_completo
Scenario Outline: Erogazione ModI <protocollo> '<applicabilita>': creazione con entrambe le sezioni, vengono salvate e restituite solo quelle applicabili

	* def api = read('<api>')
	* eval randomize(api, ["nome"])
	* eval api.referente = soggettoDefault
	* def api_path = 'api/' + api.nome + '/' + api.versione

	* def erogazione = read('<erogazione>')
	* eval erogazione.erogazione_nome = api.nome
	* eval erogazione.api_nome = api.nome
	* eval erogazione.api_versione = api.versione

	* call create ({ resourcePath: 'api', body: api, query_params: query_param_profilo_modi })
	* def erogazione_key = erogazione.erogazione_nome + '/' + erogazione.api_versione
	* call create ( { resourcePath: 'erogazioni', body: erogazione, key: erogazione_key, query_params: query_param_profilo_modi } )

	* call get ( { resourcePath: 'erogazioni', key: erogazione_key + '/modi', query_params: query_param_profilo_modi } )
	* copy modi = erogazione.modi
	* eval rimuoviSezioni('modi', '$.', <rimuovi>)
	* def expected = getExpected('<protocollo>', modi, <x509>, header_firmare_default)
	* match response.modi == expected

Examples:
|protocollo|applicabilita|api|erogazione|rimuovi|x509|
|rest|locale x509, qualsiasi|api_modi_rest_applicabilita_qualsiasi.json|erogazione_modi_rest.json|[]|true|
|rest|locale x509, richiesta|api_modi_rest_applicabilita_richiesta.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|locale x509, risposta|api_modi_rest_applicabilita_risposta.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric abilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_abilitato.json|erogazione_modi_rest.json|[]|true|
|rest|locale x509, custom ric abilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_disabilitato.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|locale x509, custom ric abilitato ris custom|api_modi_rest_applicabilita_custom_ric_abilitato_ris_custom.json|erogazione_modi_rest.json|[]|true|
|rest|locale x509, custom ric disabilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_abilitato.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric disabilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|erogazione_modi_rest.json|["richiesta","risposta"]|true|
|rest|locale x509, custom ric disabilitato ris custom|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_custom.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric custom ris abilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_abilitato.json|erogazione_modi_rest.json|[]|true|
|rest|locale x509, custom ric custom ris disabilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_disabilitato.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|locale x509, custom ric custom ris custom|api_modi_rest_applicabilita_custom_ric_custom_ris_custom.json|erogazione_modi_rest.json|[]|true|
|rest|pdnd, qualsiasi|api_modi_rest_pdnd_applicabilita_qualsiasi.json|erogazione_modi_rest_apiOAuth.json|[]|false|
|rest|pdnd, richiesta|api_modi_rest_pdnd_applicabilita_richiesta.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, risposta|api_modi_rest_pdnd_applicabilita_risposta.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric abilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|[]|false|
|rest|pdnd, custom ric abilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, custom ric abilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_custom.json|erogazione_modi_rest_apiOAuth.json|[]|false|
|rest|pdnd, custom ric disabilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric disabilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["richiesta","risposta"]|false|
|rest|pdnd, custom ric disabilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_custom.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric custom ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|[]|false|
|rest|pdnd, custom ric custom ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, custom ric custom ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_custom.json|erogazione_modi_rest_apiOAuth.json|[]|false|
|soap|qualsiasi|api_modi_soap_applicabilita_qualsiasi.json|erogazione_modi_soap.json|[]|true|
|soap|qualsiasi firma allegati|api_modi_soap_applicabilita_qualsiasi_firma_allegati.json|erogazione_modi_soap.json|[]|true|
|soap|richiesta|api_modi_soap_applicabilita_richiesta.json|erogazione_modi_soap.json|["risposta"]|true|
|soap|richiesta firma allegati|api_modi_soap_applicabilita_richiesta_firma_allegati.json|erogazione_modi_soap.json|["risposta"]|true|
|soap|risposta|api_modi_soap_applicabilita_risposta.json|erogazione_modi_soap.json|["richiesta"]|true|
|soap|risposta firma allegati|api_modi_soap_applicabilita_risposta_firma_allegati.json|erogazione_modi_soap.json|["richiesta"]|true|



@ErogazioneModI_applicabilita_creazione_body_parziale
Scenario Outline: Erogazione ModI <protocollo> '<applicabilita>': creazione senza le sezioni non applicabili <rimuovi>

	* def api = read('<api>')
	* eval randomize(api, ["nome"])
	* eval api.referente = soggettoDefault
	* def api_path = 'api/' + api.nome + '/' + api.versione

	* def erogazione = read('<erogazione>')
	* eval erogazione.erogazione_nome = api.nome
	* eval erogazione.api_nome = api.nome
	* eval erogazione.api_versione = api.versione
	* eval rimuoviSezioni('erogazione', '$.modi.', <rimuovi>)

	* call create ({ resourcePath: 'api', body: api, query_params: query_param_profilo_modi })
	* def erogazione_key = erogazione.erogazione_nome + '/' + erogazione.api_versione
	* call create ( { resourcePath: 'erogazioni', body: erogazione, key: erogazione_key, query_params: query_param_profilo_modi } )

	* call get ( { resourcePath: 'erogazioni', key: erogazione_key + '/modi', query_params: query_param_profilo_modi } )
	* copy modi = erogazione.modi
	* def expected = getExpected('<protocollo>', modi, <x509>, header_firmare_default)
	* match response.modi == expected

Examples:
|protocollo|applicabilita|api|erogazione|rimuovi|x509|
|rest|locale x509, richiesta|api_modi_rest_applicabilita_richiesta.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|locale x509, risposta|api_modi_rest_applicabilita_risposta.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric abilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_disabilitato.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|locale x509, custom ric disabilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_abilitato.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric disabilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|erogazione_modi_rest.json|["richiesta","risposta"]|true|
|rest|locale x509, custom ric disabilitato ris custom|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_custom.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric custom ris disabilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_disabilitato.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|pdnd, richiesta|api_modi_rest_pdnd_applicabilita_richiesta.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, risposta|api_modi_rest_pdnd_applicabilita_risposta.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric abilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, custom ric disabilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric disabilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["richiesta","risposta"]|false|
|rest|pdnd, custom ric disabilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_custom.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric custom ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|soap|richiesta|api_modi_soap_applicabilita_richiesta.json|erogazione_modi_soap.json|["risposta"]|true|
|soap|richiesta firma allegati|api_modi_soap_applicabilita_richiesta_firma_allegati.json|erogazione_modi_soap.json|["risposta"]|true|
|soap|risposta|api_modi_soap_applicabilita_risposta.json|erogazione_modi_soap.json|["richiesta"]|true|
|soap|risposta firma allegati|api_modi_soap_applicabilita_risposta_firma_allegati.json|erogazione_modi_soap.json|["richiesta"]|true|



@ErogazioneModI_applicabilita_aggiornamento_body_parziale
Scenario Outline: Erogazione ModI <protocollo> '<applicabilita>': aggiornamento senza le sezioni non applicabili <rimuovi>

	* def api = read('<api>')
	* eval randomize(api, ["nome"])
	* eval api.referente = soggettoDefault
	* def api_path = 'api/' + api.nome + '/' + api.versione

	* def erogazione = read('<erogazione>')
	* eval erogazione.erogazione_nome = api.nome
	* eval erogazione.api_nome = api.nome
	* eval erogazione.api_versione = api.versione

	* call create ({ resourcePath: 'api', body: api, query_params: query_param_profilo_modi })
	* def erogazione_key = erogazione.erogazione_nome + '/' + erogazione.api_versione
	* call create ( { resourcePath: 'erogazioni', body: erogazione, key: erogazione_key, query_params: query_param_profilo_modi } )

	* copy modi_update = erogazione.modi
	* eval rimuoviSezioni('modi_update', '$.', <rimuovi>)
	* call put ( { resourcePath: 'erogazioni/' + erogazione_key + '/modi', body: { modi: modi_update }, query_params: query_param_profilo_modi } )

	* call get ( { resourcePath: 'erogazioni', key: erogazione_key + '/modi', query_params: query_param_profilo_modi } )
	* def expected = getExpected('<protocollo>', modi_update, <x509>, header_firmare_default)
	* match response.modi == expected

Examples:
|protocollo|applicabilita|api|erogazione|rimuovi|x509|
|rest|locale x509, richiesta|api_modi_rest_applicabilita_richiesta.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|locale x509, risposta|api_modi_rest_applicabilita_risposta.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric abilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_disabilitato.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|locale x509, custom ric disabilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_abilitato.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric disabilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|erogazione_modi_rest.json|["richiesta","risposta"]|true|
|rest|locale x509, custom ric disabilitato ris custom|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_custom.json|erogazione_modi_rest.json|["richiesta"]|true|
|rest|locale x509, custom ric custom ris disabilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_disabilitato.json|erogazione_modi_rest.json|["risposta"]|true|
|rest|pdnd, richiesta|api_modi_rest_pdnd_applicabilita_richiesta.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, risposta|api_modi_rest_pdnd_applicabilita_risposta.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric abilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|rest|pdnd, custom ric disabilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric disabilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["richiesta","risposta"]|false|
|rest|pdnd, custom ric disabilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_custom.json|erogazione_modi_rest_apiOAuth.json|["richiesta"]|false|
|rest|pdnd, custom ric custom ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|["risposta"]|false|
|soap|richiesta|api_modi_soap_applicabilita_richiesta.json|erogazione_modi_soap.json|["risposta"]|true|
|soap|richiesta firma allegati|api_modi_soap_applicabilita_richiesta_firma_allegati.json|erogazione_modi_soap.json|["risposta"]|true|
|soap|risposta|api_modi_soap_applicabilita_risposta.json|erogazione_modi_soap.json|["richiesta"]|true|
|soap|risposta firma allegati|api_modi_soap_applicabilita_risposta_firma_allegati.json|erogazione_modi_soap.json|["richiesta"]|true|



@ErogazioneModI_applicabilita_sezione_applicabile_assente
Scenario Outline: Erogazione ModI <protocollo> '<applicabilita>': creazione senza la sezione applicabile '<sezione_applicabile>' rifiutata

	* def api = read('<api>')
	* eval randomize(api, ["nome"])
	* eval api.referente = soggettoDefault
	* def api_path = 'api/' + api.nome + '/' + api.versione

	* def erogazione = read('<erogazione>')
	* eval erogazione.erogazione_nome = api.nome
	* eval erogazione.api_nome = api.nome
	* eval erogazione.api_versione = api.versione
	* remove erogazione $.modi.<sezione_applicabile>

	* call create ({ resourcePath: 'api', body: api, query_params: query_param_profilo_modi })
	* def erogazione_key = erogazione.erogazione_nome + '/' + erogazione.api_versione
	* call create_400 ( { resourcePath: 'erogazioni', body: erogazione, key: erogazione_key, query_params: query_param_profilo_modi } )
	* match response.detail == messaggioSezioneMancante('<sezione_applicabile>')

Examples:
|protocollo|applicabilita|api|erogazione|sezione_applicabile|
|rest|locale x509, qualsiasi|api_modi_rest_applicabilita_qualsiasi.json|erogazione_modi_rest.json|richiesta|
|rest|locale x509, qualsiasi|api_modi_rest_applicabilita_qualsiasi.json|erogazione_modi_rest.json|risposta|
|rest|locale x509, richiesta|api_modi_rest_applicabilita_richiesta.json|erogazione_modi_rest.json|richiesta|
|rest|locale x509, risposta|api_modi_rest_applicabilita_risposta.json|erogazione_modi_rest.json|risposta|
|rest|locale x509, custom ric abilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_abilitato.json|erogazione_modi_rest.json|richiesta|
|rest|locale x509, custom ric abilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_abilitato.json|erogazione_modi_rest.json|risposta|
|rest|locale x509, custom ric abilitato ris disabilitato|api_modi_rest_applicabilita_custom_ric_abilitato_ris_disabilitato.json|erogazione_modi_rest.json|richiesta|
|rest|locale x509, custom ric abilitato ris custom|api_modi_rest_applicabilita_custom_ric_abilitato_ris_custom.json|erogazione_modi_rest.json|richiesta|
|rest|locale x509, custom ric abilitato ris custom|api_modi_rest_applicabilita_custom_ric_abilitato_ris_custom.json|erogazione_modi_rest.json|risposta|
|rest|locale x509, custom ric disabilitato ris abilitato|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_abilitato.json|erogazione_modi_rest.json|risposta|
|rest|locale x509, custom ric disabilitato ris custom|api_modi_rest_applicabilita_custom_ric_disabilitato_ris_custom.json|erogazione_modi_rest.json|risposta|
|rest|locale x509, custom ric custom ris abilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_abilitato.json|erogazione_modi_rest.json|richiesta|
|rest|locale x509, custom ric custom ris abilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_abilitato.json|erogazione_modi_rest.json|risposta|
|rest|locale x509, custom ric custom ris disabilitato|api_modi_rest_applicabilita_custom_ric_custom_ris_disabilitato.json|erogazione_modi_rest.json|richiesta|
|rest|locale x509, custom ric custom ris custom|api_modi_rest_applicabilita_custom_ric_custom_ris_custom.json|erogazione_modi_rest.json|richiesta|
|rest|locale x509, custom ric custom ris custom|api_modi_rest_applicabilita_custom_ric_custom_ris_custom.json|erogazione_modi_rest.json|risposta|
|rest|pdnd, qualsiasi|api_modi_rest_pdnd_applicabilita_qualsiasi.json|erogazione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, qualsiasi|api_modi_rest_pdnd_applicabilita_qualsiasi.json|erogazione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, richiesta|api_modi_rest_pdnd_applicabilita_richiesta.json|erogazione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, risposta|api_modi_rest_pdnd_applicabilita_risposta.json|erogazione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric abilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric abilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric abilitato ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric abilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_custom.json|erogazione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric abilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_abilitato_ris_custom.json|erogazione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric disabilitato ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric disabilitato ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_disabilitato_ris_custom.json|erogazione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric custom ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric custom ris abilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_abilitato.json|erogazione_modi_rest_apiOAuth.json|risposta|
|rest|pdnd, custom ric custom ris disabilitato|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_disabilitato.json|erogazione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric custom ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_custom.json|erogazione_modi_rest_apiOAuth.json|richiesta|
|rest|pdnd, custom ric custom ris custom|api_modi_rest_pdnd_applicabilita_custom_ric_custom_ris_custom.json|erogazione_modi_rest_apiOAuth.json|risposta|
|soap|qualsiasi|api_modi_soap_applicabilita_qualsiasi.json|erogazione_modi_soap.json|richiesta|
|soap|qualsiasi|api_modi_soap_applicabilita_qualsiasi.json|erogazione_modi_soap.json|risposta|
|soap|qualsiasi firma allegati|api_modi_soap_applicabilita_qualsiasi_firma_allegati.json|erogazione_modi_soap.json|richiesta|
|soap|qualsiasi firma allegati|api_modi_soap_applicabilita_qualsiasi_firma_allegati.json|erogazione_modi_soap.json|risposta|
|soap|richiesta|api_modi_soap_applicabilita_richiesta.json|erogazione_modi_soap.json|richiesta|
|soap|richiesta firma allegati|api_modi_soap_applicabilita_richiesta_firma_allegati.json|erogazione_modi_soap.json|richiesta|
|soap|risposta|api_modi_soap_applicabilita_risposta.json|erogazione_modi_soap.json|risposta|
|soap|risposta firma allegati|api_modi_soap_applicabilita_risposta_firma_allegati.json|erogazione_modi_soap.json|risposta|
