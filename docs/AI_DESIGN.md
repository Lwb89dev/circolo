# Intelligenza artificiale

Nessun modello linguistico, nessun servizio remoto: euristiche e simulazione, sul dispositivo.

## Vincolo di lealtà

`Agent<O, A>.decide(osservazione, budget, casuale)`: l'agente riceve **solo** l'osservazione del proprio posto. Le carte altrui e l'ordine del mazzo non esistono in quel tipo.

Le simulazioni costruiscono mondi **ipotetici** distribuendo a caso le carte non viste. Il test `cambiare le carte nascoste non cambia la decisione` rimescola le carte nascoste dello stato vero e verifica, per tutti i livelli, che a parità di seme la scelta sia identica.

L'IA non modifica la distribuzione, non pilota la pesca e non riceve carte migliori.

## Scopa: i cinque livelli

| # | Nome | Metodo |
|---|---|---|
| 1 | Principiante | se può prendere, di solito prende (a caso); non guarda cosa lascia |
| 2 | Occasionale | sceglie la presa più ricca, conserva denari e sette, teme a occhio i tavoli da scopa; non conta le carte |
| 3 | Esperto | conta le carte non viste, sa quali categorie sono già decise, tiene conto della primiera, stima il guadagno atteso dell'avversario sul tavolo lasciato |
| 4 | Maestro | Monte Carlo: 24 mondi compatibili, gli stessi per ogni mossa, giocati fino a fine smazzata; inferenza dal comportamento |
| 5 | Campione | 384 mondi, simulazioni più attente, finale esatto (alfa-beta) quando il mazzo è finito |

**Inferenza (4 e 5):** se in questa mano un avversario poteva fare scopa o prendere il settebello con un certo valore e non l'ha fatto, i mondi in cui possiede quel valore vengono quasi sempre scartati.

**Punteggio di partita (4 e 5):** l'utilità è la differenza di punti della smazzata, con un premio forte se quella smazzata chiude la partita.

**Finale in due:** a mazzo finito le carte non viste sono esattamente la mano avversaria, quindi il calcolo è esatto. In quattro si calcola esattamente ogni mondo ipotetico.

## Budget

Le simulazioni si contano (risultati riproducibili); il tempo massimo (3 s al tavolo) è una rete di sicurezza per i dispositivi lenti. La ricerca si annulla quando si lascia la partita.

## IS-MCTS

`core/ai` contiene un Information Set MCTS generico (Cowling, Powley, Whitehouse, 2012). Sulla Scopa è stato confrontato con il Monte Carlo: non ha superato il livello Campione ed è più lento, quindi **non è usato al tavolo**; resta nel benchmark come variante `ismcts` e per i giochi futuri.

## Limiti noti

- Nessun modello dello stile dell'avversario oltre all'inferenza descritta.
- In quattro, il compagno è coordinato solo attraverso il punteggio di squadra: non ci sono convenzioni di gioco.
- I pesi dell'euristica sono scelti a mano e validati solo dal benchmark.
- I tempi misurati sono di un PC; su telefoni economici vanno misurati.

Risultati: [AI_BENCHMARKS.md](AI_BENCHMARKS.md).
