# Briscola — regolamento implementato

**Identificativo:** `briscola-classica/1` (salvato in ogni partita; cambiare le regole richiede una nuova versione).

## Fonte

John McLeod, *Briscola*, <https://www.pagat.com/aceten/briscola.html> (consultata il 2026-11-30).

## Giocatori e mazzo

- 2 giocatori, oppure 4 in due coppie fisse (posti opposti: 0+2 contro 1+3).
- 40 carte: asso, 2–7, fante, cavallo, re per seme. Con i mazzi a semi francesi la donna prende il posto del cavallo.
- Le varianti a 3, a 5 (chiamata) e a 6 non sono implementate.

## Punti e forza

| Carta | Punti |
|---|---:|
| Asso | 11 |
| Tre | 10 |
| Re | 4 |
| Cavallo (o donna) | 3 |
| Fante | 2 |
| 7, 6, 5, 4, 2 | 0 |

Totale per mano: **120**. Forza dentro il seme: A > 3 > R > C > F > 7 > 6 > 5 > 4 > 2.

## Distribuzione

1. Il primo mazziere è scelto a caso.
2. Tre carte a testa, una alla volta, a partire da chi segue il mazziere.
3. La carta successiva si scopre: il suo seme è la **briscola**. Va sotto il mazzo, scoperta.
4. Esce per primo chi segue il mazziere.

## Il turno: azioni legali

Si gioca una carta qualsiasi della mano. **Non c'è obbligo** di rispondere al seme né di tagliare.

## La presa

- Se è stata giocata almeno una briscola, vince la briscola più forte.
- Altrimenti vince la carta più forte del seme della prima carta giocata.
- Chi vince raccoglie le carte ed esce per primo nella presa successiva.

## La pesca

Dopo ogni presa, finché c'è mazzo, si pesca una carta a testa: prima chi ha vinto, poi gli altri in ordine di turno. La briscola scoperta è l'ultima carta pescata, e tutti vedono chi la prende. Quando il mazzo è finito si continua senza pescare.

## Punteggio, vittoria e pareggio

- A mani vuote si sommano i punti delle prese di ciascuna parte.
- Con **61 o più** si vince la mano; con **60 a 60** la mano è patta.
- Partita a mano singola: una patta chiude la partita in pareggio.
- Al meglio di tre (o cinque) mani: vince chi arriva a 2 (o 3) mani vinte. Le patte non contano e si continua a distribuire; il mazziere passa ogni mano.

## Casi limite

- In quattro, quando restano tre carte nel mazzo più la briscola, l'ultimo a pescare prende la briscola scoperta (la fonte lo descrive in modo ambiguo; vale l'ordine di pesca).
- Un asso o un tre scoperti come briscola restano al loro posto (la variante che li fa rimescolare non è adottata).

## In quattro: comunicazione

La fonte descrive segni con il viso e, in alcune zone, frasi consentite tra compagni. **In questa versione non ci sono segni né parole**: ogni giocatore usa solo ciò che vede. Nemmeno è prevista la variante in cui, a mazzo finito, i compagni si scambiano uno sguardo alle carte.

## Esempi

- Briscola denari. Esce l'asso di coppe; risponde il due di denari: prende il due, 11 punti.
- Esce il re di spade; risponde l'asso di bastoni, che non è briscola: prende il re, 15 punti.
- Esce l'asso di coppe, poi il tre di coppe: prende l'asso, 21 punti.

## Test

`games/briscola/engine`: gerarchia e vincitore della presa, ordine di pesca e briscola scoperta, 120 punti per mano, patta, al meglio di tre, mosse rifiutate, 1.500 partite casuali con conservazione delle carte e replay del registro, osservazione senza segreti.
