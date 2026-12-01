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

## Briscola: i cinque livelli

| # | Nome | Metodo |
|---|---|---|
| 1 | Principiante | prende solo le prese da 10 punti in su con carte non di briscola, per il resto sceglie a caso evitando i carichi |
| 2 | Occasionale | guarda solo la presa in tavola: prende se vale la pena, altrimenti cede la carta che costa meno |
| 3 | Esperto | conta le carte non viste, stima il rischio che la presa venga superata, dà punti al compagno, pesa il valore di tenere le briscole (di più in quattro) |
| 4 | Maestro | Monte Carlo: 60 mondi compatibili giocati con la politica dell'Esperto |
| 5 | Campione | 800 mondi, finale esatto (alfa-beta) a mazzo finito |

**Inferenza (4 e 5):** chi ha lasciato agli avversari una presa da almeno 10 punti probabilmente non ha due briscole; i mondi che gliele danno sono quasi sempre scartati. La briscola scoperta, quando è stata pescata davanti a tutti, viene assegnata a chi l'ha presa.

La ricerca Monte Carlo (`core/ai/MonteCarlo`) è generica: ogni gioco le fornisce un `WorldModel` e un costruttore di mondi. Prima scelta provata e scartata: simulazioni con la politica dell'Occasionale, che rendevano il Maestro **più debole** dell'Esperto (45,6%).

## Tressette: i cinque livelli

| # | Nome | Metodo |
|---|---|---|
| 1 | Principiante | una carta giocabile a caso |
| 2 | Occasionale | guarda la presa: vince col minimo se ci sono punti, altrimenti cede la carta più povera; esce dal seme lungo |
| 3 | Esperto | conta le carte: dà punti al compagno sicuro, incassa gli assi al riparo, non spreca tre e due, segue «busso», in due esce dove l'avversario è vuoto; dà segni |
| 4 | Maestro | Monte Carlo: 30 mondi compatibili |
| 5 | Campione | 200 mondi, finale esatto con poche carte in mano |

**Cosa vincola i mondi ipotizzati:** semi mancanti (non risposta o «volo»), carte mostrate da accuse e pescate, la carta rivelata da «busso», e il fatto che in quattro chi non ha accusato non aveva combinazioni da accusare.

## Sette e mezzo: i cinque livelli

| # | Nome | Metodo |
|---|---|---|
| 1 | Principiante | si ferma a una soglia scelta a caso fra 3 e 6 |
| 2 | Occasionale | pesca sotto il cinque |
| 3 | Esperto | da giocatore calcola il valore atteso di una pescata sulle carte non viste; da banco pesca sotto il cinque |
| 4 | Maestro | valore atteso con più pescate in avanti, anche da banco, leggendo chi si è fermato |
| 5 | Campione | come il Maestro, e immagina il banco che regola la soglia sulle sue carte scoperte |

Non servono mondi simulati: le probabilità si calcolano esattamente sulla composizione delle carte non viste.

## Scala Quaranta: tre livelli

| # | Nome | Metodo |
|---|---|---|
| 1 | Principiante | pesca solo dal mazzo, cala a volte, scarta quasi a caso |
| 2 | Occasionale | prende dal pozzo se ci fa una combinazione, cala e attacca tutto, tiene le coppie |
| 3 | Esperto | misura quanto la mano migliora con la carta del pozzo, riprende i jolly, trattiene jolly e combinazioni in costruzione, non scarta carte vicine a quelle prese dal prossimo |

Prima di aprire tutti i livelli tengono le carte alte, che servono a raggiungere 40. La mano è valutata sull'osservazione: mani altrui e mazzo non esistono per l'agente.

## Burraco: quattro livelli

| # | Nome | Metodo |
|---|---|---|
| 1 | Principiante | raccoglie solo ogni tanto, cala a caso, metà delle volte scarta senza pensare |
| 2 | Occasionale | raccoglie se la carta in cima serve, cala il gioco più lungo, tiene le carte vicine |
| 3 | Esperto | valuta ogni calata (punti, burraco, costo della matta, pozzetto) e non scarta carte che si legano al gioco avversario |
| 4 | Maestro | stessi criteri con pesi trovati nel benchmark: guarda di più il monte, spende le matte diversamente |

I pesi di Esperto e Maestro dipendono dal numero di giocatori (`Weights.of`). Non c'è ricerca né simulazione: decisioni sotto il millisecondo.

## Poker: sette livelli

Gli stessi sette nomi valgono per il Texas Hold'em e per il poker all'italiana (i due in più sono Gran Maestro ed Estremo). L'agente riceve solo l'osservazione: carte proprie, carte comuni, fiches, puntate e cambi visti da tutti.

| # | Nome | Texas Hold'em | Poker all'italiana |
|---|---|---|---|
| 1 | Principiante | quasi a caso | quasi a caso |
| 2 | Occasionale | guarda solo le proprie carte | guarda solo il proprio punto |
| 3 | Esperto | forza iniziale, posizione, quote del piatto | cambio e puntate secondo il percentile della mano |
| 4 | Maestro | probabilità di vittoria simulate contro mani a caso | simula le mani avversarie |
| 5 | Campione | pesa le 1.326 mani possibili di ciascuno secondo come ha puntato; bluffa e semi-bluffa | tiene conto di quante carte ha cambiato e delle puntate |
| 6 | Gran Maestro | come il 5, e studia le abitudini dell'avversario (quanto entra, rilancia, lascia) | ricostruisce anche cosa è compatibile con l'apertura e il primo giro |
| 7 | Estremo | strategia addestrata (sotto) | strategia addestrata (sotto) |

Nel poker all'italiana il livello 6 **non** usa le abitudini studiate: nel benchmark lo facevano giocare peggio.

### Il livello 7

Una strategia calcolata prima, con **Monte Carlo CFR a campionamento esterno** e sconto lineare, che gioca il gioco contro se stesso e riduce passo dopo passo i rimpianti. La tecnica è nota dalla letteratura (Zinkevich e altri 2007; Lanctot e altri 2009; Brown e Sandholm 2019); l'implementazione è del progetto (`tools/poker-trainer`).

Il gioco vero è troppo grande, quindi si addestra su una **versione ridotta**, usata identica in addestramento e in partita (`poker/ai/blueprint`):

- solo **uno contro uno**, con due profondità: 100 e 25 grandi bui (o inviti);
- puntate: mezzo piatto, piatto, tutto (all'italiana il tutto solo se sta nel piatto); per giro al massimo due rilanci nel Texas (tre prima del flop) e quattro all'italiana, più l'eventuale tutto;
- mani raggruppate: 169 tipi iniziali; al flop e al turn per probabilità di vittoria e potenziale (45 gruppi), al river 40; all'italiana 53 gruppi prima del cambio e 54 dopo;
- nel poker all'italiana il cambio decide solo **quante** carte; quali, lo stabilisce una regola fissa.

| Strategia | Insiemi d'informazione | Iterazioni |
|---|---:|---:|
| Texas, 100 bb | 998.740 | 596.085.224 |
| Texas, 25 bb | 248.104 | 211.728.552 |
| Italiano, 100 inviti | 1.693.728 | 1.520.640.300 |
| Italiano, 25 inviti | 513.766 | 663.524.370 |

Addestramento su un Ryzen 9 8940HX (28 thread per il Texas, 30 per l'italiano), circa 3 ore in tutto. Le strategie stanno nell'APK (`poker/*.bin`, circa 4 MB). Si rigenerano con:

```bash
./gradlew :tools:poker-trainer:run --args="--game=texas --stack=100 --minutes=90 --out=$PWD/games/poker/ai/src/main/resources/poker/texas-100.bin"
```

I thread aggiornano le tabelle senza lucchetti: due addestramenti **non danno file identici**.

**Cosa non è.** Non è una strategia ottima del poker vero: è approssimata sul gioco ridotto, e nessuno ha misurato quanto un avversario che la studia potrebbe sfruttarla. Le puntate dell'avversario di taglia diversa vengono ricondotte alla più vicina; se la mano esce comunque dal gioco ridotto (per esempio con un rilancio oltre il tetto), il 7 ripiega sul gioco del 6, con più simulazioni.

**Con tre o più giocatori** la strategia non si usa: il 7 gioca come il 6, con più simulazioni. Nel Texas torna in uso quando restano in due; nel poker all'italiana solo nelle partite nate a due, perché il mazzo cambia col numero dei giocatori.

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
