# ADR 6 — Transizioni di stato incapsulate nel dominio


## Stato

Proposta

## Contesto

QS-06 richiede che passaggi di stato non previsti (per esempio riprendere in carico una
richiesta già presa in carico, o modificare una richiesta conclusa) siano rifiutati lasciando invariato lo
stato. Il 100% dei passaggi non consentiti deve essere bloccato

## Decisione

L'entità ServiceRequest ha un enum RequestStatus (Inviata, In programmazione,
Completata, Annullata, Rifiutata) e metodi che sollevano un errore se il passaggio non è consentito.
Gli stati finali non sono più modificabili. RequestService invoca i metodi e propaga l'errore al
controller

## Conseguenze
- Vantaggi:
  - Nessun modo di cambiare stato aggirando le regole
- Svantaggi:
  - Le condizioni di ciascun passaggio non sono ancora definite con il Banco; vanno
          concordate.
  - L’aggiunta di stati richiede modifiche al dominio

[Documento di riferimento](../architecture/PICUS.pdf) · [Indice delle ADR](README.md)
