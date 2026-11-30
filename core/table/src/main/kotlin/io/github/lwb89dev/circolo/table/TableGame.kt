package io.github.lwb89dev.circolo.table

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.GameRules
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Il giocatore umano siede sempre al posto 0, in basso. */
const val HUMAN_SEAT = 0

/**
 * Ciò che un gioco deve dire per essere giocato al tavolo comune: regole,
 * salvataggio, avversari ed esito. La presentazione resta nella UI del gioco.
 */
interface TableGame<S : Any, A : Any, E : Any, O : Any> {
    val gameId: String
    val rules: GameRules<S, A, E, O>
    val actionSerializer: KSerializer<A>

    /** Completa la configurazione di una partita nuova (per esempio sorteggiando il mazziere). */
    fun prepareConfig(config: JsonElement, random: Long): JsonElement = config

    /** Dalla configurazione salvata allo stato iniziale. */
    fun initialState(config: JsonElement): S

    fun agent(difficulty: Difficulty): Agent<O, A>

    /** L'avversario del livello scelto. Il poker ne ha sette, oltre i cinque comuni. */
    fun opponent(level: Int): Agent<O, A> = agent(Difficulty.ofLevel(level))

    /** Chi dà i consigli: di norma il livello più forte. */
    fun adviser(): Agent<O, A> = agent(Difficulty.CHAMPION)

    /** Dopo questi eventi si aspetta che il giocatore prosegua (fine di una mano). */
    fun pauses(events: List<E>): Boolean

    /** Per quanto tenere in vista una mossa, rispetto al ritmo normale. */
    fun holdFactor(events: List<E>): Float = 1f

    /**
     * `true` se il tavolo passa subito allo stato nuovo e poi si ferma a farlo
     * vedere (le carte si muovono appena si tocca). `false` se la mossa va
     * mostrata prima del suo effetto, come una presa che sta per essere raccolta.
     */
    val instant: Boolean get() = false

    /** Le mani di tutti i posti: si mostrano solo nella partita a carte scoperte. */
    fun hands(state: S): List<List<Card>>

    /** Esito per le statistiche, a partita conclusa, visto dal posto [HUMAN_SEAT]. */
    fun outcome(state: S, log: List<A>): TableOutcome
}

data class TableOutcome(
    /** `win`, `loss` o `draw`. */
    val result: String,
    val score: Int,
    val opponentScore: Int,
    /** Dati specifici del gioco, in JSON. */
    val details: String = "{}",
)

/** Come è stata impostata una partita. */
@Serializable
data class TableSetup(
    val difficulty: Int,
    val deckId: String,
    val players: Int,
    /** Configurazione del gioco. */
    val config: JsonElement,
    /** Partita guidata a carte scoperte: non entra nelle statistiche. */
    val openCards: Boolean = false,
)

/** Quello che finisce nel database accanto al registro delle mosse. */
@Serializable
data class SavedTable(val config: JsonElement, val players: Int, val openCards: Boolean = false)
