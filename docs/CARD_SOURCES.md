# Fonti delle carte

Regola del progetto: nessuna immagine entra nell'app senza provenienza nota. Le fotografie e le scansioni di mazzi commerciali moderni non si usano, anche se un sito le dichiara «di pubblico dominio».

## Napoletane — incluse (in attesa di approvazione visiva)

| | |
|---|---|
| Oggetto | Mazzo di 40 carte, litografia colorata a mano, 82 × 51 mm |
| Fabbricante | Luigi Pignalosa, Strada Mercanti al Cerriglio 7, Napoli (scritto sull'asso di denari) |
| Datazione | Seconda metà dell'Ottocento (bollo «Regno d'Italia, centesimi 30») |
| Inventario | British Museum 1875,1211.172-211 |
| File | Wikimedia Commons, quattro tavole (una per seme) |
| Impronte SHA-1 | in `tools/card-generator/references/sources.json`, uguali a quelle dichiarate da Commons |

Pagine dei file:

- <https://commons.wikimedia.org/wiki/File:Print,_playing-card_(BM_1875,1211.172-211).jpg> (denari e dorso)
- <https://commons.wikimedia.org/wiki/File:Print,_playing-card_(BM_1875,1211.172-211_1).jpg> (coppe)
- <https://commons.wikimedia.org/wiki/File:Print,_playing-card_(BM_1875,1211.172-211_2).jpg> (spade)
- <https://commons.wikimedia.org/wiki/File:Print,_playing-card_(BM_1875,1211.172-211_3).jpg> (bastoni)

### Diritti: cosa è certo e cosa no

- L'**opera** (stampa dell'Ottocento) è in pubblico dominio.
- **Wikimedia Commons** classifica le riproduzioni come pubblico dominio (`PD-scan | PD-old-100-expired`).
- Il **British Museum** dichiara invece le proprie immagini **CC BY-NC-SA 4.0** (la pagina Commons riporta la dichiarazione e la mette nella categoria «Uploads by copyfraud»). Una clausola «non commerciale» sarebbe incompatibile con una distribuzione libera in senso stretto.
- Argomenti a favore del pubblico dominio: per le fotografie fedeli di opere piane in pubblico dominio, l'art. 14 della direttiva UE 2019/790 (recepita in Italia) esclude nuovi diritti, salvo che la riproduzione sia essa stessa originale. Fuori dall'UE il quadro può essere diverso.

**Decisione del titolare del progetto (2026-11-29):** usare le immagini di Commons come pubblico dominio. Il rischio residuo è dichiarato qui, nel manifest e nella scheda del mazzo dentro l'app. 

**Aggiornamento (2026-11-30):** la distribuzione sarà solo su Zapstore (non F-Droid) e il titolare conferma la scelta. L'app resta gratuita e senza pubblicità.

### Interventi sulle immagini

Tutti registrati in `tools/card-generator/recipes/napoletane.json` e riproducibili:

- raddrizzamento di ogni carta dal quadrilatero misurato sulla scansione, con interpolazione bicubica;
- ricostruzione delle fasce di cornice coperte da una carta vicina (5 di denari: alto; 3 di denari: sinistra; re di denari: destra), specchiando la fascia opposta della stessa carta: le figure non sono toccate;
- dorso: il timbro d'inventario del museo è sostituito con la porzione simmetrica (il disegno ha simmetria a 180°).

Nessun ritocco di colore. La risoluzione è quella nativa della scansione (510 × 820 px per carta): non è stata ingrandita artificialmente, quindi i «master» restano sotto i 1024 px indicati come obiettivo.

Tavole per la revisione: [`art/napoletane-tavola.jpg`](art/napoletane-tavola.jpg) (tutte le carte) e [`art/napoletane-confronto.jpg`](art/napoletane-confronto.jpg) (sopra la scansione, sotto il risultato).

## Piacentine — incluse (in attesa di approvazione)

| | |
|---|---|
| Oggetto | «Jeu de cartes italien», legno colorato a mano, 91 × 49 mm — Bibliothèque nationale de France, btv1b10509171v |
| Fabbricante | Giovanni Capelli, Piacenza (iscrizioni su re di coppe e re di bastoni) |
| Datazione | circa 1800 secondo il catalogo |
| File | Wikimedia Commons (da Gallica), miniature a 960 px |
| Diritti | opera in pubblico dominio; Commons: pubblico dominio. **Gallica** permette il riuso non commerciale gratuito e chiede un compenso per quello commerciale |
| Interventi | raddrizzamento; i **timbri rossi della biblioteca sono stati rimossi** ricostruendo il disegno dalla parte speculare della stessa riga |

Il dorso fotografato col mazzo riporta «Milano» e potrebbe non essere nato insieme alle facce. Tavole: [`art/piacentine-tavola.jpg`](art/piacentine-tavola.jpg), [`art/piacentine-confronto.jpg`](art/piacentine-confronto.jpg).

## Romagnole — incluse (in attesa di approvazione)

| | |
|---|---|
| Oggetto | «N° 32 Romagnolo», litografia colorata a mano — British Museum 1901,0110.5 |
| Fabbricante | Guglielmo Murari, Bari, 1889 |
| File | Wikimedia Commons, due tavole |
| Diritti | stesso regime delle napoletane (Commons: pubblico dominio; il British Museum rivendica CC BY-NC-SA 4.0) |

Carte piccole (360 × 594 px, la risoluzione della scansione), nessun dorso; l'esemplare ha proporzioni diverse dalla taglia comunemente indicata. Tavole: [`art/romagnole-tavola.jpg`](art/romagnole-tavola.jpg), [`art/romagnole-confronto.jpg`](art/romagnole-confronto.jpg).

## Bresciane — incluse (in attesa di approvazione)

| | |
|---|---|
| Oggetto | Ridisegno vettoriale del mazzo bresciano da 52 carte |
| Autore | ZZandro, 2020 |
| File | Wikimedia Commons, 52 SVG |
| Diritti | **CC BY-SA 4.0**: attribuzione obbligatoria (è nella scheda del mazzo nell'app e in `THIRD_PARTY_NOTICES.md`); le immagini, anche convertite, restano CC BY-SA 4.0 |

È un disegno moderno su schema tradizionale, non una riproduzione storica. Alcune carte portano la firma del ridisegnatore. Tavola: [`art/bresciane-tavola.jpg`](art/bresciane-tavola.jpg).

## Francesi — incluse (in attesa di approvazione)

| | |
|---|---|
| Oggetto | Disegno inglese: 52 carte, 2 jolly, dorso |
| Autori | Dmitry Fomin (carte), Loren Osborn (foglio, jolly e dorso), 2024 |
| File | Wikimedia Commons, «English pattern playing cards deck PLUS CC0.svg» |
| Diritti | CC0 1.0 |

Servono a Scala Quaranta e Burraco (due mazzi, 108 carte). Tavola: [`art/francesi-tavola.jpg`](art/francesi-tavola.jpg).

## Cercati e non trovati

Per Bergamasche, Bolognesi, Trevisane, Genovesi, Milanesi, Piemontesi, Toscane, Siciliane, Sarde, Trentine, Triestine e Salisburghesi non c'è ancora una fonte completa con riuso consentito: i materiali trovati sono mazzi commerciali moderni, serie incomplete (le bolognesi, 38 carte su 40) o immagini troppo piccole. La scheda c'è, le immagini no.

## Esclusi, con motivo

| Materiale | Motivo |
|---|---|
| 40 napoletane + dorso caricate come «Trocche100» (Commons) | sull'asso di denari c'è «T. Dal Negro Treviso»: mazzo commerciale moderno |
| «Carte piacentine / napoletane al completo» (Commons) | scansioni di mazzi commerciali senza indicazione di edizione |
| SVG piacentini | ricalcati da un mazzo Modiano e comunque incompleti |
| Foto Armanino | prodotto commerciale |

## Altri materiali grafici

- **Icona e splash** (`brand/`): illustrazione originale del progetto, generata con ImageGen tramite Codex.
- **Illustrazione del tavolo** (`features/home/src/main/res/drawable-nodpi/home_tavolo.webp`): originale del progetto, ImageGen (brief in `github-pages/assets/CREDITS.md`). Le carte raffigurate sono di fantasia: è un'illustrazione, non una fonte sulle carte regionali.
