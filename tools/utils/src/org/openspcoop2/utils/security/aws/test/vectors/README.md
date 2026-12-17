# Vettori di riferimento AWS Signature V4

Questa directory contiene lo script che genera `../AWSSignatureV4Vectors.java`, la classe con i valori
attesi usati da `AWSSignatureV4Test.testBotocoreVectors`.

## Perché servono

Un test di firma deve confrontare il risultato di GovWay con un valore calcolato da un'implementazione
**indipendente**. Se il valore atteso lo producesse lo stesso codice di GovWay, un errore di firma
passerebbe inosservato.

Come riferimento si usa **botocore**, la libreria Python con cui AWS CLI firma le richieste. Lo script
firma con botocore le stesse richieste che GovWay invia ad AWS (KMS `Encrypt`, `Decrypt`, `GenerateDataKey`,
`Sign`, `GetPublicKey`, STS `AssumeRole`, oltre a casi su path e query string). Per ogni richiesta registra:

- la canonical request;
- la string to sign;
- l'header `Authorization` completo.

Il test Java firma le stesse richieste con `AWSSignatureV4` e confronta i tre valori.

Lo script usa:
- credenziali **fittizie**, quelle d'esempio della documentazione AWS (`AKIDEXAMPLE`, ...);
- una **data di firma fissa** (`SIGNING_DATE`), così i valori sono sempre gli stessi.

Non fa chiamate di rete e non richiede un account AWS.

## Prerequisiti

- Python 3.8 o successivo.
- botocore: è già presente se è installato AWS CLI v2 con Python di sistema, altrimenti
  `pip install --user botocore`. Verifica: `python3 -c "import botocore; print(botocore.__version__)"`.

La versione di botocore usata finisce nel Javadoc della classe generata. Versioni diverse devono produrre
gli stessi valori, perché l'algoritmo SigV4 è stabile.

## Rigenerare la classe

Dalla directory `tools/utils/src/org/openspcoop2/utils/security/aws/test`:

```bash
python3 -I vectors/generate_sigv4_vectors.py AWSSignatureV4Vectors.java
```

Poi rilanciare i test (`TestAWSSignatureV4` nel gruppo TestNG `utils.AWSSignatureV4`). La classe generata
non va modificata a mano.

## Aggiungere o modificare un caso

1. Aprire `generate_sigv4_vectors.py` e aggiungere (o modificare) un elemento della lista `CASES`.
   Per le richieste KMS c'è l'helper `kms(...)`, che imposta regione, servizio, metodo, URL e gli header
   `Content-Type` e `X-Amz-Target`:

   ```python
   kms("kmsReEncrypt",                       # identificativo, usato nei messaggi del test
       "KMS ReEncrypt verso un'altra chiave", # descrizione libera
       "ReEncrypt",                          # operazione: X-Amz-Target = TrentService.ReEncrypt
       '{"CiphertextBlob":"...","DestinationKeyId":"alias/govway-test-byok-2"}',  # corpo esatto
       temporary=True),                      # True: firma con session token (default)
   ```

   Per gli altri servizi si usa direttamente `Case(...)`:

   ```python
   Case("nome", "descrizione", "eu-west-1", "sts", POST, "https://sts.eu-west-1.amazonaws.com/",
        [(CONTENT_TYPE, FORM_CT)],           # header da firmare
        "Action=...",                        # corpo esatto, byte per byte
        True),                               # credenziali temporanee
   ```

   - Gli header indicati sono solo quelli che il chiamante passa ad `AWSSignatureV4.sign(...)`: `host`,
     `x-amz-date` e `x-amz-security-token` li aggiunge il firmatario.
   - Il corpo deve essere identico a quello che GovWay invia: anche uno spazio cambia l'hash.
   - Per STS il corpo deve coincidere con `AWSAssumeRoleCredentialsProvider.buildFormBody()`: il test
     `testAssumeRoleFormBody` lo verifica sul caso `stsAssumeRole`.

2. Rigenerare la classe con il comando sopra.
3. Rilanciare i test: il nuovo caso è verificato automaticamente da `testBotocoreVectors`.

Per cambiare la data o le credenziali fittizie basta modificare `SIGNING_DATE`, `AK`, `AK_TEMP`, `SK` e
`ST` (session token) in testa allo script e rigenerare.

## Confronto con una traccia reale di AWS CLI

Per confrontare una richiesta reale con GovWay:

```bash
aws kms describe-key --key-id alias/govway-test-byok --debug 2>&1 | grep -A20 'CanonicalRequest'
```

botocore scrive nel log `--debug` la `CanonicalRequest`, la `StringToSign` e la `Signature`. Sono gli stessi
campi della traccia `AWSSignatureV4Trace` di GovWay.
