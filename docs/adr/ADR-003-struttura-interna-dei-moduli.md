# ADR 3 — Struttura interna dei moduli


## Stato

Accettato

## Contesto

Servono modificabilità e dipendenze controllate, e serve un posto preciso per le regole di
QS-01 e QS-06

## Decisione

Ogni modulo ha cinque package: web, application, domain, infrastructure, api. Inoltre,
devono essere rispettate le seguenti regole di dipendenza:
- web chiama application, mai i repository;
- application dipende dal domain e implementa l’api del modulo;
- infrastructure implementa i repository definiti nel domain;
- Gli altri moduli si usano solo tramite la loro api.

## Conseguenze
- Vantaggi:
  - Punti precisi dove collocare i controlli e le regole di stato
- Svantaggi:
  - Richiede più package e codice di mappatura

[Documento di riferimento](../architecture/PICUS.pdf) · [Indice delle ADR](README.md)
