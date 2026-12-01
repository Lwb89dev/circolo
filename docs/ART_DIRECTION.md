# Art direction

An afternoon at a village club, between the 1950s and the 1970s: sober, legible, no postcard folklore.

## Colours

`core/design/…/Palette.kt`. Contrasts are checked by `PaletteContrastTest` (text ≥ 4.5:1, graphical accents ≥ 3:1).

| Token | Value | Use |
|---|---|---|
| Felt | `#294637` | cloth, main buttons |
| DeepGreen | `#1D3027` | shadows, dark surfaces |
| Walnut | `#53392B` | wood |
| Ivory | `#EDE1C5` | paper |
| Brass | `#B39153` | fillets (not text) |
| Bordeaux | `#813B32` | section titles |
| Ink | `#25231F` | text |
| Paper / PaperLight | `#F5EDDB` / `#FAF4E7` | menu backgrounds (like the website) |
| BrassLight | `#DFBF82` | text and accents on green |
| BordeauxLight | `#E0998C` | accents on dark backgrounds |

Light and dark theme, plus a high-contrast variant.

## Typefaces

- **EB Garamond** for titles, **Source Sans 3** for text, numbers and controls.
- Bundled in the APK (SIL OFL 1.1 licence, texts in `third-party-licenses/`). Nothing is downloaded at runtime.

## Table settings

The Club (cloth and brass wire) · The Osteria (dark wood boards) · The Caffè (walnut with light grain) · The Terrace (light wood). Drawn once on a Canvas: no background animation.

To improve: in the Caffè the marble is only suggested.

## Cards

- Authentic images, original proportions, never cut or distorted.
- The paper background as in the original, without artificial ageing.
- Accessibility aids (a "5 coins" label in a corner) are optional overlays.
- Selection does not rely on colour alone: thicker outline, shadow and lift.
- If an image is missing the card's name is written; no substitutes are drawn.

## Brand

- Name "Circolo 40", written in a single place (`app/src/main/res/values/strings.xml`).
- Icon and splash in `brand/`; website in `github-pages/` (published from the `gh-pages` branch).
- The table illustration is used only as the home header, not as a button background.
