# Scopa — regolamento implementato

**Identificativo:** `scopa-classica/1` (salvato in ogni partita; cambiare le regole richiede una nuova versione).

## Fonte

John McLeod, *Scopa*, <https://www.pagat.com/fishing/scopa.html> (consultata il 2026-11-29, pagina aggiornata al 2026-11-01).

## Giocatori e mazzo

- 2 giocatori, oppure 4 in due coppie fisse (posti opposti: 0+2 contro 1+3).
- 40 carte: asso, 2–7, fante, cavallo, re per seme. Con i mazzi a semi francesi la donna prende il posto del cavallo.

## Valori di presa

Asso 1 · 2–7 il numero · fante 8 · cavallo o donna 9 · re 10.

## Preparazione e distribuzione

1. Il primo mazziere è scelto a caso (nell'app: dal seme della partita).
2. Una carta alla volta, tre giri, a partire da chi segue il mazziere; poi quattro carte scoperte in tavola.
3. Se tra le quattro carte in tavola ci sono **tre o quattro re**, si rimescola e distribuisce di nuovo **lo stesso mazziere**.
4. Quando tutti hanno finito le tre carte se ne distribuiscono altre tre a testa, senza aggiungerne in tavola.
5. Dopo ogni smazzata il mazziere passa al giocatore successivo.

Il gioco va in senso antiorario: sullo schermo, dopo di te muove chi sta alla tua destra. Il taglio del mazzo non è modellato: non cambia le probabilità.

## Il turno: azioni legali

Si gioca esattamente una carta.

1. Se in tavola c'è una o più carte **di pari valore**, si deve prendere **una** di quelle (a scelta).
2. Altrimenti, se una combinazione di due o più carte ha **somma uguale**, si deve prenderne una (a scelta).
3. Altrimenti la carta resta in tavola.

La presa è **obbligatoria**: non si può calare una carta che permette di prendere. Si è però liberi di scegliere quale carta della mano giocare.

| Codice di rifiuto | Quando |
|---|---|
| `scopa.must-capture` | si vuole calare una carta che può prendere |
| `scopa.must-take-single` | si vuole prendere una somma quando c'è la carta uguale |
| `scopa.take-only-one` | si vogliono prendere due carte di pari valore insieme |
| `scopa.sum-mismatch` | le carte scelte non fanno il valore giocato |
| `scopa.not-your-turn`, `scopa.card-not-in-hand`, `scopa.card-not-on-table`, `scopa.wrong-phase`, `scopa.invalid-deck` | azioni impossibili |

## Scopa

Prendere tutte le carte in tavola vale **1 punto**. Eccezione: l'**ultima giocata della smazzata** non fa mai scopa.

## Fine della smazzata e punteggio

Le carte rimaste in tavola vanno alla squadra che ha fatto l'ultima presa (non è una scopa).

| Punto | A chi | A parità |
|---|---|---|
| Carte | più carte | nessuno |
| Denari | più denari | nessuno |
| Settebello | chi ha il 7 di denari | — |
| Primiera | primiera più alta | nessuno |
| Scope | 1 per scopa | — |

**Primiera:** la carta migliore di ogni seme, con questi valori: 7 = 21, 6 = 18, asso = 16, 5 = 15, 4 = 14, 3 = 13, 2 = 12, figure = 10. Chi non ha tutti e quattro i semi non concorre.

## Vittoria

Si vince raggiungendo l'obiettivo (11 di norma; l'app offre anche 16 e 21) con il totale più alto. Se più squadre lo raggiungono, vince la più alta; **a parità si gioca un'altra smazzata**.

## Interpretazioni del progetto

La fonte non tratta questi casi in modo esplicito:

- Se una sola squadra ha una primiera completa, prende il punto (deriva dalla regola «chi non ha tutti i semi non concorre»).
- Se nessuna l'ha, il punto non si assegna.
- Una smazzata senza alcuna presa è **impossibile**: finché non si prende, in tavola non possono esserci due carte giocate di pari valore, quindi al massimo dieci valori diversi; con 40 carte una presa avviene necessariamente.

## Esempi (tavola A, 3, 4, 5, 7)

| Giochi | Puoi prendere |
|---|---|
| 3 | il 3 |
| 5 | il 5 (non A+4) |
| 6 | A+5 |
| 8 | 5+3, 4+3+A oppure 7+A |
| 9 | 4+5 oppure A+3+5 |

## Varianti non implementate

Scopone, asso pigliatutto, scopa d'assi, scopa di quindici, re bello, napola, scalette, bazzica, piva, *chiamarsi fuori*, valori di primiera alternativi. Non sono mescolate alle regole base; ognuna richiederà un proprio regolamento.

## Test di riferimento

`games/scopa/engine/src/test/kotlin/…`:

- `CaptureTest` — esempi di presa e codici di rifiuto.
- `ScopaPlayTest` — obbligo di presa, scopa, ultima giocata, carte residue, ridistribuzione delle mani.
- `ScopaDealTest` — distribuzione, tre re, mazzo non valido.
- `ScopaScoringTest`, `ScopaMatchEndTest` — punteggi, parità, fine partita.
- `ScopaPropertyTest` — 1.500 partite casuali (a 2 e a 4, latine e francesi) con conservazione delle carte verificata a ogni mossa, replay e serializzazione.
