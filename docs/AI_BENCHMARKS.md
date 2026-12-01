# Benchmark dell'IA

Misure del 2026-11-30, strumento `tools/ai-benchmark`. Output grezzo in [`benchmarks/`](benchmarks/).

## Metodo

- Partite complete (Scopa a 11 punti, Briscola a mano singola), senza interfaccia; ogni mossa passa dalle regole vere.
- Per ogni seme si giocano **due partite a posti scambiati** con le stesse smazzate, per ridurre il peso della fortuna.
- Seme base 40: i risultati sono ripetibili (le simulazioni si contano; il tempo massimo qui non interviene).
- Intervallo di confidenza di Wilson al 95%.
- Macchina: AMD Ryzen 9 8940HX (16 core, 32 thread), 28 partite in parallelo, JDK 21.

```bash
./gradlew :tools:ai-benchmark:run --args="--games=1000 --threads=28 --pairs=2:1,3:2,4:3,5:4,5:3,5:1,ismcts:4"
./gradlew :tools:ai-benchmark:run --args="--games=400 --players=4 --threads=28 --pairs=2:1,3:2,4:3,5:4,5:1"
```

## Scopa in due (1.000 partite per riga)

| A contro B | Vittorie di A | IC 95% | Punti medi | A: ms medi / p95 | Violazioni |
|---|---:|---|---|---|---:|
| Occasionale – Principiante | 75,4% | 72,6–78,0 | 11,32 – 7,65 | 0,07 / 0,12 | 0 |
| Esperto – Occasionale | 59,6% | 56,5–62,6 | 10,24 – 8,91 | 0,13 / 0,37 | 0 |
| Maestro – Esperto | 66,4% | 63,4–69,3 | 10,69 – 8,25 | 6,5 / 16,8 | 0 |
| Campione – Maestro | 62,4% | 59,4–65,3 | 10,48 – 8,88 | 88 / 258 | 0 |
| Campione – Esperto | 73,3% | 70,5–75,9 | 11,10 – 7,84 | 87 / 256 | 0 |
| Campione – Principiante | 93,4% | 91,7–94,8 | 12,25 – 5,35 | 87 / 255 | 0 |
| *IS-MCTS – Maestro* | 60,6% | 57,5–63,6 | 10,51 – 8,99 | 299 / 712 | 0 |

## Scopa in quattro, a coppie (400 partite per riga)

| A contro B | Vittorie di A | IC 95% | Punti medi | A: ms medi / p95 | Violazioni |
|---|---:|---|---|---|---:|
| Occasionale – Principiante | 78,8% | 74,5–82,5 | 11,51 – 7,23 | 0,08 / 0,17 | 0 |
| Esperto – Occasionale | 55,8% | 50,9–60,5 | 9,97 – 9,18 | 0,18 / 0,47 | 0 |
| Maestro – Esperto | 60,3% | 55,4–64,9 | 10,29 – 8,85 | 6,9 / 17,0 | 0 |
| Campione – Maestro | 66,8% | 62,0–71,2 | 10,82 – 8,56 | 386 / 2.096 | 0 |
| Campione – Principiante | 91,0% | 87,8–93,4 | 12,32 – 5,69 | 388 / 2.062 | 0 |

Ogni livello batte quello immediatamente inferiore con l'intervallo sopra il 50%. Il passo più debole è Esperto–Occasionale in quattro (limite inferiore 50,9%): lì c'è margine di miglioramento.

La Scopa ha molta fortuna: il livello più alto **non** vince ogni partita.

## Memoria

Heap in uso campionato a fine confronto, con 28 partite in parallelo: 826 MiB in due, 405 MiB in quattro. È un valore d'insieme della macchina virtuale, non il consumo di una singola decisione. L'app, ferma al tavolo, usa circa 44 MB (vedi [TEST_REPORT.md](TEST_REPORT.md)).

## Briscola

Misure del 2026-11-30, mano singola, seme 40, pareggi contati mezza vittoria. Output grezzo: [`briscola-2-giocatori.txt`](benchmarks/briscola-2-giocatori.txt), [`briscola-4-giocatori.txt`](benchmarks/briscola-4-giocatori.txt).

| A contro B | In due (1.000) | IC 95% | In quattro (600) | IC 95% |
|---|---:|---|---:|---|
| Occasionale – Principiante | 71,6% | 68,7–74,3 | 60,3% | 56,4–64,2 |
| Esperto – Occasionale | 62,7% | 59,6–65,6 | 61,8% | 57,8–65,6 |
| Maestro – Esperto | 63,3% | 60,2–66,2 | 67,8% | 64,0–71,4 |
| Campione – Maestro | 58,3% | 55,2–61,3 | 55,1% | 51,1–59,0 |
| Campione – Principiante | 93,0% | 91,2–94,4 | 87,0% | 84,1–89,5 |

Zero mosse illegali. Tempo per mossa del Campione: 83 ms medi e 185 ms al 95° percentile in due, 137 e 306 ms in quattro (PC, 28 partite in parallelo).

```bash
./gradlew :tools:ai-benchmark:run --args="--game=briscola --games=1000 --threads=28 --pairs=2:1,3:2,4:3,5:4,5:3,5:1"
./gradlew :tools:ai-benchmark:run --args="--game=briscola --players=4 --games=600 --threads=28 --pairs=2:1,3:2,4:3,5:4,5:1"
```

**Messa a punto:** il primo Esperto in quattro non batteva l'Occasionale (48,5%). La causa era il peso troppo basso dato alle briscole; con un peso diverso per due e per quattro giocatori ora lo batte in entrambi i casi.

## Tressette

Misure del 2026-11-30, una mano (a parità si continua), seme 40. Output grezzo: [`tressette-4-giocatori.txt`](benchmarks/tressette-4-giocatori.txt), [`tressette-2-giocatori.txt`](benchmarks/tressette-2-giocatori.txt).

| A contro B (1.000 partite) | In quattro | IC 95% | In due | IC 95% |
|---|---:|---|---:|---|
| Occasionale – Principiante | 68,7% | 65,8–71,5 | 72,8% | 70,0–75,5 |
| Esperto – Occasionale | 52,6% | 49,5–55,7 | 52,8% | 49,7–55,9 |
| Maestro – Esperto | 64,5% | 61,5–67,4 | 67,4% | 64,4–70,2 |
| Campione – Maestro | 57,2% | 54,1–60,2 | 59,4% | 56,3–62,4 |
| Campione – Principiante | 82,2% | 79,7–84,4 | 84,2% | 81,8–86,3 |

Zero mosse illegali. Campione: 55 ms medi e 190 ms al 95° percentile in quattro, 87 e 243 ms in due.

**Il passo più debole di tutto il progetto è Esperto – Occasionale** (intervallo che tocca il 50% su 1.000 partite; su 2.000 la stessa politica dava 54%, intervallo 52–56). Provate e scartate perché peggiorative: incassare i comandi appena possibile, evitare i semi in cui l'avversario è vuoto, uscire basso nel seme dove si ha il tre o il due. La prima versione dell'Esperto perdeva contro l'Occasionale (37,5% in due) per una stima del rischio che attribuiva all'avversario anche le carte del mazzo.

## Sette e mezzo

Misure del 2026-11-30: partite di 20 mani, uno contro uno, banco a rotazione, 2.000 partite a riga, pareggi contati mezza vittoria. Output grezzo: [`setteemezzo-2-giocatori.txt`](benchmarks/setteemezzo-2-giocatori.txt).

| A contro B | Punteggio di A | IC 95% | Punti medi in più |
|---|---:|---|---:|
| Occasionale – Principiante | 56,4% | 54,2–58,5 | 1,6 |
| Esperto – Occasionale | 52,2% | 50,0–54,4 | 0,5 |
| Maestro – Esperto | 52,9% | 50,7–55,1 | 0,9 |
| Campione – Maestro | 51,0% | 48,8–53,1 | 0,3 |
| Campione – Occasionale | 55,0% | 52,8–57,2 | 1,1 |
| Campione – Principiante | 59,7% | 57,5–61,8 | 2,4 |

**È un gioco quasi tutto di fortuna:** anche la strategia migliore vince poco più della metà delle partite. Il Campione **non è distinguibile** dal Maestro. La regola «pesca sotto il cinque» (Occasionale) è già molto buona; le prime versioni a valore atteso la battevano di rado o ci perdevano, perché immaginavano che chi si era fermato potesse avere pochissimo.

## Scala Quaranta

Misure del 2026-11-30: partite a eliminazione a 101, in due, 1.000 a riga. I punti sono le penalità accumulate (meno è meglio). Output grezzo: [`scala40-2-giocatori.txt`](benchmarks/scala40-2-giocatori.txt).

| A contro B | Vittorie di A | IC 95% | Penalità medie A – B |
|---|---:|---|---|
| Occasionale – Principiante | 96,1% | 94,7–97,1 | 13 – 132 |
| Esperto – Occasionale | 66,9% | 63,9–69,7 | 62 – 104 |
| Esperto – Principiante | 99,1% | 98,3–99,5 | 6 – 135 |

Zero mosse illegali. Esperto: 0,67 ms medi, 3 ms al 95° percentile.

**Solo tre livelli.** Per Maestro e Campione sono state provate: simulazione di pescate future, conto esatto della prima pescata con una seconda simulata, e cinque modifiche di stile (attaccare tutto, spendere il jolly, pesare di più i punti o il potenziale, scegliere le combinazioni più lunghe, non nutrire l'avversario). Nessuna ha battuto l'Esperto in modo significativo (41–51%), quindi l'app non le offre.

## Burraco

Misure del 2026-11-30: partite a 1005, 2.000 a riga. Output grezzi: [`burraco-2-giocatori.txt`](benchmarks/burraco-2-giocatori.txt), [`burraco-4-giocatori.txt`](benchmarks/burraco-4-giocatori.txt).

| A contro B | Due: vittorie di A | IC 95% | Quattro: vittorie di A | IC 95% |
|---|---:|---|---:|---|
| Occasionale – Principiante | 87,0% | 85,5–88,4 | 87,4% | 85,8–88,7 |
| Esperto – Occasionale | 89,9% | 88,5–91,1 | 58,2% | 56,0–60,3 |
| Maestro – Esperto | 69,5% | 67,4–71,5 | 68,5% | 66,4–70,4 |
| Maestro – Principiante | 93,5% | 92,3–94,5 | 93,8% | 92,7–94,8 |

Zero mosse illegali; tempi medi sotto 0,25 ms a decisione, 95° percentile intorno a 1 ms.

Cosa è emerso mettendo a punto i pesi (confronti da 2.000–4.000 partite, non salvati):

- **In due conviene raccogliere sempre il monte** da due carte in su: con quella sola regola l'Esperto batte la versione che sceglie caso per caso circa 80 a 20.
- **In quattro è il contrario:** raccogliere sempre perde contro l'Occasionale (44%). L'Esperto a coppie raccoglie solo se le carte utili superano quelle da tenere.
- Non scambiare mai a vuoto una carta singola: due avversari che lo fanno chiudono ogni mano in stallo e la partita non finisce.
- Il Campione non è offerto: non c'è ancora una variante più forte del Maestro.

## Poker

Misure del 2026-12-01. Unità: **bb/100**, grandi bui (o inviti) vinti da A ogni 100 mani. Ogni confronto: 300 sessioni da 100 mani, rigiocate a posti scambiati con le stesse carte, con lo sforzo di calcolo del tavolo; le fiches si ricaricano a ogni mano. L'intervallo al 95% è sulle sessioni: se comprende lo zero, la differenza **non è dimostrata**.

```bash
./gradlew :tools:ai-benchmark:run --args="--game=texas --games=300 --hands=100 --effort=1.0 --pairs=2:1,3:2,4:3,5:4,6:5,7:6,7:5,7:4,7:1"
# poker all'italiana: --game=poker-italiano; 25 bui: --stack=25; in quattro: --players=4 --games=100
# provocatori: --pairs=6:maniaco,7:maniaco,6:punta,7:punta,6:vede,7:vede
```

Uno contro uno, a 100 bui, ogni livello batte il precedente con l'intervallo tutto sopra lo zero, in entrambi i poker. Il margine del 7 sul 6 è netto nel Texas (+30,6), più piccolo all'italiana (+10,8).

### Uno contro uno, 100 bui

| A contro B | Texas: bb/100 | IC 95% | Italiano: bb/100 | IC 95% |
|---|---:|---|---:|---|
| 2 contro 1 | +161,1 | +152,5 … +169,8 | +142,0 | +139,0 … +145,0 |
| 3 contro 2 | +95,7 | +85,3 … +106,2 | +46,8 | +42,5 … +51,1 |
| 4 contro 3 | +52,3 | +47,3 … +57,2 | +12,8 | +1,2 … +24,4 |
| 5 contro 4 | +66,9 | +61,1 … +72,7 | +86,4 | +79,3 … +93,6 |
| 6 contro 5 | +26,8 | +21,9 … +31,7 | +13,1 | +9,5 … +16,8 |
| 7 contro 6 | +30,6 | +22,4 … +38,7 | +10,8 | +4,8 … +16,9 |
| 7 contro 5 | +17,8 | +11,5 … +24,1 | +9,5 | +3,4 … +15,6 |
| 7 contro 4 | +44,7 | +36,2 … +53,1 | +27,9 | +18,7 … +37,0 |
| 7 contro 1 | +184,9 | +173,3 … +196,5 | +168,9 | +163,4 … +174,3 |

### Uno contro uno, 25 bui

| A contro B | Texas: bb/100 | IC 95% | Italiano: bb/100 | IC 95% |
|---|---:|---|---:|---|
| 7 contro 6 | +8,3 | +4,3 … +12,2 | +19,8 | +16,4 … +23,2 |
| 7 contro 5 | +6,4 | +3,2 … +9,7 | +18,0 | +14,4 … +21,6 |
| 7 contro 4 | +13,8 | +9,9 … +17,8 | +26,2 | +21,9 … +30,4 |
| 7 contro 1 | +121,5 | +114,8 … +128,1 | +168,1 | +163,6 … +172,7 |

### In quattro (A in un posto, B negli altri tre)

| A contro B | Texas: bb/100 | IC 95% | Italiano: bb/100 | IC 95% |
|---|---:|---|---:|---|
| 2 contro 1 | +1021,6 | +970,7 … +1072,5 | +612,2 | +592,9 … +631,6 |
| 4 contro 2 | +266,4 | +242,7 … +290,2 | +291,8 | +270,5 … +313,1 |
| 6 contro 4 | +98,1 | +85,8 … +110,4 | +122,3 | +109,0 … +135,6 |
| 7 contro 6 | +1,8 | −6,1 … +9,6 | −7,8 | −15,9 … +0,2 |

In quattro il 7 **non è più forte del 6**: la strategia addestrata è solo per l'uno contro uno.

### Contro stili estremi

Tre «provocatori» prevedibili: **maniaco** (rilancia il piatto sei volte su dieci, non lascia mai), **punta** (attacca quando può parlare per primo, lascia ai contrattacchi senza una coppia), **vede** (non rilancia e non lascia mai).

| Avversario | Texas: 6 | Texas: 7 | Italiano: 6 | Italiano: 7 |
|---|---:|---:|---:|---:|
| maniaco | +599,4 | +252,3 | +1042,0 | +141,9 |
| punta | +37,3 | +119,5 | +99,7 | +63,6 |
| vede | +479,8 | +162,8 | +791,5 | +196,7 |

Qui nessuno dei due perde (tutti gli intervalli sono sopra lo zero). Contro chi non lascia mai, **il 6 guadagna molto più del 7**; contro «punta» succede lo stesso all'italiana, mentre nel Texas è il 7 a guadagnare di più. Il 7 segue una strategia fissa, che non cambia in base a chi ha davanti: è pensata per non farsi sfruttare più che per spremere. Quanto la sfrutterebbe un avversario che la studia **non è stato misurato**.

### Un difetto trovato con il benchmark

La prima versione del 7 all'italiana risultava pari al 6 (+0,7 bb/100, intervallo −7,4 … +8,7). Scomponendo le mani si è visto che nel 2,9% la situazione usciva dall'albero ridotto (quasi sempre un terzo rilancio nel primo giro) e che lì, ripiegando sul gioco del 6, perdeva in media 6 inviti per mano. L'albero all'italiana ora ammette quattro rilanci ed è stato riaddestrato: nella stessa diagnosi (40.000 mani contro il 6) il ripiego non scatta più, e il vantaggio è quello in tabella. Il rovescio: contro il «maniaco» il 7 all'italiana ora guadagna meno di prima (+141,9 invece di +293,7), perché quei rilanci non passano più al gioco del 6.

## Cosa questi numeri non dicono

- **Tempi su telefono.** Il Campione in quattro arriva a circa 2 s al 95° percentile su questo PC (con molti thread in concorrenza). Su un telefono lento può toccare il tetto di 3 s: in quel caso la ricerca si ferma prima, con meno mondi simulati, e gioca un po' peggio. Da misurare su dispositivi veri.
- **Forza contro persone.** Non è stata misurata.

## Scelte fatte con il benchmark

Per il livello Campione sono state confrontate varianti (400 partite contro il Maestro): Monte Carlo con 384 mondi (64,8–65,5%), ibrido IS-MCTS con finale esatto (61,8%), 96 mondi con simulazioni semplici (57,3%). Si è tenuto il Monte Carlo a 384 mondi con peso ridotto dell'euristica.
