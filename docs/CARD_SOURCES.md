# Card sources

Project rule: no image enters the app without known provenance. Photographs and scans of modern commercial decks are not used, even when a site declares them "public domain".

## Napoletane — included (awaiting visual approval)

| | |
|---|---|
| Object | 40-card deck, hand-coloured lithograph, 82 × 51 mm |
| Maker | Luigi Pignalosa, Strada Mercanti al Cerriglio 7, Naples (written on the ace of coins) |
| Date | Second half of the 19th century (duty stamp "Regno d'Italia, centesimi 30") |
| Inventory | British Museum 1875,1211.172-211 |
| Files | Wikimedia Commons, four sheets (one per suit) |
| SHA-1 digests | in `tools/card-generator/references/sources.json`, equal to those declared by Commons |

File pages:

- <https://commons.wikimedia.org/wiki/File:Print,_playing-card_(BM_1875,1211.172-211).jpg> (coins and back)
- <https://commons.wikimedia.org/wiki/File:Print,_playing-card_(BM_1875,1211.172-211_1).jpg> (cups)
- <https://commons.wikimedia.org/wiki/File:Print,_playing-card_(BM_1875,1211.172-211_2).jpg> (swords)
- <https://commons.wikimedia.org/wiki/File:Print,_playing-card_(BM_1875,1211.172-211_3).jpg> (clubs)

### Rights: what is certain and what is not

- The **work** (a 19th-century print) is in the public domain.
- **Wikimedia Commons** classifies the reproductions as public domain (`PD-scan | PD-old-100-expired`).
- The **British Museum** instead declares its images **CC BY-NC-SA 4.0** (the Commons page reports the claim and puts it in the "Uploads by copyfraud" category). A "non-commercial" clause would be incompatible with a strictly free distribution.
- Arguments for the public domain: for faithful photographs of flat works in the public domain, art. 14 of EU directive 2019/790 (transposed in Italy) excludes new rights, unless the reproduction is itself original. Outside the EU the picture may differ.

**Decision of the project owner (2026-11-29):** use the Commons images as public domain. The residual risk is declared here, in the manifest and in the deck record inside the app.

**Update (2026-11-30):** distribution will be on Zapstore only (not F-Droid) and the owner confirms the choice. The app stays free and without ads.

### Work done on the images

All recorded in `tools/card-generator/recipes/napoletane.json` and reproducible:

- straightening of every card from the quadrilateral measured on the scan, with bicubic interpolation;
- reconstruction of the frame bands covered by a neighbouring card (5 of coins: top; 3 of coins: left; king of coins: right), mirroring the opposite band of the same card: the figures are not touched;
- back: the museum's inventory stamp is replaced with the symmetrical portion (the drawing has 180° symmetry).

No colour retouching. The resolution is the native one of the scan (510 × 820 px per card): it was not artificially enlarged, so the "masters" stay below the 1024 px set as a target.

Review sheets: [`art/napoletane-tavola.jpg`](art/napoletane-tavola.jpg) (all cards) and [`art/napoletane-confronto.jpg`](art/napoletane-confronto.jpg) (the scan above, the result below).

## Piacentine — included (awaiting approval)

| | |
|---|---|
| Object | "Jeu de cartes italien", hand-coloured woodcut, 91 × 49 mm — Bibliothèque nationale de France, btv1b10509171v |
| Maker | Giovanni Capelli, Piacenza (inscriptions on the king of cups and king of clubs) |
| Date | about 1800 according to the catalogue |
| Files | Wikimedia Commons (from Gallica), 960 px thumbnails |
| Rights | work in the public domain; Commons: public domain. **Gallica** allows free non-commercial reuse and asks a fee for commercial reuse |
| Work done | straightening; the library's **red stamps were removed**, rebuilding the drawing from the mirrored part of the same line |

The back photographed with the deck reads "Milano" and may not have been made together with the faces. Sheets: [`art/piacentine-tavola.jpg`](art/piacentine-tavola.jpg), [`art/piacentine-confronto.jpg`](art/piacentine-confronto.jpg).

## Romagnole — included (awaiting approval)

| | |
|---|---|
| Object | "N° 32 Romagnolo", hand-coloured lithograph — British Museum 1901,0110.5 |
| Maker | Guglielmo Murari, Bari, 1889 |
| Files | Wikimedia Commons, two sheets |
| Rights | same regime as the Napoletane (Commons: public domain; the British Museum claims CC BY-NC-SA 4.0) |

Small cards (360 × 594 px, the resolution of the scan), no back; the copy has proportions that differ from the commonly given size. Sheets: [`art/romagnole-tavola.jpg`](art/romagnole-tavola.jpg), [`art/romagnole-confronto.jpg`](art/romagnole-confronto.jpg).

## Bresciane — included (awaiting approval)

| | |
|---|---|
| Object | Vector redrawing of the 52-card Brescia deck |
| Author | ZZandro, 2020 |
| Files | Wikimedia Commons, 52 SVGs |
| Rights | **CC BY-SA 4.0**: attribution required (it is in the deck record in the app and in `THIRD_PARTY_NOTICES.md`); the images, converted too, stay CC BY-SA 4.0 |

A modern drawing on a traditional pattern, not a historical reproduction. Some cards carry the redrawer's signature. Sheet: [`art/bresciane-tavola.jpg`](art/bresciane-tavola.jpg).

## French — included (awaiting approval)

| | |
|---|---|
| Object | English pattern: 52 cards, 2 jokers, back |
| Authors | Dmitry Fomin (cards), Loren Osborn (sheet, jokers and back), 2024 |
| Files | Wikimedia Commons, "English pattern playing cards deck PLUS CC0.svg" |
| Rights | CC0 1.0 |

Needed by Scala Quaranta and Burraco (two decks, 108 cards) and by poker. Sheet: [`art/francesi-tavola.jpg`](art/francesi-tavola.jpg).

## Searched for and not found

For Bergamasche, Bolognesi, Trevisane, Genovesi, Milanesi, Piemontesi, Toscane, Siciliane, Sarde, Trentine, Triestine and Salisburghesi there is still no complete source that allows reuse: what was found are modern commercial decks, incomplete series (the Bolognesi, 38 cards out of 40) or images that are too small. The record is there, the images are not.

## Excluded, with reasons

| Material | Reason |
|---|---|
| 40 Napoletane + back uploaded as "Trocche100" (Commons) | the ace of coins reads "T. Dal Negro Treviso": a modern commercial deck |
| "Carte piacentine / napoletane al completo" (Commons) | scans of commercial decks with no edition given |
| Piacentine SVGs | traced from a Modiano deck and incomplete anyway |
| Armanino photos | commercial product |

## Other graphic material

- **Icon and splash** (`brand/`): original illustration of the project, generated with ImageGen through Codex.
- **Table illustration** (`features/home/src/main/res/drawable-nodpi/home_tavolo.webp`): original of the project, ImageGen (brief in `github-pages/assets/CREDITS.md`). The cards shown are invented: it is an illustration, not a source on regional cards.
