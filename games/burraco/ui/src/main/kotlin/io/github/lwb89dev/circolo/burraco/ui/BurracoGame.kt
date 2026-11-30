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
import io.github.lwb89dev.circolo.table.HUMAN_SEAT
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

/** La coppia del giocatore umano. */
const val OUR_SIDE = 0

/** Riepilogo di una partita, per le statistiche. */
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

    // I giochi calati e il pozzetto vanno guardati; la pescata è rapida.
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
                // I giochi restano sul tavolo fino alla smazzata successiva.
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
) : TableViewModel<BurracoState, BurracoAction, BurracoEvent, BurracoObservation>(
    BurracoGame, store, launch, pace, thinkingDispatcher, seeds,
) {
    private val mutableSelected = MutableStateFlow<List<CardId>>(emptyList())
    private val mutableSort = MutableStateFlow(SortMode.BY_SUIT)
    private val mutableOrder = MutableStateFlow<List<CardId>>(emptyList())

    /** Le carte scelte. */
    val selected: StateFlow<List<CardId>> = mutableSelected.asStateFlow()
    val sortMode: StateFlow<SortMode> = mutableSort.asStateFlow()

    /** L'ordine scelto a mano; vuoto se la mano segue [sortMode]. */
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

    /** Porta la carta [id] al posto [index] (trascinamento). */
    fun moveTo(id: CardId, index: Int) {
        val current = shownHand().toMutableList()
        if (!current.remove(id)) return
        current.add(index.coerceIn(0, current.size), id)
        mutableOrder.value = current
    }

    /** Sposta la carta scelta di un posto a sinistra o a destra. */
    fun move(offset: Int) {
        val id = mutableSelected.value.singleOrNull() ?: return
        val from = shownHand().indexOf(id)
        if (from >= 0) moveTo(id, from + offset)
    }

    /** Le carte scelte che sono ancora in mano. */
    private fun chosen(): List<CardId> {
        val ids = hand().mapTo(HashSet()) { it.id }
        return mutableSelected.value.filter { it in ids }
    }

    /** Gioca la mossa; se non è ammessa la spiega e lascia le carte scelte. */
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

    fun drawStock() = submit(BurracoAction.DrawStock(HUMAN_SEAT))

    fun takeDiscard() = submit(BurracoAction.TakeDiscard(HUMAN_SEAT))

    /** Apre un gioco nuovo con le carte scelte. */
    fun lay() = submit(BurracoAction.Lay(HUMAN_SEAT, chosen()))

    /** Lega le carte scelte al gioco [meld]. */
    fun attach(meld: Int) {
        val cards = chosen()
        if (cards.isEmpty() || table.value.view?.phase != BurracoPhase.PLAY) return
        submit(BurracoAction.Attach(HUMAN_SEAT, meld, cards))
    }

    fun discard() {
        val card = chosen().singleOrNull() ?: return
        submit(BurracoAction.Discard(HUMAN_SEAT, card))
    }

    fun advise() = requestAdvice()
}
