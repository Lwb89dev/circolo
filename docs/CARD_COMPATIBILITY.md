# Compatibility between games and decks

The matrix is computed by `core/cards/…/Compatibility.kt` from the composition declared in the manifest (`decks/<id>/manifest.json`). The app shows the same information on each deck's record.

**Yes** = native composition · **Adapted** = cards are removed or added (must be stated) · **?** = composition not verified · **—** = impossible.

| Deck | Suits | Cards | Scopa | Briscola | Briscola chiamata | Tressette | Sette e mezzo | Scala 40 | Burraco | Texas and Italian poker | Artwork |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Piemontesi | French | 40 (36, 52) | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Milanesi | French | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Genovesi | French | 40 (36, 52) | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Toscane | French | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Salisburghesi | German | 36 or 40 | ? | ? | ? | ? | ? | — | — | — | no |
| Bergamasche | Italian | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | **yes** |
| Bresciane | Italian | 52 | Adapted | Adapted | Adapted | Adapted | Adapted | — | — | — | **yes** |
| Trentine | Italian | 40 (52) | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Trevisane | Italian | 40 (52) | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Triestine | Italian | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Primiera bolognese | Italian | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Piacentine | Spanish | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | **yes** |
| Romagnole | Spanish | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | **yes** |
| **Napoletane** | Spanish | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | **yes** |
| Siciliane | Spanish | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| Sarde | Spanish | 40 | Yes | Yes | Yes | Yes | Yes | — | — | — | no |
| French | French | 52 + 2 jokers | Adapted | Adapted | Adapted | Adapted | Adapted | Yes (double) | Yes (double) | Yes | **yes** |

All nine games are implemented (Briscola chiamata has the same compatibility as Briscola). A deck can be used at the table when it is compatible **and** has artwork: today Napoletane, Piacentine, Romagnole, Bergamasche, Bresciane and French. Scala Quaranta, Burraco, Texas Hold'em and Italian poker use the French deck (Italian poker removes the low cards according to the number of players).

## Open points

- Salisburghesi: sources conflict on the composition of the 40-card deck.
- Bresciane for 40-card games: removing the 8s, 9s and 10s is the project's choice, not a documented practice.
- Correspondence between German/French suits and Italian suits: the engine uses coins ↔ diamonds/bells; the source consulted does not state it for the German ones.
- French court cards in 40-card games: the queen is worth the knight (9 in Scopa), as pagat indicates.
