package io.github.lwb89dev.circolo.setteemezzo.ui

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.SetteEvent
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.SetteRules
import io.github.lwb89dev.circolo.setteemezzo.SetteState
import io.github.lwb89dev.circolo.setteemezzo.SetteValues
import io.github.lwb89dev.circolo.setteemezzo.ai.SetteAgents
import io.github.lwb89dev.circolo.table.HUMAN_SEAT
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.TableGame
import io.github.lwb89dev.circolo.table.TableOutcome
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

const val SETTE_GAME_ID = "setteemezzo"

/** The saved configuration: the rules plus the choice to start as banker. */
@Serializable
data class SetteTableConfig(val config: SetteConfig = SetteConfig(), val startAsBanker: Boolean = false)

/** Summary of a game, for the statistics. */
@Serializable
data class SetteSummary(
    val hands: Int = 0,
    val handsAsBanker: Int = 0,
    val reali: Int = 0,
    val busts: Int = 0,
)

/** "5½", "7", "½": totals are counted in half points. */
fun formatHalves(halves: Int): String {
    val whole = halves / 2
    val half = if (halves % 2 == 1) "½" else ""
    return if (whole == 0 && half.isNotEmpty()) half else "$whole$half"
}

/** Probability, as a percentage, of going bust by drawing one card among the unseen ones. */
fun bustChance(view: SetteObservation): Int {
    val unseen = view.unseen()
    if (unseen.isEmpty()) return 0
    val busting = unseen.count { SetteValues.busted(view.own + it, view.config.matta) }
    return Math.round(100f * busting / unseen.size)
}

object SetteGame : TableGame<SetteState, SetteAction, SetteEvent, SetteObservation> {
    override val gameId = SETTE_GAME_ID
    override val rules = SetteRules
    override val actionSerializer: KSerializer<SetteAction> = SetteAction.serializer()

    fun encode(config: SetteTableConfig): JsonElement = Json.encodeToJsonElement(SetteTableConfig.serializer(), config)

    fun decode(config: JsonElement): SetteTableConfig = Json.decodeFromJsonElement(SetteTableConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement {
        val decoded = decode(config)
        val players = decoded.config.players
        val banker = if (decoded.startAsBanker) HUMAN_SEAT else (random.ushr(1) % players).toInt()
        return encode(decoded.copy(config = decoded.config.copy(firstBanker = banker)))
    }

    override fun initialState(config: JsonElement): SetteState = SetteRules.newGame(decode(config).config)

    override fun agent(difficulty: Difficulty): Agent<SetteObservation, SetteAction> = SetteAgents.of(difficulty)

    override fun pauses(events: List<SetteEvent>): Boolean = events.any { it is SetteEvent.HandScored }

    override fun holdFactor(events: List<SetteEvent>): Float = when {
        events.any { it is SetteEvent.Busted || it is SetteEvent.SevenAndHalf || it is SetteEvent.HandScored } -> 2f
        events.any { it is SetteEvent.Drew } -> 1f
        else -> 0.7f
    }

    override fun hands(state: SetteState): List<List<Card>> = state.seats.map { it.cards }

    override fun outcome(state: SetteState, log: List<SetteAction>): TableOutcome {
        var replay = SetteRules.newGame(state.config)
        var summary = SetteSummary()
        for (action in log) {
            val accepted = SetteRules.apply(replay, action) as? Outcome.Accepted ?: break
            replay = accepted.state
            accepted.events.forEach { event ->
                when {
                    event is SetteEvent.HandScored -> summary = summary.copy(
                        hands = summary.hands + 1,
                        handsAsBanker = summary.handsAsBanker + if (event.result.banker == HUMAN_SEAT) 1 else 0,
                        reali = summary.reali + event.result.punters.count { it.seat == HUMAN_SEAT && it.reale },
                    )
                    event is SetteEvent.Busted && event.seat == HUMAN_SEAT -> summary = summary.copy(busts = summary.busts + 1)
                }
            }
        }
        val mine = state.scores[HUMAN_SEAT]
        val best = state.scores.filterIndexed { seat, _ -> seat != HUMAN_SEAT }.max()
        val result = when {
            mine > best -> "win"
            mine == best -> "draw"
            else -> "loss"
        }
        return TableOutcome(result, mine, best, Json.encodeToString(SetteSummary.serializer(), summary))
    }
}

class SetteViewModel(
    store: GameStore,
    launch: TableSetup?,
    pace: () -> Long = { 800L },
    thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    seeds: () -> Long = { java.security.SecureRandom().nextLong() },
    shared: SharedTable<SetteAction, SetteEvent, SetteObservation>? = null,
) : TableViewModel<SetteState, SetteAction, SetteEvent, SetteObservation>(
    SetteGame, store, launch, pace, thinkingDispatcher, seeds, shared = shared,
) {
    init {
        start()
    }

    fun hit() = play(SetteAction.Hit(me))

    fun stand() = play(SetteAction.Stand(me))

    fun advise() = requestAdvice()
}
