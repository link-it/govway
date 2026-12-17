.. _awsKmsInstall:

Chiavi asimmetriche su AWS KMS
-----------------------------------

GovWay può utilizzare chiavi asimmetriche conservate in `AWS Key Management Service <https://docs.aws.amazon.com/kms/latest/developerguide/overview.html>`_ (AWS KMS) per tutte le funzionalità che richiedono una chiave privata X.509: firma e decifratura dei messaggi (JOSE, WS-Security, firma XML), token di autenticazione (es. ModI, PDND, DPoP) e autenticazione client nei connettori HTTPS. La chiave privata non lascia mai AWS KMS: firma, decifratura RSA-OAEP e accordo di chiave ECDH vengono eseguiti da KMS (operazioni 'Sign', 'Decrypt' e 'DeriveSharedSecret'), invocato con richieste firmate tramite `AWS Signature Version 4 <https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_sigv.html>`_.

Le chiavi sono rese disponibili come un keystore registrato nel file *<directory-lavoro>/hsm.properties*, con la stessa sintassi dei token PKCS#11 descritta nella sezione :ref:`pkcs11Install`, utilizzando il provider 'GovWayAWSKMS' incluso in GovWay:

::

    hsm.awsKms.provider=GovWayAWSKMS
    hsm.awsKms.provider.class=org.openspcoop2.utils.security.aws.kms.AWSKmsProvider
    hsm.awsKms.provider.configFile=/etc/govway/aws-kms-provider.properties
    hsm.awsKms.pin=-
    hsm.awsKms.keystoreType.label=AWS-KMS
    hsm.awsKms.keystoreType=awskms
    hsm.awsKms.usableAsTrustStore=false
    hsm.awsKms.usableAsSecretKeyStore=false

Rispetto alla registrazione di un token PKCS#11:

- *hsm.<idKeystore>.provider.class*: il provider non deve essere registrato nella JVM; se non è già presente, la classe indicata viene istanziata e aggiunta in fondo alla lista dei provider, così da non alterare la risoluzione degli algoritmi da parte degli altri provider;

- *hsm.<idKeystore>.pin*: non viene utilizzato, poiché l'accesso alle chiavi è regolato dai permessi IAM delle credenziali AWS; va comunque indicato un valore qualsiasi;

- *hsm.<idKeystore>.keystoreType*: deve essere 'awskms';

- *hsm.<idKeystore>.usableAsTrustStore* e *hsm.<idKeystore>.usableAsSecretKeyStore*: devono essere disabilitati; AWS KMS non conserva certificati di fiducia né chiavi segrete esportabili.

Ogni keystore registrato è identificato dal valore della proprietà *hsm.<idKeystore>.keystoreType.label* e sarà selezionabile tra i tipi di keystore disponibili nelle configurazioni di GovWay, come avviene per i token PKCS#11 (:ref:`pkcs11`). Possono essere registrati più keystore, ad esempio con credenziali o regioni differenti.

**Configurazione del provider**

La configurazione del provider è indicata nel file riferito dalla proprietà *hsm.<idKeystore>.provider.configFile*; in alternativa può essere fornita direttamente nella proprietà *hsm.<idKeystore>.provider.config*, con il prefisso '--' e le proprietà separate da '\\n' (es. 'hsm.awsKms.provider.config=--name=comune-x\\naws.region=eu-west-1\\n...'). Di seguito un esempio:

::

    name=comune-x
    aws.region=eu-west-1
    aws.credentials.source=instanceProfile
    key.pdnd.keyId=alias/govway-pdnd-sign
    key.pdnd.certificate=/etc/govway/keys/pdnd-chain.pem
    key.modi.keyId=arn:aws:kms:eu-west-1:111122223333:key/mrk-1234abcd12ab34cd56ef1234567890ab
    key.modi.certificate=modi.pem

Gli alias definiti nella configurazione ('pdnd' e 'modi' nell'esempio) sono i nomi da indicare nel campo 'Alias Chiave Privata' delle configurazioni di GovWay che utilizzano il keystore. Sono nomi locali, distinti dagli alias di AWS KMS ('alias/...') indicati nella proprietà 'key.<alias>.keyId'.

.. note::

	La configurazione del provider viene letta all'avvio di GovWay: dopo aver aggiunto o modificato un alias è necessario riavviare GovWay. Un alias non definito nella configurazione viene segnalato al primo utilizzo della chiave (errore 'Not found').

Le proprietà supportate sono:

- *name*: [optional] nome della configurazione, utilizzato come suffisso del nome dell'istanza del provider;

- *aws.region*: [required] regione AWS (es. eu-west-1), oppure un elenco ordinato di regioni separate da virgola: si passa alla regione successiva solo in caso di errori di comunicazione, timeout o risposte HTTP 5xx, mai per gli errori della richiesta (es. permessi negati, chiave disabilitata). L'elenco è utilizzabile con le `chiavi multi-regione <https://docs.aws.amazon.com/kms/latest/developerguide/multi-region-keys-overview.html>`_, riferite tramite un alias presente con lo stesso nome in tutte le regioni o tramite l'identificativo 'mrk-...';

- *aws.kms.endpoint*: [optional] endpoint di KMS della prima regione (default: https://kms.<regione>.amazonaws.com/), ad esempio un VPC endpoint; per le altre regioni si utilizza '*aws.kms.endpoint.<regione>*', valido anche per la prima;

- *aws.credentials.source*: [required] sorgente delle credenziali AWS: 'instanceProfile', 'static', 'env', 'container' o 'default'; per ciascuna sorgente valgono i parametri '*aws.credentials.\**' descritti per l'autenticazione 'aws-sigv4' dei KMS remoti nella sezione :ref:`byokInstallKmsRemoto` (es. '*aws.credentials.instanceProfile.endpoint*', '*aws.credentials.accessKeyId*'); è possibile assumere un ruolo tramite AWS STS con '*aws.credentials.assumeRole.roleArn*' e i relativi parametri facoltativi;

- *aws.kms.connectTimeout*: [optional; int; default 5000] tempo massimo in millisecondi per stabilire la connessione con KMS;

- *aws.kms.readTimeout*: [optional; int; default 15000] tempo massimo in millisecondi di attesa della risposta di KMS;

- *aws.kms.retry*: [optional; boolean; default true] singolo nuovo tentativo, con una nuova firma, sugli errori transitori (limitazione del traffico, errori interni del servizio, firma non riconosciuta, errori di comunicazione); le operazioni di KMS utilizzate non hanno effetti collaterali e possono essere ripetute senza rischi;

- *aws.kms.retry.waitMs* e *aws.kms.retry.throttling.waitMs*: [optional; int; default 100 e 500] attesa massima in millisecondi prima del nuovo tentativo, dopo un errore transitorio o dopo una limitazione del traffico;

- *aws.kms.keys.load*: [optional; default lazy] lettura da KMS delle chiavi pubbliche (operazione 'GetPublicKey'): 'lazy' al primo utilizzo di ciascuna chiave, 'eager' al caricamento del keystore, che fallisce se una chiave non è disponibile;

- *key.<alias>.keyId*: [required] chiave KMS associata all'alias del keystore, indicata tramite alias KMS (es. alias/govway-pdnd-sign), identificativo o ARN; l'ARN contiene la regione e va utilizzato solo con una regione singola: con un elenco di regioni si indica un alias presente con lo stesso nome in tutte le regioni o l'identificativo 'mrk-...' di una chiave multi-regione;

- *key.<alias>.certificate*: [optional] file PEM con il certificato della chiave, eventualmente seguito dalla catena di certificazione; un path relativo viene risolto rispetto alla directory del file di configurazione o, con la configurazione in linea ('provider.config'), rispetto alla directory di lavoro dell'application server: in questo caso si consiglia di indicare un path assoluto. AWS KMS non conserva certificati: il certificato, emesso per la chiave pubblica della chiave KMS, va fornito in questa proprietà;

- *key.<alias>.verifyCertificate*: [optional; boolean; default true] verifica che il certificato contenga la chiave pubblica restituita da KMS, rifiutando un certificato che non corrisponde alla chiave.

Le chiavi devono essere asimmetriche con uso 'SIGN_VERIFY' per la firma, 'ENCRYPT_DECRYPT' (RSA) per la decifratura o 'KEY_AGREEMENT' (curve NIST) per l'accordo di chiave ECDH. Il provider supporta:

- firma: RSA PKCS#1 v1.5 (SHA256/384/512withRSA), RSA-PSS (RSASSA-PSS, SHA256/384/512withRSAandMGF1) ed ECDSA, sia in formato DER sia nel formato R||S utilizzato dalla firma XML e da JOSE;

- decifratura: RSA-OAEP con SHA-1 o SHA-256 (es. gli algoritmi JOSE 'RSA-OAEP' e 'RSA-OAEP-256', l'algoritmo XML 'rsa-oaep-mgf1p'); RSA PKCS#1 v1.5 (es. 'RSA1_5') non è supportato da AWS KMS;

- accordo di chiave: ECDH (es. gli algoritmi JOSE 'ECDH-ES' ed 'ECDH-ES+A128KW', 'ECDH-ES+A192KW', 'ECDH-ES+A256KW').

.. note::

	Con le firme RSA-PSS i parametri dell'algoritmo devono essere noti al momento della firma: in WS-Security e nella firma XML va utilizzato l'algoritmo 'http://www.w3.org/2007/05/xmldsig-more#rsa-pss' e non i corrispondenti URI legacy 'sha256-rsa-MGF1'.

**Permessi IAM**

Le credenziali utilizzate da GovWay devono consentire sulle chiavi configurate le operazioni 'kms:GetPublicKey' e, a seconda dell'uso, 'kms:Sign', 'kms:Decrypt' o 'kms:DeriveSharedSecret'. Si consiglia di attribuire tali permessi a un ruolo IAM dedicato a GovWay (es. il ruolo dell'istanza EC2 con sorgente 'instanceProfile'), negando le operazioni non necessarie e, se presente, l'accesso a KMS al di fuori del VPC endpoint.

In caso di errore restituito da KMS, il messaggio riporta l'operazione, la chiave, il codice HTTP, il tipo di errore (es. 'DisabledException', 'AccessDeniedException') e l'identificativo della richiesta, utile per ricercare l'operazione in AWS CloudTrail.
