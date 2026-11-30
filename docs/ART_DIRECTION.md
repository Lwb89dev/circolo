# Direzione artistica

Un pomeriggio in un circolo di paese, fra gli anni Cinquanta e Settanta: sobrio, leggibile, senza folclore da cartolina.

## Colori

`core/design/…/Palette.kt`. I contrasti sono verificati da `PaletteContrastTest` (testo ≥ 4,5:1, accenti grafici ≥ 3:1).

| Token | Valore | Uso |
|---|---|---|
| Felt | `#294637` | panno, pulsanti principali |
| DeepGreen | `#1D3027` | ombre, superfici scure |
| Walnut | `#53392B` | legno |
| Ivory | `#EDE1C5` | carta |
| Brass | `#B39153` | filetti (non testo) |
| Bordeaux | `#813B32` | titoli di sezione |
| Ink | `#25231F` | testo |
| Paper / PaperLight | `#F5EDDB` / `#FAF4E7` | sfondi dei menu (come il sito) |
| BrassLight | `#DFBF82` | testo e accenti sul verde |
| BordeauxLight | `#E0998C` | accenti sugli sfondi scuri |

Tema chiaro e scuro, più una variante ad alto contrasto.

## Caratteri

- **EB Garamond** per i titoli, **Source Sans 3** per testo, numeri e comandi.
- Inclusi nell'APK (licenza SIL OFL 1.1, testi in `third-party-licenses/`). Niente scaricamenti a runtime.

## Ambientazioni del tavolo

Il Circolo (panno e filo d'ottone) · L'Osteria (tavole di legno scuro) · Il Caffè (noce con venature chiare) · La Terrazza (legno chiaro). Disegnate una volta sola su Canvas: nessuna animazione di sfondo.

Da migliorare: nel Caffè il marmo è solo suggerito.

## Carte

- Immagini autentiche, proporzioni originali, mai tagliate né deformate.
- Fondo della carta com'è nell'originale, senza invecchiamento artificiale.
- Gli aiuti di accessibilità (etichetta «5 den» in un angolo) sono sovrapposizioni facoltative.
- La selezione non si affida solo al colore: contorno più spesso, ombra e sollevamento.
- Se un'immagine manca si scrive il nome della carta; non si disegnano surrogati.

## Marchio

- Nome **provvisorio** «Circolo 40», scritto in un solo punto (`app/src/main/res/values/strings.xml`).
- Icona e splash in `brand/`; sito in `github-pages/` (pubblicato dal branch `gh-pages`).
- L'illustrazione del tavolo è usata solo come testata della home, non come sfondo dei pulsanti.
