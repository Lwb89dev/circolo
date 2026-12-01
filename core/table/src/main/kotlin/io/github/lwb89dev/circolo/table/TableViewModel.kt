package io.github.lwb89dev.circolo.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.SearchCancelled
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.ReplayException
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.persistence.MatchEntity
import io.github.lwb89dev.circolo.persistence.ResultEntity
import java.security.SecureRandom
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The move shown on the table before the view moves to the next state. The action is not known at a shared table:
 * only its events are.
 */
data class ShownMove<A, E, O>(val seat: Int, val action: A?, val events: List<E>, val before: O)

data class TableUi<A, E, O>(
    val loading: Boolean = true,
    /** The saved game is missing or cannot be read. */
    val corrupted: Boolean = false,
    val setup: TableSetup? = null,
    val view: O? = null,
    /** Only in open-card games. */
    val openHands: List<List<Card>>? = null,
    val shown: ShownMove<A, E, O>? = null,
    /** Seat that is thinking. */
    val thinking: Int? = null,
    /** A move is confirmed and being saved: no others are accepted. */
    val busy: Boolean = false,
    /** The events of the last applied action, for the notices. */
    val events: List<E> = emptyList(),
    /** Deals made since the table was opened. */
    val deals: Int = 0,
    /** End of a hand, waiting for the player to continue. */
    val pause: List<E>? = null,
    val finished: Boolean = false,
    /** Who has to act (-1: dealer or nobody). */
    val turn: Int = -1,
    /** Code of a rejected move, to be explained. */
    val violation: String? = null,
    /** Move suggested to the player. */
    val advice: A? = null,
    val advising: Boolean = false,
    /** By seat, what a game against the computer calls the others; empty at a shared table. */
    val names: List<String?> = emptyList(),
    /** The seat of whoever is looking. */
    val me: Int = HUMAN_SEAT,
    /** The player has asked for the computer to play on quickly, until this hand is over. */
    val hurrying: Boolean = false,
) {
    val myTurn: Boolean
        get() = view != null && turn == me && shown == null && pause == null && !busy
}

/**
 * Runs a game: applies actions to the rules, saves them one by one, makes the computer move off the main thread.
 * Shared by all games; each game extends it for its own actions (card selection and so on).
 *
 * The subclass calls [start] at the end of its own constructor.
 *
 * With a [shared] table the game runs elsewhere: nothing is saved, no computer plays and nothing is advised.
 *
 * @param launch settings of a new game, or `null` to resume the saved one
 */
open class TableViewModel<S : Any, A : Any, E : Any, O : Any>(
    protected val game: TableGame<S, A, E, O>,
    private val store: GameStore,
    private val launch: TableSetup?,
    private val pace: () -> Long = { 800L },
    protected val thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val seeds: () -> Long = { SecureRandom().nextLong() },
    private val now: () -> Long = System::currentTimeMillis,
    private val shared: SharedTable<A, E, O>? = null,
) : ViewModel() {

    /** The seat the player moves for. */
    protected val me: Int get() = shared?.me ?: HUMAN_SEAT

    private val mutable = MutableStateFlow(TableUi<A, E, O>(me = shared?.me ?: HUMAN_SEAT))
    val table: StateFlow<TableUi<A, E, O>> = mutable.asStateFlow()

    private lateinit var match: Match<S, A, E, O>
    private lateinit var agent: Agent<O, A>
    private lateinit var setup: TableSetup
    private var matchId = 0L
    private var seed = 0L
    private var saved = 0
    private var playedMillis = 0L
    private var lastTick = 0L
    private var driver: Job? = null
    private var advisor: Job? = null

    /** Who made the last move: its next one comes quicker. */
    private var lastMover = -1

    /** The player wants the rest of this hand over with: the computer's waits shrink and its thinking is cut short. */
    private val hurry = MutableStateFlow(false)

    /** At a shared table, between hands: nothing more is shown until the player has read the summary. */
    private val read = Channel<Unit>(Channel.CONFLATED)
    private var sharedMatch = 0

    fun start() {
        check(driver == null) { "game already started" }
        driver = viewModelScope.launch {
            yield() // let the subclass finish constructing
            if (shared == null) open() else follow(shared)
        }
    }

    private suspend fun follow(table: SharedTable<A, E, O>) {
        setup = table.setup
        // The queue keeps what arrives while a move is on screen or a summary is being read.
        table.updates.buffer(Channel.UNLIMITED).collect { update ->
            when (update) {
                is SharedUpdate.Step -> step(update)
                is SharedUpdate.Rejected -> mutable.update { it.copy(busy = false, violation = update.code) }
            }
        }
    }

    private suspend fun step(step: SharedUpdate.Step<E, O>) {
        val previous = mutable.value.view
        val another = step.match != sharedMatch
        sharedMatch = step.match
        if (previous == null || another) {
            // Nothing to animate from: the table is simply laid as it is.
            mutable.value = TableUi(loading = false, setup = setup, me = me, deals = mutable.value.deals + 1)
            // A table taken up after the game ended shows its count again, and with it the way to play once more.
            val ending = step.events.takeIf { step.over && game.pauses(it) }
            if (ending != null) mutable.update { it.copy(pause = ending) }
            showStep(step, ending.orEmpty())
            return
        }
        val by = step.by
        if (by != null) {
            val after = if (game.instant) step.observation else null
            mutable.update {
                it.copy(
                    view = after ?: it.view,
                    shown = ShownMove(by, null, step.events, previous),
                    busy = false,
                    violation = null,
                    turn = -1,
                )
            }
            delay((pace() * game.holdFactor(step.events)).toLong())
        } else if (step.events.isNotEmpty()) {
            delay(pace() / 2)
            mutable.update { it.copy(deals = it.deals + 1) }
        }
        val pauses = game.pauses(step.events)
        if (pauses) {
            read.tryReceive()
            mutable.update { it.copy(pause = step.events) }
        }
        showStep(step, step.events)
        // After the last hand there is nothing to hold back: only a rematch can follow.
        if (pauses && !step.over) read.receive()
    }

    private fun showStep(step: SharedUpdate.Step<E, O>, events: List<E>) {
        mutable.update {
            it.copy(
                view = step.observation,
                shown = null,
                events = events,
                turn = step.turn ?: -1,
                finished = step.over,
                busy = false,
            )
        }
    }

    private suspend fun open() {
        lastTick = now()
        val fresh = launch
        if (fresh != null) {
            seed = seeds()
            val config = game.prepareConfig(fresh.config, seeds())
            setup = fresh.copy(config = config)
            match = Match(game.rules, game.initialState(config))
            matchId = store.start(
                MatchEntity(
                    gameId = game.gameId,
                    rulesId = game.rules.rulesId,
                    configJson = Json.encodeToString(SavedTable.serializer(), SavedTable(config, setup.players, setup.openCards)),
                    seed = seed,
                    deckId = setup.deckId,
                    difficulty = setup.difficulty,
                    createdAt = now(),
                    updatedAt = now(),
                ),
            )
        } else if (!restore()) {
            mutable.value = TableUi(loading = false, corrupted = true)
            return
        }
        agent = game.opponent(setup.difficulty)
        // Game resumed between one hand and the next: show the summary again.
        val pending = if (match.actor !is Actor.Player) lastEvents()?.takeIf(game::pauses) else null
        mutable.value = TableUi(loading = false, setup = setup, pause = pending, names = People.seats(setup.players, seed))
        show(pending.orEmpty())
        // Process killed after the last move but before the result was archived.
        if (match.actor == Actor.Nobody) record()
        drive()
    }

    private suspend fun restore(): Boolean {
        val savedMatch = store.load(game.gameId) ?: return false
        val entity = savedMatch.match
        matchId = entity.id
        return try {
            check(entity.rulesId == game.rules.rulesId) { "different rule set" }
            val stored = Json.decodeFromString(SavedTable.serializer(), entity.configJson)
            val actions = savedMatch.actions.map { Json.decodeFromString(game.actionSerializer, it) }
            match = Match(game.rules, game.initialState(stored.config), actions)
            seed = entity.seed
            saved = actions.size
            playedMillis = entity.playedMillis
            setup = TableSetup(entity.difficulty, entity.deckId, stored.players, stored.config, stored.openCards)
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

    /** The events of the last action in the log, rebuilt by replaying it. */
    private fun lastEvents(): List<E>? {
        val log = match.log
        if (log.isEmpty()) return null
        val replay = Match(game.rules, game.initialState(setup.config), log.dropLast(1))
        return (replay.submit(log.last()) as? Outcome.Accepted)?.events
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
    private fun show(events: List<E>) {
        val state = match.state
        mutable.update {
            it.copy(
                view = game.rules.observe(state, HUMAN_SEAT),
                openHands = if (setup.openCards) game.hands(state) else null,
                shown = null,
                thinking = null,
                events = events,
                turn = (match.actor as? Actor.Player)?.seat ?: -1,
                finished = match.actor == Actor.Nobody,
            )
        }
    }

    /** Advances the game until it is the player's turn or a confirmation is needed. */
    private suspend fun drive() {
        while (true) {
            if (mutable.value.pause != null) return
            when (val actor = match.actor) {
                Actor.Dealer -> {
                    hold(pace() / 2)
                    val outcome = match.dealWith(SeededDeckAuthority(seed)) as? Outcome.Accepted ?: return
                    lastMover = -1
                    persist()
                    mutable.update { it.copy(deals = it.deals + 1) }
                    show(outcome.events)
                }
                is Actor.Player -> {
                    if (actor.seat == HUMAN_SEAT) return
                    computerTurn(actor.seat)
                }
                Actor.Nobody -> return
            }
        }
    }

    private suspend fun computerTurn(seat: Int) {
        mutable.update { it.copy(thinking = seat) }
        val observation = game.rules.observe(match.state, seat)
        val random = SplitMix64(seed xor (saved * 1_000_003L + seat))
        val started = now()
        var action: A? = null
        while (action == null) {
            val alreadyHurrying = hurry.value
            try {
                action = think { cancelled ->
                    val budget = if (alreadyHurrying) HURRIED_THINKING_MILLIS else 3_000L
                    agent.decide(
                        observation,
                        ThinkingBudget(maxTimeMillis = budget, cancelled = {
                            cancelled() || (!alreadyHurrying && hurry.value)
                        }),
                        random,
                    )
                }
            } catch (cancelled: SearchCancelled) {
                // If the player asked for speed mid-search, stop the long search and decide again on the short budget.
                if (!hurry.value || alreadyHurrying) throw cancelled
            }
        }
        val decided = requireNotNull(action)
        // As long as somebody would take, less what the computing already took.
        val wait = (pace() * computerPonder(sameTurn = seat == lastMover)).toLong() - (now() - started)
        hold(wait.coerceAtLeast(pace() / 4))
        perform(seat, decided)
    }

    /** Computation off the main thread, interruptible. */
    protected suspend fun <T> think(block: (cancelled: () -> Boolean) -> T): T = withContext(thinkingDispatcher) {
        val job = coroutineContext.job
        block { !job.isActive }
    }

    /** Applies a move: first it is saved, then shown. */
    private suspend fun perform(seat: Int, action: A) {
        val before = game.rules.observe(match.state, HUMAN_SEAT)
        val outcome = match.submit(action)
        if (outcome is Outcome.Rejected) {
            mutable.update { it.copy(violation = outcome.violation.code, thinking = null, busy = false) }
            return
        }
        persist()
        lastMover = seat
        val events = (outcome as Outcome.Accepted).events
        val after = if (game.instant) game.rules.observe(match.state, HUMAN_SEAT) else null
        mutable.update {
            it.copy(
                view = after ?: it.view,
                shown = ShownMove(seat, action, events, before),
                openHands = if (setup.openCards) game.hands(match.state) else null,
                thinking = null,
                busy = false,
                violation = null,
                advice = null,
                turn = -1,
            )
        }
        hold((pace() * game.holdFactor(events)).toLong())
        // A hand that ends puts an end to the hurry: the next one is played at the usual pace.
        if (game.pauses(events) || match.actor == Actor.Nobody) setHurry(false)
        if (game.pauses(events)) mutable.update { it.copy(pause = events) }
        show(events)
        if (match.actor == Actor.Nobody) record()
    }

    private suspend fun persist() {
        val log = match.log
        val time = now()
        // Playing time ignores long pauses with the phone lying on the table.
        playedMillis += (time - lastTick).coerceIn(0, 120_000)
        lastTick = time
        val fresh = log.drop(saved).map { Json.encodeToString(game.actionSerializer, it) }
        store.append(matchId, saved, fresh, time, playedMillis)
        saved = log.size
    }

    private suspend fun record() {
        if (setup.openCards) {
            store.discard(matchId)
            return
        }
        val outcome = game.outcome(match.state, match.log)
        store.finish(
            matchId,
            ResultEntity(
                gameId = game.gameId,
                rulesId = game.rules.rulesId,
                finishedAt = now(),
                outcome = outcome.result,
                mode = "offline",
                difficulty = setup.difficulty,
                deckId = setup.deckId,
                players = setup.players,
                score = outcome.score,
                opponentScore = outcome.opponentScore,
                durationMillis = playedMillis,
                detailsJson = outcome.details,
            ),
        )
    }

    // --- Player actions ------------------------------------------------------

    /** The player's move; if it is not allowed it is only explained, with no penalty. */
    fun play(action: A) {
        if (!mutable.value.myTurn) return
        advisor?.cancel()
        // At once, not after saving: a double tap must not get through.
        mutable.update { it.copy(busy = true, violation = null) }
        if (shared != null) {
            viewModelScope.launch {
                val refused = shared.submit(action)
                if (refused != null) mutable.update { it.copy(busy = false, violation = refused) }
            }
            return
        }
        enqueue {
            perform(HUMAN_SEAT, action)
            drive()
        }
    }

    /**
     * Plays the rest of the hand quickly: for a player who is out of it and has nothing left to decide. Only against
     * the computer; at a table with others the game runs elsewhere and the pace is not ours to change.
     */
    fun hurryUp() {
        if (shared != null || mutable.value.pause != null) return
        setHurry(true)
    }

    /** Whether this table can play on quickly: only against the computer. */
    val canHurry: Boolean get() = shared == null

    private fun setHurry(on: Boolean) {
        hurry.value = on
        mutable.update { it.copy(hurrying = on) }
    }

    /** Waits [millis]; much less when the player is in a hurry, and a wait that is on goes short as soon as they are. */
    private suspend fun hold(millis: Long) {
        if (millis <= 0) return
        if (hurry.value) {
            delay(millis / HURRY_FACTOR)
        } else {
            withTimeoutOrNull(millis) { hurry.first { it } }
        }
    }

    /** Removes the illegal-move notice. */
    fun dismissViolation() = mutable.update { it.copy(violation = null) }

    protected fun explainViolation(code: String) = mutable.update { it.copy(violation = code) }

    /** From the end-of-hand window to the next hand. */
    fun proceed() {
        if (mutable.value.pause == null) return
        hurry.value = false
        mutable.update { it.copy(pause = null, events = emptyList(), hurrying = false) }
        if (shared != null) {
            read.trySend(Unit)
        } else {
            enqueue { drive() }
        }
    }

    /**
     * Advice: the move the Champion would make with the same information. It cannot see others' cards, like every
     * opponent.
     */
    fun requestAdvice() {
        val ui = mutable.value
        // Against other people there is no adviser.
        if (shared != null || !ui.myTurn || ui.advising) return
        val view = ui.view ?: return
        advisor = viewModelScope.launch {
            mutable.update { it.copy(advising = true) }
            try {
                val champion = game.adviser()
                val random = SplitMix64(seed xor (saved * 7_919L))
                val advice = think { cancelled ->
                    champion.decide(view, ThinkingBudget(maxTimeMillis = 1_500, cancelled = cancelled), random)
                }
                mutable.update { it.copy(advice = advice, violation = null) }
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
}

/** How many times shorter the computer's waits are when the player is in a hurry. */
private const val HURRY_FACTOR = 8L

/** The longest a computer thinks over a move when the player is in a hurry. */
private const val HURRIED_THINKING_MILLIS = 300L
