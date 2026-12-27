function clean_remote_store_key(kid) {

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
    dbquery = "delete from remote_store_key where kid='"+kid+"'"
    var n = db.update(dbquery);
    karate.log("Update (row:"+n+"): " + dbquery)
}

function get_remote_store_key(kid) {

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
    dbquery = "select * from remote_store_key where kid='"+kid+"'"
    //karate.log("Query: " + dbquery)
    return db.readRows(dbquery);
}

function clean_remote_store_key_client_id_prefix(cid) {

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
    dbquery = "delete from remote_store_key where kid='ClientId--"+cid+"'"
    var n = db.update(dbquery);
    karate.log("Update (row:"+n+"): " + dbquery)
}

function get_remote_store_key_client_id_prefix(cid) {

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
    dbquery = "select * from remote_store_key where kid='ClientId--"+cid+"'"
    //karate.log("Query: " + dbquery)
    return db.readRows(dbquery);
}
function clean_remote_store_key_like(pattern) {
    // Elimina, da tutti i remote store, le voci il cui kid corrisponde al pattern indicato (sintassi LIKE)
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
    dbquery = "delete from remote_store_key where kid like '"+pattern+"'"
    var n = db.update(dbquery);
    karate.log("Update (row:"+n+"): " + dbquery)
    return n
}
