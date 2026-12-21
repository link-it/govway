function set_remote_store_key_store(kid, storeName, content) {

    // Sovrascrive il contenuto della chiave salvata per lo store indicato (es. per simulare una chiave salvata non correttamente)

    govwayDbConfig = { 
        username: karate.properties['db_username'],
        password: karate.properties['db_password'],
        url: karate.properties['db_url'],
        driverClassName: karate.properties['db_driverClassName']
     }

    db_sleep_before_read = karate.properties['db_sleep_before_read']
    
    java.lang.Thread.sleep(db_sleep_before_read)
    DbUtils = Java.type('org.openspcoop2.core.protocolli.modipa.testsuite.DbUtils')
    db = new DbUtils(govwayDbConfig)
    // il contenuto viene passato come parametro binario per essere compatibile con tutti i database (BLOB/bytea)
    var bytes = new java.lang.String(content).getBytes('UTF-8')
    dbquery = "update remote_store_key set content_key=? where kid='"+kid+"' AND id_remote_store IN (select id from remote_store where nome='"+storeName+"')"
    var n = db.update(dbquery, bytes);
    karate.log("Update (row:"+n+"): " + dbquery)
    return n
}
