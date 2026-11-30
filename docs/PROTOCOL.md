# Protocollo multiplayer

**Stato: non progettato.** Non è stato assegnato né scelto alcun *event kind*, e la ricerca sui NIP richiesta prima di definirne non è stata ancora fatta. Questo file raccoglie solo i vincoli, perché il motore attuale non li ostacoli.

## Ciò che nel codice è già predisposto

- Le azioni sono serializzabili e passano dalle regole (`GameRules.apply`).
- Il mescolamento è separato dalle regole (`DeckAuthority`): un host potrà fornire l'ordine generato con un generatore crittografico.
- Ogni gioco definisce cosa può vedere un posto (`observe`): è la base per decidere cosa inviare a chi.
- Ogni partita salva la versione del regolamento (`rulesId`).

## Da fare prima di scrivere codice di rete

1. Leggere NIP-01, 11, 17, 19, 42, 44, 46, 55, 59, 65 e il registro dei *kind*; cercare protocolli di gioco esistenti.
2. Verificare quali relay accettano eventi effimeri cifrati.
3. Scrivere la proposta in `docs/protocol/card-game-protocol.md` (formato dei messaggi, serializzazione canonica, sessioni, recupero, vettori di test).
4. Scrivere il modello delle minacce completo.
5. Realizzare un relay locale per i test **prima** dell'integrazione con quelli pubblici.

Nessuna pubblicazione di proposte o richieste a registri esterni senza approvazione del titolare.
