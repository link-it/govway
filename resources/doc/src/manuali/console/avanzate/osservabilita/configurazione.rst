.. _osservabilitaConfigurazioneAvanzata:

Configurazione avanzata
~~~~~~~~~~~~~~~~~~~~~~~

Oltre all'abilitazione dei collettori (sezione :ref:`osservabilitaInstall`), il file
*<directory-lavoro>/govway_local.observability.properties* consente di personalizzare le metriche
prodotte. Le proprietà vengono lette all'avvio: una modifica richiede il riavvio del gateway.

**Default per segnale**

È possibile definire dei **default per segnale**, validi per tutti i collettori, omettendo il
segmento ``collector.<name>``:

.. code-block:: properties

   # default applicato a tutti i collettori
   observability.metrics.enabled=true

I valori specifici del collettore (``observability.collector.<name>.<chiave>``) hanno la
precedenza sui default (``observability.<chiave>``).

**Metriche di sistema**

L'esposizione delle metriche di sistema JVM/process (memoria, garbage collector, thread, CPU,
uptime, ecc.) descritte nella sezione :ref:`Metriche di sistema JVM/process <osservabilitaMetricheJvm>` è attivabile/disattivabile con:

.. code-block:: properties

   observability.metrics.system-metrics.enabled=true

**Bucket degli istogrammi (SLO)**

I confini (*bucket*) degli istogrammi sono configurabili come liste di valori separati da virgola.
Sono definiti insiemi distinti, applicati rispettivamente alla durata delle richieste, alla
dimensione dei messaggi, ai tempi di elaborazione per fase e alla persistenza del tracciamento. Il
significato dei bucket, le metriche a cui si applica ciascun insieme e il loro utilizzo nelle query
sono descritti nella sezione :ref:`osservabilitaIstogrammi`.

.. code-block:: properties

   # durata delle richieste (millisecondi)
   observability.metrics.duration-slotMs=5,10,25,50,100,250,500,1000,2500,5000,10000
   # dimensione messaggi (byte)
   observability.metrics.size-slotByte=256,1024,4096,16384,65536,262144,1048576,4194304,16777216
   # tempi di elaborazione per fase (millisecondi)
   observability.metrics.processing-slotMs=5,10,25,50,100,250,500,1000,2500,5000,10000
   # persistenza tracciamento (millisecondi)
   observability.metrics.persistence-slotMs=5,10,25,50,100,250,500,1000,2500,5000,10000

.. note::
   La proprietà ``duration-slotMs`` sostituisce la precedente ``latency-slotMs``, ancora accettata
   come alias deprecato: se ``latency-slotMs`` è valorizzata (ad es. in un file locale di una
   installazione aggiornata) ha precedenza su ``duration-slotMs``.

**Controllo per famiglia (riduzione della cardinalità)**

Le metriche sono raggruppate in *famiglie* (``requests``, ``duration``, ``size``, ``processing``,
``persistence``, ``jvm``, ``gateway``, ``events``); ogni famiglia può essere configurata con due
*scope*: ``global`` (metrica aggregata) e ``service`` (metrica per-servizio ``govway_service_*``).
Una chiave che indica lo scope sovrascrive **completamente** la corrispondente senza scope.

- **Abilitazione della famiglia** (per default tutte abilitate), complessiva o per singolo scope;
  la chiave con lo scope ha precedenza su quella di famiglia:

  .. code-block:: properties

     observability.metrics.family.<fam>.enabled=true|false
     observability.metrics.family.<fam>.global.enabled=true|false
     observability.metrics.family.<fam>.service.enabled=true|false

  Ad esempio, per mantenere la latenza aggregata rinunciando a quella per-servizio:

  .. code-block:: properties

     observability.metrics.family.duration.service.enabled=false

- **Tipo di esposizione** (solo famiglie a istogramma: ``duration``, ``size``, ``processing``,
  ``persistence``; per default ``histogram``):

  .. code-block:: properties

     observability.metrics.family.<fam>.type=histogram|summary|quantile
     observability.metrics.family.<fam>.<scope>.type=...

  ``histogram`` espone i bucket SLO; ``summary`` espone solo ``_count``, ``_sum`` e ``_max``; ``quantile``
  calcola i percentili lato client e richiede la lista dei percentili (valori in ``(0,1)``):

  .. code-block:: properties

     observability.metrics.<fam>-percentileMs=0.5,0.95,0.99
     observability.metrics.<fam>.<scope>-percentileMs=...

  Anche i bucket sono ridefinibili per scope: ``observability.metrics.<fam>.<scope>-slotMs``.

  È possibile indicare più tipi separati da virgola: la metrica viene allora esposta una volta per
  ciascun tipo, con il tipo come suffisso del nome (``<nome>_<tipo>``); con un solo tipo il nome
  resta quello originale. Ad esempio, con:

  .. code-block:: properties

     observability.metrics.family.duration.type=histogram,summary,quantile
     observability.metrics.duration-percentileMs=0.5,0.95,0.99

  la latenza aggregata è esposta come ``govway_request_duration_seconds_histogram`` (bucket),
  ``govway_request_duration_seconds_summary`` (``_count``, ``_sum``, ``_max``) e
  ``govway_request_duration_seconds_quantile`` (serie ``{quantile="0.5"}``, ...). La
  configurazione è pensata soprattutto per ambienti di test o di confronto: ogni tipo aggiuntivo
  moltiplica le serie esposte e cambia il nome delle metriche, che le query e le dashboard
  esistenti devono quindi riferire con il suffisso.

- **Finestra della statistica di distribuzione** (famiglie a istogramma): i percentili calcolati
  lato client (tipo ``quantile``) e il valore massimo (``_max``) si riferiscono a una finestra
  mobile, per default di 2 minuti suddivisa in 3 sotto-finestre, con una cifra significativa di
  precisione (i default di Micrometer). I tre parametri sono configurabili per famiglia e per scope:

  .. code-block:: properties

     # durata della finestra, in secondi (default 120)
     observability.metrics.family.<fam>[.<scope>].expiryS=120
     # numero di sotto-finestre in rotazione (default 3)
     observability.metrics.family.<fam>[.<scope>].bufferLength=3
     # cifre significative di precisione dei percentili, da 0 a 5 (default 1)
     observability.metrics.family.<fam>[.<scope>].percentilePrecision=1

  Una finestra più lunga rende i percentili più stabili ma più lenti a riflettere un cambiamento;
  una precisione maggiore aumenta la memoria occupata da ogni serie.

- **Riduzione della cardinalità delle etichette**:

  .. code-block:: properties

     # azzeramento: l'etichetta resta esposta ma con valore vuoto
     observability.metrics.family.<fam>.labels.exclude=<label>,...
     observability.metrics.family.<fam>.<scope>.labels.exclude=<label>,...
     # esclusione di serie per valore (solo etichette enumerabili della famiglia)
     observability.metrics.family.<fam>.labels.<label>.exclude-value=<valore>,...
     observability.metrics.family.<fam>.<scope>.labels.<label>.exclude-value=<valore>,...

  Il valore ``none`` (o il valore vuoto) annulla il filtro ereditato, ad esempio quello del file di
  default o della configurazione globale; ``none`` non può essere indicato insieme ad altri valori.

  I valori escludibili sono quelli che l'etichetta assume nella famiglia indicata; un valore non
  ammesso (o un'etichetta non enumerabile per la famiglia) impedisce l'avvio se configurato
  globalmente, mentre tra le Proprietà di una porta viene segnalato nel log e ignorato:

  ===========================  ================================================================
  Famiglia ed etichetta        Valori ammessi
  ===========================  ================================================================
  ``duration.phase``           ``total``, ``service``, ``gateway``
  ``processing.phase``         le fasi dei tempi di elaborazione (``token``, ``authentication``,
                               ``authorization``, ``requestValidation``, ...)
  ``persistence.phase``        ``IN_REQUEST``, ``OUT_REQUEST``, ``OUT_RESPONSE``,
                               ``POST_OUT_RESPONSE``
  ``persistence.component``    ``fillTransaction``, ``checkTraffic``, ``writeDatabase`` e le
                               componenti di dettaglio (``getConnection``, ``insertTransaction``,
                               ``commit``, ...)
  ``size.direction``           ``in_req``, ``out_req``, ``in_resp``, ``out_resp``
  ===========================  ================================================================

  Ad esempio, per non esporre le fasi ``token`` e ``authentication`` dei tempi di elaborazione:

  .. code-block:: properties

     observability.metrics.family.processing.labels.phase.exclude-value=token,authentication

.. note::
   L'abilitazione (``enabled``) e i filtri delle etichette (``exclude`` / ``exclude-value``) sono
   ridefinibili per la singola erogazione o fruizione tramite le Proprietà della porta (stesse
   chiavi, con effetto sulle metriche per-servizio); il tipo, i bucket, i percentili e i parametri
   della finestra sono invece proprietà del nome-metrica (globali) e non sono ridefinibili per servizio.

.. _osservabilitaDefaultServizio:

**Default delle metriche per servizio**

Le metriche per-servizio (scope ``service``) hanno una cardinalità che cresce con il numero di
erogazioni e fruizioni su cui sono abilitate e, per ciascuna, con le operazioni invocate, gli esiti e
le fasi. Per evitare che il loro numero esploda, il file ``govway.observability.properties``
imposta per lo scope ``service`` i seguenti default, che riducono le serie prodotte da ogni servizio
mantenendo le informazioni di uso più comune:

.. code-block:: properties

   # tempi di elaborazione per fase: famiglia disabilitata (vedi sotto)
   observability.metrics.family.processing.enabled=false
   # distribuzioni per servizio come summary (count, sum, max): nessun bucket per servizio
   observability.metrics.family.duration.service.type=summary
   observability.metrics.family.size.service.type=summary
   observability.metrics.family.processing.service.type=summary
   # etichetta 'action' azzerata: una serie per servizio e non per operazione
   observability.metrics.family.requests.service.labels.exclude=action
   observability.metrics.family.duration.service.labels.exclude=action
   observability.metrics.family.size.service.labels.exclude=action
   observability.metrics.family.processing.service.labels.exclude=action
   # latenza per servizio: solo le fasi 'total' e 'service' ('gateway' si ricava per differenza)
   observability.metrics.family.duration.service.labels.phase.exclude-value=gateway
   # dimensione per servizio: solo la richiesta in ingresso e la risposta in uscita
   observability.metrics.family.size.service.labels.direction.exclude-value=out_req,in_resp

La famiglia ``processing`` (tempi delle singole fasi funzionali, presente solo per servizio) è
disabilitata per default: con 33 fasi possibili è quella che cresce di più per ciascun servizio. Si
abilita esplicitamente con ``observability.metrics.family.processing.enabled=true``; una volta
abilitata valgono per essa i default di tipo ``summary`` e di label ``action`` azzerata indicati sopra.

A ciò si aggiunge un default per la persistenza del tracciamento, che non ha la variante per
servizio ed è quindi impostato a livello di famiglia: viene registrata solo la fase
``POST_OUT_RESPONSE``, in cui avviene normalmente la scrittura della transazione.

.. code-block:: properties

   observability.metrics.family.persistence.labels.phase.exclude-value=IN_REQUEST,OUT_REQUEST,OUT_RESPONSE

Le metriche aggregate non sono interessate da questi default ed espongono tutte le fasi, le
direzioni e gli istogrammi. Con i default, un servizio con le metriche di dettaglio abilitate
produce poche decine di serie indipendentemente dal numero di operazioni: circa 39 serie e 45 KB di
memoria heap con tre esiti (ad esempio 10.000 servizi occupano circa 430 MB di heap ed espongono
390.000 serie, circa 140 MB per scrape). Abilitando la famiglia ``processing`` si aggiungono 3 serie
e circa 3 KB per ogni fase eseguita dal servizio. Senza i default ogni singola operazione produrrebbe
circa 370 serie e 210 KB di memoria.

Questi default valgono anche quando le metriche di dettaglio sono abilitate su tutti i servizi con
``observability.metrics.details=true`` nel file ``govway_local.observability.properties`` (vedi
:ref:`osservabilitaMetricheDettaglio`): in quel caso il costo indicato si moltiplica per il numero
di erogazioni e fruizioni.

I default si ridefiniscono nel file ``govway_local.observability.properties``, indicando il tipo
voluto (es. ``observability.metrics.family.duration.service.type=histogram``) o valorizzando con
``none`` la chiave di un filtro per annullarlo (es. ``observability.metrics.family.requests.service.labels.exclude=none``);
nel file è ammesso anche il valore vuoto. Anche tra le Proprietà di una singola erogazione o fruizione
il valore ``none`` annulla il default per quel servizio (ad esempio per riportare la label ``action``
su un servizio specifico); qui il valore vuoto non è utilizzabile, perché il valore di una proprietà è
obbligatorio.

.. note::
   Poiché la chiave con lo scope sostituisce completamente quella di famiglia, un filtro
   configurato a livello di famiglia (es. ``observability.metrics.family.requests.labels.exclude=role``)
   non si applica alle metriche per-servizio, per le quali vale la chiave ``...service.labels.exclude``
   del default: per applicarlo anche a queste occorre ridefinire la chiave con scope, includendo
   ``action`` se lo si vuole mantenere azzerato.
