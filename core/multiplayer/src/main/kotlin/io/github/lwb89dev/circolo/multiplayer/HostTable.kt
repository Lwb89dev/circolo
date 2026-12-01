package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.DeckAuthority
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

data class HostStatus<O>(
    /** The account public key of each seat, or `null` while it is free. Seat 0 is the host's. */
    val players: List<String?>,
    val started: Boolean = false,
    /** Actions applied since the start, deals included. */
    val seq: Int = 0,
    /** What the host's seat may see. */
    val observation: O? = null,
    val over: Boolean = false,
)

/**
 * The host of a table: the trusted dealer. It holds the whole state, applies every action through the same rules
 * as a local game and tells each guest only what that seat may see.
 *
 * Everything happens on one coroutine of [scope], whatever thread a message or a call comes from.
 */
class HostTable<S : Any, A : Any, E : Any, O : Any>(
    private val game: OnlineGame<S, A, E, O>,
    private val initialState: S,
    private val seats: Int,
    private val relays: List<String>,
    private val account: NostrSigner,
    private val connector: RelayConnector,
    private val scope: CoroutineScope,
    private val deck: DeckAuthority = SecureDeckAuthority(),
    private val session: SessionKey = SessionKey(),
    private val now: () -> Long = ::unixNow,
) {
    private val tableId = randomHex(16)
    private val secret = randomHex(16)
    private val inbox = Channel<() -> Unit>(Channel.UNLIMITED)
    private val players = MutableList<String?>(seats) { null }

    /** The session key of each guest's seat. */
    private val guests = MutableList<String?>(seats) { null }

    /** Actions already done, by id, with the seat that sent them. */
    private val done = HashMap<String, Int>()
    private var match: Match<S, A, E, O>? = null
    private var claim = ""
    private var pool: RelayPool? = null
    private var worker: Job? = null

    /** The whole state, secrets included: for tests only. */
    internal val wholeState: S? get() = match?.state

    private val state = MutableStateFlow(HostStatus<O>(List(seats) { null }))
    val status: StateFlow<HostStatus<O>> = state.asStateFlow()

    init {
        require(seats >= 2) { "a table needs at least two seats" }
    }

    /** Opens the table. `null` if the account declined to sign its claim. */
    suspend fun open(): TableInvite? {
        check(worker == null) { "the table is already open" }
        val draft = SeatClaim.draft(account.publicKey, tableId, session.publicKey, session.publicKey, now())
        val signed = account.sign(draft)?.toJson() ?: return null
        if (SeatClaim.verify(signed, tableId, session.publicKey, session.publicKey, now()) != account.publicKey) return null
        claim = signed
        players[0] = account.publicKey
        publishStatus()
        worker = scope.launch { for (task in inbox) task() }
        pool = RelayPool(
            connector,
            relays,
            Filter(kinds = listOf(TableProtocol.MESSAGE_KIND), to = listOf(session.publicKey)),
            scope,
        ) { event -> inbox.trySend { receive(event) } }.also { it.start() }
        return TableInvite(session.publicKey, tableId, secret, relays, game.rules.rulesId)
    }

    /** Deals the first hand. `false` while a seat is free, or if the game has already started. */
    suspend fun start(): Boolean = command(false) {
        if (match != null || players.any { it == null }) {
            false
        } else {
            match = Match(game.rules, initialState)
            broadcast()
            dealWhileDealerToMove()
            true
        }
    }

    /** The host's own move. `null` when done. */
    suspend fun play(action: A): RuleViolation? = command(RuleViolation("closed")) {
        val violation = perform(0, action, Json.encodeToJsonElement(game.actionSerializer, action))
        if (violation == null) {
            broadcast()
            dealWhileDealerToMove()
        }
        violation
    }

    /** Tells the guests and leaves the relays. */
    suspend fun close() {
        command(Unit) { guests.filterNotNull().forEach { send(it, TableMessage.Closed) } }
        pool?.close()
        inbox.close()
    }

    private suspend fun <T> command(whenClosed: T, block: () -> T): T {
        val result = CompletableDeferred<T>()
        // A failure goes to whoever asked, and the table keeps listening.
        if (worker == null || !inbox.trySend { result.completeWith(runCatching(block)) }.isSuccess) return whenClosed
        return result.await()
    }

    private fun receive(event: NostrEvent) {
        val message = session.open(tableId, event) ?: return
        val from = event.pubkey
        if (message is TableMessage.Join) return join(from, message)
        // Anything else counts only from a seated key.
        val seat = guests.indexOf(from).takeIf { it > 0 } ?: return
        when (message) {
            is TableMessage.Action -> act(seat, message)
            TableMessage.Sync -> sendCurrent(seat)
            TableMessage.Leave -> leave(seat)
            else -> Unit
        }
    }

    private fun join(from: String, request: TableMessage.Join) {
        fun refuse(reason: String) = send(from, TableMessage.Refused(reason))
        if (request.secret != secret) return refuse(Refusal.SECRET)
        val who = SeatClaim.verify(request.claim, tableId, session.publicKey, from, now()) ?: return refuse(Refusal.CLAIM)
        val held = guests.indexOf(from)
        // One key speaks for one account, and the host's seat is not to be taken.
        if (who == account.publicKey || (held >= 0 && players[held] != who)) return refuse(Refusal.CLAIM)
        var seat = players.indexOf(who)
        if (seat < 0) {
            if (match != null) return refuse(Refusal.STARTED)
            seat = players.indexOf(null)
            if (seat < 0) return refuse(Refusal.FULL)
            players[seat] = who
        }
        // The same account with a new key takes its seat back: its app may have restarted.
        guests[seat] = from
        publishStatus()
        if (match == null) sendLobby() else sendCurrent(seat)
    }

    private fun leave(seat: Int) {
        guests[seat] = null
        // Once the cards are dealt the seat is kept: the same account may come back.
        if (match == null) {
            players[seat] = null
            publishStatus()
            sendLobby()
        }
    }

    private fun act(seat: Int, request: TableMessage.Action) {
        val match = match ?: return
        val to = guests[seat] ?: return
        fun reject(code: String) = send(to, TableMessage.Rejected(request.id, code))
        // Said again because the answer was lost: answer again, do nothing twice.
        if (done[request.id] == seat) return sendCurrent(seat, request.id)
        if (request.seq != match.log.size) {
            reject(ActionRejection.STALE)
            return sendCurrent(seat)
        }
        val action = try {
            Json.decodeFromJsonElement(game.actionSerializer, request.action)
        } catch (_: SerializationException) {
            return reject(ActionRejection.MALFORMED)
        } catch (_: IllegalArgumentException) {
            return reject(ActionRejection.MALFORMED)
        }
        val violation = perform(seat, action, request.action)
        if (violation != null) return reject(violation.code)
        done[request.id] = seat
        broadcast(seat to request.id)
        dealWhileDealerToMove()
    }

    private fun perform(seat: Int, action: A, encoded: JsonElement): RuleViolation? {
        val match = match ?: return RuleViolation("not-started")
        if (seatOf(encoded) != seat || match.actor != Actor.Player(seat)) return RuleViolation(ActionRejection.NOT_YOUR_TURN)
        return when (val outcome = match.submit(action)) {
            is Outcome.Rejected -> outcome.violation
            is Outcome.Accepted -> null
        }
    }

    private fun dealWhileDealerToMove() {
        val match = match ?: return
        while (match.actor == Actor.Dealer) {
            val outcome = match.dealWith(deck)
            check(outcome is Outcome.Accepted) { "the rules refused a deal: $outcome" }
            broadcast()
        }
    }

    private fun broadcast(answering: Pair<Int, String>? = null) {
        for (seat in 1 until seats) sendCurrent(seat, answering?.takeIf { it.first == seat }?.second)
        publishStatus()
    }

    private fun sendCurrent(seat: Int, answers: String? = null) {
        val to = guests[seat] ?: return
        val match = match
        if (match == null) {
            sendLobby()
            return
        }
        val observation = Json.encodeToJsonElement(game.observationSerializer, game.rules.observe(match.state, seat))
        send(to, TableMessage.State(seat, match.log.size, observation, claim, players.toList(), answers))
    }

    private fun sendLobby() {
        guests.forEachIndexed { seat, to ->
            if (to != null) send(to, TableMessage.Lobby(seat, game.rules.rulesId, seats, claim, players.toList()))
        }
    }

    private fun send(to: String, message: TableMessage) {
        pool?.publish(session.seal(tableId, message, to, now()))
    }

    private fun publishStatus() {
        val match = match
        state.value = HostStatus(
            players = players.toList(),
            started = match != null,
            seq = match?.log?.size ?: 0,
            observation = match?.let { game.rules.observe(it.state, 0) },
            over = match?.actor == Actor.Nobody,
        )
    }
}
