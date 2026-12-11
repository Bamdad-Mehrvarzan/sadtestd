# Demo della seconda iterazione

Questa guida spiega come avviare PICUS sul proprio computer e provare il percorso della seconda iterazione.

## Video della demo

[Guarda o scarica il video della seconda iterazione](sprint-2/PICUS_demo.mp4).

Il video mostra la dimostrazione di PICUS per lo Sprint 2. Se GitHub non lo riproduce nella pagina, usare il pulsante di download e aprirlo sul proprio computer.

## Preparare il progetto

1. Installare Java 21.
2. Scaricare il repository e aprire la cartella che contiene il file `pom.xml`.
3. Aprire un terminale in quella cartella. I comandi seguenti usano il wrapper Maven incluso nel progetto, che al primo utilizzo scarica Maven e le dipendenze necessarie. Serve una connessione Internet.

## Controllare il progetto e avviarlo

Su Windows eseguire prima il controllo del progetto e dei test:

```powershell
.\mvnw.cmd verify
```

Se il controllo termina con `BUILD SUCCESS`, avviare l’applicazione:

```powershell
.\mvnw.cmd spring-boot:run
```

Su Linux o macOS usare rispettivamente `./mvnw verify` e `./mvnw spring-boot:run`. Chi ha già installato Maven può usare `mvn` al posto del wrapper.

Lasciare aperto il terminale mentre si usa PICUS. Quando l’avvio è terminato, aprire [la pagina di accesso](http://localhost:8080/login) nel browser dello stesso computer.

## Account disponibili al primo avvio

Quando si avvia PICUS con un database nuovo, il programma inserisce automaticamente il Banco, 19 OPT, il catalogo delle misure e alcune richieste di esempio.

| Ruolo | Nome utente | Password iniziale |
|---|---|---|
| Banco | `banco` | `password` |
| OPT Caritas Territoriale | `opt1` | `password` |
| OPT Croce Solidale | `opt2` | `password` |
| Altre 17 OPT | `opt04`, `opt05`, …, `opt20` | `password` |

Nella versione attuale l’elenco iniziale salta il numero 3. Per questo gli account OPT creati automaticamente sono 19. I nomi utente `opt1` e `opt2` si scrivono senza lo zero iniziale.

Gli account elencati servono a provare l’applicazione in locale. La password indicata viene impostata alla creazione dell’account. Un database già usato conserva gli utenti e le password precedenti.

## Operatori e altri account aggiunti dal gruppo

La copia locale della demo del gruppo comprende anche due operatori. Il codice attuale permette al Banco di registrare operatori autonomi o esterni, scegliendone identificativo, nome, nome utente e password.

Questi due operatori non vengono inseriti automaticamente dal programma al primo avvio. Chi scarica il repository con un database nuovo deve accedere come `banco` e registrarli attraverso il modulo di registrazione, scegliendo il tipo `OPERATORE`. Per accedere con un operatore si usano il nome utente e la password scelti durante quella registrazione.

## Dove vengono salvati i dati

PICUS salva il database H2 nella cartella `data/`. Le OPT, gli operatori e le richieste creati durante l’uso restano disponibili ai successivi avvii sullo stesso computer.

Il database locale non è incluso nel repository. Una nuova copia del progetto, avviata senza un database esistente, contiene quindi gli account iniziali descritti sopra. I test usano un database separato in memoria.

## Percorso della review

1. Accedere come `opt1`, consultare il catalogo e creare una richiesta per la misura MIS-03.
2. Verificare che la richiesta sia presente nell'elenco della richiedente.
3. Accedere come `banco`, aprire la richiesta e prenderla in carico.
4. Individuare l'erogatore idoneo OPT-2 e assegnargli l'incarico.
5. Accedere come `opt2` e accettare l'incarico ricevuto.
6. Accedere come `banco` e chiudere la richiesta registrando l'esito.
7. Accedere come `opt1` e verificare lo stato e l'esito della richiesta.

Questo percorso coinvolge #12, #45, #21, #33, #22, #23, #24, #25 e #30. La copertura completa dei criteri di accettazione delle singole storie va verificata durante la review. Il codice comprende l'accettazione e il rifiuto dell'incarico previsti da GRA-US5 nel nuovo MVP presentato nel Canva.

## Verifiche di qualità

- QS-01, issue #57, `Qs01OptDataIsolationTest`: visibilità delle richieste per le organizzazioni coinvolte e rifiuto degli accessi estranei.
- QS-06, issue #58, `Qs06RequestStateTransitionsTest`: transizioni consentite e rifiuto di passaggi illegali.

Il workflow GitHub `Build and test` esegue `mvn verify` sulle pull request. I report Maven si trovano in `target/surefire-reports` dopo l'esecuzione. I report e il database presenti nello ZIP originale non sono inclusi nel repository.

## Architettura e documentazione

Il codice mantiene i package `com.example.demo` della demo ricevuta. I moduli sono `identity`, `organizations`, `catalog`, `providers` e `requests`, con servizi comuni e bootstrap. Il POM mantiene Spring Boot 4.1.2 della demo ricevuta, aggiornando la baseline 3.5.6 del repository iniziale. Le viste e le ADR aggiornate saranno integrate attraverso #53 e #54.
