function clean_remote_store_key_store(kid, storeName) {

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
    // viene eliminata solamente la chiave salvata per lo store indicato
    dbquery = "delete from remote_store_key where kid='"+kid+"' AND id_remote_store IN (select id from remote_store where nome='"+storeName+"')"
    var n = db.update(dbquery);
    karate.log("Update (row:"+n+"): " + dbquery)
}
