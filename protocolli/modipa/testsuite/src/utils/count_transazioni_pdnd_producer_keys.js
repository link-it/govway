function count_transazioni_pdnd_producer_keys(soggettoErogatore, kid, minimoAtteso) {

    // Conta le invocazioni GET /producerKeys/{kid} ricevute dall'erogazione 'simulazione-api-pdnd' v3 del soggetto indicato.
    // Se viene indicato 'minimoAtteso' la query viene ripetuta finché il conteggio non lo raggiunge (le transazioni vengono salvate dopo la risposta)
    // o non scade il tempo massimo configurato.

    govwayDbConfig = { 
        username: karate.properties['db_username'],
        password: karate.properties['db_password'],
        url: karate.properties['db_url'],
        driverClassName: karate.properties['db_driverClassName']
     }

    db_sleep_before_read = karate.properties['db_sleep_before_read']
    db_retry_max_total_ms = parseInt(karate.properties['db_retry_max_total_ms'] || '5000')
    db_retry_interval_ms = parseInt(karate.properties['db_retry_interval_ms'] || '500')

    java.lang.Thread.sleep(db_sleep_before_read)
    DbUtils = Java.type('org.openspcoop2.core.protocolli.modipa.testsuite.DbUtils')
    db = new DbUtils(govwayDbConfig)
    dbquery = "select count(*) as tot from transazioni where pdd_ruolo='applicativa' AND nome_soggetto_erogatore='"+soggettoErogatore+"'"+
        " AND nome_servizio='simulazione-api-pdnd' AND versione_servizio=3 AND url_invocazione like '%/producerKeys/"+kid+"%'"
    karate.log("Query: " + dbquery)

    var deadline = java.lang.System.currentTimeMillis() + db_retry_max_total_ms
    while (true) {
        var tot = parseInt(db.readRows(dbquery).get(0).get('TOT') + '')
        if (minimoAtteso == null || tot >= minimoAtteso || java.lang.System.currentTimeMillis() >= deadline) {
            karate.log("Invocazioni /producerKeys/"+kid+" ricevute da '"+soggettoErogatore+"': " + tot)
            return tot
        }
        java.lang.Thread.sleep(db_retry_interval_ms)
    }
}
