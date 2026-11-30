# Scala Quaranta — regolamento implementato

**Identificativo:** `scala40-fisca/1` (salvato in ogni partita; cambiare le regole richiede una nuova versione).

## Fonti

- FISCA, *Regolamento Scala Quaranta*, <https://www.fisca.it/regolamento_scala.html> (fonte primaria; consultata il 2026-11-30).
- John McLeod, *Scala 40*, <https://www.pagat.com/rummy/scala40.html> (per ciò che FISCA non specifica).

## Giocatori e mazzo

- Da 2 a 4 giocatori.
- Due mazzi francesi da 52 con 4 jolly: **108 carte**.

## Distribuzione e turno

- 13 carte a testa, una alla volta; poi una carta scoperta avvia il pozzo degli scarti.
- A ogni turno: si **pesca** (dal mazzo, o dal pozzo se si è già aperto), si **cala** se si vuole, si **scarta** una carta.

## Combinazioni

- **Tris e poker:** stesso valore, semi tutti diversi, al massimo 4 carte.
- **Scale:** almeno 3 carte dello stesso seme in ordine; l'asso sta sotto il 2 o sopra il re, **senza giro** (K-A-2 non vale); fino a 14 carte (seme intero più jolly).
- Al massimo **un jolly** per combinazione. In un tris con jolly si dichiara il seme che sostituisce.

## Apertura

Combinazioni nuove calate insieme per **almeno 40 punti**. Valori: asso 11 nei tris e sopra il re, 1 sotto il 2; figure 10; le altre il proprio numero; il jolly il valore della carta che sostituisce.

## Dopo aver aperto

- Si possono **attaccare** carte a qualsiasi combinazione, anche altrui.
- Si può **sostituire un jolly** con la carta che rappresenta; il jolly ripreso va messo in tavola **nello stesso turno**.
- Si può prendere la carta in cima al pozzo, ma va **usata subito** (non si può rimettere negli scarti). Se si ha l'altra copia identica, quella si può scartare.
- L'app lascia prendere una carta, o sostituire un jolly, solo se esiste davvero una sequenza di mosse che la mette in tavola.

## Scarti vietati

- Una carta che si può attaccare a una combinazione: **in tre o quattro** mai; **in due** solo prima di aver aperto. Eccezione: lo scarto che chiude.
- Un jolly prima di aver aperto.
- Se nessuna carta della mano si potrebbe scartare, se ne può scartare una qualsiasi (scelta del progetto per non bloccare il turno).

## Chiusura e fine mano

- Si chiude **scartando l'ultima carta**: non si possono calare tutte le carte restando senza scarto.
- **Al primo giro non si chiude.**
- Finito il mazzo, dopo il turno gli scarti (tranne l'ultimo) si rimescolano. **Al quarto esaurimento la mano è annullata** senza punti (regola del progetto: senza questo limite alcune situazioni non finirebbero mai, per esempio un giocatore con una sola carta e nessun posto dove attaccarla).

## Punteggio

- Chi chiude segna 0; gli altri i punti delle carte in mano (jolly 25, asso 11, figure 10, le altre il numero), anche se non hanno aperto.
- Chi raggiunge il limite (**101** o **201**) esce. Vince l'ultimo rimasto; se escono tutti insieme, il punteggio più basso.
- Nell'app la partita finisce anche quando esce il giocatore umano.

## Non implementato

Raddoppio per la chiusura in mano, penalità fissa di 100 punti, rientro degli eliminati, apertura con la carta del pozzo.

## Codici di rifiuto

`scala.opening-below-40`, `scala.invalid-meld`, `scala.not-opened`, `scala.cannot-attach`, `scala.cannot-swap`, `scala.must-keep-card`, `scala.taken-card-unusable`, `scala.must-use-taken-card`, `scala.discard-fits-table`, `scala.discard-joker-before-opening`, `scala.no-closing-first-round`, `scala.nothing-to-draw`.

## Test

`games/scala40/engine`: validità e valori delle combinazioni, ricerca dell'apertura migliore, apertura a 40, pozzo e carta obbligata, jolly sostituito, scarti vietati, divieto di chiusura al primo giro, punteggio ed eliminazione, rimescolo, mano annullata, 250 partite casuali con conservazione delle 108 carte, combinazioni sempre valide, nessun blocco e replay, osservazione senza segreti.
