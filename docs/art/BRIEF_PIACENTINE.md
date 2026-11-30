# Brief: mazzo Piacentine (per Codex + ImageGen)

> **Superato (2026-11-30):** le Piacentine sono state ricavate da un mazzo storico (BnF, circa 1800), vedi `docs/CARD_SOURCES.md`. Il brief resta per la storia.

**Stato:** il quality gate non è superato perché mancano immagini utilizzabili. Questo brief non basta da solo: **serve prima un riferimento storico** (vedi sotto). Senza, il risultato non può essere giudicato fedele e non va incluso.

## Riferimento obbligatorio

Un mazzo piacentino a **figure intere** anteriore al 1950 (scansione propria o da collezione con riuso consentito), oppure foto di un esemplare d'epoca. Salvare le immagini in `tools/card-generator/references/files/` e registrarle in `references/sources.json` con provenienza e diritti.

Non usare come modello i mazzi Modiano, Dal Negro, Armanino o altri in commercio.

## Fatti da rispettare (documentati)

- Semi spagnoli: denari, coppe, spade, bastoni.
- 40 carte: asso, 2–7, fante, cavallo, re.
- Figure intere nei disegni anteriori al 1950 circa; il tipo «moderno» le ha a due teste.
- Dimensioni indicate: 50 × 94 mm (dato da confermare sul riferimento).

Da verificare sul riferimento, **non da dare per acquisito**: i soprannomi dell'asso di denari (aquila, «la polla») e dell'asso di spade («l'angiolino»).

## Richiesta

- 40 fronti + 1 dorso, coerenti per tratto, palette, spessore della linea e posizione dei semi.
- Disegni fedeli al riferimento: numero e disposizione dei semi, pose, abiti, armi, cavalli. Niente reinterpretazioni, niente testo aggiunto, niente effetto pergamena.
- Fondo chiaro come l'originale, cornice se presente nel riferimento.
- PNG 8 bit sRGB senza trasparenza, rapporto pari al riferimento, lato lungo 1024–1536 px.
- Nomi: `coins_ace`, `coins_2` … `coins_7`, `coins_jack`, `coins_knight`, `coins_king`; poi `cups_*`, `swords_*`, `clubs_*`; `back`.

## Primo lotto (quality gate)

Asso di denari, 2 di coppe, 7 di spade, fante di bastoni, cavallo di spade, re di denari, dorso. Confrontare affiancati con il riferimento **prima** di produrre il resto: se la differenza è evidente a chi gioca con le piacentine, fermarsi.

## Integrazione

1. Mettere i PNG approvati in `tools/card-generator/incoming/piacentine/`.
2. Estendere il generatore perché li converta in WebP e miniature (oggi legge solo ritagli da scansioni).
3. Aggiungere `assets` al manifest `decks/piacentine/manifest.json`, dichiarando che le immagini sono **generate**, da quale riferimento, e con quale licenza.
4. `npm run validate` e `./gradlew :core:cards:test`.

Il motore e l'interfaccia non vanno toccati: il mazzo compare da solo nella collezione e diventa selezionabile.
