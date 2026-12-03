# Roadmap

Phases follow the original project. Detailed status is in [PROJECT_STATUS.md](PROJECT_STATUS.md).

| Phase | Content | Status |
|---|---|---|
| 0 — Foundations | architecture, engine, design system, manifests, documentation | done |
| 1 — Scopa | engine, AI, table, tutorial, saving, statistics, Napoletane and Piacentine, tests | done, polish remains |
| 2 — Briscola, Tressette, Sette e Mezzo | Briscola chiamata (five players) added in 0.2.0; guided games in 0.3.0 | done |
| 3 — Scala Quaranta, Burraco | French deck, hand management; guided games in 0.3.0 | done |
| 4 — Regional collection | 16 decks with artwork | 5 regional out of 16, plus the French one |
| 5 — Nostr multiplayer | sign-in, protocol, host and guest | playable; to be tried between real phones; deck commitment to do |
| 6 — Polish | audio, animations, accessibility, tablets | partly |
| 7 — Distribution | signing, reproducible builds, SBOM, publication on Zapstore | signing and Zapstore (0.1.0 and 0.2.0) done; reproducible builds and SBOM to do |

## Suggested next steps

1. **Approve or reject** the decks (`docs/art/`) and reread the notes on rights in `CARD_SOURCES.md`.
2. **Try the games on a real phone**, especially Scala Quaranta and Burraco with long hands; TalkBack, large fonts, tablets.
3. Have the **guided games** read by someone who does not know the games, and by native speakers in the other languages.
4. Deal and trick animations, audio.
5. Move Scopa to the shared table (`core/table`).
6. Artwork for the other 11 regional decks: sources that allow reuse are needed (or own scans).
7. Play online between two real phones, on mobile networks, with Amber and a bunker; check on real phones that a host in the background stays reachable (some makers stop apps more eagerly); deck commitment.
8. Reproducible builds and SBOM.
