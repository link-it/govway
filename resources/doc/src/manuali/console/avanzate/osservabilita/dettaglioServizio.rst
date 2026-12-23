.. _osservabilitaMetricheDettaglio:

Metriche di dettaglio per servizio
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

Le metriche di transazione (numero di richieste, latenze e dimensioni dei messaggi) sono prodotte
per default in forma aggregata, distinte solamente per ruolo (erogazione/fruizione), esito e
profilo di interoperabilità.

Per analizzare latenze, dimensioni e tempi delle singole fasi di elaborazione per erogazione,
fruizione e operazione è possibile abilitare le **metriche di dettaglio**, registrando tra le
:ref:`configProprieta` dell'erogazione o della fruizione la proprietà:

.. code-block:: text

   observability.metrics.details=true

La proprietà agisce sulla configurazione in cui viene registrata: se l'erogazione o la fruizione
possiede dei gruppi (configurazioni specifiche per un insieme di azioni), le metriche di dettaglio
vengono prodotte solamente per le azioni dei gruppi in cui la proprietà è stata registrata. Ad
esempio, registrando la proprietà solamente nella configurazione di un gruppo, le azioni degli altri
gruppi e della configurazione predefinita continuano a produrre le sole metriche aggregate.

**Abilitazione su tutti i servizi**

Negli ambienti in cui si desidera avere le metriche di dettaglio su tutte le erogazioni e fruizioni,
senza registrare la proprietà su ciascuna, è possibile valorizzare la stessa proprietà nel file
``govway_local.observability.properties``:

.. code-block:: properties

   observability.metrics.details=true

Il valore indicato nel file (per default ``false``) vale per tutte le erogazioni, fruizioni e
gruppi che non registrano la proprietà, come se questa fosse impostata su ciascuno di essi. La
proprietà registrata su una specifica configurazione ha sempre precedenza: con il default a
``true``, un'erogazione, una fruizione o un gruppo si esclude registrando
``observability.metrics.details=false``. Prima di abilitarla su tutti i servizi si consideri
l'impatto sul numero di serie, descritto nella sezione
:ref:`Default delle metriche per servizio <osservabilitaDefaultServizio>`.

Le metriche di dettaglio riportano le label descritte nella sezione :ref:`Label delle metriche di dettaglio <osservabilitaLabelDettaglio>`:
la label ``interface_id`` identifica univocamente l'erogazione o la fruizione (riporta sempre la
configurazione predefinita, anche quando la richiesta è gestita da un gruppo), mentre la label
``group`` indica il gruppo che ha gestito la richiesta. L'elenco delle metriche prodotte è riportato
nella sezione :ref:`Metriche di dettaglio per servizio <osservabilitaCatalogoDettaglio>`.

.. note::
   Ogni combinazione di valori delle label genera una serie distinta nel sistema di monitoraggio.
   Per contenerne il numero, le metriche di dettaglio sono prodotte per default come summary, senza
   la label ``action`` valorizzata e con fasi e direzioni ridotte (sezione
   :ref:`Default delle metriche per servizio <osservabilitaDefaultServizio>`): ogni servizio produce
   così poche decine di serie, indipendentemente dal numero di operazioni. In un ambiente di
   produzione si consiglia comunque di abilitarle solamente sulle erogazioni, fruizioni o gruppi
   relativi ai servizi critici, che si desidera analizzare puntualmente.

Oltre all'abilitazione, tra le :ref:`configProprieta` dell'erogazione o della fruizione è possibile
ridurre la cardinalità delle sole metriche per-servizio, disabilitando singole famiglie o filtrando
le etichette con le stesse chiavi descritte nella sezione :ref:`osservabilitaConfigurazioneAvanzata`
(``observability.metrics.family.<fam>.enabled`` o ``observability.metrics.family.<fam>.service.enabled``,
``...labels.exclude``, ``...labels.<label>.exclude-value``).
