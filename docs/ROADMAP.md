# Roadmap

Le fasi seguono il progetto originale. Lo stato dettagliato è in [PROJECT_STATUS.md](PROJECT_STATUS.md).

| Fase | Contenuto | Stato |
|---|---|---|
| 0 — Fondamenta | architettura, motore, design system, manifest, documentazione | fatta |
| 1 — Scopa | motore, IA, tavolo, tutorial, salvataggio, statistiche, Napoletane e Piacentine, test | quasi completa: mancano le Piacentine e la rifinitura qui sotto |
| 2 — Briscola, Tressette, Sette e Mezzo | | da fare |
| 3 — Scala Quaranta, Burraco | mazzo francese, gestione della mano | da fare |
| 4 — Collezione regionale | 16 mazzi con immagini | 1 su 16 |
| 5 — Multiplayer Nostr | | da fare (prima la ricerca sui NIP) |
| 6 — Rifinitura | audio, animazioni, accessibilità, tablet | in parte |
| 7 — Distribuzione | firma, build riproducibili, SBOM, pubblicazione su Zapstore | da fare |

## Prossimi passi consigliati

1. **Approvare o respingere** le Napoletane (`docs/art/`) e decidere sul rischio di licenza descritto in `CARD_SOURCES.md`.
2. **Chiudere la Fase 1:** animazioni di distribuzione e presa, trascinamento facoltativo, prova con TalkBack e su un telefono vero (anche economico), revisione su tablet.
3. **Romagnole** dal mazzo Murari del 1889 già individuato (la pipeline c'è: serve la ricetta).
4. **Piacentine:** procurare un riferimento storico.
5. **Briscola:** il primo gioco a prese; farà emergere cosa va spostato in `core`.
6. Confermare **nome e `applicationId`** prima di qualsiasi pubblicazione.
