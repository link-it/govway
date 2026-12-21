function get_remote_store_key_store(kid, storeName) {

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
    dbquery = "select content_key from remote_store_key where kid='"+kid+"' AND id_remote_store IN (select id from remote_store where nome='"+storeName+"')"
    karate.log("Query: " + dbquery)
    var rows = db.readRows(dbquery);
    // ritorna il contenuto della chiave salvata come stringa, o una stringa vuota se la chiave non è stata salvata
    if (rows.size() == 0 || rows.get(0).get('CONTENT_KEY') == null) {
        return '';
    }
    var content = new java.lang.String(rows.get(0).get('CONTENT_KEY'), 'UTF-8') + '';
    karate.log("Chiave '"+kid+"' dello store '"+storeName+"': " + content)
    return content;
}
