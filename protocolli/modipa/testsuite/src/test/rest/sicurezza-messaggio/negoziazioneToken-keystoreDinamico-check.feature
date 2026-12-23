@ignore
Feature: Invocazione di una operazione JMX di verifica dei certificati

Scenario: Verifica dei certificati

* def basic = read('classpath:utils/basic-auth.js')
Given url govway_base_path + "/check"
And param resourceName = risorsa
And param methodName = metodo
And param paramValue = id
And param paramValue2 = '1'
And header Authorization = call basic ({ username: jmx_username, password: jmx_password })
When method get
Then status 200
* def esito = response + ''
