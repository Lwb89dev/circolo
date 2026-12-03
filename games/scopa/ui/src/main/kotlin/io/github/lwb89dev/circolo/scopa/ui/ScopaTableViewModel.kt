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
import io.github.lwb89dev.circolo.scopa.PlayedMove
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
import io.github.lwb89dev.circolo.table.People
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.SharedUpdate
import io.github.lwb89dev.circolo.table.computerPonder
import java.security.SecureRandom
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val SCOPA_GAME_ID = "scopa"

/** The human player always sits at seat 0, at the bottom. */
const val HUMAN = 0

@Serializable
data class ScopaSetup(
    val players: Int = 2,
    val difficulty: Int = 1,
    val target: Int = 11,
    val deckId: String = "napoletane",
    val compositionId: String = DeckCompositions.LATIN_40.id,
    /** Practice game with open cards: it does not count in the statistics. */
    val openCards: Boolean = false,
)

@Serializable
internal data class SavedScopa(val config: ScopaConfig, val openCards: Boolean = false)

/** The move shown on the table before the result is applied on screen. */
data class StagedMove(val seat: Int, val card: Card, val take: List<Card>, val sweep: Boolean)

enum class TableNotice { SWEEP, MISDEAL, NEW_HANDS, TABLE_AWARDED }

data class ScopaTableUi(
    val loading: Boolean = true,
    /** The saved game cannot be read. */
    val corrupted: Boolean = false,
    val setup: ScopaSetup = ScopaSetup(),
    val view: ScopaObservation? = null,
    /** Only in open-card games. */
    val openHands: List<List<Card>>? = null,
    val selected: CardId? = null,
    val take: Set<CardId> = emptySet(),
    val staged: StagedMove? = null,
    val thinking: Boolean = false,
    val notice: TableNotice? = null,
    val noticeSeat: Int = 0,
    /** Deals made since the table was opened. */
    val deals: Int = 0,
    /** Hand just ended, waiting for the player to continue. */
    val roundSummary: RoundScore? = null,
    val winner: Int? = null,
    /** Violation code to explain. */
    val violation: String? = null,
    val advice: Advice? = null,
    val advising: Boolean = false,
    /** A play has been confirmed and is being saved: no others are accepted. */
    val busy: Boolean = false,
    /** By seat, what a game against the computer calls the others; empty at a shared table. */
    val names: List<String?> = emptyList(),
) {
    val myTurn: Boolean
        get() = view?.let { it.phase == ScopaPhase.PLAYING && it.turn == it.seat } == true && staged == null && !busy

    val selectedCard: Card? get() = view?.hand?.firstOrNull { it.id == selected }

    /** The captures allowed for the chosen card. */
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
 * Runs a game: applies actions to the rules, saves them one by one, makes the computer move off the main thread.
 *
 * With a [shared] table the game runs elsewhere: nothing is saved, no computer plays and nothing is advised.
 *
 * @param launch settings of a new game, or `null` to resume the saved one
 */
class ScopaTableViewModel(
    private val store: GameStore,
    private val launch: ScopaSetup?,
    private val pace: () -> Long = { 800L },
    private val thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val seeds: () -> Long = { SecureRandom().nextLong() },
    private val now: () -> Long = System::currentTimeMillis,
    private val shared: SharedTable<ScopaAction, ScopaEvent, ScopaObservation>? = null,
) : ViewModel() {

    private val me: Int get() = shared?.me ?: HUMAN

    /** At a shared table: nothing more is shown until the player has read the count. */
    private val read = Channel<Unit>(Channel.CONFLATED)
    private var sharedMatch = 0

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
        driver = viewModelScope.launch { if (shared == null) open() else follow(shared) }
    }

    private suspend fun follow(table: SharedTable<ScopaAction, ScopaEvent, ScopaObservation>) {
        val config = Json.decodeFromJsonElement(ScopaConfig.serializer(), table.setup.config)
        setup = ScopaSetup(
            players = config.players,
            difficulty = table.setup.difficulty,
            target = config.targetScore,
            deckId = table.setup.deckId,
            compositionId = config.compositionId,
        )
        table.updates.buffer(Channel.UNLIMITED).collect { update ->
            when (update) {
                is SharedUpdate.Step -> step(update)
                is SharedUpdate.Rejected -> mutable.update { it.copy(busy = false, violation = update.code) }
            }
        }
    }

    private suspend fun step(step: SharedUpdate.Step<ScopaEvent, ScopaObservation>) {
        val previous = mutable.value.view
        val another = step.match != sharedMatch
        sharedMatch = step.match
        if (previous == null || another) {
            mutable.value = ScopaTableUi(loading = false, setup = setup, deals = mutable.value.deals + 1)
            // A table taken up after the game ended shows its count again, and with it the way to play once more.
            if (step.over) announce(step.events)
            showShared(step.observation)
            return
        }
        val move = step.events.filterIsInstance<ScopaEvent.Played>().singleOrNull()?.move
        if (move != null) {
            stage(move, previous)
            delay(holdFor(move))
        } else if (step.events.isNotEmpty()) {
            delay(pace() / 2)
            mutable.update { it.copy(deals = it.deals + 1) }
        }
        val counted = step.events.any { it is ScopaEvent.RoundScored }
        if (counted) read.tryReceive()
        announce(step.events)
        showShared(step.observation)
        if (counted && !step.over) read.receive()
    }

    private fun showShared(view: ScopaObservation) {
        mutable.update {
            // A choice made before this state keeps only what still exists.
            val kept = it.selected?.takeIf { id -> view.turn == view.seat && view.hand.any { card -> card.id == id } }
            it.copy(
                view = view,
                staged = null,
                thinking = false,
                winner = view.winner,
                busy = false,
                selected = kept,
                take = if (kept == null) emptySet() else it.take,
            )
        }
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
            // Game resumed between one hand and the next: show the summary again.
            roundSummary = state.lastRound.takeIf { state.phase == ScopaPhase.AWAITING_DEAL },
            names = People.seats(setup.players, seed),
        )
        show()
        // Process killed after the last play but before the result was archived.
        if (match.actor == Actor.Nobody) record()
        drive()
    }

    private suspend fun restore(): Boolean {
        val savedMatch = store.load(SCOPA_GAME_ID) ?: return false
        val entity = savedMatch.match
        matchId = entity.id
        return try {
            check(entity.rulesId == ScopaRules.rulesId) { "different rule set" }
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

    /** The game advances in one coroutine at a time, in the order of the requests. */
    private fun enqueue(block: suspend () -> Unit) {
        val previous = driver
        driver = viewModelScope.launch {
            previous?.join()
            block()
        }
    }

    /** Brings the current state to the screen. */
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

    /** Advances the game until it is the player's turn or a confirmation is needed. */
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
        val started = now()
        val action = withContext(thinkingDispatcher) {
            val job = coroutineContext.job
            agent.decide(observation, ThinkingBudget(maxTimeMillis = 3_000, cancelled = { !job.isActive }), random)
        }
        // As long as somebody would take, less what the computing already took.
        val wait = (pace() * computerPonder(sameTurn = false)).toLong() - (now() - started)
        delay(wait.coerceAtLeast(pace() / 4))
        perform(action)
    }

    /** Applies a play: first it is saved, then shown. */
    private suspend fun perform(action: ScopaAction.Play) {
        val before = match.state
        val outcome = match.submit(action)
        if (outcome is Outcome.Rejected) {
            mutable.update { it.copy(violation = outcome.violation.code, thinking = false, busy = false) }
            return
        }
        persist()
        val move = (outcome as Outcome.Accepted).events.filterIsInstance<ScopaEvent.Played>().single().move
        stage(move, ScopaRules.observe(before, HUMAN))
        delay(holdFor(move))
        announce(outcome)
        show()
        if (match.actor == Actor.Nobody) record()
    }

    /** How long a play stays on the table: a card that takes keeps its beat on top of what it took. */
    private fun holdFor(move: PlayedMove): Long = if (move.taken.isNotEmpty()) pace() * 5 / 4 else pace()

    /** Puts a play on the table, over what [before] showed. */
    private fun stage(move: PlayedMove, before: ScopaObservation) {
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
                // The played card is no longer in hand while it is shown on the table.
                view = if (move.seat == before.seat) before.copy(hand = before.hand - move.card) else before,
            )
        }
    }

    private fun announce(outcome: Outcome<ScopaState, ScopaEvent>) {
        announce((outcome as? Outcome.Accepted)?.events ?: return)
    }

    private fun announce(events: List<ScopaEvent>) {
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
        // Playing time ignores long pauses with the phone lying on the table.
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

    // --- Player actions ------------------------------------------------------

    fun selectCard(id: CardId) {
        val state = mutable.value
        if (!state.myTurn) return
        val view = state.view ?: return
        val card = view.hand.firstOrNull { it.id == id } ?: return
        val options = Captures.options(view.table, io.github.lwb89dev.circolo.scopa.ScopaValues.capture(card))
        mutable.update {
            it.copy(
                selected = id,
                // With a single possible capture there is no strategic choice: it is marked already.
                take = options.singleOrNull()?.map(Card::id)?.toSet() ?: emptySet(),
                violation = null,
                notice = null,
            )
        }
    }

    /** A tap chooses the card; a tap on the chosen one, as in a double tap, plays it. */
    fun tapCard(id: CardId) {
        if (mutable.value.selected == id) confirm() else selectCard(id)
    }

    /**
     * Swiped up onto the table: played at once if what it takes is not in doubt. With more captures to choose from, the
     * card is only chosen and the player is asked which cards to take.
     *
     * @return whether the card was played
     */
    fun throwCard(id: CardId): Boolean {
        if (!mutable.value.myTurn) return false
        if (mutable.value.selected != id) selectCard(id)
        if (mutable.value.selected != id) return false
        confirm()
        return mutable.value.violation == null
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

    /** Plays or captures. An invalid choice is only explained, with no penalty. */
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
        // At once, not after saving: a double tap must not get through.
        mutable.update { it.copy(busy = true) }
        if (shared != null) {
            viewModelScope.launch {
                val refused = shared.submit(ScopaAction.Play.of(me, card, take))
                if (refused != null) mutable.update { it.copy(busy = false, violation = refused) }
            }
            return
        }
        enqueue {
            perform(ScopaAction.Play.of(HUMAN, card, take))
            drive()
        }
    }

    /** From the end-of-hand window to the next hand. */
    fun continueAfterRound() {
        if (mutable.value.roundSummary == null) return
        mutable.update { it.copy(roundSummary = null, notice = null) }
        if (shared != null) {
            read.trySend(Unit)
        } else {
            enqueue { drive() }
        }
    }

    fun requestAdvice() {
        val state = mutable.value
        // Against other people there is no adviser.
        if (shared != null || !state.myTurn || state.advising) return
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

    /** Abandon: the game is deleted and does not enter the statistics. */
    fun abandon(then: () -> Unit) {
        driver?.cancel()
        advisor?.cancel()
        viewModelScope.launch {
            if (shared != null) shared.leave() else store.discard(matchId)
            then()
        }
    }

    companion object {
        const val SELECT_HAND_FIRST = "ui.select-hand-first"
    }
}
