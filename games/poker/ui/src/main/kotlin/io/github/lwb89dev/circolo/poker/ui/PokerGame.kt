package io.github.lwb89dev.circolo.poker.ui

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerRules
import io.github.lwb89dev.circolo.poker.PokerState
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.poker.ai.PokerAgents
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
import kotlinx.coroutines.flow.update
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

const val TEXAS_GAME_ID = "texas"
const val POKER_GAME_ID = "poker-italiano"

/** Summary of a game, for the statistics. */
@Serializable
data class PokerSummary(
    val hands: Int = 0,
    val won: Int = 0,
    val showdowns: Int = 0,
    val biggest: Int = 0,
)

/** What the two poker games share at the table. */
sealed class PokerTableGame(
    final override val rules: PokerRules,
    final override val gameId: String,
) : TableGame<PokerState, PokerAction, PokerEvent, PokerObservation> {

    final override val actionSerializer: KSerializer<PokerAction> = PokerAction.serializer()

    /** The table updates at once: chips and cards move on tap. */
    final override val instant = true

    fun encode(config: PokerConfig): JsonElement = Json.encodeToJsonElement(PokerConfig.serializer(), config)

    fun decode(config: JsonElement): PokerConfig = Json.decodeFromJsonElement(PokerConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement {
        val decoded = decode(config)
        return encode(
            decoded.copy(firstButton = (random.ushr(1) % decoded.players).toInt(), stopWhenOut = HUMAN_SEAT),
        )
    }

    // Among people the game goes on until one is left, whoever that is.
    override fun prepareSharedConfig(config: JsonElement, random: Long): JsonElement =
        encode(decode(prepareConfig(config, random)).copy(stopWhenOut = null))

    override fun initialState(config: JsonElement): PokerState = rules.newGame(decode(config))

    override fun agent(difficulty: Difficulty): Agent<PokerObservation, PokerAction> = PokerAgents.of(difficulty.level)

    override fun opponent(level: Int): Agent<PokerObservation, PokerAction> =
        PokerAgents.of(level.coerceIn(1, PokerAgents.LEVELS))

    override fun adviser(): Agent<PokerObservation, PokerAction> = PokerAgents.of(PokerAgents.LEVELS)

    // With cards shown we stop and look; if everyone folded we carry on.
    override fun pauses(events: List<PokerEvent>): Boolean =
        events.any { it is PokerEvent.HandEnded && it.result.shown.isNotEmpty() }

    override fun holdFactor(events: List<PokerEvent>): Float = when {
        events.any { it is PokerEvent.HandEnded } -> 2f
        events.any { it is PokerEvent.Board } -> 1.5f
        events.any { it is PokerEvent.Raised || it is PokerEvent.Drew } -> 1.1f
        else -> 0.8f
    }

    override fun hands(state: PokerState): List<List<Card>> = state.hands

    override fun outcome(state: PokerState, log: List<PokerAction>): TableOutcome {
        var replay = rules.newGame(state.config)
        var summary = PokerSummary()
        for (action in log) {
            val accepted = rules.apply(replay, action) as? Outcome.Accepted ?: break
            replay = accepted.state
            accepted.events.filterIsInstance<PokerEvent.HandEnded>().forEach { event ->
                val delta = event.result.delta[HUMAN_SEAT]
                summary = PokerSummary(
                    hands = summary.hands + 1,
                    won = summary.won + if (delta > 0) 1 else 0,
                    showdowns = summary.showdowns + if (HUMAN_SEAT in event.result.shown) 1 else 0,
                    biggest = maxOf(summary.biggest, delta),
                )
            }
        }
        val mine = state.stacks[HUMAN_SEAT]
        val others = state.stacks.filterIndexed { seat, _ -> seat != HUMAN_SEAT }.max()
        val result = if (state.winner == HUMAN_SEAT) "win" else if (mine > 0 && mine == others) "draw" else "loss"
        return TableOutcome(result, mine, others, Json.encodeToString(PokerSummary.serializer(), summary))
    }
}

object TexasGame : PokerTableGame(TexasRules, TEXAS_GAME_ID)

object ItalianGame : PokerTableGame(ItalianPokerRules, POKER_GAME_ID)

class PokerViewModel(
    val pokerGame: PokerTableGame,
    store: GameStore,
    launch: TableSetup?,
    pace: () -> Long = { 800L },
    thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    seeds: () -> Long = { java.security.SecureRandom().nextLong() },
    shared: SharedTable<PokerAction, PokerEvent, PokerObservation>? = null,
) : TableViewModel<PokerState, PokerAction, PokerEvent, PokerObservation>(
    pokerGame, store, launch, pace, thinkingDispatcher, seeds, shared = shared,
) {
    private val mutableDiscards = MutableStateFlow<Set<CardId>>(emptySet())
    private val mutableAmount = MutableStateFlow<Int?>(null)

    /** The cards chosen for the draw. */
    val discards: StateFlow<Set<CardId>> = mutableDiscards.asStateFlow()

    /** The bet chosen with the slider; `null` = the minimum. */
    val amount: StateFlow<Int?> = mutableAmount.asStateFlow()

    init {
        start()
    }

    fun setAmount(value: Int) {
        mutableAmount.value = value
    }

    private fun act(action: PokerAction) {
        if (!table.value.myTurn) return
        mutableAmount.value = null
        mutableDiscards.value = emptySet()
        play(action)
    }

    fun fold() = act(PokerAction.Fold(me))

    /** Checks or calls, as the case may be. */
    fun checkOrCall() {
        val view = table.value.view ?: return
        act(if (view.toCall == 0) PokerAction.Check(me) else PokerAction.Call(me))
    }

    fun raise(to: Int) = act(PokerAction.Raise(me, to))

    fun toggleDiscard(card: Card) {
        val view = table.value.view ?: return
        if (view.phase != PokerPhase.DRAWING || !table.value.myTurn) return
        mutableDiscards.update { chosen ->
            if (card.id in chosen) chosen - card.id else if (chosen.size < PokerRules.MAX_DRAW) chosen + card.id else chosen
        }
    }

    fun draw() {
        val view = table.value.view ?: return
        act(PokerAction.Draw(me, view.hand.map { it.id }.filter { it in mutableDiscards.value }))
    }

    fun advise() = requestAdvice()
}
