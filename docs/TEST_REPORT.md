# Report dei test

Esecuzione del 2026-11-30, tutti i task rieseguiti da zero (`--rerun-tasks --no-build-cache`).

**60 test automatici, 0 falliti, 0 saltati.** Lint: 0 errori, 1 avviso voluto (Compose BOM non aggiornato).

| Modulo | Test | Cosa coprono |
|---|---:|---|
| games/scopa/engine | 23 | prese (esempi di pagat), obbligo di presa, scopa e ultima giocata, distribuzione e tre re, punteggio e parità, fine partita, property test, osservazione senza segreti |
| games/scopa/ui | 12 | scenari del tutorial, ViewModel (salvataggio e ripristino, doppio tocco, mossa illegale, statistiche, carte scoperte, partita illeggibile), disposizione delle carte su 840 combinazioni di spazio |
| games/scopa/ai | 5 | tutti i livelli solo mosse legali, decisione invariante alle carte nascoste, riproducibilità, annullamento, tetto di tempo |
| core/cards | 5 | 17 manifest validi, file presenti, compatibilità, composizioni |
| core/persistence | 5 | ordine del registro, sostituzione della partita, archiviazione, esportazione/importazione, file estranei |
| core/engine | 3 | SplitMix64 contro valori di riferimento, determinismo, uniformità della mescolata |
| core/design | 3 | contrasti della palette e delle ambientazioni |
| features/statistics | 3 | aggregazioni |
| app | 1 | percorso completo benvenuto → home → collezione → partita, con controllo delle azioni accessibili sulle carte |

Il property test della Scopa gioca 1.500 partite casuali (**5.416 smazzate**, 10 ridistribuzioni) controllando a ogni mossa che nessuna carta si duplichi o sparisca, poi rigioca il registro serializzato.

Il generatore delle carte ha la sua verifica (`npm run validate`): 82 file controllati.

## Prove in emulatore

Android 14, 1080 × 2400, emulatore temporaneo. Verificato a mano con schermate: onboarding, home, impostazioni di partita, tavolo in due e a coppie, consiglio, presa, ripresa dopo chiusura del processo, orientamento orizzontale, tutorial, collezione e scheda del mazzo, ambientazioni, etichette sulle carte. Sulla build di **release** (R8, firmata con una chiave di prova): distribuzione, consiglio, presa, chiusura forzata e ripresa, nessun crash.

### Prestazioni misurate (release, emulatore x86_64 su Ryzen 9)

| Misura | Valore |
|---|---|
| Avvio a freddo (7 prove) | 402–438 ms |
| Memoria al tavolo (PSS) | circa 44 MB |
| CPU a tavolo fermo, 10 s | 0 tick |
| APK release / debug | 8,5 MB / 21,5 MB (di cui circa 5,2 MB di mazzi) |

**Non sono misure da telefono economico** e non c'è ancora una misura dei fotogrammi al secondo.

## Difetti trovati con queste prove e corretti

- Le carte in tavola potevano **sparire** quando il tavolo si restringeva (il contenitore a flusso scartava l'ultima riga).
- In orizzontale il tavolo aveva altezza zero.
- Subito dopo la conferma l'interfaccia diceva ancora «tocca a te» mentre salvava.
- La lettura dell'elenco dei mazzi dipendeva da un dettaglio dell'`AssetManager`.
- Una partita salvata illeggibile non si poteva eliminare.

## Non verificato

- Nessun dispositivo fisico.
- TalkBack non provato con la sintesi vocale: è controllata solo la presenza di descrizioni e azioni.
- Caratteri di sistema molto grandi, tablet, pieghevoli.
- Screenshot test automatici.
- Importazione ed esportazione tramite il selettore di file sul dispositivo.
- Fine partita completa giocata a mano (è coperta dai test del ViewModel).
