package io.github.lwb89dev.circolo.burraco.ui

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.burraco.Burraco
import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.BurracoPhase
import io.github.lwb89dev.circolo.burraco.BurracoRules
import io.github.lwb89dev.circolo.burraco.BurracoState
import io.github.lwb89dev.circolo.burraco.ai.BurracoAgents
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.persistence.GameStore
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

const val BURRACO_GAME_ID = "burraco"

/** The human player's pair. */
const val OUR_SIDE = 0

/** Summary of a game, for the statistics. */
@Serializable
data class BurracoSummary(
    val hands: Int = 0,
    val closed: Int = 0,
    val clean: Int = 0,
    val semi: Int = 0,
    val dirty: Int = 0,
)

object BurracoGame : TableGame<BurracoState, BurracoAction, BurracoEvent, BurracoObservation> {
    override val gameId = BURRACO_GAME_ID
    override val instant = true
    override val rules = BurracoRules
    override val actionSerializer: KSerializer<BurracoAction> = BurracoAction.serializer()

    fun encode(config: BurracoConfig): JsonElement = Json.encodeToJsonElement(BurracoConfig.serializer(), config)

    fun decode(config: JsonElement): BurracoConfig = Json.decodeFromJsonElement(BurracoConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement {
        val decoded = decode(config)
        return encode(decoded.copy(firstDealer = (random.ushr(1) % decoded.players).toInt()))
    }

    override fun initialState(config: JsonElement): BurracoState = BurracoRules.newGame(decode(config))

    override fun agent(difficulty: Difficulty): Agent<BurracoObservation, BurracoAction> = BurracoAgents.of(difficulty)

    override fun pauses(events: List<BurracoEvent>): Boolean = events.any { it is BurracoEvent.HandEnded }

    // Laid melds and the pozzetto need a look; drawing is quick.
    override fun holdFactor(events: List<BurracoEvent>): Float = when {
        events.any { it is BurracoEvent.HandEnded } -> 2.2f
        events.any { it is BurracoEvent.TookPozzetto } -> 1.8f
        events.any { it is BurracoEvent.Laid || it is BurracoEvent.Attached } -> 1.1f
        events.any { it is BurracoEvent.TookDiscard || it is BurracoEvent.Discarded } -> 0.9f
        else -> 0.5f
    }

    override fun hands(state: BurracoState): List<List<Card>> = state.hands.map { sortHand(it, SortMode.BY_SUIT) }

    override fun outcome(state: BurracoState, log: List<BurracoAction>): TableOutcome {
        var replay = BurracoRules.newGame(state.config)
        var summary = BurracoSummary()
        for (action in log) {
            val accepted = BurracoRules.apply(replay, action) as? Outcome.Accepted ?: break
            replay = accepted.state
            accepted.events.filterIsInstance<BurracoEvent.HandEnded>().forEach { event ->
                // Melds stay on the table until the next deal.
                val burracos = replay.melds.filter { it.side == OUR_SIDE }.mapNotNull { it.burraco }
                val closer = event.result.closer
                summary = summary.copy(
                    hands = summary.hands + 1,
                    closed = summary.closed + if (closer != null && state.config.side(closer) == OUR_SIDE) 1 else 0,
                    clean = summary.clean + burracos.count { it == Burraco.CLEAN },
                    semi = summary.semi + burracos.count { it == Burraco.SEMI },
                    dirty = summary.dirty + burracos.count { it == Burraco.DIRTY },
                )
            }
        }
        return TableOutcome(
            if (state.winner == OUR_SIDE) "win" else "loss",
            state.scores[OUR_SIDE],
            state.scores[1 - OUR_SIDE],
            Json.encodeToString(BurracoSummary.serializer(), summary),
        )
    }
}

class BurracoViewModel(
    store: GameStore,
    launch: TableSetup?,
    pace: () -> Long = { 800L },
    thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    seeds: () -> Long = { java.security.SecureRandom().nextLong() },
    shared: SharedTable<BurracoAction, BurracoEvent, BurracoObservation>? = null,
) : TableViewModel<BurracoState, BurracoAction, BurracoEvent, BurracoObservation>(
    BurracoGame, store, launch, pace, thinkingDispatcher, seeds, shared = shared,
) {
    private val mutableSelected = MutableStateFlow<List<CardId>>(emptyList())
    private val mutableSort = MutableStateFlow(SortMode.BY_SUIT)
    private val mutableOrder = MutableStateFlow<List<CardId>>(emptyList())

    /** The chosen cards. */
    val selected: StateFlow<List<CardId>> = mutableSelected.asStateFlow()
    val sortMode: StateFlow<SortMode> = mutableSort.asStateFlow()

    /** The order chosen by hand; empty if the hand follows [sortMode]. */
    val order: StateFlow<List<CardId>> = mutableOrder.asStateFlow()

    init {
        start()
    }

    private fun hand(): List<Card> = table.value.view?.hand.orEmpty()

    fun toggle(card: Card) {
        dismissViolation()
        mutableSelected.update { if (card.id in it) it - card.id else it + card.id }
    }

    fun sort(mode: SortMode) {
        mutableSort.value = mode
        mutableOrder.value = emptyList()
    }

    private fun shownHand(): List<CardId> = ordered(hand(), mutableSort.value, mutableOrder.value).map { it.id }

    /** Moves card [id] to position [index] (drag and drop). */
    fun moveTo(id: CardId, index: Int) {
        val current = shownHand().toMutableList()
        if (!current.remove(id)) return
        current.add(index.coerceIn(0, current.size), id)
        mutableOrder.value = current
    }

    /** Moves the chosen card one place left or right. */
    fun move(offset: Int) {
        val id = mutableSelected.value.singleOrNull() ?: return
        val from = shownHand().indexOf(id)
        if (from >= 0) moveTo(id, from + offset)
    }

    /** The chosen cards that are still in hand. */
    private fun chosen(): List<CardId> {
        val ids = hand().mapTo(HashSet()) { it.id }
        return mutableSelected.value.filter { it in ids }
    }

    /** Plays the move; if it is not allowed, explains it and leaves the cards chosen. */
    private fun submit(action: BurracoAction) {
        val ui = table.value
        val view = ui.view ?: return
        if (!ui.myTurn) return
        val check = BurracoRules.apply(view.asState(), action)
        if (check is Outcome.Rejected) {
            explainViolation(check.violation.code)
            return
        }
        mutableSelected.value = emptyList()
        play(action)
    }

    fun drawStock() = submit(BurracoAction.DrawStock(me))

    fun takeDiscard() = submit(BurracoAction.TakeDiscard(me))

    /** Opens a new meld with the chosen cards. */
    fun lay() = submit(BurracoAction.Lay(me, chosen()))

    /** Adds the chosen cards to meld [meld]. */
    fun attach(meld: Int) {
        val cards = chosen()
        if (cards.isEmpty() || table.value.view?.phase != BurracoPhase.PLAY) return
        submit(BurracoAction.Attach(me, meld, cards))
    }

    /** A card dropped on meld [meld]: the other chosen cards go with it, if it is one of them. */
    fun attachDropped(meld: Int, card: CardId) {
        if (table.value.view?.phase != BurracoPhase.PLAY) return
        val cards = if (card in mutableSelected.value) listOf(card) + chosen().filter { it != card } else listOf(card)
        submit(BurracoAction.Attach(me, meld, cards))
    }

    fun discard() {
        val card = chosen().singleOrNull() ?: return
        submit(BurracoAction.Discard(me, card))
    }

    fun advise() = requestAdvice()
}
