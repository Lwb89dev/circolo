# Poker all'italiana — regolamento implementato

**Identificativo:** `poker-italiano/1`.

## Fonti

- John McLeod, *Italian Poker*, <https://pagat.com/poker/variants/italian.html> (basata su una descrizione di Massimo Ilardo; consultata il 2026-11-30). La fonte avverte che non tutti i giocatori concordano sui dettagli.

Si gioca **solo con fiches finte**, senza valore, acquisti o premi.

## Giocatori e mazzo

- Da 2 a 6 giocatori.
- Mazzo francese **ridotto**: la carta più bassa è 11 meno il numero dei giocatori (6 giocatori: dal 5; 4: dal 7). Per 2 (dal 9) e 3 (dall'8) la regola è estesa dal progetto: la fonte non dà cifre.

## Punti, dal più alto

1. **Scala reale** (scala di un seme) — minima, media, massima
2. **Poker**
3. **Colore** (batte il full: con il mazzo ridotto è più raro)
4. **Full**
5. **Scala**
6. **Tris**
7. **Doppia coppia**
8. **Coppia**
9. **Carta più alta**

- Nelle scale l'asso sta in cima o sotto la carta più bassa del mazzo (con 4 giocatori: A‑7‑8‑9‑10 è la scala minima).
- **«La minima batte la massima, la massima batte la media, la media batte la minima»** (solo tra scale reali). Minima: l'asso con le quattro carte più basse; massima: 10‑J‑Q‑K‑A. Se si incontrano tutte e tre, il piatto si divide in tre.
- **Semi:** cuori > quadri > fiori > picche («Come Quando Fuori Piove»). Decidono solo tra punti altrimenti uguali: colori e scale reali per seme; scale per il seme della carta più alta; doppie coppie e coppie uguali per il seme migliore nella coppia (nella più alta); carta alta per il seme della carta più alta.

## La mano

1. Tutti mettono l'**invito**.
2. Cinque carte a testa.
3. **Primo giro**: ciascuno **passa** (resta in attesa) o **apre**. Per aprire serve almeno una **coppia di fanti**, oppure quattro carte consecutive dello stesso seme, senza asso, che possano diventare scala reale da entrambi i lati. Dopo l'apertura ognuno, anche chi aveva passato, lascia, vede o rilancia.
4. Se passano tutti, le carte si ritirano, il piatto resta, si rimette l'invito e il requisito sale: **donne**, poi **re**, poi di nuovo fanti.
5. **Cambio:** da 0 a 4 carte. Se il mazzo finisce si rimescolano gli scarti.
6. **Secondo giro:** parte da chi ha rilanciato per ultimo (o da chi ha aperto): puntata, **busso**, o dopo una puntata lascio/vedo/rilancio.
7. Chi resta mostra le carte; il migliore prende il piatto. Chi resta solo vince senza mostrarle.

## Puntate (scelta del progetto)

La fonte lascia limiti e importi agli accordi. L'app usa il **piatto** come massimo, l'invito come puntata minima, rilancio minimo pari all'ultimo rilancio, e **resta** (tutte le fiches) quando non si arriva oltre il piatto. Chi va in resta partecipa ai piatti per quanto ha messo (piatti laterali).

## Fine partita (scelta del progetto)

Chi resta senza fiches esce. La partita finisce quando esce il giocatore umano, quando resta un solo giocatore o dopo il numero di mani scelto (vince chi ha più fiches).

## Non implementato

Il buio e i controbui, la «parola» (annullamento concordato del giro), la variante dei semi di Fantini e Santelia.
