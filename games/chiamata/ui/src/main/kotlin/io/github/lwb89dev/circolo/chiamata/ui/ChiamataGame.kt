package io.github.lwb89dev.circolo.chiamata.ui

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.chiamata.ChiamataAction
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ChiamataEvent
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ChiamataPhase
import io.github.lwb89dev.circolo.chiamata.ChiamataRules
import io.github.lwb89dev.circolo.chiamata.ChiamataState
import io.github.lwb89dev.circolo.chiamata.ai.ChiamataAgents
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

const val CHIAMATA_GAME_ID = "chiamata"

/** Summary of a game, for the statistics: hands won and lost by the player, and the best one. */
@Serializable
data class ChiamataSummary(
    val handsWon: Int = 0,
    val handsLost: Int = 0,
    val handsCalled: Int = 0,
    val bestHand: Int = 0,
)

object ChiamataGame : TableGame<ChiamataState, ChiamataAction, ChiamataEvent, ChiamataObservation> {
    override val gameId = CHIAMATA_GAME_ID
    override val rules = ChiamataRules
    override val actionSerializer: KSerializer<ChiamataAction> = ChiamataAction.serializer()

    fun encode(config: ChiamataConfig): JsonElement = Json.encodeToJsonElement(ChiamataConfig.serializer(), config)

    fun decode(config: JsonElement): ChiamataConfig = Json.decodeFromJsonElement(ChiamataConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement {
        val decoded = decode(config)
        return encode(decoded.copy(firstDealer = (random.ushr(1) % ChiamataConfig.PLAYERS).toInt()))
    }

    override fun initialState(config: JsonElement): ChiamataState = ChiamataRules.newGame(decode(config))

    override fun agent(difficulty: Difficulty): Agent<ChiamataObservation, ChiamataAction> = ChiamataAgents.of(difficulty)

    override fun pauses(events: List<ChiamataEvent>): Boolean = events.any { it is ChiamataEvent.HandScored }

    // The complete trick, the call and the partner's reveal stay in view longer.
    override fun holdFactor(events: List<ChiamataEvent>): Float = when {
        events.any { it is ChiamataEvent.TrickTaken } -> 1.8f
        events.any { it is ChiamataEvent.PartnerRevealed } -> 1.6f
        events.any { it is ChiamataEvent.Called || it is ChiamataEvent.AuctionWon } -> 1.3f
        else -> 0.8f
    }

    override fun hands(state: ChiamataState): List<List<Card>> = state.hands

    override fun outcome(state: ChiamataState, log: List<ChiamataAction>): TableOutcome {
        var replay = ChiamataRules.newGame(state.config)
        var summary = ChiamataSummary()
        for (action in log) {
            val accepted = ChiamataRules.apply(replay, action) as? Outcome.Accepted ?: break
            replay = accepted.state
            accepted.events.filterIsInstance<ChiamataEvent.HandScored>().forEach { event ->
                val delta = event.result.deltas[HUMAN_SEAT]
                summary = summary.copy(
                    handsWon = summary.handsWon + if (delta > 0) 1 else 0,
                    handsLost = summary.handsLost + if (delta < 0) 1 else 0,
                    handsCalled = summary.handsCalled + if (event.result.caller == HUMAN_SEAT) 1 else 0,
                    bestHand = maxOf(summary.bestHand, delta),
                )
            }
        }
        val mine = state.scores[HUMAN_SEAT]
        val best = state.scores.max()
        val others = state.scores.filterIndexed { seat, _ -> seat != HUMAN_SEAT }.max()
        val result = when {
            state.winner == HUMAN_SEAT -> "win"
            mine == best -> "draw"
            else -> "loss"
        }
        return TableOutcome(result, mine, others, Json.encodeToString(ChiamataSummary.serializer(), summary))
    }
}

class ChiamataViewModel(
    store: GameStore,
    launch: TableSetup?,
    pace: () -> Long = { 800L },
    thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    seeds: () -> Long = { java.security.SecureRandom().nextLong() },
    shared: SharedTable<ChiamataAction, ChiamataEvent, ChiamataObservation>? = null,
) : TableViewModel<ChiamataState, ChiamataAction, ChiamataEvent, ChiamataObservation>(
    ChiamataGame, store, launch, pace, thinkingDispatcher, seeds, shared = shared,
) {
    private val mutableSelected = MutableStateFlow<CardId?>(null)

    /** The chosen card, waiting for confirmation. */
    val selected: StateFlow<CardId?> = mutableSelected.asStateFlow()

    private val mutableBid = MutableStateFlow(ChiamataConfig.MIN_BID)

    /** The bid being set; it is held within the legal range when it is read. */
    val bid: StateFlow<Int> = mutableBid.asStateFlow()

    init {
        start()
    }

    private fun playing(): Boolean = table.value.view?.phase == ChiamataPhase.PLAYING

    /** One tap chooses the card, a second tap plays it. */
    fun tap(card: Card) {
        if (!table.value.myTurn || !playing()) return
        if (mutableSelected.value == card.id) confirm() else mutableSelected.value = card.id
    }

    /** Swiped up onto the table: played at once. */
    fun throwCard(card: Card): Boolean {
        if (!table.value.myTurn || !playing()) return false
        mutableSelected.value = card.id
        confirm()
        return true
    }

    fun cancel() {
        mutableSelected.value = null
    }

    fun confirm() {
        val id = mutableSelected.value ?: return
        if (!table.value.myTurn || !playing()) return
        mutableSelected.value = null
        play(ChiamataAction.Play(me, id))
    }

    fun setBid(points: Int) {
        mutableBid.value = points.coerceIn(ChiamataConfig.MIN_BID, ChiamataConfig.MAX_BID)
    }

    fun placeBid() {
        val view = table.value.view ?: return
        if (view.phase != ChiamataPhase.BIDDING) return
        play(ChiamataAction.Bid(me, mutableBid.value.coerceIn(view.lowestBid, ChiamataConfig.MAX_BID)))
    }

    fun pass() {
        play(ChiamataAction.Pass(me))
    }

    fun call(card: CardId) {
        play(ChiamataAction.Call(me, card))
    }

    fun advise() {
        requestAdvice()
    }
}
