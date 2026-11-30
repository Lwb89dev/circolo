# Tressette — regolamento implementato

**Identificativo:** `tressette-classico/1` (salvato in ogni partita; cambiare le regole richiede una nuova versione).

## Fonti

- John McLeod, *Tressette*, <https://www.pagat.com/tressette/tressette.html> (in quattro; consultata il 2026-11-30).
- John McLeod, *Tressette in due / Spizzichino*, <https://www.pagat.com/tressette/spizzichino.html> (variante «a metà mazzo»; consultata il 2026-11-30).

## Giocatori e mazzo

- **4** in due coppie fisse (posti opposti: 0+2 contro 1+3), oppure **2** pescando dal mazzo.
- 40 carte. Nessuna briscola.

## Forza e punti

Forza nel seme: **3 > 2 > asso > re > cavallo > fante > 7 > 6 > 5 > 4**.

| Carte | Punti |
|---|---|
| asso | 1 |
| 3, 2, re, cavallo (o donna), fante | ⅓ ciascuna |
| 7, 6, 5, 4 | 0 |
| ultima presa | 1 |

I punti si contano in **terzi interi**. In una mano ci sono 35 terzi (11 punti e ⅔); a fine mano ogni squadra scarta la frazione, quindi le prese valgono sempre **11** punti in tutto.

## Distribuzione

- Dieci carte a testa, cinque alla volta, a partire da chi segue il mazziere. Il mazziere passa ogni mano.
- In due le venti carte restanti formano il mazzo.

## Il turno: azioni legali

- Chi esce gioca qualsiasi carta.
- Gli altri **devono rispondere al seme** se possono; altrimenti giocano qualsiasi carta.
- Vince la carta più forte del seme di uscita; chi prende esce per primo.

## La pesca (in due)

Dopo ogni presa pesca prima chi ha vinto, poi l'altro. **La carta pescata si mostra** prima di metterla in mano. Finito il mazzo si gioca senza pescare, per venti prese in tutto.

## Accuse (buon gioco)

| Combinazione | Punti |
|---|---:|
| napoletana (3, 2 e asso dello stesso seme) | 3 |
| tre carte di 3, di 2 o di asso | 3 |
| quattro carte di 3, di 2 o di asso | 4 |

- La stessa carta può stare in più combinazioni.
- In quattro si accusa **alla fine della prima presa**, sulla mano di partenza (anche se una carta è già stata giocata). Nell'app l'accusa è automatica.
- In due si accusa la mano iniziale e poi le combinazioni **completate dalla carta appena pescata** (anche se alcune carte erano già state accusate: per esempio il quarto asso).
- Le accuse si possono disattivare nelle impostazioni della partita.

## Segni (solo in quattro, solo uscendo)

| Segno | Significato | Quando è ammesso |
|---|---|---|
| **Busso** | ho la carta più alta ancora in giro di questo seme: giocami la tua più alta e torna qui | solo se è vero |
| **Striscio** | ho altre carte basse (dal re in giù) di questo seme | solo se è vero |
| **Volo** | di questo seme non ne ho più | solo se è vero |

I segni sono pubblici. **Scelta del progetto:** il regolamento consiglia di non bluffare «busso»; qui nessun segno può essere falso, così il computer e l'avversario possono fidarsi. Per questo chi busa rivela con certezza la carta più alta rimasta.

## Punteggio e fine partita

- A fine mano: punti delle prese (frazioni scartate) più le accuse.
- Vince la squadra che raggiunge l'obiettivo (11, 21, 31 o 41) con il totale più alto; a parità si continua.
- **Scelte del progetto:** il punteggio si controlla a fine mano (la fonte permette di dichiararsi arrivati a metà mano), e cappotto, stramazzo e simili non moltiplicano il punteggio.

## Varianti non adottate

Tressette in due «a pizzichino» con i mazzetti, mediatore, terziglio, ciapanò.

## Codici di rifiuto

`tressette.must-follow-suit`, `tressette.signal-not-allowed`, `tressette.not-your-turn`, `tressette.card-not-in-hand`, `tressette.wrong-phase`, `tressette.invalid-deck`.

## Test

`games/tressette/engine`: gerarchia, 35 terzi per mazzo, obbligo di risposta, accuse, segni ammessi solo se veri, 600 partite casuali con conservazione delle carte, 11 punti di prese in ogni mano, nessuna informazione dichiarata che non sia vera e replay del registro.
