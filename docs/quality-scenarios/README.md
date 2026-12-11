# Scenari di qualità

## QS-01 — Isolamento dei dati tra OPT

| Campo | Contenuto del documento |
|---|---|
| Attributo | Security |
| Sorgente | Utente di un’OPT autenticato |
| Stimolo | Tenta di aprire una richiesta di un’altra OPT, anche con link diretto |
| Ambiente | PICUS normalmente operativo |
| Artefatto | Consultazione delle richieste e controllo delle autorizzazioni |
| Risposta | Accesso negato senza esporre dati |
| Misura | Il 100% dei tentativi non autorizzati previsti dai test viene bloccato |

Issue [#57](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/57). Test `Qs01OptDataIsolationTest`. Decisione collegata [ADR 5](../adr/ADR-005-isolamento-per-opt.md).

La regola dell’OPT erogatrice assegnata è uno dei punti da allineare nel documento aggiornato.

## QS-06 — Stati delle richieste e appuntamenti

Il primo giro ADD e la demo verificano il ciclo di vita delle richieste.

| Campo | Contenuto del documento |
|---|---|
| Attributo | Data Integrity |
| Sorgente | Incaricato del Banco autenticato |
| Stimolo | Tenta un passaggio non previsto, come riprendere in carico una richiesta già presa in carico o modificare una richiesta conclusa |
| Ambiente | PICUS normalmente operativo |
| Artefatto | Gestione delle richieste e dei cambi di stato |
| Risposta | Operazione rifiutata e stato precedente invariato |
| Misura | Il 100% dei passaggi non consentiti viene bloccato |

Issue [#58](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/58). Test `Qs06RequestStateTransitionsTest`. Decisione collegata [ADR 6](../adr/ADR-006-transizioni-di-stato-nel-dominio.md).

## Evidenze

La [build della PR [#59](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/59)](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/actions/runs/44299357607) ha eseguito `mvn verify` con Java 21 sul commit `071960125459b50ac036becb6a004239ecc845cc`.

Sono passati 48 test complessivi, di cui 8 QS-01 e 8 QS-06. Non risultano fallimenti, errori o test saltati. L’evidenza riguarda questa versione del codice.

Per ripetere la verifica usare `mvn verify`. La [guida della demo](../reviews/sprint-2-demo.md) descrive avvio e percorso da provare.

[Indice della documentazione](../README.md)
