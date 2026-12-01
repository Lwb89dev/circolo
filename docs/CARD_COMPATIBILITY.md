# Compatibilità fra giochi e mazzi

La matrice è calcolata da `core/cards/…/Compatibility.kt` a partire dalla composizione dichiarata nel manifest (`decks/<id>/manifest.json`). L'app mostra la stessa informazione nella scheda di ogni mazzo.

**Sì** = composizione nativa · **Adatt.** = si tolgono o aggiungono carte (va segnalato) · **?** = composizione non verificata · **—** = impossibile.

| Mazzo | Semi | Carte | Scopa | Briscola | Tressette | Sette e mezzo | Scala 40 | Burraco | Texas e poker it. | Immagini |
|---|---|---|---|---|---|---|---|---|---|---|
| Piemontesi | francesi | 40 (36, 52) | Sì | Sì | Sì | Sì | — | — | — | no |
| Milanesi | francesi | 40 | Sì | Sì | Sì | Sì | — | — | — | no |
| Genovesi | francesi | 40 (36, 52) | Sì | Sì | Sì | Sì | — | — | — | no |
| Toscane | francesi | 40 | Sì | Sì | Sì | Sì | — | — | — | no |
| Salisburghesi | tedeschi | 36 o 40 | ? | ? | ? | ? | — | — | — | no |
| Bergamasche | italiani | 40 | Sì | Sì | Sì | Sì | — | — | — | no |
| Bresciane | italiani | 52 | Adatt. | Adatt. | Adatt. | Adatt. | — | — | — | **sì** |
| Trentine | italiani | 40 (52) | Sì | Sì | Sì | Sì | — | — | — | no |
| Trevisane | italiani | 40 (52) | Sì | Sì | Sì | Sì | — | — | — | no |
| Triestine | italiani | 40 | Sì | Sì | Sì | Sì | — | — | — | no |
| Primiera bolognese | italiani | 40 | Sì | Sì | Sì | Sì | — | — | — | no |
| Piacentine | spagnoli | 40 | Sì | Sì | Sì | Sì | — | — | — | **sì** |
| Romagnole | spagnoli | 40 | Sì | Sì | Sì | Sì | — | — | — | **sì** |
| **Napoletane** | spagnoli | 40 | Sì | Sì | Sì | Sì | — | — | — | **sì** |
| Siciliane | spagnoli | 40 | Sì | Sì | Sì | Sì | — | — | — | no |
| Sarde | spagnoli | 40 | Sì | Sì | Sì | Sì | — | — | — | no |
| Francesi | francesi | 52 + 2 jolly | Adatt. | Adatt. | Adatt. | Adatt. | Sì (doppio) | Sì (doppio) | Sì | **sì** |

Tutti gli otto giochi sono implementati. Un mazzo si può usare al tavolo quando è compatibile **e** ha le immagini: oggi Napoletane, Piacentine, Romagnole, Bresciane e Francesi. Scala Quaranta, Burraco, Texas Hold'em e poker all'italiana usano le Francesi (il poker all'italiana ne toglie le carte basse secondo il numero dei giocatori).

## Punti aperti

- Salisburghesi: le fonti sono in conflitto sulla composizione del mazzo da 40.
- Bresciane per i giochi da 40: togliere 8, 9 e 10 è una scelta del progetto, non una prassi documentata.
- Corrispondenza fra semi tedeschi/francesi e semi italiani: il motore usa denari ↔ quadri/campanelli; la fonte consultata non la dichiara per i tedeschi.
- Figure delle francesi nei giochi da 40: la donna vale come il cavallo (9 nella Scopa), come indicato da pagat.
