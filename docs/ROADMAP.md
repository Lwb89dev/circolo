# Roadmap

Le fasi seguono il progetto originale. Lo stato dettagliato è in [PROJECT_STATUS.md](PROJECT_STATUS.md).

| Fase | Contenuto | Stato |
|---|---|---|
| 0 — Fondamenta | architettura, motore, design system, manifest, documentazione | fatta |
| 1 — Scopa | motore, IA, tavolo, tutorial, salvataggio, statistiche, Napoletane e Piacentine, test | fatta, resta la rifinitura |
| 2 — Briscola, Tressette, Sette e Mezzo | | fatta, senza tutorial guidato |
| 3 — Scala Quaranta, Burraco | mazzo francese, gestione della mano | fatta, senza tutorial guidato |
| 4 — Collezione regionale | 16 mazzi con immagini | 4 regionali su 16, più le francesi |
| 5 — Multiplayer Nostr | | da fare (prima la ricerca sui NIP) |
| 6 — Rifinitura | audio, animazioni, accessibilità, tablet | in parte |
| 7 — Distribuzione | firma, build riproducibili, SBOM, pubblicazione su Zapstore | da fare |

## Prossimi passi consigliati

1. **Approvare o respingere** i mazzi (`docs/art/`) e rileggere le note sui diritti in `CARD_SOURCES.md`.
2. **Provare i giochi su un telefono vero**, soprattutto Scala Quaranta e Burraco con mani lunghe; TalkBack, caratteri grandi, tablet.
3. **Tutorial guidati** per i cinque giochi che hanno solo le regole scritte.
4. Animazioni di distribuzione e presa, audio.
5. Spostare la Scopa sul tavolo comune (`core/table`).
6. Immagini per gli altri 12 mazzi regionali: servono fonti con riuso consentito (o scansioni proprie).
7. Multiplayer Nostr (prima la ricerca sui NIP), poi firma e pubblicazione su Zapstore.
