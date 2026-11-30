# Stato del progetto

Aggiornato al 2026-11-30. Versione 0.1.0, non pubblicata.

Legenda: ✅ fatto e verificato · ◐ parziale · ✗ non iniziato.

## Giochi

| Gioco | Motore | IA | Tavolo | Tutorial |
|---|---|---|---|---|
| Scopa | ✅ | ✅ 5 livelli | ✅ | ✅ |
| Briscola, Tressette, Sette e Mezzo, Scala Quaranta, Burraco | ✗ | ✗ | ✗ | ✗ |

## Funzioni

| Funzione | Stato | Note |
|---|---|---|
| Motore universale, replay, invarianti | ✅ | provato con un solo gioco: alcune astrazioni (prese, combinazioni, matte) nasceranno con i giochi che le usano |
| Salvataggio e ripristino | ✅ | verificato chiudendo il processo anche sulla build di release |
| Statistiche | ✅ per la Scopa | solo contro il computer |
| Esportazione/importazione JSON | ✅ | provata nei test, non a mano sul dispositivo |
| Onboarding | ✅ | |
| Tutorial a scenari e partita a carte scoperte | ✅ | niente scenario sul conteggio finale di una smazzata intera |
| Consiglio spiegato | ✅ | |
| Collezione dei mazzi | ◐ | 17 schede, immagini per 1; niente astucci |
| Impostazioni | ◐ | mancano audio e vibrazione |
| Ambientazioni del tavolo | ✅ 4 | il Caffè andrebbe migliorato |
| Italiano e inglese | ✅ | alcune note nei manifest sono solo in italiano |
| Accessibilità | ◐ | descrizioni per TalkBack, alto contrasto, etichette, animazioni ridotte; **non provata con TalkBack** né con caratteri molto grandi |
| Orizzontale e tablet | ◐ | disposizione orizzontale verificata su schermo da telefono; tablet non verificato |
| Animazioni | ◐ | comparsa e selezione; **mancano** voli di distribuzione, presa e raccolta |
| Trascinamento delle carte | ✗ | si gioca a tocco |
| Riordino della mano | ✗ | utile soprattutto per Scala Quaranta e Burraco |
| Audio | ✗ | |
| Multiplayer Nostr | ✗ | vedi PROTOCOL.md |
| Distribuzione (firma, riproducibilità, SBOM, F-Droid, Fastlane) | ✗ | |

## Carte

| | |
|---|---|
| Napoletane | ◐ complete e nell'app; **qualità in attesa di approvazione umana**; punto di licenza aperto |
| Piacentine | ✗ nessuna fonte utilizzabile; brief preparato |
| Romagnole | ✗ mazzo storico individuato, non elaborato |
| Altri 13 mazzi e francese | ✗ solo scheda |
| Risoluzione | 510 × 820 px, nativa della scansione (sotto i 1024 px indicati) |

## Limiti noti

- Compose BOM fermo a 2026.09.00 (il successivo richiede la piattaforma Android 37.1).
- `applicationId` e nome sono provvisori.
- Le statistiche per «miglior punteggio» considerano il totale di partita.
- Le prestazioni sono misurate in emulatore su PC: mancano misure su dispositivi veri e sui fotogrammi.
- Nessun test automatico di screenshot.
- La rotazione conserva la partita; l'ingrandimento di una carta aperto si chiude.

## Decisioni che spettano al titolare

1. Approvazione delle immagini napoletane.
2. Licenza delle immagini del British Museum: scelto di usarle il 2026-11-29; da riconsiderare prima di uno store.
3. Nome definitivo e `applicationId`.
4. Pubblicazione di release (nessuna è stata pubblicata).
