package io.github.lwb89dev.circolo.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** La mossa mostrata sul tavolo prima che la vista passi allo stato successivo. */
data class ShownMove<A, E, O>(val seat: Int, val action: A, val events: List<E>, val before: O)

data class TableUi<A, E, O>(
    val loading: Boolean = true,
    /** La partita salvata non c'è o non si può rileggere. */
    val corrupted: Boolean = false,
    val setup: TableSetup? = null,
    val view: O? = null,
    /** Solo nelle partite a carte scoperte. */
    val openHands: List<List<Card>>? = null,
    val shown: ShownMove<A, E, O>? = null,
    /** Posto che sta pensando. */
    val thinking: Int? = null,
    /** Una mossa è confermata e si sta salvando: non se ne accettano altre. */
    val busy: Boolean = false,
    /** Gli eventi dell'ultima azione applicata, per gli avvisi. */
    val events: List<E> = emptyList(),
    /** Distribuzioni fatte da quando il tavolo è aperto. */
    val deals: Int = 0,
    /** Fine mano in attesa che il giocatore prosegua. */
    val pause: List<E>? = null,
    val finished: Boolean = false,
    /** Chi deve agire (-1: mazziere o nessuno). */
    val turn: Int = -1,
    /** Codice di una mossa rifiutata, da spiegare. */
    val violation: String? = null,
    /** Mossa suggerita al giocatore. */
    val advice: A? = null,
    val advising: Boolean = false,
) {
    val myTurn: Boolean
        get() = view != null && turn == HUMAN_SEAT && shown == null && pause == null && !busy
}

/**
 * Conduce una partita: applica le azioni alle regole, le salva una per una,
 * fa muovere il computer fuori dal thread principale. Comune a tutti i giochi;
 * ogni gioco la estende per le proprie azioni (selezione delle carte e così via).
 *
 * La sottoclasse chiama [start] alla fine del proprio costruttore.
 *
 * @param launch impostazioni di una partita nuova, o `null` per riprendere quella salvata
 */
open class TableViewModel<S : Any, A : Any, E : Any, O : Any>(
    protected val game: TableGame<S, A, E, O>,
    private val store: GameStore,
    private val launch: TableSetup?,
    private val pace: () -> Long = { 800L },
    protected val thinkingDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val seeds: () -> Long = { SecureRandom().nextLong() },
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val mutable = MutableStateFlow(TableUi<A, E, O>())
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

    fun start() {
        check(driver == null) { "partita già avviata" }
        driver = viewModelScope.launch {
            yield() // lascia finire la costruzione della sottoclasse
            open()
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
        agent = game.agent(Difficulty.ofLevel(setup.difficulty))
        // Partita ripresa tra una mano e l'altra: si ripropone il riepilogo.
        val pending = if (match.actor !is Actor.Player) lastEvents()?.takeIf(game::pauses) else null
        mutable.value = TableUi(loading = false, setup = setup, pause = pending)
        show(pending.orEmpty())
        // Processo terminato dopo l'ultima mossa ma prima di archiviare l'esito.
        if (match.actor == Actor.Nobody) record()
        drive()
    }

    private suspend fun restore(): Boolean {
        val savedMatch = store.load(game.gameId) ?: return false
        val entity = savedMatch.match
        matchId = entity.id
        return try {
            check(entity.rulesId == game.rules.rulesId) { "regolamento diverso" }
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

    /** Gli eventi dell'ultima azione del registro, ricostruiti rigiocandolo. */
    private fun lastEvents(): List<E>? {
        val log = match.log
        if (log.isEmpty()) return null
        val replay = Match(game.rules, game.initialState(setup.config), log.dropLast(1))
        return (replay.submit(log.last()) as? Outcome.Accepted)?.events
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

    /** Fa avanzare la partita finché non tocca al giocatore o serve una conferma. */
    private suspend fun drive() {
        while (true) {
            if (mutable.value.pause != null) return
            when (val actor = match.actor) {
                Actor.Dealer -> {
                    delay(pace() / 2)
                    val outcome = match.dealWith(SeededDeckAuthority(seed)) as? Outcome.Accepted ?: return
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
        val action = think { cancelled ->
            agent.decide(observation, ThinkingBudget(maxTimeMillis = 3_000, cancelled = cancelled), random)
        }
        delay(pace() / 2)
        perform(seat, action)
    }

    /** Calcolo fuori dal thread principale, interrompibile. */
    protected suspend fun <T> think(block: (cancelled: () -> Boolean) -> T): T = withContext(thinkingDispatcher) {
        val job = coroutineContext.job
        block { !job.isActive }
    }

    /** Applica una mossa: prima si salva, poi la si mostra. */
    private suspend fun perform(seat: Int, action: A) {
        val before = game.rules.observe(match.state, HUMAN_SEAT)
        val outcome = match.submit(action)
        if (outcome is Outcome.Rejected) {
            mutable.update { it.copy(violation = outcome.violation.code, thinking = null, busy = false) }
            return
        }
        persist()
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
        delay((pace() * game.holdFactor(events)).toLong())
        if (game.pauses(events)) mutable.update { it.copy(pause = events) }
        show(events)
        if (match.actor == Actor.Nobody) record()
    }

    private suspend fun persist() {
        val log = match.log
        val time = now()
        // Il tempo di gioco ignora le lunghe pause con il telefono posato sul tavolo.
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

    // --- Azioni del giocatore ------------------------------------------------

    /** Mossa del giocatore; se non è ammessa viene solo spiegata, senza penalità. */
    fun play(action: A) {
        if (!mutable.value.myTurn) return
        advisor?.cancel()
        // Subito, non dopo il salvataggio: un doppio tocco non deve passare.
        mutable.update { it.copy(busy = true, violation = null) }
        enqueue {
            perform(HUMAN_SEAT, action)
            drive()
        }
    }

    /** Toglie l'avviso di mossa non ammessa. */
    fun dismissViolation() = mutable.update { it.copy(violation = null) }

    protected fun explainViolation(code: String) = mutable.update { it.copy(violation = code) }

    /** Dalla finestra di fine mano alla successiva. */
    fun proceed() {
        if (mutable.value.pause == null) return
        mutable.update { it.copy(pause = null, events = emptyList()) }
        enqueue { drive() }
    }

    /**
     * Consiglio: la mossa che farebbe il Campione con le stesse informazioni.
     * Non vede le carte altrui, come ogni avversario.
     */
    fun requestAdvice() {
        val ui = mutable.value
        if (!ui.myTurn || ui.advising) return
        val view = ui.view ?: return
        advisor = viewModelScope.launch {
            mutable.update { it.copy(advising = true) }
            try {
                val champion = game.agent(Difficulty.CHAMPION)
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

    /** Abbandona: la partita viene cancellata e non entra nelle statistiche. */
    fun abandon(then: () -> Unit) {
        driver?.cancel()
        advisor?.cancel()
        viewModelScope.launch {
            store.discard(matchId)
            then()
        }
    }
}
