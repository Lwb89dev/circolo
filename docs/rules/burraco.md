# Burraco — regolamento implementato

**Identificativo:** `burraco-fibur/1` (salvato in ogni partita; cambiare le regole richiede una nuova versione).

## Fonti

- F.I.Bur., *Codice di gara*, edizione 2026, <https://fibur.it/codice_di_gara.php> (fonte primaria; consultata il 2026-11-30). Gli articoli citati sotto sono i suoi.
- John McLeod, *Burraco*, <https://www.pagat.com/rummy/burraco.html> (per ciò che il codice dà per noto).

## Giocatori, mazzo e distribuzione

- **2 giocatori** (uno contro uno) o **4 giocatori** a coppie, compagni di fronte (art. 2).
- Due mazzi francesi con 4 jolly: **108 carte** (art. 1).
- 11 carte a testa, **due pozzetti** da 11, poi una carta scoperta avvia il monte degli scarti (art. 4).

## Il turno (artt. 7–9)

1. Si **pesca** dal tallone **oppure** si raccoglie **tutto** il monte degli scarti.
2. Si aprono giochi e si legano carte a quelli propri (o del compagno). Non si tocca il gioco avversario.
3. Si **scarta** una carta.

Se il monte è di una sola carta, **quella carta** non si può riscartare subito; l'altra copia identica sì (art. 9).

## Giochi (artt. 10–12)

- **Combinazioni:** almeno 3 carte dello stesso valore (non il 2), al massimo 8 naturali più una matta.
- **Sequenze:** almeno 3 carte dello stesso seme in ordine, al massimo 13 naturali più una matta. L'asso sta sotto il 2 o sopra il re.
- Si possono legare più carte insieme: una matta calata con la carta oltre un buco lo riempie (es. jolly e 7 sopra 3‑4‑5).
- **Matte:** jolly e 2 (pinelle). **Una sola** per gioco. La pinella dello stesso seme, al posto del 2, vale come naturale e lascia posto a un'altra matta.
- In una sequenza la matta riempie il buco; se non c'è buco va in basso, o in alto se in basso c'è l'asso.
- La matta collocata resta lì: si sposta solo quando arriva la carta che sostituisce (e allora va in basso, o in alto). La pinella naturale può diventare matta se serve a legare una carta oltre un buco (es. 2‑3‑4‑5‑6 più 8).
- Due combinazioni dello stesso valore sono ammesse solo se quella esistente non può accogliere le nuove carte (art. 7). Sequenze dello stesso seme: quante se ne vogliono.

## Burraco (art. 13)

Un gioco di **almeno 7 carte**:

| Tipo | Condizione | Punti |
|---|---|---:|
| Pulito | nessuna matta (la pinella naturale non conta) | 200 |
| Semipulito | una matta, ma 7 carte naturali di fila (in una combinazione: 7 naturali più la matta) | 150 |
| Sporco | con una matta, negli altri casi | 100 |

## Pozzetto

Il primo della coppia che finisce le carte prende il proprio pozzetto (in due giocatori, ognuno il suo):

- **al volo:** calando tutte le carte senza scartare, e continua il turno;
- **con lo scarto:** scartando l'ultima carta, e lo gioca dal turno dopo.

## Chiusura e fine mano (artt. 14, 16, 17)

- Si **chiude** se la coppia ha preso il pozzetto, ha **almeno un burraco** e un giocatore gioca tutte le carte **scartando l'ultima**, che **non può essere una matta**. Vale 100 punti.
- L'app rifiuta in anticipo le mosse che lascerebbero senza uno scarto valido.
- **Tallone:** le ultime due carte non si giocano; chi pesca la terzultima fa l'ultimo turno.
- **Stallo:** dopo 4 turni di fila in cui si prende l'unica carta del monte e se ne scarta una senza calare, la mano finisce. Il codice lo affida all'arbitro per i quattro giocatori; in due, vale la stessa soglia di 4 turni (scelta del progetto).

## Punteggio (art. 18)

Per coppia:

- **più** il valore delle carte nei giochi, i burrachi e i 100 della chiusura;
- **meno** il valore delle carte in mano (anche di un pozzetto preso e non giocato);
- **meno 100** a chi non ha preso il pozzetto, **solo se** l'altra coppia lo ha preso.

| Carta | Jolly | 2 | Asso | K Q J 10 9 8 | 7 6 5 4 3 |
|---|---:|---:|---:|---:|---:|
| Punti | 30 | 20 | 15 | 10 | 5 |

La partita arriva a **2005** punti, come nelle partite libere del codice; vince il punteggio più alto, e in parità si gioca un'altra mano. L'app offre anche la partita breve a **1005** (scelta del progetto).

## Non implementato

Victory Points e tempi di torneo, irregolarità e penalità arbitrali (l'app non permette mosse irregolari), burraco a sei, variante brasiliana.

## Codici di rifiuto

`burraco.wrong-phase`, `burraco.invalid-deck`, `burraco.not-your-turn`, `burraco.card-not-in-hand`, `burraco.nothing-to-draw`, `burraco.invalid-meld`, `burraco.cannot-attach`, `burraco.duplicate-set`, `burraco.must-keep-card`, `burraco.discard-taken-card`, `burraco.no-burraco`, `burraco.close-with-wild`.

## Test

`games/burraco/engine`: costruzione dei giochi e posto della matta, legature con pinella naturale, tipi di burraco, pozzetto al volo e con lo scarto, chiusura e suoi divieti, tallone, stallo, punteggio, partite casuali con conservazione delle 108 carte e replay, osservazione senza segreti.
