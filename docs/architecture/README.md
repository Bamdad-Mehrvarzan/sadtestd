# Architettura PICUS

- **Sprint 2** · [ADD e ADR della seconda iterazione](PICUS.pdf)
- **Sprint 3** · [ADD e ADR aggiornati per la terza review](ADD-ADR-terza-review.pdf)

## Documento di riferimento

[PICUS — Attribute-Driven Design (ADD)](PICUS.pdf) contiene il primo giro ADD sul flusso delle richieste, i cinque moduli, le regole di dipendenza, le viste architetturali, il backlog architetturale e le sette Architecture Decision Record (ADR).

Questa è la versione condivisa il 17 novembre 2026. Il gruppo sta preparando una versione aggiornata del documento.

## Viste architetturali

Le immagini sono estratte dal documento originale. I titoli seguono quelli usati nel testo.

### Vista dei moduli

![Vista dei moduli](diagrams/vista-dei-moduli.png)

### Struttura interna di un modulo

![Struttura interna di un modulo](diagrams/struttura-interna-di-un-modulo.png)

### Vista component-and-connector

![Vista component-and-connector](diagrams/vista-component-and-connector.png)

### Vista di deployment

![Vista di deployment](diagrams/vista-di-deployment.png)

## Architecture Decision Record (ADR)

Le sette decisioni del documento sono consultabili anche singolarmente nell’[indice delle ADR](../adr/README.md). Gli stati sono quelli riportati nel documento originale.

## Collegamenti al lavoro dello sprint

- [#52](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/52) raccoglie obiettivo e backlog dello Sprint 2.
- [#53](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/53) riguarda le viste architetturali.
- [#54](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/54) riguarda ADD e ADR.
- [#55](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/55) riguarda il codice e l’avvio della demo.
- [#57](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/57) e [#58](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/58) riguardano QS-01 e QS-06.

## MVP aggiornato

Il nuovo MVP presentato nel Canva comprende GRA-US5, cioè accettare o rifiutare la proposta. Questa funzionalità è presente anche nella demo. Il PDF dello Sprint 2 documenta le scelte iniziali. L’aggiornamento presentato alla terza review è collegato all’inizio di questa pagina.

## Ambiente della demo

La demo viene eseguita in locale. Il browser accede tramite HTTP all’applicazione Spring Boot e il database H2 è salvato su file nello stesso computer. La Vista di deployment rappresenta un application host e un database server collegati tramite JDBC, con accesso HTTPS dal browser.

## Decisioni proposte

ADR 5 e ADR 6 sono nello stato Proposta, in attesa dell’approvazione della professoressa.

## Aspetti da approfondire nella review

La registrazione delle OPT è un caso da esaminare per verificare i collegamenti tra moduli. Attualmente RequestController usa direttamente OptRegistrationService del modulo organizations. La regola architetturale proposta prevede che i moduli comunichino attraverso le loro api.

## Backlog architetturale

Dal documento originale restano da approfondire la gestione degli appuntamenti, la matrice dettagliata dei permessi, gli operatori senza account, le proposte parallele, notifiche e comunicazioni, la traccia delle modifiche e l’ambiente di deployment con le prestazioni. GRA-US5 è compresa nel nuovo MVP.

[Indice della documentazione](../README.md)
