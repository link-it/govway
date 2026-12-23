.. _scenari_monitoraggio_metriche:

Metriche
========

Oltre alla consultazione delle singole transazioni, Govway espone delle metriche aggregate sul traffico gestito (numero di richieste per esito, latenze, dimensione dei messaggi) e sullo stato del gateway, nel formato Prometheus, sull'endpoint '/govway/metrics'. Le metriche disponibili sono descritte nella sezione :ref:`osservabilitaMetriche` del manuale della Console di Gestione.

Nell'ambiente degli scenari l'esposizione è già abilitata, tramite il file 'data/govway/etc/govway_local.observability.properties' presente nella cartella di destinazione dell'ambiente:

   ::

        observability.collectors=prometheus
        observability.collector.prometheus.type=prometheus
        observability.metrics.system-metrics.enabled=true

Le metriche esposte vengono raccolte ogni 15 secondi dal servizio 'prometheus' e visualizzate tramite la dashboard "GovWay - Metriche" del servizio 'grafana'. Le modalità di accesso alle due console sono descritte nella sezione :ref:`scenari_ambiente_avvio`.

Per popolare le metriche è sufficiente inviare delle richieste a Govway, ad esempio eseguendo più volte le richieste dello scenario :ref:`scenari_erogazione_pubblica` e quelle dello scenario :ref:`scenari_erogazione_oauth` (comprese quelle prive di token, che terminano con errore). Per generare un traffico continuo è possibile utilizzare la funzionalità 'Run collection' di Postman, indicando un numero di iterazioni e un ritardo tra le richieste.

.. note::

	Le metriche sul traffico sono calcolate come tassi e percentili sugli ultimi minuti: i grafici si popolano qualche decina di secondi dopo l'invio delle prime richieste e tornano a zero alcuni minuti dopo l'ultima.

**Dashboard Grafana**

La dashboard "GovWay - Metriche" (:numref:`grafana_dashboard_fig`) presenta, per l'intervallo temporale selezionato in alto a destra (per default gli ultimi 30 minuti, con aggiornamento ogni 10 secondi):

- *Richieste/s*, *Latenza p95 (fase total)* ed *Errori (KO)/s*: i valori correnti del numero di richieste al secondo, del tempo di risposta entro cui si conclude il 95% delle richieste e del numero di richieste al secondo terminate con errore;

- *Richieste al secondo per esito*: l'andamento delle richieste distinte per classe di esito ('OK' = completate con successo, 'KO' = terminate con errore, 'FAULT' = fault applicativo restituito dal backend);

- *Latenza richieste (fase total)*: l'andamento del tempo di risposta complessivo (50°, 95° e 99° percentile);

- *Dimensione messaggi p95 per direzione*: la dimensione dei messaggi, distinta tra richiesta e risposta, in ingresso e in uscita da Govway;

- *Memoria JVM usata per area*: l'occupazione di memoria della JVM su cui è in esecuzione Govway;

- *Richieste per servizio "<nome>"*: le richieste al secondo ricevute dal servizio, distinte per codice di esito di Govway e status HTTP restituito al client. Il pannello è ripetuto per ciascun servizio che produce metriche di dettaglio; i servizi visualizzati si scelgono con il filtro 'Servizio' in alto a sinistra. Nell'ambiente le metriche di dettaglio sono abilitate sull'erogazione 'PetStore' (vedi più avanti), per la quale compare il pannello *Richieste per servizio "PetStore"*.

.. figure:: ../_figure_scenari/scenari_grafana_dashboard.png
 :scale: 70%
 :align: center
 :name: grafana_dashboard_fig

 Dashboard "GovWay - Metriche" con il traffico generato dagli scenari

Nell'esempio della figura le richieste in errore corrispondono alle invocazioni prive del token richiesto (HTTP 401, esito 41) e alle risorse non presenti sul backend (HTTP 404, esito 29).

**Interrogazione delle metriche in Prometheus**

Le metriche possono essere interrogate anche direttamente dalla console di Prometheus, nella sezione "Query", tramite il linguaggio PromQL. Ad esempio, la seguente interrogazione mostra il numero di richieste al secondo ricevute sulle erogazioni, distinte per codice HTTP restituito al client (:numref:`prometheus_query_fig`):

   ::

        sum by (http_status) (rate(govway_requests_total{role="inbound"}[1m]))

.. figure:: ../_figure_scenari/scenari_prometheus_query.png
 :scale: 70%
 :align: center
 :name: prometheus_query_fig

 Richieste al secondo per codice HTTP in Prometheus

Altri esempi di interrogazioni sono riportati nella sezione :ref:`osservabilitaIntegrazione`; il significato delle label utilizzate nei filtri è descritto in :ref:`Label comuni <osservabilitaLabelComuni>`.

**Metriche di dettaglio e riduzione della cardinalità**

Per default le metriche sul traffico sono aggregate per protocollo, ruolo ed esito. Le metriche di dettaglio per singola erogazione o fruizione si abilitano sulla specifica configurazione, come descritto nella sezione :ref:`osservabilitaMetricheDettaglio`.

Nell'ambiente degli scenari l'erogazione 'PetStore' ha già la proprietà 'observability.metrics.details' valorizzata a 'true', sia sulla configurazione predefinita sia sul gruppo 'Specific1', e produce quindi anche le metriche per servizio (govway_service_*), visualizzate nell'ultimo pannello della dashboard, che utilizza la seguente interrogazione:

   ::

        sum by (result_code, http_status) (rate(govway_service_requests_total{service="PetStore"}[1m]))

Per contenere il numero di serie, le metriche per servizio sono prodotte per default come summary, con la label 'action' vuota (una serie per servizio e non per operazione) e con fasi e direzioni ridotte; i tempi delle singole fasi di elaborazione (famiglia 'processing') sono disabilitati. Il dettaglio è descritto nella sezione :ref:`Default delle metriche per servizio <osservabilitaDefaultServizio>`. Per abilitarle su altre erogazioni o fruizioni è sufficiente aggiungere la stessa proprietà dalla govwayConsole; per abilitarle su tutti i servizi si può invece de-commentare la riga 'observability.metrics.details=true' nel file 'govway_local.observability.properties' dell'ambiente (sezione :ref:`osservabilitaMetricheDettaglio`).

Il file 'govway_local.observability.properties' dell'ambiente contiene inoltre, commentati, alcuni esempi delle proprietà che consentono di ridurre il numero di serie esposte (disabilitare una famiglia di metriche, escludere alcune fasi, esporre la durata come summary invece che come istogramma), descritte nella sezione :ref:`osservabilitaConfigurazioneAvanzata`. Dopo aver modificato il file è necessario riavviare Govway (ad esempio con il comando 'docker restart gateway').
