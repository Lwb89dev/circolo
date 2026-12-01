# Stato del progetto

Aggiornato al 2026-12-01. Versione 0.1.0, non pubblicata.

Legenda: ✅ fatto e verificato · ◐ parziale · ✗ non iniziato.

## Giochi

| Gioco | Motore | IA | Tavolo | Tutorial guidato |
|---|---|---|---|---|
| Scopa (2 o 4 a coppie) | ✅ | ✅ 5 livelli | ✅ | ✅ |
| Briscola (2 o 4 a coppie) | ✅ | ✅ 5 livelli | ✅ | ✗ (regole scritte) |
| Tressette (2 o 4 a coppie) | ✅ | ✅ 5 livelli | ✅ | ✗ (regole scritte) |
| Sette e Mezzo (2–6, senza puntate) | ✅ | ◐ 5 livelli; il Campione non si distingue dal Maestro | ✅ | ✗ (regole scritte) |
| Scala Quaranta (2–4) | ✅ | ◐ 3 livelli | ✅ | ✗ (regole scritte) |
| Burraco (2 o 4 a coppie) | ✅ | ◐ 4 livelli | ✅ | ✗ (regole scritte) |
| Poker all'italiana (2–6, fiches finte) | ✅ | ◐ 7 livelli; il 7 è addestrato solo uno contro uno | ✅ | ✗ (regole scritte) |
| Texas Hold'em no-limit (2–6, fiches finte) | ✅ | ◐ 7 livelli; il 7 è addestrato solo uno contro uno | ✅ | ✗ (regole scritte) |

Le misure dei livelli sono in [AI_BENCHMARKS.md](AI_BENCHMARKS.md). Alcuni gradini sono piccoli (intorno al 52–55%): è scritto lì.

## Funzioni

| Funzione | Stato | Note |
|---|---|---|
| Motore universale, replay, invarianti | ✅ | provato con otto giochi |
| Salvataggio e ripristino | ✅ | una partita in sospeso per gioco |
| Statistiche | ✅ | per ogni gioco, solo contro il computer |
| Esportazione/importazione JSON | ✅ | provata nei test, non a mano sul dispositivo |
| Onboarding | ✅ | |
| Tutorial | ◐ | scenari e carte scoperte per la Scopa; negli altri giochi solo la partita a carte scoperte e le regole |
| Consiglio | ✅ | |
| Collezione dei mazzi | ◐ | 17 schede, immagini per 5; niente astucci |
| Impostazioni | ✅ | |
| Ambientazioni del tavolo | ✅ 4 | il Caffè andrebbe migliorato |
| Italiano e inglese | ✅ | alcune note nei manifest sono solo in italiano; qualche plurale da sistemare |
| Accessibilità | ◐ | descrizioni per TalkBack, alto contrasto, etichette, animazioni ridotte; **non provata con TalkBack** né con caratteri molto grandi |
| Orizzontale e tablet | ◐ | disposizioni orizzontali presenti; dei giochi nuovi non verificate a schermo |
| Conteggio di fine mano | ✅ | i punti si contano uno a uno, un tocco mostra tutto |
| Home | ✅ | giochi e ventagli si aprono all'ingresso, testata con parallasse |
| Animazioni | ✅ | distribuzione, lancio con giro, pesca, presa verso chi vince, scarti e giochi; feste per scopa, burraco, sette e mezzo, napoletana, chiusura e punti forti del poker; fiches che volano verso il piatto; passaggi tra schermate. Rispettano «riduci animazioni». Fluidità **non misurata su telefono** |
| Mano: ordinamento, riordino, trascinamento | ✅ in Scala Quaranta e Burraco | ordine per seme o valore, trascinamento o frecce |
| Suoni e vibrazione | ✅ | carte che partono e si posano, prese, mazzo, fiches, festa, mossa rifiutata; vibrazione solo per le proprie azioni; disattivabili. **Non ascoltati su un telefono** |
| Multiplayer Nostr | ✗ | vedi PROTOCOL.md |
| Distribuzione (firma, riproducibilità, SBOM, Zapstore) | ✗ | |

## Carte

| Mazzo | Stato |
|---|---|
| Napoletane, Piacentine, Romagnole, Bresciane, Francesi | ◐ complete e nell'app, **in attesa di approvazione umana** |
| Altri 12 mazzi regionali | ✗ solo scheda: nessuna fonte utilizzabile trovata |

Le risoluzioni sono quelle delle fonti (da 360 a 520 px di larghezza), sotto i 1024 px indicati come obiettivo. Diritti: vedi [CARD_SOURCES.md](CARD_SOURCES.md).

## Limiti noti

- I giochi diversi dalla Scopa **non sono stati provati a mano** su un dispositivo né in emulatore dall'inizio alla fine: sono coperti da test e da alcune schermate generate nei test.
- Compose BOM fermo a 2026.09.00 (il successivo richiede la piattaforma Android 37.1).
- Il nome è provvisorio; `applicationId` è `app.circolo40.apk`.
- La Scopa non usa ancora il tavolo comune.
- Le prestazioni sono misurate in emulatore su PC e solo per la Scopa.
- Nessun test automatico di screenshot.
- La rotazione conserva la partita; l'ingrandimento di una carta aperto si chiude.

## Decisioni che spettano al titolare

1. Approvazione delle immagini dei cinque mazzi.
2. Diritti: British Museum (napoletane, romagnole) e Gallica (piacentine) hanno pretese sulle riproduzioni; scelta attuale: usarle, app gratuita su Zapstore.
3. Nome definitivo.
4. Pubblicazione di release (nessuna è stata pubblicata).
