.. _byokInstallKmsRemoto:

KMS Remoto
-------------------------------------------------------

In questa sezione viene descritta la sintassi da utilizzare per definire i KMS funzionali ad operazioni di cifratura (wrap) o di decifratura (unwrap) dove la master key  è depositata su un servizio remoto (es. in cloud) e le operazioni di wrap e unwrap sono rese disponibili dal servizio remoto tramite chiamate di API.

Di seguito un esempio di KMS basato sulla chiamata dell'operazione wrap in cui l'informazione da cifrare viene fornita nel payload http come json payload e l'informazione cifrata viene ritornata all'interno di una risposta json nel claim 'value'.

::

    # Esempio di KMS Wrap
    kms.govway-remote-wrap.label=GovWay Remote Wrap Example
    kms.govway-remote-wrap.type=govway-remote-wrap
    kms.govway-remote-wrap.mode=wrap
    kms.govway-remote-wrap.encryptionMode=remote
    kms.govway-remote-wrap.http.endpoint=https://vault.example/keys/wrapkey?api-version=1.0
    kms.govway-remote-wrap.http.method=POST
    kms.govway-remote-wrap.http.payload.inline={"alg": "RSA1_5","value": "${kms-key}"}
    kms.govway-remote-wrap.http.response.jsonPath=$.value
    
Un esempio di KMS basato sulla chiamata dell'operazione unwrap in cui l'informazione da decifrare viene fornita come parametro 'key' della query url, e l'informazione decifrata viene tornata nel payload http codificata in base64. Viene inoltre attivata una gestione personalizzata del protocollo https dove viene indicato un truststore custom per effettuare l'autenticazione server.

::
    
    # Esempio di KMS Unwrap
    kms.govway-remote-unwrap.label=GovWay Remote Unwrap Example
    kms.govway-remote-unwrap.type=govway-remote-unwrap
    kms.govway-remote-unwrap.mode=unwrap
    kms.govway-remote-unwrap.encryptionMode=remote
    kms.govway-remote-unwrap.http.endpoint=https://vault.example/keys/unwrapkey?api-version=1.0&key=${kms-urlencoded-key}
    kms.govway-remote-unwrap.http.method=GET
    kms.govway-remote-unwrap.http.username=test
    kms.govway-remote-unwrap.http.password=changeme
    kms.govway-remote-unwrap.http.response.base64Encoded=true
    kms.govway-remote-unwrap.https=true
    kms.govway-remote-unwrap.https.hostnameVerifier=true
    kms.govway-remote-unwrap.https.serverAuth=true
    kms.govway-remote-unwrap.https.serverAuth.trustStore.path=/tmp/test.jks
    kms.govway-remote-unwrap.https.serverAuth.trustStore.type=jks
    kms.govway-remote-unwrap.https.serverAuth.trustStore.password=123456

L'operazione viene descritta da un insieme di direttive definite tramite la sintassi:

- '*kms.<idKms>.http.<direttiva>*'

Di seguito vengono fornite tutte le direttive supportate per la gestione della richiesta http:

- *endpoint* [required]: definisce l'endpoint del kms;

- *method* [required]: definisce il metodo HTTP utilzzato per connettersi al kms;

- *header.<nome>* [optional]: consente di definire un header http con nome '<name>' valorizzato con il valore indicato nella proprietà;

- *payload.inline*: [optional] payload inviato nella richiesta http;

- *payload.path*: [optional; ignorata se presente 'http.payload.inline'] path su filesystem relativo al contenuto da inviare nella richiesta http;

- *username* e *password*: [optional] definiscono la credenziale http-basic (in alternativa alla direttiva 'auth' descritta di seguito);

- *connectionTimeout*: [optional; int] tempo massimo in millisecondi di attesa per stabilire una connessione con il server;

- *readTimeout*: [optional; int] tempo massimo in millisecondi di attesa per la ricezione di una risposta dal server;

- *retry*: [optional; boolean; default false] se abilitato, un errore transitorio provoca un singolo nuovo tentativo, preceduto da una breve attesa casuale e con gli header di autenticazione ricalcolati (per AWS una nuova firma). Sono considerati transitori, come negli SDK AWS: la limitazione del traffico (es. 'ThrottlingException', HTTP 429), gli errori interni del servizio (HTTP 500, 502, 503, 504, es. 'KMSInternalException'), la firma non riconosciuta ('InvalidSignatureException', 'SignatureDoesNotMatch', esclusa la firma scaduta per l'orologio sfasato) e gli errori di comunicazione. Non vengono ripetuti gli errori della richiesta (es. permessi negati, chiave disabilitata o inesistente, encryption context errato). Le operazioni di cifratura e decifratura non hanno effetti collaterali: ripeterle è sicuro;

- *retry.waitMs*: [optional; int; default 100] attesa massima in millisecondi prima del nuovo tentativo;

- *retry.throttling.waitMs*: [optional; int; default 500] attesa massima in millisecondi prima del nuovo tentativo dopo una limitazione del traffico.

**Autenticazione verso il KMS**

Oltre alla credenziale http-basic, l'autenticazione della richiesta può essere configurata tramite la direttiva '*kms.<idKms>.http.auth*', che indica il tipo di autenticazione; i parametri di ciascun tipo sono definiti tramite la sintassi '*kms.<idKms>.http.auth.<tipo>.<parametro>*'. Le informazioni di autenticazione vengono calcolate al momento di ogni invio della richiesta: una firma ha una validità temporale limitata e un token può essere rinnovato senza riavviare GovWay. I valori dei parametri possono contenere le stesse variabili utilizzabili nelle altre direttive (es. '${kms:<nomeParametro>}' o '${envj:read(<nomeVariabile>)}').

La direttiva 'http.auth' non può essere utilizzata insieme alle direttive 'http.username' e 'http.password'.

I tipi di autenticazione supportati sono:

- *basic*: credenziale http-basic, equivalente alle direttive 'http.username' e 'http.password':

     - *auth.basic.username* [required]: username;

     - *auth.basic.password* [required]: password.

- *aws-sigv4*: ogni richiesta viene firmata con `AWS Signature Version 4 <https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv.html>`_, come richiesto dai servizi AWS (es. AWS KMS):

     - *auth.aws-sigv4.region* [required]: regione AWS (es. eu-west-1);

     - *auth.aws-sigv4.service* [required]: nome del servizio AWS utilizzato nella firma (es. kms);

     - *auth.aws-sigv4.credentials.source* [required]: sorgente delle credenziali AWS:

          - 'instanceProfile': credenziali del ruolo associato all'istanza EC2, ottenute tramite IMDSv2; parametri facoltativi: '*credentials.instanceProfile.endpoint*' (endpoint del servizio dei metadati; se non indicato viene utilizzato il valore della variabile d'ambiente AWS_EC2_METADATA_SERVICE_ENDPOINT e, se anche questa non è definita, l'indirizzo standard http://169.254.169.254), '*credentials.instanceProfile.role*' (default: ruolo restituito da IMDS), '*credentials.instanceProfile.tokenTtlSeconds*', '*credentials.instanceProfile.connectTimeout*', '*credentials.instanceProfile.readTimeout*'; GovWay deve essere in esecuzione su un'istanza EC2 con un ruolo IAM associato e il servizio dei metadati deve essere raggiungibile dal processo (se GovWay è in un container sull'istanza, l'hop limit dei metadati deve essere almeno 2);

          - 'static': credenziali indicate in '*credentials.accessKeyId*', '*credentials.secretAccessKey*' ed eventualmente '*credentials.sessionToken*';

          - 'env': credenziali lette dalle variabili d'ambiente AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY ed eventualmente AWS_SESSION_TOKEN, che devono essere definite nell'ambiente del processo dell'application server su ogni nodo (non sono lette come proprietà Java);

          - 'container': credenziali dei container ECS o EKS Pod Identity, indicate dalle variabili d'ambiente AWS_CONTAINER_CREDENTIALS_RELATIVE_URI o AWS_CONTAINER_CREDENTIALS_FULL_URI (con il token in AWS_CONTAINER_AUTHORIZATION_TOKEN_FILE o AWS_CONTAINER_AUTHORIZATION_TOKEN), di norma impostate dalla piattaforma quando al task o al pod è associato un ruolo IAM;

          - 'default': viene utilizzata la prima sorgente disponibile nell'ambiente, nell'ordine variabili d'ambiente, credenziali dei container, instance profile (con gli eventuali parametri '*credentials.instanceProfile.\**').

     - *auth.aws-sigv4.credentials.assumeRole.roleArn* [optional]: ARN di un ruolo da assumere tramite AWS STS utilizzando le credenziali della sorgente; parametri facoltativi: '*credentials.assumeRole.sessionName*' (default: govway), '*credentials.assumeRole.durationSeconds*' (900-43200, default 3600), '*credentials.assumeRole.externalId*', '*credentials.assumeRole.region*', '*credentials.assumeRole.stsEndpoint*'.

     - *auth.aws-sigv4.credentials.refreshMarginSeconds* [optional; int; default 300]: le credenziali temporanee vengono rinnovate quando mancano meno secondi alla loro scadenza.

     - *auth.aws-sigv4.credentials.retry* [optional; boolean; default true]: singolo nuovo tentativo sugli errori transitori di AWS STS (AssumeRole) e del servizio dei metadati (IMDS, endpoint dei container) durante l'ottenimento delle credenziali; un servizio dei metadati non raggiungibile non viene ripetuto.

- *bearer*: header 'Authorization: Bearer <token>', con token fornito dalla sorgente indicata:

     - *auth.bearer.token.source* [required]: 'static' (valore indicato in '*auth.bearer.token.static.value*') o 'file' (file indicato in '*auth.bearer.token.file.path*', riletto a ogni invio e quindi aggiornabile senza riavviare GovWay).

- *header*: token inviato in un header http a scelta (es. 'X-Vault-Token'):

     - *auth.header.name* [required]: nome dell'header;

     - *auth.header.prefix* [optional]: prefisso del valore, separato dal token da uno spazio;

     - *auth.header.token.source* [required]: sorgente del token, come per il tipo 'bearer' ('*auth.header.token.static.value*' o '*auth.header.token.file.path*').

- *custom*: autenticazione realizzata da una classe che implementa l'interfaccia 'org.openspcoop2.utils.security.auth.IHttpRequestAuthenticator':

     - *auth.custom.class* [required]: nome della classe, che deve disporre di un costruttore pubblico senza parametri;

     - *auth.custom.<parametro>* [optional]: tutte le altre proprietà vengono fornite alla classe tramite il metodo 'init'.

In caso di errore restituito dal KMS, il messaggio di errore riporta il codice HTTP e, se presenti nella risposta, il tipo e il messaggio di errore (es. per AWS KMS 'InvalidCiphertextException' o 'AccessDeniedException') e l'identificativo della richiesta (header 'x-amzn-RequestId'), utile per ricercare l'operazione nei log del servizio (es. AWS CloudTrail).

Per cifrare e decifrare tramite le chiavi simmetriche di AWS KMS è disponibile la modalità dedicata '*aws-kms*' (encryptionMode=aws-kms), descritta nella sezione :ref:`byokInstallKmsAws`, che non richiede la definizione della richiesta http e supporta contenuti oltre i 4096 byte accettati dall'operazione Encrypt, la verifica dell'encryption context e il failover tra regioni. Il tipo di autenticazione 'aws-sigv4' resta utilizzabile per invocare tramite la modalità remota altri servizi esposti su AWS.

Un esempio di autenticazione tramite token inviato in un header, letto da un file aggiornato periodicamente da un processo esterno (es. un agent del servizio di gestione dei segreti):

::

    kms.vault-unwrap.http.auth=header
    kms.vault-unwrap.http.auth.header.name=X-Vault-Token
    kms.vault-unwrap.http.auth.header.token.source=file
    kms.vault-unwrap.http.auth.header.token.file.path=/run/govway/vault-token

.. note::

    Con un endpoint https la direttiva 'kms.<idKms>.https=true', senza abilitare l'autenticazione server ('https.serverAuth=true'), comporta l'accettazione di qualsiasi certificato server. Per i servizi esposti con certificati emessi da autorità riconosciute (es. AWS KMS) è sufficiente non definire la direttiva 'https': vengono utilizzati il truststore e la verifica dell'hostname della JVM.

L'informazione cifrata o decifrata viene attesa per default nel payload della risposta http. È possibile configurare comportamenti differenti tramite le seguenti proprietà:

- *response.base64Encoded*: [optional; boolean] indicazione se sarà attesa una risposta codificata in base64;

- *response.hexEncoded*: [optional; boolean] indicazione se sarà attesa una risposta codificata tramite una rappresentazione esadecimale;

- *response.jsonPath*: [optional] se la risposta è un json (eventualmente dopo la decodificata base64/hex) consente di indicare un jsonPath per estrarre l'informazione da un singolo elemento.
	
- *response.jsonPath.base64Encoded*: [optional; boolean] indicazione se sarà atteso un valore, estratto tramite jsonPath, codificato in base64;

- *response.jsonPath.hexEncoded*: [optional; boolean] indicazione se sarà atteso un valore, estratto tramite jsonPath, codificato tramite una rappresentazione esadecimale;	

Inoltre se l'endpoint contattato è su protocollo https, può essere attivata una gestione personalizzata dell'autenticazione server e/o client definendo la seguente proprietà:

- kms.<idKMS>.https=true

Tutte le configurazioni relative al protocollo https possono essere fornite utilizzando le seguenti ulteriori direttive definibili tramite la sintassi:

- '*kms.<idKms>.https.<direttivaHttps>*'

Di seguito vengono fornite tutte le direttive https supportate:

- *hostnameVerifier*: [optional; boolean] indica se deve essere verificato l'hostname rispetto al certificato server;

- *serverAuth*: [optional; boolean] indica se deve essere effettuata l'autenticazione del certificato server; nel caso venga abilitata la verifica possono essere forniti i seguenti parametri:

     - *serverAuth.trustStore.path*: path su filesystem al truststore;
     
     - *serverAuth.trustStore.type*: tipo del truststore;
     
     - *serverAuth.trustStore.password*: password del truststore;
     
     - *serverAuth.trustStore.crls*: path su filesystem delle CRL;
     
     - *serverAuth.trustStore.ocspPolicy*: identificativo di una OCSP Policy (:ref:`ocspInstall`);

- *clientAuth*: [optional; boolean] indica se deve essere inviato un certificato client; nel caso venga abilitata l'autenticazione client possono essere forniti i seguenti parametri:

     - *clientAuth.keyStore.path*: path su filesystem al keystore;
     
     - *clientAuth.keyStore.type*: tipo di keystore;
     
     - *clientAuth.keyStore.password*: password per l'accesso al keystore;
     
     - *clientAuth.key.alias*: alias che identifica il certificato client nel keystore;
     
     - *clientAuth.key.password*: password della chiave privata.
	 
È infine possibile selezionare la libreria client utilizzata attraverso la direttiva 'kms.<idKMS>.http.httpLibrary' valorizzata come segue:

     - 'org.apache.hc.client5': (default) viene utilizzato come client http la libreria `Apache HttpClient 5 <https://hc.apache.org/httpcomponents-client-5.5.x/index.html>`_;
     - 'java.net.HttpURLConnection': viene utilizzata come client http la precedente libreria utilizzata nelle versioni 3.3.x di GovWay.	  
    

