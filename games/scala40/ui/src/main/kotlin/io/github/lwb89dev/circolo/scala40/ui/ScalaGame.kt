package io.github.lwb89dev.circolo.scala40.ui

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.scala40.Meld
import io.github.lwb89dev.circolo.scala40.MeldFinder
import io.github.lwb89dev.circolo.scala40.Melds
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaEvent
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaPhase
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scala40.ScalaState
import io.github.lwb89dev.circolo.scala40.ScalaViolations
import io.github.lwb89dev.circolo.scala40.ai.ScalaAgents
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

const val SCALA_GAME_ID = "scala40"

/** Riepilogo di una partita, per le statistiche. */
@Serializable
data class ScalaSummary(
    val hands: Int = 0,
    val closed: Int = 0,
    val penalty: Int = 0,
)

object ScalaGame : TableGame<ScalaState, ScalaAction, ScalaEvent, ScalaObservation> {
    override val gameId = SCALA_GAME_ID
    override val instant = true
    override val rules = ScalaRules
    override val actionSerializer: KSerializer<ScalaAction> = ScalaAction.serializer()

    fun encode(config: ScalaConfig): JsonElement = Json.encodeToJsonElement(ScalaConfig.serializer(), config)

    fun decode(config: JsonElement): ScalaConfig = Json.decodeFromJsonElement(ScalaConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement {
        val decoded = decode(config)
        return encode(
            decoded.copy(firstDealer = (random.ushr(1) % decoded.players).toInt(), stopWhenOut = HUMAN_SEAT),
        )
    }

    override fun initialState(config: JsonElement): ScalaState = ScalaRules.newGame(decode(config))

    override fun agent(difficulty: Difficulty): Agent<ScalaObservation, ScalaAction> = ScalaAgents.of(difficulty)

    override fun pauses(events: List<ScalaEvent>): Boolean = events.any { it is ScalaEvent.HandEnded }

    // Le combinazioni calate vanno guardate; la pescata è rapida.
    override fun holdFactor(events: List<ScalaEvent>): Float = when {
        events.any { it is ScalaEvent.HandEnded } -> 2.2f
        events.any { it is ScalaEvent.Laid || it is ScalaEvent.Swapped } -> 1.6f
        events.any { it is ScalaEvent.Attached || it is ScalaEvent.Discarded } -> 0.9f
        else -> 0.5f
    }

    override fun hands(state: ScalaState): List<List<Card>> = state.hands.map { sortHand(it, SortMode.BY_SUIT) }

    override fun outcome(state: ScalaState, log: List<ScalaAction>): TableOutcome {
        var replay = ScalaRules.newGame(state.config)
        var summary = ScalaSummary()
        var othersClosed = 0
        for (action in log) {
            val accepted = ScalaRules.apply(replay, action) as? Outcome.Accepted ?: break
            replay = accepted.state
            accepted.events.filterIsInstance<ScalaEvent.HandEnded>().forEach { event ->
                val closer = event.result.closer
                if (closer != null && closer != HUMAN_SEAT) othersClosed++
                summary = summary.copy(
                    hands = summary.hands + 1,
                    closed = summary.closed + if (closer == HUMAN_SEAT) 1 else 0,
                    penalty = summary.penalty + event.result.points[HUMAN_SEAT],
                )
            }
        }
        val result = when (state.winner) {
            HUMAN_SEAT -> "win"
            null -> if (state.active[HUMAN_SEAT]) "draw" else "loss"
            else -> "loss"
        }
        // Il punteggio delle statistiche sono le mani chiuse: nella Scala meno punti è meglio.
        return TableOutcome(result, summary.closed, othersClosed, Json.encodeToString(ScalaSummary.serializer(), summary))
    }
}

class ScalaViewModel(
    store: GameStore,
    launch: TableSetup?,
    pace: () -> Long = { 800L },
    thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    seeds: () -> Long = { java.security.SecureRandom().nextLong() },
) : TableViewModel<ScalaState, ScalaAction, ScalaEvent, ScalaObservation>(
    ScalaGame, store, launch, pace, thinkingDispatcher, seeds,
) {
    private val mutableSelected = MutableStateFlow<List<CardId>>(emptyList())
    private val mutablePrepared = MutableStateFlow<List<Meld>>(emptyList())
    private val mutableOrder = MutableStateFlow<List<CardId>>(emptyList())

    /** Le carte scelte, nell'ordine in cui sono state toccate. */
    val selected: StateFlow<List<CardId>> = mutableSelected.asStateFlow()

    /** Combinazioni preparate in mano, da calare insieme. */
    val prepared: StateFlow<List<Meld>> = mutablePrepared.asStateFlow()

    /** L'ordine della mano scelto dal giocatore. */
    val order: StateFlow<List<CardId>> = mutableOrder.asStateFlow()

    init {
        start()
    }

    private fun hand(): List<Card> = table.value.view?.hand.orEmpty()

    private fun selectedCards(): List<Card> {
        val byId = hand().associateBy { it.id }
        return mutableSelected.value.mapNotNull { byId[it] }
    }

    /** Le combinazioni preparate che esistono ancora in mano. */
    fun usablePrepared(): List<Meld> {
        val ids = hand().mapTo(HashSet()) { it.id }
        return mutablePrepared.value.filter { meld -> meld.cards.all { it.id in ids } }
    }

    fun toggle(card: Card) {
        dismissViolation()
        mutableSelected.update { if (card.id in it) it - card.id else it + card.id }
    }

    fun clearSelection() {
        mutableSelected.value = emptyList()
    }

    fun sort(mode: SortMode) {
        mutableOrder.value = sortHand(hand(), mode).map { it.id }
    }

    /** Le carte in mano nell'ordine mostrato, senza quelle preparate. */
    private fun shownHand(): List<Card> {
        val staged = usablePrepared().flatMapTo(HashSet()) { meld -> meld.cards.map { it.id } }
        return ordered(hand(), mutableOrder.value).filterNot { it.id in staged }
    }

    /** Porta la carta [id] al posto [index] della mano mostrata (trascinamento). */
    fun moveTo(id: CardId, index: Int) {
        val shown = shownHand().map { it.id }.toMutableList()
        if (!shown.remove(id)) return
        shown.add(index.coerceIn(0, shown.size), id)
        mutableOrder.value = shown + hand().map { it.id }.filterNot { it in shown }
    }

    /** Sposta la carta scelta di un posto a sinistra o a destra. */
    fun move(offset: Int) {
        val id = mutableSelected.value.singleOrNull() ?: return
        val current = ordered(hand(), mutableOrder.value).map { it.id }.toMutableList()
        val from = current.indexOf(id)
        if (from < 0) return
        val to = (from + offset).coerceIn(0, current.lastIndex)
        current.removeAt(from)
        current.add(to, id)
        mutableOrder.value = current
    }

    /** Mette da parte le carte scelte come combinazione, se lo sono. */
    fun prepare() {
        val meld = arrange(selectedCards())
        if (meld == null) {
            explainViolation(ScalaViolations.INVALID_MELD)
            return
        }
        mutablePrepared.update { (usablePrepared() + meld).distinctBy { m -> m.cards.map { it.id }.toSet() } }
        mutableSelected.value = emptyList()
    }

    fun unprepare(meld: Meld) {
        mutablePrepared.update { list -> list - meld }
    }

    /** Cala le combinazioni preparate o, se non ce ne sono, quella delle carte scelte. */
    fun lay() {
        if (!table.value.myTurn) return
        val melds = usablePrepared().ifEmpty { listOfNotNull(arrange(selectedCards())) }
        if (melds.isEmpty()) {
            explainViolation(ScalaViolations.INVALID_MELD)
            return
        }
        play(ScalaAction.Lay(HUMAN_SEAT, melds.map(MeldFinder::spec)))
        mutablePrepared.value = emptyList()
        mutableSelected.value = emptyList()
    }

    fun drawStock() = play(ScalaAction.DrawStock(HUMAN_SEAT))

    fun drawDiscard() = play(ScalaAction.DrawDiscard(HUMAN_SEAT))

    /** Con una carta scelta, toccare una combinazione la attacca o riprende il jolly. */
    fun tapMeld(meld: Meld) {
        if (!table.value.myTurn || table.value.view?.phase != ScalaPhase.PLAY) return
        val card = selectedCards().singleOrNull() ?: return
        val action = if (Melds.swap(meld, card) != null) {
            ScalaAction.Swap(HUMAN_SEAT, meld.id, card.id)
        } else {
            val high = Melds.attach(meld, card, high = true) != null
            ScalaAction.Attach(HUMAN_SEAT, meld.id, card.id, high)
        }
        play(action)
        mutableSelected.value = emptyList()
    }

    fun discard() {
        val id = mutableSelected.value.singleOrNull() ?: return
        if (!table.value.myTurn) return
        mutableSelected.value = emptyList()
        mutablePrepared.value = emptyList()
        play(ScalaAction.Discard(HUMAN_SEAT, id))
    }

    fun advise() = requestAdvice()
}
