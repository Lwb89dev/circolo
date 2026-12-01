# Brief: the Piacentine deck (for Codex + ImageGen)

> **Superseded (2026-11-30):** the Piacentine were taken from a historical deck (BnF, about 1800), see `docs/CARD_SOURCES.md`. The brief is kept for the record.

**Status:** the quality gate is not passed because usable images are missing. This brief is not enough on its own: **a historical reference is needed first** (see below). Without it the result cannot be judged faithful and must not be included.

## Required reference

A **full-figure** Piacentine deck older than 1950 (own scan or from a collection that allows reuse), or a photo of a period copy. Save the images in `tools/card-generator/references/files/` and record them in `references/sources.json` with provenance and rights.

Do not use Modiano, Dal Negro, Armanino or other decks on sale as models.

## Facts to respect (documented)

- Spanish suits: coins, cups, swords, clubs.
- 40 cards: ace, 2 to 7, jack, knight, king.
- Full figures in designs older than about 1950; the "modern" type has them double-headed.
- Size given: 50 × 94 mm (to be confirmed on the reference).

To be checked on the reference, **not to be taken for granted**: the nicknames of the ace of coins (eagle, "la polla") and of the ace of swords ("l'angiolino").

## Request

- 40 fronts + 1 back, consistent in line, palette, stroke width and position of the suit signs.
- Drawings faithful to the reference: number and arrangement of the signs, poses, clothes, weapons, horses. No reinterpretation, no added text, no parchment effect.
- Light background like the original, frame if present in the reference.
- 8-bit sRGB PNG without transparency, ratio equal to the reference, long side 1024–1536 px.
- Names: `coins_ace`, `coins_2` … `coins_7`, `coins_jack`, `coins_knight`, `coins_king`; then `cups_*`, `swords_*`, `clubs_*`; `back`.

## First batch (quality gate)

Ace of coins, 2 of cups, 7 of swords, jack of clubs, knight of swords, king of coins, back. Compare side by side with the reference **before** producing the rest: if the difference is obvious to someone who plays with Piacentine cards, stop.

## Integration

1. Put the approved PNGs in `tools/card-generator/incoming/piacentine/`.
2. Extend the generator to convert them to WebP and thumbnails (today it only reads crops from scans).
3. Add `assets` to the `decks/piacentine/manifest.json` manifest, declaring that the images are **generated**, from which reference, and under which licence.
4. `npm run validate` and `./gradlew :core:cards:test`.

Engine and interface need no changes: the deck appears by itself in the collection and becomes selectable.
