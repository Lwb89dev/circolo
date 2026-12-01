# Report dei test

Esecuzione del 2026-12-01 (`test lintDebug`, assemblaggio debug e release).

**204 test automatici, 0 falliti, 0 saltati** (aggiunti: regole e valutatori del poker, i sette livelli, la strategia addestrata, il tavolo del poker, il nome del livello nella partita in sospeso). Lint: 0 errori, 35 avvisi (24 plurali; poi presunti refusi su parole italiane, due costanti di vibrazione presenti solo da API 30, quattro convenzioni di Compose, Compose BOM non aggiornato).

| Gioco o modulo | Motore | IA | UI | Cosa coprono |
|---|---:|---:|---:|---|
| Scopa | 23 | 5 | 12 | prese, scopa, distribuzione, punteggio, property test, tutorial, ViewModel, disposizione |
| Briscola | 11 | 3 | 6 | prese, punteggio, 2 e 4 giocatori, livelli, ViewModel |
| Tressette | 9 | 3 | 2 | obbligo di seme, accuse, punteggio, ViewModel |
| Sette e Mezzo | 7 | 3 | 3 | matta, sballo, reale, banco, ViewModel |
| Scala Quaranta | 14 | 2 | 4 | combinazioni, apertura, pozzo, jolly, scarti vietati, mano annullata, ViewModel |
| Burraco | 22 | 3 | 4 | giochi e matte (esempi del codice F.I.Bur.), burraco, pozzetto, chiusura, tallone, stallo, ViewModel |
| Poker (Texas e all'italiana) | 20 | 5 | 4 | valutatori, piatti laterali, apertura e cambio, livelli, copertura della strategia addestrata, ViewModel |
| core (cards, engine, design, persistence) | 18 | | | manifest, mescolata, contrasti, salvataggi |
| core/audio | | | 3 | effetti audio |
| features/statistics | | | 3 | aggregazioni |
| core/table | | | 3 | punto di rilascio nel trascinamento |
| app | | | 12 | ogni gioco si apre e si gioca una mossa; percorso benvenuto → collezione → partita; trascinamento sul tavolo; livello della partita in sospeso |

I property test giocano partite casuali controllando a ogni mossa che nessuna carta si duplichi o sparisca, che non ci siano blocchi e che il registro serializzato si rigiochi identico. I benchmark (decine di migliaia di partite) non hanno mai prodotto mosse illegali.

Il generatore delle carte ha la sua verifica (`npm run validate`): 458 file controllati.

APK: release non firmata 24,6 MB, debug 38,8 MB; circa 4 MB sono le strategie del poker.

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

## Prove in emulatore del poker (2026-12-01)

Android 14, 1080 × 2340, emulatore temporaneo x86_64.

- Build di **debug**, verificate a schermo: home, impostazioni, tavolo del Texas (puntate, flop, confronto delle carte), apertura e cambio all'italiana, orizzontale.
- Build di **release** (R8, firmata con una chiave di prova): Texas e italiano a due, livello 7. Le strategie addestrate **si caricano** (controllo con una stampa temporanea, poi tolta: senza, il 7 ripiegherebbe sul gioco del 6 senza dirlo). Dopo chiusura forzata il Texas riprende con le stesse carte e lo stesso piatto.

| Misura (una sola lettura ciascuna) | Valore |
|---|---|
| Caricamento della strategia, Texas 100 bb | 255 ms |
| Caricamento della strategia, italiano 100 inviti | 216 ms |
| Heap Java al tavolo, prima e dopo la strategia italiana | circa 6 → 31 MB |
| Memoria totale al tavolo (PSS), prima e dopo | circa 99 → 125 MB |

## Difetti trovati con queste prove e corretti

- Le carte in tavola potevano **sparire** quando il tavolo si restringeva (il contenitore a flusso scartava l'ultima riga).
- In orizzontale il tavolo aveva altezza zero.
- Subito dopo la conferma l'interfaccia diceva ancora «tocca a te» mentre salvava.
- La lettura dell'elenco dei mazzi dipendeva da un dettaglio dell'`AssetManager`.
- Una partita salvata illeggibile non si poteva eliminare.
- Poker: il pulsante «Consiglio» finiva schiacciato in una colonnina che gonfiava le righe.
- Poker: il gettone del mazziere passava al successivo mentre si guardavano ancora le carte.
- Poker: a piatto diviso non si diceva quanto si era vinto.
- Poker: la home chiamava «Campione» le partite in sospeso ai livelli 6 e 7.

## Non verificato

- Suoni e vibrazione non ascoltati su un telefono; fluidità delle animazioni non misurata su dispositivo (l'emulatore di prova disegna via software).
- Briscola, Tressette, Sette e Mezzo, Scala Quaranta e Burraco giocati a mano su emulatore o dispositivo: le schermate controllate vengono da test Robolectric.
- Poker: nessuna partita intera giocata a mano; al tavolo viste poche mani, in due e in quattro (cinque e sei posti non guardati); suoni delle fiches non ascoltati.
- Tempi e memoria della strategia addestrata su un telefono vero, soprattutto economico.
- Quanto il 7 del poker si lascia sfruttare da un avversario che lo studia.
- Nessun dispositivo fisico.
- TalkBack non provato con la sintesi vocale: è controllata solo la presenza di descrizioni e azioni.
- Caratteri di sistema molto grandi, tablet, pieghevoli.
- Screenshot test automatici.
- Importazione ed esportazione tramite il selettore di file sul dispositivo.
- Fine partita completa giocata a mano (è coperta dai test del ViewModel).
