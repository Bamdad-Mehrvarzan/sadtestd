# ADR 5 — Isolamento per OPT nel livello application


## Stato

Proposta

## Contesto

QS-01 richiede che un utente di un'OPT non possa accedere alle richieste di un'altra OPT.
Il 100% dei tentativi non autorizzati nei test deve essere bloccato

## Decisione

Il controllo di appartenenza è nel servizio applicativo (RequestService). L'organizzazione
è sempre presa dall'utente autenticato (tramite identity.api) e mai dai parametri della richiesta. Ogni
query parte dall'organizzazione dell'utente, anche per l'accesso a una singola richiesta; se la
richiesta non appartiene all'OPT, l'accesso è negato senza esporre dati

## Conseguenze
- Vantaggi:
  - L’utente non può falsificare l’OPT tramite parametri

[Documento di riferimento](../architecture/PICUS.pdf) · [Indice delle ADR](README.md)
