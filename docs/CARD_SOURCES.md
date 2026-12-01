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

## Trevisane — included (approved by the owner, 2026-12-01)

| | |
|---|---|
| Object | Venetian-type pack, 52 cards and back, woodcut coloured with stencils |
| Maker | Antonio Moro, Venice (on the 2 of swords and on the king of clubs) |
| Date | 1847 (duty stamp) |
| Collection | British Museum, Schreiber bequest; printed catalogue, Italian no. 99. Images `PPA194350` A–D, **downloaded by hand by the project owner** (2026-12-01). The museum's inventory number is not recorded yet |
| Files | `tools/card-generator/references/files/bm-schreiber-moro-sheet-*.jpg`, digests in `sources.json` |
| Rights | same regime as the other British Museum copies: the work is in the public domain; the museum claims CC BY-NC-SA 4.0 for its images; the owner's decision is to use them |
| Work done | straightening of 40 of the 52 cards (no 8, 9 and 10: the app's games use 40); the collection's stamp on the back replaced with the symmetrical portion. The museum mounted the court cards of swords and clubs on each other's sheet: they are put back with their suit |

**Small cards: 164 × 322 px**, the size of the scan as downloaded (the "mid" size). A larger download of the same four images would replace them with no other work than measuring the cards again. Sheets: [`art/trevisane-tavola.jpg`](art/trevisane-tavola.jpg), [`art/trevisane-confronto.jpg`](art/trevisane-confronto.jpg).

## Siciliane — included (artwork approved by the owner, 2026-12-01)

| | |
|---|---|
| Object | the 40 cards of a Sicilian pack printed in modern times; **maker not identified**, no back |
| Files | Wikimedia Commons, one scan per suit by **Matsoftware** (`File:Carte da gioco siciliane - …`) |
| Rights | the scans are **CC BY-SA 3.0**: attribution required and the converted images stay CC BY-SA. That licence is the scanner's: who drew this printing, and whether the drawing is still protected, **has not been established** |
| Decision | the project owner's, on 2026-12-01, after being told the above: use them. The cards carry no maker's mark and their motifs (the arms of Savoy, a sail-and-steam ship) are of the 19th century |
| Work done | each card cropped from its scan, corners rounded; the swords sheet, scanned smaller, is enlarged by about a fifth |

206 × 338 px per card. Sheet: [`art/siciliane-tavola.jpg`](art/siciliane-tavola.jpg). If a maker objects, the deck is removed by deleting `decks/siciliane/cards`, `thumbs` and the `assets` entry of its manifest.

## Searched for and not found

Searched twice on 2026-12-01: first Wikimedia Commons and the web, then museum and library collections too, including those that claim rights on their reproductions (the owner does not accept such claims on faithful reproductions of old, public-domain cards). **Access restrictions were respected**: a site that refuses programs was not read by program.

None of them could be added by program. The Trevisane were added later from a download by hand, and the Siciliane from scans the owner chose; **nine decks are still missing**.

| Deck | What was found, and why it is not used |
|---|---|
| Bolognesi | An incomplete, very small picture. Columbia: 24 cards of Germano Natali's pack (about 1800), very good quality, incomplete. **The British Museum's catalogue lists complete packs** (below) |
| Trentine, Triestine | Only modern commercial decks (Dal Negro, Modiano). The British Museum's catalogue lists Trentine packs of 36 cards, too few for the 40-card games |
| Sarde | Only modern commercial decks. A photograph of the swords of Manuel Alegre's Spanish deck of 1811 (one suit). No scan of José Martínez de Castro's deck of 1810, the model of the Sardinian pattern |
| Piemontesi, Milanesi, Genovesi, Toscane | A few tiny photographs of modern decks |
| Salisburghesi | **A complete set of 36 cards** (Anton Fuchs, Salzburg, 19th century; scans by Wolfgang Altfahrt on Commons, public domain), but only about 100 × 190 px per card. German suits: no game of the app uses them, and the app has no composition for them yet |

### Collections that were not read, and why

| Collection | Why |
|---|---|
| British Museum | bot challenge on its pages, and `robots.txt` bars `ClaudeBot` and `anthropic-ai` by name |
| Yale (Cary Collection) | bot challenge on the catalogue; `robots.txt` bars the image manifests |
| Gallica (Bibliothèque nationale de France) | refuses automated requests |

A person can browse all three and download by hand; the images can then be processed as the others were.

## Download links

For downloading by hand. **✔** the link was opened and answered on 2026-12-01; **✋** a site that refuses programs (or a search page built from its address format): **not opened**, open it in a browser.

**Where to put the files:** `tools/card-generator/references/downloads/<deck>/` (for example `downloads/trevisane/`). That folder is not committed. Take the largest size offered and keep a note of the page each file came from. Useful images show a complete pack at about 300 px of width per card or more.

| Deck | Link | What it should give | |
|---|---|---|:-:|
| Bolognesi | [Penn Museum 15560](https://www.penn.museum/collections/object/325483) | 40-card pack made in Bologna (Pietro Fiorentini, stamp of 1891): **the first to try**; whether it is of the Bolognese pattern and fully photographed has to be seen | ✋ |
| Bolognesi | [British Museum: search "al Soldato"](https://www.britishmuseum.org/collection/search?keyword=al%20Soldato&keyword=playing-card) | Schreiber 67 and 115: complete packs | ✋ |
| Bolognesi | [Columbia: Germano Natali, about 1800](https://dlc.library.columbia.edu/catalog/cul:r2280gb76d) | very good quality, **only 24 cards** | ✔ |
| Sarde | [British Museum: search "Martinez de Castro"](https://www.britishmuseum.org/collection/search?keyword=Martinez%20de%20Castro) | the Spanish pack of 1810 that the Sardinian pattern comes from. Complete in the printed catalogue, but **only a few cards are photographed online** (checked by the owner, 2026-12-01). Another way: the owner's own scans of a faithful facsimile of that pack (Fournier, "Baraja neoclásica", 1977, 48 cards): a faithful copy of a public-domain work gains no new copyright; the added cards, back and box do not count | ✋ |
| Sarde | [Columbia: G. B. Bocciardi, about 1780](https://dlc.library.columbia.edu/catalog/cul:2bvq83bmsr) · [P. Bosio, about 1790](https://dlc.library.columbia.edu/catalog/cul:qjq2bvq9q7) | Spanish suits, part of a pack; not established that they are of the Sardinian pattern | ✔ |
| Trentine | [search "Trento"](https://www.britishmuseum.org/collection/search?keyword=Trento&keyword=playing-card) | the printed catalogue only has packs of 36: too few | ✋ |
| Triestine | [search "Trieste"](https://www.britishmuseum.org/collection/search?keyword=Trieste&keyword=playing-card) | Schreiber 123 and 124 are fragments (18 and 14 cards) | ✋ |
| Piemontesi, Milanesi, Genovesi, Toscane | [British Museum](https://www.britishmuseum.org/collection/search?keyword=playing-card&keyword=Italian) · [Penn Museum](https://www.penn.museum/collections) | **no pack identified**: browse for Torino, Milano, Genova, Firenze | ✋ |
| Salisburghesi | [Penn Museum "Salzburger Deutsche"](https://collections.penn.museum/collections/object/209626) | 36 cards with wrapper (C. Titze & Schink): to be seen; German suits, which no game uses yet | ✋ |
| Salisburghesi | [Commons category](https://commons.wikimedia.org/wiki/Category:Salzburg_pattern) (files named `SPKW-Salzburg-Fuchs-…`) | 39 files, Anton Fuchs, about 100 × 188 px per card: complete but tiny | ✔ |
| Any | [Yale, Cary Collection](https://collections.library.yale.edu/catalog?q=playing+cards+italy) | browse | ✋ |
| Any | [Gallica](https://gallica.bnf.fr/services/engine/search/sru?operation=searchRetrieve&version=1.2&query=%28gallica%20all%20%22jeu%20de%20cartes%20italien%22%29) | browse; free reuse for non-commercial use, a fee for commercial use | ✋ |

**What cannot be used**, even if easy to find: photographs of the decks sold today (Dal Negro, Modiano, Masenghini and others). Their drawings belong to the maker. A "classic" deck is usable when it is old enough to be out of copyright, or redrawn by somebody who released it under a free licence.

**Schreiber numbers** are entries of the printed catalogue of the bequest to the British Museum (1901): [Internet Archive](https://archive.org/details/aen4312.0001.001.umich.edu) ✔, Italian section. They are **not** the museum's inventory numbers, and the single records of entries 67, 91, 96, 99 and 115 have not been found: use the searches above.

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
| Dal Negro Sardinian pack (`File:Carte sarde.jpg`, CC BY-SA 4.0 on the photograph) | the ace of coins reads "Teodomiro Dal Negro Treviso": a deck sold today. For the Sardinian pattern, the way is Martínez de Castro's pack of 1810, the model of the pattern |
| `File:Spanish deck Fournier.jpg` (CC0 on the photograph) | Heraclio Fournier's deck, whose cards state that the drawings are registered property; Castilian pattern, not a deck of this app |
| `File:Spanish National pattern.png`, `File:Cartas Tatú 50.png` | decks of Grimaud and of Casabó (Uruguay) sold in our time; not Italian regional decks |

A free licence given by whoever photographed or scanned a deck covers their photograph, **not the maker's drawings**.

## Other graphic material

- **Icon and splash** (`brand/`): original illustration of the project, generated with ImageGen through Codex.
- **Table illustration** (`features/home/src/main/res/drawable-nodpi/home_tavolo.webp`): original of the project, ImageGen (brief in `github-pages/assets/CREDITS.md`). The cards shown are invented: it is an illustration, not a source on regional cards.
