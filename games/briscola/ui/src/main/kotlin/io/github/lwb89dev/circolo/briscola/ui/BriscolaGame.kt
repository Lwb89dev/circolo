package io.github.lwb89dev.circolo.briscola.ui

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaEvent
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.briscola.BriscolaState
import io.github.lwb89dev.circolo.briscola.ai.BriscolaAgents
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.table.HUMAN_SEAT
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.TableGame
import io.github.lwb89dev.circolo.table.TableOutcome
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

const val BRISCOLA_GAME_ID = "briscola"

/** Summary of a game, for the statistics. */
@Serializable
data class BriscolaSummary(
    val handsWon: Int = 0,
    val handsLost: Int = 0,
    val handsDrawn: Int = 0,
    val bestHand: Int = 0,
)

object BriscolaGame : TableGame<BriscolaState, BriscolaAction, BriscolaEvent, BriscolaObservation> {
    override val gameId = BRISCOLA_GAME_ID
    override val rules = BriscolaRules
    override val actionSerializer: KSerializer<BriscolaAction> = BriscolaAction.serializer()

    fun encode(config: BriscolaConfig): JsonElement = Json.encodeToJsonElement(BriscolaConfig.serializer(), config)

    fun decode(config: JsonElement): BriscolaConfig = Json.decodeFromJsonElement(BriscolaConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement {
        val decoded = decode(config)
        return encode(decoded.copy(firstDealer = (random.ushr(1) % decoded.players).toInt()))
    }

    override fun initialState(config: JsonElement): BriscolaState = BriscolaRules.newGame(decode(config))

    override fun agent(difficulty: Difficulty): Agent<BriscolaObservation, BriscolaAction> = BriscolaAgents.of(difficulty)

    override fun pauses(events: List<BriscolaEvent>): Boolean = events.any { it is BriscolaEvent.HandScored }

    // The complete trick stays in view longer, to see who wins it.
    override fun holdFactor(events: List<BriscolaEvent>): Float =
        if (events.any { it is BriscolaEvent.TrickTaken }) 1.8f else 0.8f

    override fun hands(state: BriscolaState): List<List<Card>> = state.hands

    override fun outcome(state: BriscolaState, log: List<BriscolaAction>): TableOutcome {
        val team = state.config.teamOf(HUMAN_SEAT)
        var replay = BriscolaRules.newGame(state.config)
        var mine = 0
        var theirs = 0
        var summary = BriscolaSummary()
        for (action in log) {
            val accepted = BriscolaRules.apply(replay, action) as? Outcome.Accepted ?: break
            replay = accepted.state
            accepted.events.filterIsInstance<BriscolaEvent.HandScored>().forEach { event ->
                val points = event.result.points[team]
                mine += points
                theirs += event.result.points[1 - team]
                summary = summary.copy(
                    handsWon = summary.handsWon + if (event.result.winner == team) 1 else 0,
                    handsLost = summary.handsLost + if (event.result.winner == 1 - team) 1 else 0,
                    handsDrawn = summary.handsDrawn + if (event.result.winner == null) 1 else 0,
                    bestHand = maxOf(summary.bestHand, points),
                )
            }
        }
        val result = when (state.winner) {
            null -> "draw"
            team -> "win"
            else -> "loss"
        }
        return TableOutcome(result, mine, theirs, Json.encodeToString(BriscolaSummary.serializer(), summary))
    }
}

class BriscolaViewModel(
    store: GameStore,
    launch: TableSetup?,
    pace: () -> Long = { 800L },
    thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    seeds: () -> Long = { java.security.SecureRandom().nextLong() },
    shared: SharedTable<BriscolaAction, BriscolaEvent, BriscolaObservation>? = null,
) : TableViewModel<BriscolaState, BriscolaAction, BriscolaEvent, BriscolaObservation>(
    BriscolaGame, store, launch, pace, thinkingDispatcher, seeds, shared = shared,
) {
    private val mutableSelected = MutableStateFlow<io.github.lwb89dev.circolo.cards.CardId?>(null)

    /** The chosen card, waiting for confirmation. */
    val selected: StateFlow<io.github.lwb89dev.circolo.cards.CardId?> = mutableSelected.asStateFlow()

    init {
        start()
    }

    /** One tap chooses the card, a second tap plays it. */
    fun tap(card: Card) {
        if (!table.value.myTurn) return
        if (mutableSelected.value == card.id) confirm() else mutableSelected.value = card.id
    }

    /** Swiped up onto the table: played at once. */
    fun throwCard(card: Card): Boolean {
        if (!table.value.myTurn) return false
        mutableSelected.value = card.id
        confirm()
        return true
    }

    fun cancel() {
        mutableSelected.value = null
    }

    fun confirm() {
        val id = mutableSelected.value ?: return
        if (!table.value.myTurn) return
        mutableSelected.value = null
        play(BriscolaAction.Play(me, id))
    }

    fun advise() {
        requestAdvice()
    }
}
