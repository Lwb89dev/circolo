package io.github.lwb89dev.circolo.feature.online

import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.multiplayer.Bot
import io.github.lwb89dev.circolo.multiplayer.GuestPhase
import io.github.lwb89dev.circolo.multiplayer.GuestTable
import io.github.lwb89dev.circolo.multiplayer.HostTable
import io.github.lwb89dev.circolo.multiplayer.TableStep
import io.github.lwb89dev.circolo.nostr.Nip19
import io.github.lwb89dev.circolo.table.SharedRole
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.SharedUpdate
import io.github.lwb89dev.circolo.table.TableSetup
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One place at the table, as the waiting room and the table show it. */
data class SeatView(
    /** The name its player gave, if any. */
    val name: String? = null,
    /** The player's public key, shortened. */
    val key: String? = null,
    val computer: Boolean = false,
    /** Not heard from for a while. */
    val away: Boolean = false,
) {
    val taken: Boolean get() = key != null || computer
}

data class RoomState(
    val seats: List<SeatView> = emptyList(),
    val me: Int = 0,
    /** Cards are on the table. */
    val started: Boolean = false,
    val over: Boolean = false,
    /** Still waiting for the first word from the host. */
    val connecting: Boolean = false,
    /** Why the host gave no seat. */
    val refusal: String? = null,
    /** The host closed the table. */
    val closed: Boolean = false,
    val hostSilent: Boolean = false,
    val clockWrong: Boolean = false,
) {
    val full: Boolean get() = seats.isNotEmpty() && seats.all { it.taken }
}

private fun shortKey(publicKey: String): String = Nip19.encodePublicKey(publicKey).let { it.take(10) + "…" + it.takeLast(4) }

private fun seatViews(players: List<String?>, names: List<String?>, bots: List<Boolean>, away: List<Boolean>): List<SeatView> =
    players.indices.map { seat ->
        val computer = bots.getOrNull(seat) == true
        SeatView(
            name = names.getOrNull(seat).takeUnless { computer },
            key = players[seat]?.takeUnless { computer }?.let(::shortKey),
            computer = computer,
            away = away.getOrNull(seat) == true,
        )
    }

/**
 * A table this app is at, as host or as guest. It lives as long as the app, not as long as a screen: leaving the
 * screen, for instance to send the invite, does not close the table.
 */
sealed class TableSession<S : Any, A : Any, E : Any, O : Any>(
    val spec: OnlineSpec<S, A, E, O>,
    val role: SharedRole,
    val nearby: Boolean,
) : SharedTable<A, E, O> {
    /** Different for every session: what screens key their state on. */
    val id: Long = SecureRandom().nextLong()

    /** The link that invites others; empty for a guest. */
    abstract val invite: String

    /** Set by [TableSessions]: called once this session has left its table. */
    internal var onLeft: () -> Unit = {}

    protected val room = MutableStateFlow(RoomState())
    val state: StateFlow<RoomState> = room.asStateFlow()

    protected val steps = MutableSharedFlow<TableStep<E, O>>(replay = 1, extraBufferCapacity = 256)
    protected val refusals = MutableSharedFlow<String>(extraBufferCapacity = 16)

    override val me: Int get() = room.value.me

    override val updates: Flow<SharedUpdate<E, O>>
        get() = merge(
            steps.map<TableStep<E, O>, SharedUpdate<E, O>> {
                SharedUpdate.Step(it.match, it.seq, it.by, it.events, it.observation, it.turn, it.over)
            },
            refusals.map<String, SharedUpdate<E, O>> { SharedUpdate.Rejected(it) },
        )

    /** The app is back on screen: make sure the connections are alive. */
    abstract fun refresh()
}

/** With every value written out: the screens and the choice of deck need the ones left at their default too. */
private val complete = Json { encodeDefaults = true }

/** The configuration the game itself reports, to set up a guest's table. */
private fun <O : Any> configOf(spec: OnlineSpec<*, *, *, O>, observation: O): JsonElement =
    spec.publicConfig?.invoke(observation) ?: (complete.encodeToJsonElement(spec.game.observationSerializer, observation) as JsonObject).getValue("config")

class HostSession<S : Any, A : Any, E : Any, O : Any> internal constructor(
    spec: OnlineSpec<S, A, E, O>,
    private val table: HostTable<S, A, E, O>,
    override val invite: String,
    initialSetup: TableSetup,
    private var initialConfig: JsonElement,
    private val relays: List<String>,
    private val scope: CoroutineScope,
    private val thinking: CoroutineDispatcher,
    nearby: Boolean,
    private val keep: (KeptTable?) -> Unit,
) : TableSession<S, A, E, O>(spec, SharedRole.HOST, nearby) {

    override var setup: TableSetup = initialSetup
        private set

    private val random = SecureRandom()

    /** The table was closed for good: nothing more is to be kept. */
    @Volatile
    private var gone = false

    init {
        scope.launch {
            table.status.collect { status ->
                room.value = RoomState(
                    seats = seatViews(status.players, status.names, status.bots, status.away),
                    me = 0,
                    started = status.started,
                    over = status.over,
                    clockWrong = status.clockWrong,
                )
            }
        }
        scope.launch { table.steps.collect { steps.emit(it) } }
        if (!nearby) scope.launch {
            table.remember.collect { memory ->
                if (memory != null && !gone) keep(KeptTable.Hosting(spec.gameId, setup, initialConfig, relays, memory))
            }
        }
    }

    private fun computer(): Bot<O, A> {
        val agent = spec.computer(setup.difficulty)
        val dice = SplitMix64(random.nextLong())
        return Bot { observation ->
            withContext(thinking) {
                val job = coroutineContext.job
                agent.decide(observation, ThinkingBudget(maxTimeMillis = 2_000, cancelled = { !job.isActive }), dice)
            }
        }
    }

    suspend fun addComputer(seat: Int) {
        table.setBot(seat, computer())
    }

    suspend fun removeComputer(seat: Int) {
        table.setBot(seat, null)
    }

    /** Takes a player's seat away before the start. */
    suspend fun removePlayer(seat: Int) {
        table.remove(seat)
    }

    suspend fun fillWithComputers() {
        state.value.seats.forEachIndexed { seat, view -> if (!view.taken) addComputer(seat) }
    }

    /** Gives back to the computer the seats that were its own before the app was closed. */
    internal suspend fun restoreComputers(seats: List<Boolean>) {
        seats.forEachIndexed { seat, computer -> if (computer) addComputer(seat) }
    }

    suspend fun start(): Boolean = table.start()

    /** Lets the computer play for somebody who is away, until they are back. */
    suspend fun takeOver(seat: Int) = addComputer(seat)

    suspend fun rematch(): Boolean {
        if (!state.value.over) return false
        val config = spec.prepare(setup.config, random.nextLong())
        // Kept before dealing: whatever is saved from here on belongs to the new game.
        val previous = initialConfig
        initialConfig = config
        val done = table.restart(spec.initialState(config))
        if (!done) initialConfig = previous
        return done
    }

    override suspend fun submit(action: A): String? = table.play(action)?.code

    override suspend fun leave() {
        gone = true
        table.close()
        if (!nearby) keep(null)
        onLeft()
    }

    override fun refresh() = table.refresh()

    /** Leaves the relays but keeps the table, to take it up again later. */
    internal fun suspendTable() = table.suspend()
}

class GuestSession<S : Any, A : Any, E : Any, O : Any> internal constructor(
    spec: OnlineSpec<S, A, E, O>,
    private val table: GuestTable<A, E, O>,
    private val link: String,
    private val deckFor: (config: JsonElement) -> String,
    private val scope: CoroutineScope,
    nearby: Boolean,
    private val keep: (KeptTable?) -> Unit,
) : TableSession<S, A, E, O>(spec, SharedRole.GUEST, nearby) {

    /**
     * This table is the one kept. Only once seated: an invite that leads nowhere must not erase the table kept
     * before it.
     */
    @Volatile
    private var kept = false

    private fun remember(table: KeptTable?) {
        if (table == null && !kept) return
        kept = table != null
        keep(table)
    }

    override val invite: String = ""

    private var chosen: TableSetup? = null

    /** Ready once the first state arrived, which is when the room says the game has started. */
    override val setup: TableSetup get() = requireNotNull(chosen) { "the game has not started" }

    init {
        scope.launch {
            table.status.collect { status ->
                if (!nearby) when (status.phase) {
                    GuestPhase.LOBBY, GuestPhase.PLAYING -> if (!kept) remember(KeptTable.Joined(spec.gameId, link))
                    GuestPhase.CLOSED, GuestPhase.REFUSED -> remember(null)
                    GuestPhase.JOINING -> Unit
                }
                val observation = status.observation
                if (observation != null && chosen == null) {
                    val config = configOf(spec, observation)
                    chosen = TableSetup(difficulty = 1, deckId = deckFor(config), players = status.players.size, config = config)
                }
                room.value = RoomState(
                    seats = seatViews(status.players, status.names, status.bots, status.away),
                    me = status.seat ?: 0,
                    started = status.phase == GuestPhase.PLAYING,
                    over = status.over,
                    connecting = status.phase == GuestPhase.JOINING,
                    refusal = status.refusal,
                    closed = status.phase == GuestPhase.CLOSED,
                    hostSilent = status.silent,
                    clockWrong = status.clockWrong,
                )
            }
        }
        scope.launch { table.steps.collect { steps.emit(it) } }
        scope.launch { table.rejections.collect { refusals.emit(it) } }
    }

    override suspend fun submit(action: A): String? = if (table.play(action)) null else NOT_SENT

    override suspend fun leave() {
        table.leave()
        remember(null)
        onLeft()
    }

    override fun refresh() = table.refresh()

    internal fun closeTable() = table.close()

    companion object {
        /** The previous move has not been answered yet, or the table is not playing. */
        const val NOT_SENT = "online.not-sent"
    }
}
