package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.nostr.Filter
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.NostrSigner
import io.github.lwb89dev.circolo.nostr.RelayConnector
import io.github.lwb89dev.circolo.nostr.RelayPool
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

enum class GuestPhase { JOINING, LOBBY, PLAYING, REFUSED, CLOSED }

data class GuestStatus<O>(
    val phase: GuestPhase = GuestPhase.JOINING,
    val seat: Int? = null,
    /** The account public key of each seat. */
    val players: List<String?> = emptyList(),
    /** The account of the host, as its claim proves. */
    val host: String? = null,
    val seq: Int = 0,
    val observation: O? = null,
    /** A move was sent and not answered yet. */
    val pending: Boolean = false,
    /** Why the last move was not done. */
    val rejection: String? = null,
    /** Why there is no seat. */
    val refusal: String? = null,
)

/**
 * A guest at a table: sends what it wants to do and shows what the host lets it see. Relays lose messages, so it
 * repeats what is not answered and asks again for the state when the table has been silent for a while.
 */
class GuestTable<A : Any, O : Any>(
    private val game: OnlineGame<*, A, *, O>,
    private val invite: TableInvite,
    private val account: NostrSigner,
    private val connector: RelayConnector,
    private val scope: CoroutineScope,
    private val session: SessionKey = SessionKey(),
    private val now: () -> Long = ::unixNow,
) {
    private val inbox = Channel<() -> Unit>(Channel.UNLIMITED)
    private var claim = ""
    private var pending: TableMessage.Action? = null
    private var quiet = 0
    private var pool: RelayPool? = null
    private var worker: Job? = null
    private var clock: Job? = null

    private val state = MutableStateFlow(GuestStatus<O>())
    val status: StateFlow<GuestStatus<O>> = state.asStateFlow()

    /** Asks for a seat. `false` if the invite is for another rule set or the account declined to sign. */
    suspend fun join(): Boolean {
        check(worker == null) { "already joining" }
        if (invite.rules != game.rules.rulesId) return false
        val draft = SeatClaim.draft(account.publicKey, invite.table, invite.host, session.publicKey, now())
        val signed = account.sign(draft)?.toJson() ?: return false
        if (SeatClaim.verify(signed, invite.table, invite.host, session.publicKey, now()) != account.publicKey) return false
        claim = signed
        worker = scope.launch { for (task in inbox) task() }
        pool = RelayPool(
            connector,
            invite.relays,
            Filter(kinds = listOf(TableProtocol.MESSAGE_KIND), authors = listOf(invite.host), to = listOf(session.publicKey)),
            scope,
        ) { event -> inbox.trySend { receive(event) } }.also { it.start() }
        send(TableMessage.Join(claim, invite.secret))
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
            val message = TableMessage.Action(randomHex(8), current.seq, Json.encodeToJsonElement(game.actionSerializer, action))
            pending = message
            state.update { it.copy(pending = true, rejection = null) }
            send(message)
            true
        }
    }

    suspend fun leave() {
        command(Unit) { send(TableMessage.Leave) }
        close()
    }

    /** Leaves the relays without telling anyone. */
    fun close() {
        clock?.cancel()
        pool?.close()
        inbox.close()
    }

    private suspend fun <T> command(whenClosed: T, block: () -> T): T {
        val result = CompletableDeferred<T>()
        // A failure goes to whoever asked, and the table keeps listening.
        if (worker == null || !inbox.trySend { result.completeWith(runCatching(block)) }.isSuccess) return whenClosed
        return result.await()
    }

    private fun tick() {
        quiet++
        val unanswered = pending
        when (state.value.phase) {
            GuestPhase.JOINING -> send(TableMessage.Join(claim, invite.secret))
            GuestPhase.LOBBY, GuestPhase.PLAYING ->
                if (unanswered != null) send(unanswered) else if (quiet >= QUIET_TICKS) send(TableMessage.Sync)
            GuestPhase.REFUSED, GuestPhase.CLOSED -> close()
        }
    }

    private fun receive(event: NostrEvent) {
        if (event.pubkey != invite.host) return
        val message = session.open(invite.table, event) ?: return
        val current = state.value
        if (current.phase == GuestPhase.CLOSED || current.phase == GuestPhase.REFUSED) return
        quiet = 0
        when (message) {
            is TableMessage.Lobby -> lobby(message)
            is TableMessage.State -> table(message)
            is TableMessage.Rejected -> if (message.id == pending?.id) {
                pending = null
                state.update { it.copy(pending = false, rejection = message.code) }
            }
            // A late answer to a repeated request means nothing once seated.
            is TableMessage.Refused -> if (current.phase == GuestPhase.JOINING) {
                state.update { it.copy(phase = GuestPhase.REFUSED, refusal = message.reason) }
            }
            TableMessage.Closed -> state.update { it.copy(phase = GuestPhase.CLOSED, pending = false) }
            else -> Unit
        }
    }

    private fun hostAccount(claim: String): String? =
        state.value.host ?: SeatClaim.verify(claim, invite.table, invite.host, invite.host, now = null)

    private fun lobby(message: TableMessage.Lobby) {
        if (state.value.phase == GuestPhase.PLAYING || message.rules != game.rules.rulesId) return
        val host = hostAccount(message.host) ?: return
        state.update { it.copy(phase = GuestPhase.LOBBY, seat = message.seat, players = message.players, host = host) }
    }

    private fun table(message: TableMessage.State) {
        val current = state.value
        if (current.phase == GuestPhase.PLAYING && message.seq < current.seq) return
        val host = hostAccount(message.host) ?: return
        val observation = try {
            Json.decodeFromJsonElement(game.observationSerializer, message.observation)
        } catch (_: SerializationException) {
            return
        } catch (_: IllegalArgumentException) {
            return
        }
        if (message.answers != null && message.answers == pending?.id) pending = null
        state.update {
            it.copy(
                phase = GuestPhase.PLAYING,
                seat = message.seat,
                players = message.players,
                host = host,
                seq = message.seq,
                observation = observation,
                pending = pending != null,
            )
        }
    }

    private fun send(message: TableMessage) {
        pool?.publish(session.seal(invite.table, message, invite.host, now()))
    }

    companion object {
        const val TICK_MILLIS = 4_000L

        /** Ticks of silence after which the state is asked for again. */
        const val QUIET_TICKS = 3
    }
}
