# ADR 1 — Monolite modulare


## Stato

Accettato

## Contesto

Il team ha poca esperienza e tempo limitato. Servono iterazioni brevi e un deploy
semplice. Il vincolo di progetto è un server monolitico modulare con Spring Boot.

## Decisione

Un'unica applicazione Spring Boot distribuita come un solo jar (picus.jar), suddivisa in
cinque moduli: identity, organizations, catalog, providers, requests. I moduli comunicano solo tramite
la propria api.

## Conseguenze
- Vantaggi:
  - Deploy e sviluppo semplici.
  - I confini dei moduli permettono in futuro di estrarre servizi separati
- Svantaggi:
  - I confini tra moduli reggono solo se le regole di dipendenza sono rispettate

[Documento di riferimento](../architecture/PICUS.pdf) · [Indice delle ADR](README.md)
