.. _avanzate_connettori_proxy:

Proxy
~~~~~

Funzionalità che consente di configurare un proxy http che media la
comunicazione. Oltre ai classici parametri hostname e porta, è possibile
anche indicare delle credenziali http basic (username e password) da
fornire al proxy:

- con un backend *http* le credenziali vengono iniettate nella richiesta
  inviata al proxy tramite l'header 'Proxy-Authorization';

- con un backend *https* il proxy apre un tunnel verso il backend
  (metodo CONNECT) all'interno del quale la comunicazione è cifrata: le
  credenziali vengono fornite al proxy esclusivamente nella richiesta
  CONNECT, in risposta alla sua richiesta di autenticazione, e non vengono
  mai inoltrate al backend.

.. note::
   Con la libreria client 'java.net.HttpURLConnection', selezionabile nella
   configurazione http avanzata del connettore (sezione
   :ref:`avanzate_connettori_httpOpzioniAvanzate`), l'autenticazione 'Basic'
   verso un proxy nei tunnel https è disabilitata per default dalla JVM
   (proprietà *jdk.http.auth.tunneling.disabledSchemes*): in tal caso
   l'invocazione fallisce con un errore che lo segnala. Per utilizzarla è
   necessario avviare l'application server con l'opzione
   *-Djdk.http.auth.tunneling.disabledSchemes=""*, oppure utilizzare la
   libreria di default 'org.apache.hc.client5'.

   .. figure:: ../../_figure_console/ProxyHTTP.jpg
    :scale: 100%
    :align: center
    :name: configProxyHTTPFig

    Dati di configurazione di un Proxy Http
