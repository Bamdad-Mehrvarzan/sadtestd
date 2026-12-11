# ADR 2 — Spring MVC con Thymeleaf


## Stato

Accettato

## Contesto

Il vincolo impone Spring Boot e Spring MVC.

## Decisione

Interfaccia web con Sping MVC e template Thymeleaf, per la gestione di un'interfaccia
utente renderizzata dal server (evitando la complessità iniziale di un frontend separato)

## Conseguenze
  - Deploy e sviluppo semplici.
  - I confini dei moduli permettono in futuro di estrarre servizi separati

[Documento di riferimento](../architecture/PICUS.pdf) · [Indice delle ADR](README.md)
