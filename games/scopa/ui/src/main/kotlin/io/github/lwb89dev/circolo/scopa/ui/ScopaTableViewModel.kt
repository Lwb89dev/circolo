package io.github.lwb89dev.circolo.scopa.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.ReplayException
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.persistence.MatchEntity
import io.github.lwb89dev.circolo.persistence.ResultEntity
import io.github.lwb89dev.circolo.scopa.Captures
import io.github.lwb89dev.circolo.scopa.RoundScore
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ScopaEvent
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaPhase
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.scopa.ScopaState
import io.github.lwb89dev.circolo.scopa.ScopaSummary
import io.github.lwb89dev.circolo.scopa.ai.ScopaAgents
import java.security.SecureRandom
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val SCOPA_GAME_ID = "scopa"

/** Il giocatore umano siede sempre al posto 0, in basso. */
const val HUMAN = 0

@Serializable
data class ScopaSetup(
    val players: Int = 2,
    val difficulty: Int = 1,
    val target: Int = 11,
    val deckId: String = "napoletane",
    val compositionId: String = DeckCompositions.LATIN_40.id,
    /** Partita guidata a carte scoperte: non entra nelle statistiche. */
    val openCards: Boolean = false,
)

@Serializable
internal data class SavedScopa(val config: ScopaConfig, val openCards: Boolean = false)

/** La mossa mostrata sul tavolo prima che il risultato venga applicato a video. */
data class StagedMove(val seat: Int, val card: Card, val take: List<Card>, val sweep: Boolean)

enum class TableNotice { SWEEP, MISDEAL, NEW_HANDS, TABLE_AWARDED }

data class ScopaTableUi(
    val loading: Boolean = true,
    /** La partita salvata non si può rileggere. */
    val corrupted: Boolean = false,
    val setup: ScopaSetup = ScopaSetup(),
    val view: ScopaObservation? = null,
    /** Solo nelle partite a carte scoperte. */
    val openHands: List<List<Card>>? = null,
    val selected: CardId? = null,
    val take: Set<CardId> = emptySet(),
    val staged: StagedMove? = null,
    val thinking: Boolean = false,
    val notice: TableNotice? = null,
    val noticeSeat: Int = 0,
    /** Distribuzioni fatte da quando il tavolo è aperto. */
    val deals: Int = 0,
    /** Smazzata appena finita, in attesa che il giocatore prosegua. */
    val roundSummary: RoundScore? = null,
    val winner: Int? = null,
    /** Codice di violazione da spiegare. */
    val violation: String? = null,
    val advice: Advice? = null,
    val advising: Boolean = false,
    /** Una giocata è stata confermata e si sta salvando: non se ne accettano altre. */
    val busy: Boolean = false,
) {
    val myTurn: Boolean
        get() = view?.let { it.phase == ScopaPhase.PLAYING && it.turn == HUMAN } == true && staged == null && !busy

    val selectedCard: Card? get() = view?.hand?.firstOrNull { it.id == selected }

    /** Le prese ammesse per la carta scelta. */
    val options: List<Set<CardId>>
        get() {
            val card = selectedCard ?: return emptyList()
            return Captures.options(view!!.table, io.github.lwb89dev.circolo.scopa.ScopaValues.capture(card))
                .map { option -> option.map(Card::id).toSet() }
        }

    val canConfirm: Boolean
        get() = myTurn && selected != null && (if (options.isEmpty()) take.isEmpty() else take in options)
}

/**
 * Conduce una partita: applica le azioni alle regole, le salva una per una,
 * fa muovere il computer fuori dal thread principale.
 *
 * @param launch impostazioni di una partita nuova, o `null` per riprendere quella salvata
 */
class ScopaTableViewModel(
    private val store: GameStore,
    private val launch: ScopaSetup?,
    private val pace: () -> Long = { 800L },
    private val thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val seeds: () -> Long = { SecureRandom().nextLong() },
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val mutable = MutableStateFlow(ScopaTableUi())
    val ui: StateFlow<ScopaTableUi> = mutable.asStateFlow()

    private lateinit var match: Match<ScopaState, ScopaAction, ScopaEvent, ScopaObservation>
    private lateinit var agent: Agent<ScopaObservation, ScopaAction.Play>
    private var setup = ScopaSetup()
    private var matchId = 0L
    private var seed = 0L
    private var saved = 0
    private var playedMillis = 0L
    private var lastTick = 0L
    private var driver: Job? = null
    private var advisor: Job? = null

    init {
        driver = viewModelScope.launch { open() }
    }

    private suspend fun open() {
        lastTick = now()
        if (launch != null) {
            setup = launch
            val config = ScopaConfig(
                players = setup.players,
                targetScore = setup.target,
                firstDealer = (seeds().ushr(1) % setup.players).toInt(),
                compositionId = setup.compositionId,
            )
            seed = seeds()
            matchId = store.start(
                MatchEntity(
                    gameId = SCOPA_GAME_ID,
                    rulesId = ScopaRules.rulesId,
                    configJson = Json.encodeToString(SavedScopa.serializer(), SavedScopa(config, setup.openCards)),
                    seed = seed,
                    deckId = setup.deckId,
                    difficulty = setup.difficulty,
                    createdAt = now(),
                    updatedAt = now(),
                ),
            )
            match = Match(ScopaRules, ScopaRules.newGame(config))
        } else if (!restore()) {
            mutable.value = ScopaTableUi(loading = false, corrupted = true)
            return
        }
        agent = ScopaAgents.of(Difficulty.ofLevel(setup.difficulty))
        val state = match.state
        mutable.value = ScopaTableUi(
            loading = false,
            setup = setup,
            // Partita ripresa tra una smazzata e l'altra: si ripropone il riepilogo.
            roundSummary = state.lastRound.takeIf { state.phase == ScopaPhase.AWAITING_DEAL },
        )
        show()
        // Processo terminato dopo l'ultima giocata ma prima di archiviare l'esito.
        if (match.actor == Actor.Nobody) record()
        drive()
    }

    private suspend fun restore(): Boolean {
        val savedMatch = store.load(SCOPA_GAME_ID) ?: return false
        val entity = savedMatch.match
        matchId = entity.id
        return try {
            check(entity.rulesId == ScopaRules.rulesId) { "regolamento diverso" }
            val stored = Json.decodeFromString(SavedScopa.serializer(), entity.configJson)
            val actions = savedMatch.actions.map { Json.decodeFromString(ScopaAction.serializer(), it) }
            match = Match(ScopaRules, ScopaRules.newGame(stored.config), actions)
            seed = entity.seed
            saved = actions.size
            playedMillis = entity.playedMillis
            setup = ScopaSetup(
                players = stored.config.players,
                difficulty = entity.difficulty,
                target = stored.config.targetScore,
                deckId = entity.deckId,
                compositionId = stored.config.compositionId,
                openCards = stored.openCards,
            )
            true
        } catch (_: SerializationException) {
            false
        } catch (_: ReplayException) {
            false
        } catch (_: IllegalStateException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    /** La partita avanza in una sola coroutine alla volta, nell'ordine delle richieste. */
    private fun enqueue(block: suspend () -> Unit) {
        val previous = driver
        driver = viewModelScope.launch {
            previous?.join()
            block()
        }
    }

    /** Porta a video lo stato corrente. */
    private fun show() {
        val state = match.state
        mutable.update {
            it.copy(
                view = ScopaRules.observe(state, HUMAN),
                openHands = state.hands.takeIf { setup.openCards },
                staged = null,
                thinking = false,
                winner = state.winner,
            )
        }
    }

    /** Fa avanzare la partita finché non tocca al giocatore o serve una conferma. */
    private suspend fun drive() {
        while (true) {
            if (mutable.value.roundSummary != null) return
            when (val actor = match.actor) {
                Actor.Dealer -> {
                    delay(pace() / 2)
                    val outcome = match.dealWith(SeededDeckAuthority(seed)) ?: return
                    persist()
                    announce(outcome)
                    mutable.update { it.copy(deals = it.deals + 1) }
                    show()
                }
                is Actor.Player -> {
                    if (actor.seat == HUMAN) return
                    computerTurn(actor.seat)
                }
                Actor.Nobody -> return
            }
        }
    }

    private suspend fun computerTurn(seat: Int) {
        mutable.update { it.copy(thinking = true) }
        val observation = ScopaRules.observe(match.state, seat)
        val random = SplitMix64(seed xor (saved * 1_000_003L + seat))
        val action = withContext(thinkingDispatcher) {
            val job = coroutineContext.job
            agent.decide(observation, ThinkingBudget(maxTimeMillis = 3_000, cancelled = { !job.isActive }), random)
        }
        delay(pace() / 2)
        perform(action)
    }

    /** Applica una giocata: prima si salva, poi la si mostra. */
    private suspend fun perform(action: ScopaAction.Play) {
        val before = match.state
        val outcome = match.submit(action)
        if (outcome is Outcome.Rejected) {
            mutable.update { it.copy(violation = outcome.violation.code, thinking = false, busy = false) }
            return
        }
        persist()
        val move = (outcome as Outcome.Accepted).events.filterIsInstance<ScopaEvent.Played>().single().move
        mutable.update {
            it.copy(
                staged = StagedMove(move.seat, move.card, move.taken, move.sweep),
                thinking = false,
                busy = false,
                selected = null,
                take = emptySet(),
                advice = null,
                violation = null,
                notice = if (move.sweep) TableNotice.SWEEP else null,
                noticeSeat = move.seat,
                // La carta giocata non è più in mano mentre la si mostra sul tavolo.
                view = ScopaRules.observe(before, HUMAN).let { view ->
                    if (move.seat == HUMAN) view.copy(hand = view.hand - move.card) else view
                },
            )
        }
        delay(pace())
        announce(outcome)
        show()
        if (match.actor == Actor.Nobody) record()
    }

    private fun announce(outcome: Outcome<ScopaState, ScopaEvent>) {
        val events = (outcome as? Outcome.Accepted)?.events ?: return
        events.forEach { event ->
            when (event) {
                is ScopaEvent.Misdeal -> mutable.update { it.copy(notice = TableNotice.MISDEAL) }
                is ScopaEvent.HandsRefilled -> mutable.update { it.copy(notice = TableNotice.NEW_HANDS) }
                is ScopaEvent.TableAwarded -> mutable.update { it.copy(notice = TableNotice.TABLE_AWARDED, noticeSeat = event.team) }
                is ScopaEvent.RoundScored -> mutable.update { it.copy(roundSummary = event.score) }
                else -> Unit
            }
        }
    }

    private suspend fun persist() {
        val log = match.log
        val time = now()
        // Il tempo di gioco ignora le lunghe pause con il telefono posato sul tavolo.
        playedMillis += (time - lastTick).coerceIn(0, 120_000)
        lastTick = time
        val fresh = log.drop(saved).map { Json.encodeToString(ScopaAction.serializer(), it) }
        store.append(matchId, saved, fresh, time, playedMillis)
        saved = log.size
    }

    private suspend fun record() {
        val state = match.state
        val winner = state.winner ?: return
        if (setup.openCards) {
            store.discard(matchId)
            return
        }
        val summary = ScopaSummary.of(state.config, match.log, team = 0)
        store.finish(
            matchId,
            ResultEntity(
                gameId = SCOPA_GAME_ID,
                rulesId = ScopaRules.rulesId,
                finishedAt = now(),
                outcome = if (winner == 0) "win" else "loss",
                mode = "offline",
                difficulty = setup.difficulty,
                deckId = setup.deckId,
                players = setup.players,
                score = state.totals[0],
                opponentScore = state.totals[1],
                durationMillis = playedMillis,
                detailsJson = Json.encodeToString(ScopaSummary.serializer(), summary),
            ),
        )
    }

    // --- Azioni del giocatore ------------------------------------------------

    fun selectCard(id: CardId) {
        val state = mutable.value
        if (!state.myTurn) return
        val view = state.view ?: return
        val card = view.hand.firstOrNull { it.id == id } ?: return
        val options = Captures.options(view.table, io.github.lwb89dev.circolo.scopa.ScopaValues.capture(card))
        mutable.update {
            it.copy(
                selected = id,
                // Con una sola presa possibile non c'è scelta strategica: si segna già.
                take = options.singleOrNull()?.map(Card::id)?.toSet() ?: emptySet(),
                violation = null,
                notice = null,
            )
        }
    }

    fun toggleTable(id: CardId) {
        val state = mutable.value
        if (!state.myTurn) return
        if (state.selected == null) {
            mutable.update { it.copy(violation = SELECT_HAND_FIRST) }
            return
        }
        mutable.update { it.copy(take = if (id in it.take) it.take - id else it.take + id, violation = null) }
    }

    fun clearSelection() = mutable.update { it.copy(selected = null, take = emptySet(), violation = null) }

    /** Cala o prende. Una scelta non valida viene solo spiegata, senza penalità. */
    fun confirm() {
        val state = mutable.value
        if (!state.myTurn) return
        val view = state.view ?: return
        val card = state.selectedCard ?: return
        val take = view.table.filter { it.id in state.take }
        val violation = Captures.violation(view.table, card, take)
        if (violation != null) {
            mutable.update { it.copy(violation = violation) }
            return
        }
        advisor?.cancel()
        // Subito, non dopo il salvataggio: un doppio tocco non deve passare.
        mutable.update { it.copy(busy = true) }
        enqueue {
            perform(ScopaAction.Play.of(HUMAN, card, take))
            drive()
        }
    }

    /** Dalla finestra di fine smazzata alla successiva. */
    fun continueAfterRound() {
        if (mutable.value.roundSummary == null) return
        mutable.update { it.copy(roundSummary = null, notice = null) }
        enqueue { drive() }
    }

    fun requestAdvice() {
        val state = mutable.value
        if (!state.myTurn || state.advising) return
        val view = state.view ?: return
        advisor = viewModelScope.launch {
            mutable.update { it.copy(advising = true) }
            try {
                val advice = withContext(thinkingDispatcher) {
                    val job = coroutineContext.job
                    ScopaAdvisor.advise(view) { !job.isActive }
                }
                mutable.update { it.copy(advice = advice, selected = advice.card, take = advice.take, violation = null) }
            } finally {
                mutable.update { it.copy(advising = false) }
            }
        }
    }

    /** Abbandona: la partita viene cancellata e non entra nelle statistiche. */
    fun abandon(then: () -> Unit) {
        driver?.cancel()
        advisor?.cancel()
        viewModelScope.launch {
            store.discard(matchId)
            then()
        }
    }

    companion object {
        const val SELECT_HAND_FIRST = "ui.select-hand-first"
    }
}
