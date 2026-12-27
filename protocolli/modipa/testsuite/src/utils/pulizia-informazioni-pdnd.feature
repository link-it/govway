Feature: Pulizia delle informazioni sui client e sulle organizzazioni recuperate dalla PDND

# Prerequisito delle feature che verificano le informazioni recuperate dalla PDND (getInformazioniPdnd*.feature), da richiamare con 'callonce'.
# Le informazioni sul client e sulla sua organizzazione vengono salvate da GovWay nelle voci 'ClientId--<clientId>' dei remote store
# e mantenute nella cache dei keystore: voci lasciate da feature o esecuzioni precedenti verrebbero riutilizzate al posto di quelle
# restituite dal simulatore PDND. Le feature vengono eseguite in sequenza, per cui la pulizia non interferisce con altri test.

Scenario: Pulizia delle informazioni PDND salvate e della cache dei keystore

* def basic = read('classpath:utils/basic-auth.js')
* def clean_remote_store_key = read('classpath:utils/remote_store_key.js')
* eval clean_remote_store_key_like('ClientId--%')

* def credenziali = ({ username: jmx_username, password: jmx_password })
Given url govway_base_path + "/check?methodName=resetCache&resourceName=Keystore"
And header Authorization = call basic (credenziali)
When method get
Then status 200
