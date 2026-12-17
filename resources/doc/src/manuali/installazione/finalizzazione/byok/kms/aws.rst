.. _byokInstallKmsAws:

KMS AWS
-------------------------------------------------------

In questa sezione viene descritta la sintassi da utilizzare per definire i KMS funzionali ad operazioni di cifratura (wrap) o di decifratura (unwrap) tramite una chiave simmetrica di `AWS Key Management Service <https://docs.aws.amazon.com/kms/latest/developerguide/overview.html>`_ (AWS KMS), indicando nella proprietà 'kms.<idKms>.encryptionMode' il valore 'aws-kms'. GovWay invoca direttamente AWS KMS, firmando le richieste tramite `AWS Signature Version 4 <https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv.html>`_: non è necessario descrivere le chiamate http come per un :ref:`byokInstallKmsRemoto`.

Il contenuto cifrato è un documento JSON (formato 'govway-kms') che riporta la chiave KMS utilizzata, l'`encryption context <https://docs.aws.amazon.com/kms/latest/developerguide/encrypt_context.html>`_ e la modalità di cifratura, senza alcun dato in chiaro. In decifratura encryption context e modalità vengono letti dal contenuto cifrato e la chiave viene individuata da AWS KMS a partire dal testo cifrato (il campo 'keyId' del documento è informativo; la chiave attesa può essere imposta con '*aws.kms.keyId*'). L'encryption context viene rimandato ad AWS KMS, che rifiuta la decifratura se non corrisponde a quello indicato nella cifratura.

Sono supportate le seguenti modalità di cifratura:

- *direct*: il contenuto viene cifrato da AWS KMS (operazione 'Encrypt'); è utilizzabile per contenuti fino a 4096 byte (es. le informazioni confidenziali salvate su database);

- *envelope*: AWS KMS genera una chiave dati (operazione 'GenerateDataKey') con cui GovWay cifra localmente il contenuto in AES-256-GCM; nel contenuto cifrato viene conservata la sola chiave dati cifrata da KMS. È utilizzabile per contenuti di qualsiasi dimensione (es. i keystore); l'intestazione del documento JSON è protetta come dato autenticato di AES-GCM, quindi un'intestazione alterata fa fallire la decifratura;

- *auto* (default): 'direct' se il contenuto rientra nei 4096 byte, altrimenti 'envelope'.

In entrambe le modalità la decifratura richiede ad AWS KMS la sola operazione 'Decrypt'.

Di seguito un esempio di security engine per la cifratura delle informazioni confidenziali salvate su database, in cui il KMS di wrap è utilizzato dall'operatore tramite il tool 'govway-vault-cli' (:ref:`byokInstallToolVaultCli`) e GovWay dispone del solo KMS di unwrap:

::

    # Esempio di KMS Wrap per le informazioni sensibili
    kms.aws-kms-secrets-wrap.label=AWS KMS Wrap (informazioni sensibili)
    kms.aws-kms-secrets-wrap.type=aws-kms-secrets-wrap
    kms.aws-kms-secrets-wrap.mode=wrap
    kms.aws-kms-secrets-wrap.encryptionMode=aws-kms
    kms.aws-kms-secrets-wrap.aws.region=eu-west-1
    kms.aws-kms-secrets-wrap.aws.credentials.source=instanceProfile
    kms.aws-kms-secrets-wrap.aws.kms.keyId=alias/govway-secrets
    kms.aws-kms-secrets-wrap.aws.kms.wrapMode=direct
    kms.aws-kms-secrets-wrap.aws.context.ente=comune-x
    kms.aws-kms-secrets-wrap.aws.context.uso=db-secrets

    # Esempio di KMS Unwrap per le informazioni sensibili, con failover su una seconda regione
    kms.aws-kms-secrets-unwrap.label=AWS KMS Unwrap (informazioni sensibili)
    kms.aws-kms-secrets-unwrap.type=aws-kms-secrets-unwrap
    kms.aws-kms-secrets-unwrap.mode=unwrap
    kms.aws-kms-secrets-unwrap.encryptionMode=aws-kms
    kms.aws-kms-secrets-unwrap.aws.region=eu-west-1,eu-south-1
    kms.aws-kms-secrets-unwrap.aws.credentials.source=instanceProfile
    kms.aws-kms-secrets-unwrap.aws.kms.keyId=alias/govway-secrets
    kms.aws-kms-secrets-unwrap.aws.expectedContext.ente=comune-x
    kms.aws-kms-secrets-unwrap.aws.expectedContext.uso=db-secrets

    security.gw-aws-kms.kms.wrap=aws-kms-secrets-wrap
    security.gw-aws-kms.kms.unwrap=aws-kms-secrets-unwrap

Di seguito un esempio per i keystore cifrati, in cui l'uso del keystore viene indicato dall'operatore nell'encryption context al momento della cifratura (opzione '-context' del tool 'govway-vault-cli', descritta nella sezione :ref:`byokInstallToolVaultCliEncDec`) ed è verificato in decifratura tramite un parametro del KMS (:ref:`byokInstallKmsParametri`), valorizzato nel security engine:

::

    # Cifratura da parte dell'operatore:
    #   encrypt.sh -file_in=keystore.p12 -file_out=keystore.p12.kms -kms=aws-kms-keystore-wrap -context=uso=keystore-pdnd
    kms.aws-kms-keystore-wrap.label=AWS KMS Wrap (keystore)
    kms.aws-kms-keystore-wrap.type=aws-kms-keystore-wrap
    kms.aws-kms-keystore-wrap.mode=wrap
    kms.aws-kms-keystore-wrap.encryptionMode=aws-kms
    kms.aws-kms-keystore-wrap.aws.region=eu-west-1
    kms.aws-kms-keystore-wrap.aws.credentials.source=instanceProfile
    kms.aws-kms-keystore-wrap.aws.kms.keyId=alias/govway-keystore
    kms.aws-kms-keystore-wrap.aws.context.ente=comune-x

    kms.aws-kms-keystore-unwrap.label=AWS KMS Unwrap (keystore)
    kms.aws-kms-keystore-unwrap.type=aws-kms-keystore-unwrap
    kms.aws-kms-keystore-unwrap.mode=unwrap
    kms.aws-kms-keystore-unwrap.encryptionMode=aws-kms
    kms.aws-kms-keystore-unwrap.input.param1.name=uso
    kms.aws-kms-keystore-unwrap.input.param1.label=Uso
    kms.aws-kms-keystore-unwrap.aws.region=eu-west-1
    kms.aws-kms-keystore-unwrap.aws.credentials.source=instanceProfile
    kms.aws-kms-keystore-unwrap.aws.expectedContext.ente=comune-x
    kms.aws-kms-keystore-unwrap.aws.expectedContext.uso=${kms:uso}

    security.gw-aws-kms-keystore.kms.wrap=aws-kms-keystore-wrap
    security.gw-aws-kms-keystore.kms.unwrap=aws-kms-keystore-unwrap
    security.gw-aws-kms-keystore.kms.param.uso=keystore-pdnd

Per keystore con usi differenti si definisce un security engine per ogni uso, ciascuno con il proprio valore del parametro.

Di seguito vengono descritte le opzioni di configurazione di un KMS con 'encryptionMode' uguale ad 'aws-kms':

- *aws.region*: [required] regione AWS (es. eu-west-1), oppure un elenco ordinato di regioni separate da virgola; si passa alla regione successiva solo in caso di errori di comunicazione, timeout o risposte HTTP 5xx, mai per gli errori della richiesta (es. permessi negati, chiave disabilitata, encryption context errato). L'elenco è utilizzabile con le `chiavi multi-regione <https://docs.aws.amazon.com/kms/latest/developerguide/multi-region-keys-overview.html>`_, riferite tramite un alias presente con lo stesso nome in tutte le regioni o tramite l'identificativo 'mrk-...';

- *aws.kms.endpoint*: [optional] endpoint di KMS della prima regione (default: https://kms.<regione>.amazonaws.com/), ad esempio un VPC endpoint; per le altre regioni si utilizza '*aws.kms.endpoint.<regione>*';

- *aws.credentials.source*: [required] sorgente delle credenziali AWS: 'instanceProfile', 'static', 'env', 'container' o 'default'; i parametri di ciascuna sorgente e dell'eventuale ruolo da assumere ('*aws.credentials.assumeRole.roleArn*') sono gli stessi descritti per l'autenticazione 'aws-sigv4' dei KMS remoti (:ref:`byokInstallKmsRemoto`), con il prefisso '*aws.*' al posto di '*http.auth.aws-sigv4.*';

- *aws.kms.connectTimeout* e *aws.kms.readTimeout*: [optional; int; default 5000 e 15000] tempi massimi in millisecondi per stabilire la connessione e per ricevere la risposta di KMS;

- *aws.kms.retry*: [optional; boolean; default true] singolo nuovo tentativo, con una nuova firma, sugli errori transitori (limitazione del traffico, errori interni del servizio, firma non riconosciuta, errori di comunicazione); '*aws.kms.retry.waitMs*' e '*aws.kms.retry.throttling.waitMs*' (default 100 e 500) indicano l'attesa massima in millisecondi prima del nuovo tentativo;

- *aws.kms.keyId*: [required in wrap; optional in unwrap] chiave KMS simmetrica, indicata tramite alias (es. alias/govway-secrets), identificativo o ARN (quest'ultimo solo con una regione singola, poiché contiene la regione: con un elenco di regioni si indica un alias presente in tutte le regioni o l'identificativo 'mrk-...'); in un KMS di unwrap, se indicata, AWS KMS rifiuta la decifratura dei contenuti cifrati con una chiave differente;

- *aws.kms.wrapMode*: [optional; default auto] modalità di cifratura: 'auto', 'direct' o 'envelope'; con 'direct' un contenuto oltre i 4096 byte viene rifiutato prima di invocare KMS;

- *aws.context.<nome>*: [optional; solo wrap] coppie dell'encryption context registrate nella cifratura;

- *aws.expectedContext.<nome>*: [optional; solo unwrap] coppie dell'encryption context che il contenuto cifrato deve riportare per essere decifrato; la verifica avviene prima di invocare KMS. I valori possono essere fissi o riferire i parametri del KMS ('${kms:<nomeParametro>}') e le variabili '${env:NOME}', '${java:NOME}', '${envj:NOME}' e '${system:NOME}' descritte nella sezione :ref:`byokInstallKmsParametri`.

Le altre proprietà accettano tutte le variabili utilizzabili nelle direttive dei KMS (es. '${kms:<nomeParametro>}').

**Permessi IAM**

GovWay necessita, sulle chiavi configurate nei KMS di unwrap, della sola operazione 'kms:Decrypt'. Le operazioni di cifratura ('kms:Encrypt' per la modalità 'direct', 'kms:GenerateDataKey' per la modalità 'envelope') servono soltanto a chi cifra le informazioni tramite il tool 'govway-vault-cli' o tramite le console di gestione, quando salvano informazioni confidenziali sul database: si consiglia di attribuirle a ruoli IAM differenti da quello utilizzato dal nodo runtime di GovWay. L'encryption context può essere utilizzato nelle condizioni delle policy IAM e delle key policy (es. 'kms:EncryptionContext:ente') per limitare ogni ruolo alle sole informazioni di propria competenza.

In caso di errore restituito da KMS, il messaggio riporta l'operazione, la chiave, il codice HTTP, il tipo di errore (es. 'AccessDeniedException', 'InvalidCiphertextException') e l'identificativo della richiesta, utile per ricercare l'operazione in AWS CloudTrail.
