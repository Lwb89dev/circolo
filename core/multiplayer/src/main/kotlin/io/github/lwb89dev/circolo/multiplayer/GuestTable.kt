package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.nostr.Filter
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.NostrSigner
import io.github.lwb89dev.circolo.nostr.RelayConnector
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

enum class GuestPhase { JOINING, LOBBY, PLAYING, REFUSED, CLOSED }

data class GuestStatus<O>(
    val phase: GuestPhase = GuestPhase.JOINING,
    val seat: Int? = null,
    /** The account public key of each seat. */
    val players: List<String?> = emptyList(),
    val names: List<String?> = emptyList(),
    /** Seats the computer plays. */
    val bots: List<Boolean> = emptyList(),
    /** Seats whose player the host has not heard from for a while. */
    val away: List<Boolean> = emptyList(),
    /** The account of the host, as its claim proves. */
    val host: String? = null,
    val match: Int = 0,
    val seq: Int = 0,
    val observation: O? = null,
    val turn: Int? = null,
    val over: Boolean = false,
    /** A move was sent and not answered yet. */
    val pending: Boolean = false,
    /** Why the last move was not done. */
    val rejection: String? = null,
    /** Why there is no seat. */
    val refusal: String? = null,
    /** Nothing has come from the host for a long while. */
    val silent: Boolean = false,
    /** A relay refused a message because of its time: this device's clock is wrong. */
    val clockWrong: Boolean = false,
)

/**
 * A guest at a table: sends what it wants to do and shows what the host lets it see. Relays lose messages, so it
 * repeats what is not answered and asks again for the state when the table has been silent for a while.
 */
class GuestTable<A : Any, E : Any, O : Any>(
    private val game: OnlineGame<*, A, E, O>,
    private val invite: TableInvite,
    private val account: NostrSigner,
    private val connector: RelayConnector?,
    private val scope: CoroutineScope,
    private val session: SessionKey = SessionKey(),
    private val now: () -> Long = ::unixNow,
    name: String? = null,
    private val nearby: NearbyTransportFactory? = null,
) {
    private val name = cleanName(name)
    private val inbox = Channel<() -> Unit>(if (nearby == null) Channel.UNLIMITED else 64)
    private var claim = ""
    private var pending: TableMessage.Action? = null
    private var quiet = 0
    private var transport: TableTransport? = null
    private var worker: Job? = null
    private var clock: Job? = null

    private val state = MutableStateFlow(GuestStatus<O>())
    val status: StateFlow<GuestStatus<O>> = state.asStateFlow()

    private val changes = Channel<TableStep<E, O>>(Channel.UNLIMITED)

    /** Every new state of the game, in order. A state that was missed is skipped. One collector. */
    val steps: Flow<TableStep<E, O>> = changes.receiveAsFlow()

    private val refusals = Channel<String>(Channel.UNLIMITED)

    /** The code of every move the host did not do. One collector. */
    val rejections: Flow<String> = refusals.receiveAsFlow()

    /** Asks for a seat. `false` if the invite is for another rule set or the account declined to sign. */
    suspend fun join(): Boolean {
        check(worker == null) { "already joining" }
        if (invite.rules != game.rules.rulesId) return false
        val draft = SeatClaim.draft(account.publicKey, invite.table, invite.host, session.publicKey, now())
        val signed = account.sign(draft)?.toJson() ?: return false
        if (SeatClaim.verify(signed, invite.table, invite.host, session.publicKey, now()) != account.publicKey) return false
        claim = signed
        worker = scope.launch { for (task in inbox) task() }
        transport = nearby?.open(invite, session, scope, ::enqueue)
            ?: relayTransport(requireNotNull(connector), invite.relays, Filter(
                kinds = listOf(TableProtocol.MESSAGE_KIND), authors = listOf(invite.host), to = listOf(session.publicKey),
            ), scope, { reason ->
                if (refusedForItsTime(reason)) inbox.trySend { state.update { it.copy(clockWrong = true) } }
            }) { enqueue(it) }
        sendJoin()
        clock = scope.launch {
            while (isActive) {
                delay(TICK_MILLIS)
                inbox.trySend { tick() }
            }
        }
        return true
    }

    /** Sends a move. `false` if it is not the moment: not playing, or the previous move still unanswered. */
    suspend fun play(action: A): Boolean = command(false) {
        val current = state.value
        if (current.phase != GuestPhase.PLAYING || pending != null) {
            false
        } else {
            val encoded = Json.encodeToJsonElement(game.actionSerializer, action)
            val message = TableMessage.Action(randomHex(8), current.seq, encoded, current.match)
            pending = message
            state.update { it.copy(pending = true, rejection = null) }
            send(message)
            true
        }
    }

    /** For an app coming back to the screen: connections that died while it slept are made again. */
    fun refresh() {
        inbox.trySend {
            transport?.reconnect()
            if (state.value.phase == GuestPhase.JOINING) sendJoin() else send(TableMessage.Sync)
        }
    }

    suspend fun leave() {
        command(Unit) { send(TableMessage.Leave) }
        transport?.flush()
        close()
    }

    /** Leaves the relays without telling anyone. */
    fun close() {
        clock?.cancel()
        transport?.close()
        inbox.close()
        changes.close()
        refusals.close()
    }

    private suspend fun <T> command(whenClosed: T, block: () -> T): T {
        val running = worker ?: return whenClosed
        if (!running.isActive) return whenClosed
        val result = CompletableDeferred<T>(running)
        // A command waits for mailbox space. Remote traffic can be dropped and recovered by sync.
        try {
            inbox.send { result.completeWith(runCatching(block)) }
        } catch (_: ClosedSendChannelException) {
            result.cancel()
            return whenClosed
        } catch (cancelled: CancellationException) {
            result.cancel()
            throw cancelled
        }
        return result.await()
    }

    private fun sendJoin() = send(TableMessage.Join(claim, invite.secret, name))

    private fun tick() {
        quiet++
        val unanswered = pending
        when (state.value.phase) {
            GuestPhase.JOINING -> sendJoin()
            GuestPhase.LOBBY, GuestPhase.PLAYING -> {
                when {
                    unanswered != null -> send(unanswered)
                    quiet >= QUIET_TICKS -> send(TableMessage.Sync)
                }
                // The host may have lost track of which key this seat uses: say it again.
                if (quiet >= REJOIN_TICKS && quiet % REJOIN_TICKS == 0) sendJoin()
                if (quiet >= SILENT_TICKS) state.update { it.copy(silent = true) }
            }
            GuestPhase.REFUSED, GuestPhase.CLOSED -> close()
        }
    }

    private fun enqueue(event: NostrEvent): Boolean = inbox.trySend { receive(event) }.isSuccess

    private fun receive(event: NostrEvent) {
        if (event.pubkey != invite.host) return
        val message = session.open(invite.table, event) ?: return
        val current = state.value
        if (current.phase == GuestPhase.CLOSED || current.phase == GuestPhase.REFUSED) return
        quiet = 0
        if (current.silent) state.update { it.copy(silent = false) }
        when (message) {
            is TableMessage.Lobby -> lobby(message)
            is TableMessage.State -> table(message)
            is TableMessage.Rejected -> if (message.id == pending?.id) {
                pending = null
                state.update { it.copy(pending = false, rejection = message.code) }
                refusals.trySend(message.code)
            }
            // A late answer to a repeated request means nothing once seated; being removed does, before the start.
            is TableMessage.Refused -> if (
                current.phase == GuestPhase.JOINING || (current.phase == GuestPhase.LOBBY && message.reason == Refusal.REMOVED)
            ) {
                state.update { it.copy(phase = GuestPhase.REFUSED, refusal = message.reason) }
            }
            TableMessage.Closed -> state.update { it.copy(phase = GuestPhase.CLOSED, pending = false) }
            else -> Unit
        }
    }

    private fun hostAccount(claim: String): String? =
        state.value.host ?: SeatClaim.verify(claim, invite.table, invite.host, invite.host, now = null)

    private fun names(raw: List<String?>) = raw.map(::cleanName)

    private fun lobby(message: TableMessage.Lobby) {
        if (state.value.phase == GuestPhase.PLAYING || message.rules != game.rules.rulesId ||
            message.seats !in 2..MAX_SEATS || message.players.size != message.seats ||
            message.seat !in 1 until message.seats
        ) return
        val host = hostAccount(message.host) ?: return
        state.update {
            it.copy(
                phase = GuestPhase.LOBBY,
                seat = message.seat,
                players = message.players,
                names = names(message.names),
                bots = message.bots,
                host = host,
            )
        }
    }

    private fun table(message: TableMessage.State) {
        val current = state.value
        val first = current.observation == null
        // Games count from zero, and within one the actions applied only grow.
        if (!first && (message.match < current.match || (message.match == current.match && message.seq < current.seq))) return
        val host = hostAccount(message.host) ?: return
        if (!consistent(message)) return
        val observation: O
        val events: List<E>
        try {
            observation = Json.decodeFromJsonElement(game.observationSerializer, message.observation)
            events = message.events?.let { Json.decodeFromJsonElement(ListSerializer(game.eventSerializer), it) }.orEmpty()
        } catch (_: SerializationException) {
            return
        } catch (_: IllegalArgumentException) {
            return
        }
        if (message.answers != null && message.answers == pending?.id) pending = null
        val newer = first || message.match != current.match || message.seq != current.seq
        // A move sent for a state that has gone by will be refused or has been done: do not hold the player.
        if (newer && pending?.let { it.match != message.match || it.seq < message.seq } == true) pending = null
        state.update {
            it.copy(
                phase = GuestPhase.PLAYING,
                seat = message.seat,
                players = message.players,
                names = names(message.names),
                bots = message.bots,
                away = message.away,
                host = host,
                match = message.match,
                seq = message.seq,
                observation = observation,
                turn = message.turn,
                over = message.over,
                pending = pending != null,
            )
        }
        if (newer) {
            changes.trySend(TableStep(message.match, message.seq, message.by, events, observation, message.turn, message.over))
        }
    }

    /**
     * Whether a state holds together: the host is trusted with the cards, not with crashing the app by naming seats
     * that do not exist.
     */
    private fun consistent(message: TableMessage.State): Boolean {
        val seats = message.players.size
        val view = message.observation as? JsonObject ?: return false
        val table = (view["config"] as? JsonObject)?.get("players")
        return seats in 2..MAX_SEATS && message.seat in 0 until seats &&
            message.turn?.let { it in 0 until seats } != false &&
            message.by?.let { it in 0 until seats } != false &&
            (view["seat"] as? JsonPrimitive)?.intOrNull == message.seat &&
            (table == null || (table as? JsonPrimitive)?.intOrNull == seats)
    }

    private fun send(message: TableMessage) {
        transport?.publish(session.seal(invite.table, message, invite.host, now()))
    }

    companion object {
        /** Largest supported table, including Mercante in Fiera. */
        private const val MAX_SEATS = 8

        const val TICK_MILLIS = 4_000L

        /** Ticks of silence after which the state is asked for again. */
        const val QUIET_TICKS = 3

        /** Ticks of silence after which the seat is asked for again. */
        const val REJOIN_TICKS = 5

        /** Ticks of silence after which the host is shown as not answering. */
        const val SILENT_TICKS = 10
    }
}
