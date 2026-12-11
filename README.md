# PICUS

Progetto di Software Architecture Design del gruppo **GR-07**. PICUS permette alle OPT di inviare richieste di supporto al Banco Alimentare, che può prenderle in carico, assegnarle a un erogatore e programmare gli appuntamenti. Le organizzazioni coinvolte ricevono aggiornamenti nell’applicazione.

[Video Full HD della terza review](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/releases/download/sprint-3-demo/PICUS-Terza-Review-HD.mp4) · [Guida per riprodurre la demo](docs/reviews/sprint-3-demo.md)

## Avvia PICUS su Windows

1. Su GitHub clicca **Code → Download ZIP**. Sul file scaricato, fai clic destro e scegli **Estrai tutto**. Puoi estrarlo sul Desktop.
2. Apri la cartella estratta e fai doppio clic su **`Avvia-PICUS.bat`**. Al primo avvio, tieni Internet attivo e aspetta qualche minuto.
3. Il browser si apre da solo. Entra con uno degli account di prova qui sotto. Se il browser non si apre quando il programma è pronto, apri [la pagina di accesso](http://localhost:8080/accedi).

Il file di avvio prepara Java 21 se manca e compila PICUS al primo avvio da GitHub. I dati di prova vengono creati automaticamente. Per chiudere PICUS, torna alla finestra del programma e premi **Ctrl+C**.

### Entra con un account di prova

| Chi vuoi impersonare | Nome utente | Password |
| --- | --- | --- |
| OPT che invia la richiesta | `opt1` | `password` |
| Banco Alimentare | `banco` | `password` |
| OPT che riceve l’incarico | `opt2` | `password` |

Per provare una prima azione, entra come **`opt1`**, crea una richiesta di prova per la misura **`MIS-03`** e controlla che appaia nel tuo elenco. Nella guida della review trovi anche i passaggi per assegnare la richiesta, confermare un appuntamento e vedere la notifica. [Percorso completo della demo](docs/reviews/sprint-3-demo.md)

### Su macOS o Linux

Installa il [JDK 21](https://adoptium.net/temurin/releases/?version=21). Scarica ed estrai lo ZIP come sopra, apri il Terminale nella cartella che contiene `pom.xml` ed esegui:

```bash
./mvnw spring-boot:run
```

Quando compare `Started DemoApplication`, apri [PICUS](http://localhost:8080/accedi).

## Per il gruppo e per la review

Per eseguire i test da terminale, usare `.\mvnw.cmd verify` su Windows oppure `./mvnw verify` su macOS e Linux. [Risultati GitHub Actions dello Sprint 3](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/actions/runs/46736488495)

Se hai modificato i sorgenti su Windows, chiudi PICUS e fai doppio clic su `Aggiorna-PICUS.bat` prima di riavviare. Questo ricompila la copia locale.

Il database della demo è salvato in `data/`. La chat pubblica può essere configurata con la variabile d’ambiente `GROQ_API_KEY`; il percorso delle richieste e degli appuntamenti funziona senza configurare la chat.

## Documentazione

- [Obiettivo e backlog dello Sprint 3](https://github.com/SAD-2026-UNINA-Projects/GR-07-Repository/issues/69)
- [Indice della documentazione](docs/README.md)
- [Regole per le contribuzioni](CONTRIBUTING.md)

## Repository visibility and licensing

This repository is used for an academic project and must remain private for the
entire duration of the course and until the examination process is completed.

No open-source license is initially assigned to the project. Consequently, the
source code and documentation may not be copied, redistributed or reused
outside the project team without the consent of all contributors.

After the examination, the group may decide, with the agreement of all its
members, whether to:

- keep the repository private;
- make it public without granting reuse rights;
- make it public and adopt an open-source license, preferably the MIT License.

The group is responsible for checking the licenses of third-party software,
libraries, datasets and other materials included in the project.
