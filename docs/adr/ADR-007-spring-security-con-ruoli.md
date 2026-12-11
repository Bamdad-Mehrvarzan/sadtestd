# ADR 7 — Spring Security con ruoli


## Stato

Accettato

## Contesto

Esistono ruoli diversi (per esempio incaricato del Banco e utente di un'OPT) con permessi
diversi. L'accesso a PICUS richiede autenticazione (ACC-US1). QS-01 richiede di conoscere l'OPT
dell'utente autenticato

## Decisione

Autenticazione e autorizzazione per ruolo con Spring Security, a monte dei controller.
L'identità, il ruolo e l'organizzazione dell'utente corrente sono esposti dal modulo identity tramite
identity.api

## Conseguenze
  - Soluzione integrata con Spring MVC
  - Fornisce a QS-01 l’identità affidabile da cui prendere l’OPT

[Documento di riferimento](../architecture/PICUS.pdf) · [Indice delle ADR](README.md)
