# ADR 4 — Database relazionale con JPA


## Stato

Accettato

## Contesto

Serve persistenza semplice.

## Decisione

Database relazione, con accesso tramite JPA (Spring Data JPA). I repository sono
interfacce nel domain, implementate da adapter JPA nel package infrastructure.

## Conseguenza
- Il dominio resta indipendente dalla persistenza grazie alle interfacce

[Documento di riferimento](../architecture/PICUS.pdf) · [Indice delle ADR](README.md)
