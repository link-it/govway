.. _tokenNegoziazionePolicy_awsSigV4:

Firma AWS Signature V4
-------------------------------------------------

La modalità di negoziazione con tipo 'AWS Signature V4' consente di invocare servizi AWS (es. AWS KMS, Amazon Bedrock, API Gateway) senza un token da inoltrare: ogni richiesta spedita dal connettore a cui è associata la policy viene firmata con AWS Signature V4 al momento dell'invio. La firma comprende il metodo, la URL, l'hash del body e gli header 'Host', 'X-Amz-Date', 'Content-Type' e gli eventuali header 'X-Amz-\*' spediti (es. 'X-Amz-Target'); vengono aggiunti alla richiesta gli header 'Authorization', 'X-Amz-Date', 'X-Amz-Content-Sha256' e, con credenziali temporanee, 'X-Amz-Security-Token'.

La firma viene calcolata da tutti i connettori HTTP (HttpURLConnection e HttpCore5, anche in modalità NIO). Poiché comprende l'hash del body, la richiesta viene accumulata prima della spedizione, in memoria o su file system oltre la soglia prevista per il dump binario. Le richieste senza body vengono firmate con l'hash del body vuoto. Una richiesta reindirizzata (redirect) non viene firmata nuovamente.

Nella sezione 'Token Endpoint' si indicano:

-  *Credenziali AWS*: sorgente delle credenziali con cui firmare le richieste. Solo con le credenziali statiche le credenziali sono indicate nella policy; le altre sorgenti le ricavano dall'ambiente in cui è in esecuzione GovWay, che deve essere predisposto su ogni nodo:

   -  *Statiche*: nella maschera si indicano 'Access Key ID', 'Secret Access Key' ed eventuale 'Session Token' (solo per credenziali temporanee); all'ambiente non è richiesto nulla;
   -  *Variabili d'ambiente*: nella maschera non si indica nulla; nell'ambiente del processo dell'application server devono essere definite le variabili standard 'AWS_ACCESS_KEY_ID', 'AWS_SECRET_ACCESS_KEY' ed eventualmente 'AWS_SESSION_TOKEN' (sono lette solo come variabili d'ambiente, non come proprietà Java);
   -  *Instance Profile EC2 (IMDSv2)*: nella maschera si possono indicare, facoltativamente, l'endpoint del servizio dei metadati (IMDS) e il nome del ruolo (se non indicato viene utilizzato il ruolo associato all'istanza); nell'ambiente GovWay deve essere in esecuzione su un'istanza EC2 con un ruolo IAM associato (instance profile) e il servizio dei metadati deve essere raggiungibile dal processo; se GovWay è in un container sull'istanza, l'hop limit dei metadati deve essere almeno 2. L'endpoint IMDS viene scelto nel seguente ordine:

      #. il valore del campo 'Endpoint IMDS', se indicato;
      #. altrimenti il valore della variabile d'ambiente 'AWS_EC2_METADATA_SERVICE_ENDPOINT', se definita (es. per utilizzare l'endpoint IPv6 'http://[fd00:ec2::254]');
      #. altrimenti l'indirizzo standard 'http://169.254.169.254'.

   -  *Container (ECS, EKS)*: nella maschera non si indica nulla; nell'ambiente devono essere presenti le variabili 'AWS_CONTAINER_CREDENTIALS_RELATIVE_URI' (ECS) o 'AWS_CONTAINER_CREDENTIALS_FULL_URI' (EKS Pod Identity) con, per quest'ultima, il token in 'AWS_CONTAINER_AUTHORIZATION_TOKEN_FILE' o 'AWS_CONTAINER_AUTHORIZATION_TOKEN'; di norma sono impostate dalla piattaforma quando al task o al pod è associato un ruolo IAM;
   -  *Catena di default*: nell'ambiente viene utilizzata la prima sorgente disponibile, nell'ordine variabili d'ambiente, endpoint dei container e instance profile; nella maschera si possono indicare, facoltativamente, i campi 'Endpoint IMDS' e 'Ruolo', con lo stesso significato descritto per l'instance profile, utilizzati solo se nessuna delle sorgenti precedenti è disponibile.

-  *AssumeRole*: se abilitato, con le credenziali della sorgente viene assunto il ruolo indicato tramite AWS STS e le richieste vengono firmate con le credenziali temporanee ottenute; le credenziali della sorgente devono avere il permesso 'sts:AssumeRole' sul ruolo e la trust policy del ruolo deve consentirne l'assunzione. La chiamata a STS utilizza i parametri 'Connection Timeout', 'Read Timeout', 'Https' e 'Proxy' della policy, presenti solamente con AssumeRole abilitato.

Nella sezione 'AWS Signature V4' si indicano la *Regione* (es. eu-west-1) e il *Servizio* (es. kms, bedrock, execute-api) della firma, oltre ai dati della sorgente delle credenziali.

Con AssumeRole abilitato, nella sezione 'AssumeRole' si indicano:

-  *Role ARN*: ARN del ruolo da assumere (es. arn:aws:iam::123456789012:role/govway);
-  *Nome Sessione*: nome della sessione (se non indicato: govway);
-  *External ID*: identificativo esterno richiesto dalla trust policy del ruolo;
-  *Durata Sessione*: durata in secondi delle credenziali temporanee (da 900 a 43200);
-  *Regione STS* ed *Endpoint STS*: se non indicati viene utilizzato l'endpoint regionale 'https://sts.<regione>.amazonaws.com/'; è possibile indicare ad esempio l'endpoint di un VPC endpoint.

I campi testuali (Regione, Servizio, credenziali statiche, endpoint e ruolo IMDS, Role ARN, Nome Sessione, External ID, Regione ed Endpoint STS) possono essere definiti tramite costanti o possono contenere parti dinamiche risolte a runtime dal Gateway (per maggiori dettagli :ref:`valoriDinamici`); ad esempio '${clientApplicationConfig:awsRoleArn}' consente di assumere un ruolo differente per ogni applicativo richiedente. I valori risolti concorrono alla chiave della cache della negoziazione (i valori riservati solamente come impronta SHA-256); l'inclusione di ciascun campo è configurabile tramite le proprietà 'org.openspcoop2.pdd.retrieveToken.cacheKey.aws.\*' del file govway.properties.

Le credenziali temporanee (AssumeRole, instance profile, container) vengono mantenute in cache e rinnovate prima della scadenza; un errore transitorio di AWS STS o del servizio dei metadati (limitazione del traffico, errore interno, firma non riconosciuta, errore di comunicazione) provoca un singolo nuovo tentativo, disattivabile con la proprietà 'org.openspcoop2.pdd.retrieveToken.aws.credentials.retry' del file govway.properties; la negoziazione registrata nella transazione riporta regione, servizio, sorgente, Access Key ID, eventuale ruolo assunto e scadenza delle credenziali, mai la Secret Access Key o il Session Token.

Gli errori di firma dei servizi AWS (es. 'InvalidSignatureException', 'SignatureDoesNotMatch') riportano nel messaggio la richiesta canonica ricevuta, compreso il Session Token delle credenziali usate dal Gateway: nelle risposte d'errore il valore viene sostituito dal segnaposto '\*\*\*SESSION-TOKEN-MASKED-BY-GOVWAY\*\*\*' prima che la risposta venga registrata o restituita al chiamante.

Le sezioni 'Dati Richiesta', 'Dati Risposta', 'DPoP' e 'Token Forward' non sono previste per questa modalità.
