# Demo della terza iterazione

## Video della demo

[Scarica il video Full HD dello Sprint 3](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/releases/download/sprint-3-demo/PICUS-Terza-Review-HD.mp4). La versione Full HD (1920 × 1080) è quella usata nella presentazione. Gli altri montaggi si trovano nella [release della demo](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/releases/tag/sprint-3-demo).

[Versione precedente della demo](sprint-3/PICUS-demo-sprint-3.mp4)

## Percorso per la review

1. Accedere come `opt1`, creare una richiesta di prova per la misura `MIS-03` e scegliere un comune dall’elenco.
2. Accedere come `banco`, prendere in carico la richiesta e inviare l’incarico a OPT-2.
3. Accedere come `opt2` e accettare l’incarico. Inserire una disponibilità se richiesta dalla schermata.
4. Tornare come `banco` e confermare un appuntamento con data e ora future.
5. Accedere come `opt1`, aprire la notifica interna e riaprire la richiesta. L’appuntamento confermato e i dettagli visibili all’OPT devono restare disponibili dopo aver ricaricato la pagina.
6. Per mostrare un caso di errore, tentare la conferma con una data passata. PICUS deve mostrare il messaggio di validazione e conservare l’appuntamento precedente, se presente.

Le istruzioni per partire da un clone pulito sono nel [README](../../README.md). Usare esclusivamente dati di prova.

## Architettura e decisioni

- **Vista dei moduli.** Il flusso coinvolge richieste, appuntamenti, notifiche e identità. Il Banco opera sulle richieste, il servizio appuntamenti gestisce conferma e variazioni, il modulo notifiche registra gli eventi di workflow.
- **Vista component-and-connector.** Il browser invia il form al controller Spring MVC. Il servizio applicativo valida l’azione, aggiorna la richiesta e pubblica l’evento di workflow. Il listener salva la notifica. L’OPT la consulta dal browser nella propria sessione.
- **Vista di deployment.** Browser e applicazione Spring Boot girano in locale nella demo. Thymeleaf genera le pagine e H2 salva i dati su disco. La chat pubblica può usare Groq se configurato. Il percorso appuntamenti e notifiche si svolge in locale.

Le motivazioni delle scelte, tra cui persistenza degli appuntamenti, controllo della concorrenza e notifiche tramite eventi, sono nel [documento ADD e ADR fornito dal gruppo](../architecture/ADD-ADR-terza-review.pdf).

## Evidenze e perimetro

La [verifica GitHub Actions dello Sprint 3](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/actions/runs/46736488495) riporta 190 test superati. Per ripetere la verifica in locale, eseguire `.\mvnw.cmd verify` su Windows oppure `./mvnw verify` su macOS o Linux.

- Appuntamenti e variazioni: `AppointmentWorkflowTest`, `AppointmentChangeWorkflowTest`.
- Notifiche e ricevute: `NotificationsTest`, `NotificationReadReceiptsTest`.
- Errori di salvataggio: `AppointmentStorageFailureTest`, `CreateRequestFailureTest`.
- Scenari da verificare: #63–#68. Ripetere anche QS-01 (#57) e QS-06 (#58). La revoca degli accessi e delle sessioni (QS-03) è indicata come parziale nell’ADD/ADR.

Il [backlog dello Sprint 3](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/69) raccoglie le storie, le evidenze e le attività della review.
