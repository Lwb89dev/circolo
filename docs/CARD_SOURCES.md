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

## Bergamasche — included (awaiting approval)

| | |
|---|---|
| Object | Bergamo-pattern pack, 39 of 40 cards — British Museum 1901,0110.4 |
| Maker | Pietro Masenghini, Bergamo, Via Cologno (on the ace of coins, with the Kingdom of Italy duty stamp) |
| Date | 19th century; acquired by the museum in 1901 |
| Files | Wikimedia Commons, two sheets |
| Rights | same regime as the Napoletane (Commons: public domain; the British Museum claims CC BY-NC-SA 4.0) |
| The missing card | the museum's copy lacks the **4 of swords**: it comes from a later printing of the same design, [scanned by Luigi Chiesa](https://commons.wikimedia.org/wiki/File:Carte_bergamasche.jpg) and released as public domain, with its white tinted to the colour of the other cards |

Small cards (204 × 376 px, the resolution of the scan), no back. The rounded corners are filled with the colour of the card stock. Sheets: [`art/bergamasche-tavola.jpg`](art/bergamasche-tavola.jpg), [`art/bergamasche-confronto.jpg`](art/bergamasche-confronto.jpg).

## Searched for and not found

Searched twice on 2026-12-01: first Wikimedia Commons and the web, then museum and library collections too, including those that claim rights on their reproductions (the owner does not accept such claims on faithful reproductions of old, public-domain cards). **Access restrictions were respected**: a site that refuses programs was not read by program.

None of the eleven missing decks could be added.

| Deck | What was found, and why it is not used |
|---|---|
| Trevisane | Commons: modern commercial decks; a complete 52-card pack of the British Museum (1896,0501.145) at about 90 × 160 px per card; an 18th-century deck of the Museo Correr, small and watermarked. **The British Museum's catalogue lists complete packs of the type** (below) |
| Bolognesi | An incomplete, very small picture. Columbia: 24 cards of Germano Natali's pack (about 1800), very good quality, incomplete. **The British Museum's catalogue lists complete packs** (below) |
| Trentine, Triestine | Only modern commercial decks (Dal Negro, Modiano). The British Museum's catalogue lists Trentine packs of 36 cards, too few for the 40-card games |
| Sarde, Siciliane | Only modern commercial decks. A photograph of the swords of Manuel Alegre's Spanish deck of 1811 (one suit). No scan of José Martínez de Castro's deck of 1810, the model of the Sardinian pattern |
| Piemontesi, Milanesi, Genovesi, Toscane | A few tiny photographs of modern decks |
| Salisburghesi | **A complete set of 36 cards** (Anton Fuchs, Salzburg, 19th century; scans by Wolfgang Altfahrt on Commons, public domain), but only about 100 × 190 px per card. German suits: no game of the app uses them, and the app has no composition for them yet |

### Collections that were not read, and why

| Collection | Why |
|---|---|
| British Museum | bot challenge on its pages, and `robots.txt` bars `ClaudeBot` and `anthropic-ai` by name |
| Yale (Cary Collection) | bot challenge on the catalogue; `robots.txt` bars the image manifests |
| Gallica (Bibliothèque nationale de France) | refuses automated requests |

A person can browse all three and download by hand; the images can then be processed as the others were.

### What to download by hand, if wanted

From the printed catalogue of the Schreiber bequest to the British Museum (1901, [Internet Archive](https://archive.org/details/aen4312.0001.001.umich.edu)), Italian section; the museum's own numbers still have to be looked up, and whether they are photographed was not checked:

| Deck | Entry | As the catalogue describes it |
|---|---|---|
| Trevisane | 99 | Venice, Antonio Moro, 1847: complete, Venetian type, double-headed courts |
| Trevisane | 96, 91 | Padua "all'Aquila Coronata"; Bologna "al Mondo": complete, Venetian type |
| Bolognesi | 67, 115 | Bologna "al Soldato", 19th and 18th century: complete |

### Columbia University (Albert Field Collection of Playing Cards)

Open to programs (10 seconds between requests, as asked); marked "No Copyright - United States"; sheets of about 7000 × 8700 px. Of the old Italian decks only the mounted part is photographed, 16 to 24 cards, the others being stored. The library takes reproduction orders: ordering the stored cards of a deck is a way to complete it. Records seen: Germano Natali, Bologna, about 1800 (`cul:r2280gb76d`); Bassano, 1758 (`cul:7h44j0zqxz`); G. B. Bocciardi, about 1780 (`cul:2bvq83bmsr`); P. Bosio, about 1790 (`cul:qjq2bvq9q7`); a Salzburg or Bavarian German-suited deck, about 1800 (`cul:h70rxwdd9c`).

Other ways forward, all needing the owner's decision: own scans of old decks; permission from a maker; new original drawings in each regional style (as for the app icon).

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
