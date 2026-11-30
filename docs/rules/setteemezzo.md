# Sette e mezzo — regolamento implementato

**Identificativo:** `setteemezzo/1` (salvato in ogni partita; cambiare le regole richiede una nuova versione).

## Fonte

John McLeod, *Sette e Mezzo*, <https://www.pagat.com/banking/sette_e_mezzo.html> (consultata il 2026-11-30; pagina aggiornata al 2026-05-13).

## Senza puntate

Il gioco tradizionale si fa con puntate in denaro. **Qui non ci sono poste, gettoni né nulla che abbia o simuli un valore:** ogni mano assegna punti di partita, che servono solo a dire chi ha giocato meglio.

## Giocatori e mazzo

- Da 2 a 6, banco compreso.
- 40 carte. Un mazzo nuovo mescolato a ogni mano.

## Valori

| Carta | Valore |
|---|---|
| asso | 1 |
| 2 – 7 | il proprio numero |
| fante, cavallo (o donna), re | ½ |
| **matta** (re di denari, se attivata) | ½ oppure da 1 a 7, a scelta di chi la ha |

I valori si contano in **mezzi punti interi** (sette e mezzo = 15). Per la matta l'app sceglie sempre il valore che avvicina di più a 7½ senza sballare.

## La mano

1. Una carta coperta a testa, cominciando da chi segue il banco; il banco per ultimo.
2. A turno ciascuno chiede **carta** (scoperta) quante volte vuole, oppure dice **sto**.
3. Chi supera 7½ **sballa**: mostra la carta coperta e perde subito.
4. Chi fa esattamente 7½ mostra la carta e ha finito.
5. Per ultimo il banco scopre la sua carta e pesca allo stesso modo. Se sono tutti sballati non pesca.

## Chi vince e quanti punti

- **I pari vanno al banco.**
- Se il banco sballa, vincono tutti quelli ancora in gioco.
- Chi vince prende **+1**, chi perde **−1**; il banco prende l'opposto della somma.
- **Sette e mezzo reale** (7½ con due carte: un sette e una figura, o matta e figura): supera gli altri sette e mezzo e, se vince, vale **±2**. Il reale del banco vince i pari ma non vale doppio.

La somma dei punti al tavolo è sempre zero.

## Il banco

Si sceglie all'inizio della partita fra:

- **tradizionale:** passa al primo che, in ordine di gioco, fa sette e mezzo reale battendo il banco;
- **a rotazione:** passa al giocatore successivo a ogni mano, così tutti lo fanno.

Il primo banco è sorteggiato, oppure si può scegliere di cominciare al banco.

## Fine della partita

Si gioca un numero fisso di mani (10, 20 o 30). Vince chi ha il punteggio più alto; se il primo posto è condiviso la partita è patta.

## Cosa non è implementato

Il «triplé» con due sette, le varianti spagnole e brasiliane (divisione delle figure, carte coperte, aumento della posta) e la vendita del banco.

## Test

`games/setteemezzo/engine`: valori e matta, sballata immediata, pari al banco, reale doppio e passaggio del banco, carta del banco coperta fino al suo turno, 2.000 partite casuali da 2 a 6 giocatori con conservazione delle carte, somma zero e replay del registro.
