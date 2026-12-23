@ignore
Feature: Chiavi presenti nella cache dei keystore

Scenario: Chiavi presenti nella cache dei keystore

* def basic = read('classpath:utils/basic-auth.js')
Given url govway_base_path + "/check"
And param resourceName = 'Keystore'
And param methodName = 'listKeysCache'
And header Authorization = call basic ({ username: jmx_username, password: jmx_password })
When method get
Then status 200
* def chiavi = response + ''
