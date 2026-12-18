@ignore
Feature: Eliminazione di una generica entità senza verificarne l'esito

# Usata nelle pulizie di fine scenario (afterScenario): la risorsa può non esistere
# se lo scenario si è interrotto prima di crearla o l'ha già eliminata.
# RICHIEDE CHE LA FEATURE CHIAMANTE PASSI I SEGUENTI ARGOMENTI:
#   resourcePath
#   query_params

Scenario: Eliminazione senza verifica

Given url configUrl
And path resourcePath
And header Authorization = govwayConfAuth
And params query_params
When method delete
