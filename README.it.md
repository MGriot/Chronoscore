<p align="center">
  <img src="docs/images/icon.png" width="120" alt="Icona di Chronoscore">
</p>

<h1 align="center">Chronoscore</h1>

<p align="center">
  Il segnapunti offline per giochi da tavolo e di carte: un solo schermo condiviso, da 1 a 8 giocatori, senza internet.<br>
  Android 7.0+ · Windows · Linux · un unico codice Compose Multiplatform (Kotlin)
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Italiano</b>
</p>

<p align="center">
  <img src="docs/images/it/phone-neutral.png" width="260" alt="Tavolo da quattro, stile dei posti Neutro">
  <img src="docs/images/it/phone-colored.png" width="260" alt="Tavolo da quattro, stile dei posti Colorato">
  <img src="docs/images/it/phone-winner.png" width="260" alt="Una partita decisa, con Rivincita, Fine e Nuova partita">
</p>

## Documentazione

- **[Guida illustrata](https://mgriot.github.io/Chronoscore/guide/it.html)**: tutto quello che fa l'app, con le schermate. La stessa pagina è nel repository, in [`docs/guide/it.html`](docs/guide/it.html): scaricala e aprila nel browser.
- In inglese: [guida HTML](https://mgriot.github.io/Chronoscore/guide/), [guida in Markdown](docs/USER_GUIDE.md), [changelog](CHANGELOG.md), [come contribuire](CONTRIBUTING.md) e [come funzionano i tavoli condivisi](docs/multi-device.md).

## Download

Scarica l'ultima versione dalle [**Release**](https://github.com/MGriot/Chronoscore/releases/latest):

| Piattaforma | File | Note |
| --- | --- | --- |
| Android 7.0+ | `Chronoscore-1.5.0.apk` | Versione firmata. Consenti l'installazione dal browser o dal gestore file, poi apri il file. Gli aggiornamenti conservano tutte le partite. |
| Windows x64 | `Chronoscore-1.5.0.exe` | Programma di installazione con il suo runtime Java: non serve avere Java. Aggiunge Chronoscore al menu Start. |
| Windows x64 (portatile) | `Chronoscore-windows-x64-1.5.0.jar` | Richiede Java 17+. Avvialo con `java -jar Chronoscore-windows-x64-1.5.0.jar`. |
| Linux x64 (Debian, Ubuntu) | `chronoscore_1.5.0-1_amd64.deb` | Installalo con `sudo apt install ./chronoscore_1.5.0-1_amd64.deb`. |
| Linux x64 (portatile) | `Chronoscore-linux-x64-1.5.0.jar` | Richiede Java 17+. |

Per altri pacchetti Linux, compila dai sorgenti (vedi sotto).

## Funzioni

Tutto quello che va oltre il semplice conteggio è facoltativo e si imposta partita per partita. Con ogni opzione spenta, Chronoscore è un contatore veloce.

### Il tavolo

- **Da 1 a 8 posti su uno schermo.** I posti della metà superiore guardano il lato opposto del tavolo, e ogni posto si gira a passi di 30° verso il suo giocatore.
- **Si conta toccando:** la metà sinistra di un posto toglie 1, la destra aggiunge 1, e tenendo premuto si ripete. Dopo circa un secondo si passa a ±5. Il passo del tocco può arrivare a 1000.
- **Tastierino** che accetta espressioni come `12+5×3`, oppure `+5` per cambiare il valore attuale.
- **Fino a 4 contatori per posto:** Veleno, Comandante, Energia, PV e altri, o uno tuo.
- **Modifica tutti i posti** in un colpo solo, con un solo Annulla per tutto.
- **Strumenti da tavolo:** d4–d20, un dX a scelta fino a d1000, lancio della moneta, scelta del primo giocatore e ordine di turno casuale.

### Turni, tempo e vittoria

- **Turni** con i round, e il segnalino del mazziere che passa a ogni round.
- **Tempo:** cronometro della partita, timer dei posti e limite di turno, oppure un **orologio da scacchi** da 1 a 8 posti con incremento o ritardo.
- **Regole di vittoria:** primo a un obiettivo, fuori sotto o sopra un punteggio, limite di round, e regole come *0 punti = perdente*.
- **Fine della partita** (dopo la 1.5.0): **Fine** mostra un riepilogo con il vincitore, ogni round e i totali. **Rivincita** fa ripartire il gioco con un tocco, e le partite giocate di fila contano come una serie con un totale generale.

### Giochi con il loro punteggio

- **Freccette:** X01, Cricket, Around the Clock e Shanghai, una freccetta alla volta, con leg, set, suggerimenti di chiusura e medie.
- **Sport a set:** tennis, padel, ping pong, badminton, pallavolo e beach volley, punto per punto.
- **Bowling a dieci birilli**, frame per frame.
- **Foglio dei round:** un blocco segnapunti con il calcolo della mano per Scopa, Scopone, Briscola, Burraco, Scala 40 e bocce.
- **Fogli segnapunti a categorie:** Yahtzee, 7 Wonders o uno tuo.
- **Extra di Magic: The Gathering:** danni da comandante, Monarca, Iniziativa e Giorno/Notte.
- **Squadre**, e più di 30 **preset** da cui partire, oltre ai tuoi.

### Giocare insieme

- **Tavoli condivisi:** *Menu → Invita giocatori* mostra un codice QR. Gli ospiti lo inquadrano e il tavolo si apre nel browser del loro telefono, senza installare nulla. Possono guardare o segnare i punti del proprio posto. Funziona via Wi-Fi, con l'hotspot di chi ospita, o via Bluetooth se chi ospita usa Android.
- **Condividi il risultato** come immagine o come testo.

### Storico e statistiche

- **Registro della partita:** la scheda **Riepilogo** con ogni round, i totali e un grafico (dopo la 1.5.0), e la scheda **Modifiche**, dove ogni voce si può correggere o eliminare. Annulla e Ripeti valgono ovunque.
- **Partite salvate**, raggruppate per gioco. Ognuna si può riprendere.
- **Giocatori e statistiche:** vittorie, medie, testa a testa e record.
- **Backup** in un file JSON, ed esportazione di una partita in CSV.

### Privato e accessibile

- **Niente pubblicità, account, tracciamento o server.** Le partite stanno in un database locale, e il backup nel cloud è disattivato. I permessi `INTERNET` e Bluetooth dell'app Android servono solo al tavolo condiviso: se non ospiti, l'app non resta in ascolto e non si annuncia.
- **Italiano e inglese,** secondo la lingua del sistema.
- **Lettori di schermo:** ogni posto si legge come una riga sola, con azioni TalkBack per aggiungere, togliere o inserire un valore.
- **Tema Sistema, Scuro o Chiaro,** posti Neutri o Colorati, e motivi per distinguere i posti.

<p align="center">
  <img src="docs/images/it/dialog-start.png" width="260" alt="Home: continua, avvio rapido, partita personalizzata o partite salvate">
  <img src="docs/images/it/dialog-new-game.png" width="260" alt="Nuova partita, passo 1: gioco e preset">
  <img src="docs/images/it/dialog-recap.png" width="260" alt="Riepilogo dopo due rivincite">
</p>

<p align="center">
  <img src="docs/images/it/phone-sheet.png" width="260" alt="Foglio dei round, con chi è in testa e l'avanzamento verso l'obiettivo">
  <img src="docs/images/it/phone-darts.png" width="260" alt="Freccette 501 con le ultime visite">
  <img src="docs/images/it/dialog-menu.png" width="260" alt="Menu">
</p>

<p align="center">
  <img src="docs/images/it/dialog-invite.png" width="260" alt="Invita giocatori: codice QR, ospiti e chiusura del tavolo">
  <img src="docs/images/it/guest-pick.png" width="220" alt="Un ospite sceglie il posto nel browser">
  <img src="docs/images/it/guest-seat.png" width="220" alt="Il posto di un ospite sul suo telefono">
</p>

<p align="center">
  <img src="docs/images/it/desktop-colored.png" width="800" alt="Desktop, stile dei posti Colorato">
</p>

## Compilare dai sorgenti

Serve il JDK 17+. Per Android serve anche l'Android SDK, con `sdk.dir` impostato in `local.properties`.

```bash
./gradlew :composeApp:run                         # avvia l'app desktop
./gradlew :composeApp:desktopTest                 # test: motore, database e schermate
./gradlew :composeApp:assembleDebug               # APK Android di debug
./gradlew :composeApp:assembleRelease             # APK Android di release (firmato se c'è keystore.properties)
./gradlew :composeApp:packageUberJarForCurrentOS  # JAR desktop per questo sistema
./gradlew :composeApp:packageExe                  # installer .exe per Windows (va anche packageMsi; serve WiX 3)
./gradlew :composeApp:packageDeb                  # .deb per Linux (packageRpm per .rpm)
```

La firma della release legge `keystore.properties` dalla cartella principale. Il file è escluso da git e contiene queste chiavi:

```properties
storeFile=keystore/chronoscore-release.jks
storePassword=…
keyAlias=chronoscore
keyPassword=…
```

Gli installer si creano per il sistema e l'architettura del computer che compila. Per esempio, i pacchetti Linux ARM64 vanno compilati su una macchina ARM64.

Su desktop i dati si trovano qui:

| Piattaforma | Database |
| --- | --- |
| Windows | `%APPDATA%\Chronoscore\chronoscore.db` |
| Linux | `$XDG_DATA_HOME/chronoscore/` (di norma `~/.local/share/chronoscore/`) |

Con `-Dchronoscore.db=<percorso>` puoi usarne un altro.

## Struttura del progetto

Tutto il codice condiviso sta in `composeApp/src/commonMain/kotlin/io/chronoscore/`:

| Percorso | Contenuto |
| --- | --- |
| `model/` | Modelli di dati immutabili e preset predefiniti |
| `engine/` | Le regole: il reducer puro (`GameEngine.reduce`), i risultati e le serie di rivincite |
| `random/` | Dadi, moneta e sorteggio dei posti |
| `data/` | Il repository SQLDelight (migrazioni in `sqldelight/…/*.sqm`), i backup JSON e l'esportazione CSV |
| `party/` | Il tavolo condiviso: stanza, messaggi e collegamento con gli ospiti |
| `viewmodel/` | Il ViewModel con `StateFlow`: salvataggio automatico, partite salvate, impostazioni |
| `ui/` | Il tavolo, le finestre e il design system (`ui/theme`) |

Altre cartelle:

| Percorso | Contenuto |
| --- | --- |
| `docs/guide/` | La guida HTML, in inglese (`index.html`) e in italiano (`it.html`) |
| `docs/ui-kit/` | Il Chronoscore UI Kit seguito dall'interfaccia |
| `tools/` | Generatori delle icone e delle immagini della documentazione |

## Contribuire

[CONTRIBUTING.md](CONTRIBUTING.md) (in inglese) spiega com'è organizzato il codice, cosa serve per una modifica e come si pubblica una versione. [CHANGELOG.md](CHANGELOG.md) elenca le novità di ogni versione. I testi e le immagini per gli store sono in `fastlane/metadata/android/`, in inglese e in italiano.

## Licenza

Chronoscore è software libero: puoi ridistribuirlo e modificarlo secondo i termini della [GNU General Public License](LICENSE) pubblicata dalla Free Software Foundation, versione 3 o, a tua scelta, una successiva (`GPL-3.0-or-later`). È distribuito senza alcuna garanzia.

## Crediti

Caratteri: [Inter e Inter Tight](https://github.com/rsms/inter), SIL Open Font License 1.1 (vedi `docs/licenses/Inter-OFL.txt`).
