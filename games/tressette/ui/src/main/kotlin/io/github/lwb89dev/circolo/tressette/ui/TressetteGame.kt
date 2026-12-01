package io.github.lwb89dev.circolo.tressette.ui

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.table.HUMAN_SEAT
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.TableGame
import io.github.lwb89dev.circolo.table.TableOutcome
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableViewModel
import io.github.lwb89dev.circolo.tressette.DeclarationKind
import io.github.lwb89dev.circolo.tressette.Signal
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.TressetteEvent
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.TressetteRules
import io.github.lwb89dev.circolo.tressette.TressetteState
import io.github.lwb89dev.circolo.tressette.TressetteValues
import io.github.lwb89dev.circolo.tressette.ai.TressetteAgents
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

const val TRESSETTE_GAME_ID = "tressette"

/** Summary of a game, for one's own team's statistics. */
@Serializable
data class TressetteSummary(
    val hands: Int = 0,
    val napoletane: Int = 0,
    val declarationPoints: Int = 0,
    val lastTricks: Int = 0,
)

/** The hand sorted as a player holds it: by suit, strongest card first. */
fun sortedHand(hand: List<Card>): List<Card> =
    hand.sortedWith(compareBy({ it.suit!!.ordinal }, { -TressetteValues.strength(it) }))

object TressetteGame : TableGame<TressetteState, TressetteAction, TressetteEvent, TressetteObservation> {
    override val gameId = TRESSETTE_GAME_ID
    override val rules = TressetteRules
    override val actionSerializer: KSerializer<TressetteAction> = TressetteAction.serializer()

    fun encode(config: TressetteConfig): JsonElement = Json.encodeToJsonElement(TressetteConfig.serializer(), config)

    fun decode(config: JsonElement): TressetteConfig = Json.decodeFromJsonElement(TressetteConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement {
        val decoded = decode(config)
        return encode(decoded.copy(firstDealer = (random.ushr(1) % decoded.players).toInt()))
    }

    override fun initialState(config: JsonElement): TressetteState = TressetteRules.newGame(decode(config))

    override fun agent(difficulty: Difficulty): Agent<TressetteObservation, TressetteAction> = TressetteAgents.of(difficulty)

    override fun pauses(events: List<TressetteEvent>): Boolean = events.any { it is TressetteEvent.HandScored }

    // The trick stays in view; declarations and drawn cards need to be read calmly.
    override fun holdFactor(events: List<TressetteEvent>): Float = when {
        events.any { it is TressetteEvent.Declared || it is TressetteEvent.Drawn } -> 2.4f
        events.any { it is TressetteEvent.TrickTaken } -> 1.6f
        else -> 0.8f
    }

    override fun hands(state: TressetteState): List<List<Card>> = state.hands.map(::sortedHand)

    override fun outcome(state: TressetteState, log: List<TressetteAction>): TableOutcome {
        val team = state.config.teamOf(HUMAN_SEAT)
        var replay = TressetteRules.newGame(state.config)
        var summary = TressetteSummary()
        for (action in log) {
            val accepted = TressetteRules.apply(replay, action) as? Outcome.Accepted ?: break
            replay = accepted.state
            accepted.events.forEach { event ->
                if (event is TressetteEvent.Declared) {
                    val mine = event.declarations.filter { state.config.teamOf(it.seat) == team }
                    summary = summary.copy(
                        napoletane = summary.napoletane + mine.count { it.kind == DeclarationKind.NAPOLETANA },
                        declarationPoints = summary.declarationPoints + mine.sumOf { it.points },
                    )
                }
                if (event is TressetteEvent.HandScored) {
                    summary = summary.copy(
                        hands = summary.hands + 1,
                        lastTricks = summary.lastTricks + if (event.result.lastTrickTeam == team) 1 else 0,
                    )
                }
            }
        }
        val result = if (state.winner == team) "win" else "loss"
        return TableOutcome(
            result, state.totals[team], state.totals[1 - team],
            Json.encodeToString(TressetteSummary.serializer(), summary),
        )
    }
}

class TressetteViewModel(
    store: GameStore,
    launch: TableSetup?,
    pace: () -> Long = { 800L },
    thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    seeds: () -> Long = { java.security.SecureRandom().nextLong() },
    shared: SharedTable<TressetteAction, TressetteEvent, TressetteObservation>? = null,
) : TableViewModel<TressetteState, TressetteAction, TressetteEvent, TressetteObservation>(
    TressetteGame, store, launch, pace, thinkingDispatcher, seeds, shared = shared,
) {
    private val mutableSelected = MutableStateFlow<CardId?>(null)
    private val mutableSignal = MutableStateFlow<Signal?>(null)

    val selected: StateFlow<CardId?> = mutableSelected.asStateFlow()

    /** The signal that will go with the lead, if chosen. */
    val signal: StateFlow<Signal?> = mutableSignal.asStateFlow()

    init {
        start()
    }

    /** One tap chooses, a second tap plays. A card that is not allowed is explained. */
    fun tap(card: Card) {
        val ui = table.value
        if (!ui.myTurn) return
        val view = ui.view ?: return
        if (card !in TressetteRules.playable(view.hand, view.current)) {
            explainViolation(io.github.lwb89dev.circolo.tressette.TressetteViolations.MUST_FOLLOW)
            return
        }
        dismissViolation()
        if (mutableSelected.value == card.id) {
            confirm()
        } else {
            mutableSelected.value = card.id
            mutableSignal.value = null
        }
    }

    fun toggleSignal(value: Signal) {
        mutableSignal.value = if (mutableSignal.value == value) null else value
    }

    fun cancel() {
        mutableSelected.value = null
        mutableSignal.value = null
    }

    fun confirm() {
        val id = mutableSelected.value ?: return
        if (!table.value.myTurn) return
        val chosen = mutableSignal.value
        cancel()
        play(TressetteAction.Play(me, id, chosen))
    }

    fun advise() {
        requestAdvice()
    }
}
