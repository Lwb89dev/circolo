# Report dei test

Esecuzione del 2026-11-30 (`test lintDebug`, assemblaggio debug e release).

**172 test automatici, 0 falliti, 0 saltati** (aggiunti: suoni al volo delle carte, festa, conteggio dei punti, effetti audio). Lint: 0 errori, 20 avvisi (plurali, due convenzioni di Compose, tre falsi «refusi» su parole italiane, Compose BOM non aggiornato).

| Gioco o modulo | Motore | IA | UI | Cosa coprono |
|---|---:|---:|---:|---|
| Scopa | 23 | 5 | 12 | prese, scopa, distribuzione, punteggio, property test, tutorial, ViewModel, disposizione |
| Briscola | 11 | 3 | 6 | prese, punteggio, 2 e 4 giocatori, livelli, ViewModel |
| Tressette | 9 | 3 | 2 | obbligo di seme, accuse, punteggio, ViewModel |
| Sette e Mezzo | 7 | 3 | 3 | matta, sballo, reale, banco, ViewModel |
| Scala Quaranta | 14 | 2 | 4 | combinazioni, apertura, pozzo, jolly, scarti vietati, mano annullata, ViewModel |
| Burraco | 22 | 3 | 4 | giochi e matte (esempi del codice F.I.Bur.), burraco, pozzetto, chiusura, tallone, stallo, ViewModel |
| core (cards, engine, design, persistence) | 16 | | | manifest, mescolata, contrasti, salvataggi |
| features/statistics | | | 3 | aggregazioni |
| core/table | | | 3 | punto di rilascio nel trascinamento |
| app | | | 6 | ogni gioco si apre e si gioca una mossa; percorso benvenuto → collezione → partita; trascinamento sul tavolo |

I property test giocano partite casuali controllando a ogni mossa che nessuna carta si duplichi o sparisca, che non ci siano blocchi e che il registro serializzato si rigiochi identico. I benchmark (decine di migliaia di partite) non hanno mai prodotto mosse illegali.

Il generatore delle carte ha la sua verifica (`npm run validate`): 458 file controllati.

APK: release non firmata 20,5 MB, debug 34,1 MB.

## Prove in emulatore (Scopa, fase precedente)

Android 14, 1080 × 2400, emulatore temporaneo. Verificato a mano con schermate: onboarding, home, impostazioni di partita, tavolo in due e a coppie, consiglio, presa, ripresa dopo chiusura del processo, orientamento orizzontale, tutorial, collezione e scheda del mazzo, ambientazioni, etichette sulle carte. Sulla build di **release** (R8, firmata con una chiave di prova): distribuzione, consiglio, presa, chiusura forzata e ripresa, nessun crash.

### Prestazioni misurate (release, emulatore x86_64 su Ryzen 9)

| Misura | Valore |
|---|---|
| Avvio a freddo (7 prove) | 402–438 ms |
| Memoria al tavolo (PSS) | circa 44 MB |
| CPU a tavolo fermo, 10 s | 0 tick |
| APK release / debug (allora, con un solo mazzo) | 8,5 MB / 21,5 MB |

**Non sono misure da telefono economico** e non c'è ancora una misura dei fotogrammi al secondo.

## Difetti trovati con queste prove e corretti

- Le carte in tavola potevano **sparire** quando il tavolo si restringeva (il contenitore a flusso scartava l'ultima riga).
- In orizzontale il tavolo aveva altezza zero.
- Subito dopo la conferma l'interfaccia diceva ancora «tocca a te» mentre salvava.
- La lettura dell'elenco dei mazzi dipendeva da un dettaglio dell'`AssetManager`.
- Una partita salvata illeggibile non si poteva eliminare.

## Non verificato

- Suoni e vibrazione non ascoltati su un telefono; fluidità delle animazioni non misurata su dispositivo (l'emulatore di prova disegna via software).
- Briscola, Tressette, Sette e Mezzo, Scala Quaranta e Burraco giocati a mano su emulatore o dispositivo: le schermate controllate vengono da test Robolectric.
- Nessun dispositivo fisico.
- TalkBack non provato con la sintesi vocale: è controllata solo la presenza di descrizioni e azioni.
- Caratteri di sistema molto grandi, tablet, pieghevoli.
- Screenshot test automatici.
- Importazione ed esportazione tramite il selettore di file sul dispositivo.
- Fine partita completa giocata a mano (è coperta dai test del ViewModel).
