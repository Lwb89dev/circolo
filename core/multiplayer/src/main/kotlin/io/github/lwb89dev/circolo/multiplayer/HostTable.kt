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
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

data class HostStatus<O>(
    /** The account public key of each seat, or `null`. Seat 0 is the host's. */
    val players: List<String?>,
    val names: List<String?> = List(players.size) { null },
    /** Seats the computer plays. */
    val bots: List<Boolean> = List(players.size) { false },
    /** Seats whose player has not been heard from for a while. */
    val away: List<Boolean> = List(players.size) { false },
    val started: Boolean = false,
    /** Which game of the table, from zero. */
    val match: Int = 0,
    /** Actions applied since the start of that game, deals included. */
    val seq: Int = 0,
    /** What the host's seat may see. */
    val observation: O? = null,
    val turn: Int? = null,
    val over: Boolean = false,
    /** A relay refused a message because of its time: this device's clock is wrong. */
    val clockWrong: Boolean = false,
) {
    /** Every seat has somebody: the game can start. */
    val full: Boolean get() = players.indices.all { players[it] != null || bots[it] }
}

/** The computer at a seat: it is told only what the seat may see. */
fun interface Bot<O, A> {
    suspend fun decide(observation: O): A
}

/**
 * All a host needs to carry on after the app was closed. It holds the table's secrets, the deck included: it must
 * be kept as safely as a key.
 */
@Serializable
data class HostMemory(
    val table: String,
    val secret: String,
    val sessionSecret: String,
    val claim: String,
    val players: List<String?>,
    val names: List<String?>,
    /** The session key of each guest's seat, and when it was said. */
    val guests: List<String?>,
    val joinedAt: List<Long>,
    val bots: List<Boolean>,
    /** Seats the computer holds for a player who is away. */
    val takenOver: List<Boolean>,
    val match: Int,
    val started: Boolean,
    val log: List<JsonElement>,
    /** Accounts the host removed from the waiting room. */
    val removed: List<String> = emptyList(),
) {
    override fun toString(): String = "HostMemory(<redacted>)"
}

/**
 * The host of a table: the trusted dealer. It holds the whole state, applies every action through the same rules
 * as a local game and tells each guest only what that seat may see.
 *
 * Everything happens on one coroutine of [scope], whatever thread a message or a call comes from.
 *
 * @param memory carries on a table that was already open, instead of making a new one
 * @param botPaceMillis how long the computer takes, so that its moves can be followed
 */
class HostTable<S : Any, A : Any, E : Any, O : Any>(
    private val game: OnlineGame<S, A, E, O>,
    private var initialState: S,
    private val seats: Int,
    private val relays: List<String>,
    private val account: NostrSigner,
    private val connector: RelayConnector?,
    private val scope: CoroutineScope,
    private val deck: DeckAuthority = SecureDeckAuthority(),
    session: SessionKey? = null,
    private val now: () -> Long = ::unixNow,
    name: String? = null,
    private val memory: HostMemory? = null,
    private val botPaceMillis: Long = BOT_PACE_MILLIS,
    private val nearby: NearbyTransportFactory? = null,
) {
    private val session = session ?: memory?.let { SessionKey(it.sessionSecret) } ?: SessionKey()
    private val tableId = memory?.table ?: randomHex(16)
    private val secret = memory?.secret ?: randomHex(16)
    private val inbox = Channel<() -> Unit>(if (nearby == null) Channel.UNLIMITED else 64)
    private val players = MutableList<String?>(seats) { memory?.players?.getOrNull(it) }
    private val names = MutableList(seats) { memory?.names?.getOrNull(it) }

    /** The session key of each guest's seat, and the time of the message that gave it. */
    private val guests = MutableList(seats) { memory?.guests?.getOrNull(it) }
    private val joinedAt = LongArray(seats) { memory?.joinedAt?.getOrNull(it) ?: 0 }

    /** When each guest was last heard; 0 for never since this host started listening. */
    private val heard = LongArray(seats)
    private val away = BooleanArray(seats)
    private val bots = MutableList<Bot<O, A>?>(seats) { null }

    /** Seats given to the computer by [memory]: they wait for [setBot]. */
    private val botSeats = BooleanArray(seats) { memory?.bots?.getOrNull(it) == true }
    private val takenOver = BooleanArray(seats) { memory?.takenOver?.getOrNull(it) == true }

    /** Accounts that were removed and are not seated again at this table. */
    private val removed = HashSet(memory?.removed.orEmpty())
    private var thinking = false

    /** Actions already done in this game, by id, with the seat that sent them. */
    private val done = HashMap<String, Int>()
    private var match: Match<S, A, E, O>? = null
    private var number = memory?.match ?: 0
    private var lastBy: Int? = null
    private var lastEvents: JsonElement? = null
    private var claim = memory?.claim.orEmpty()
    private var transport: TableTransport? = null
    private var worker: Job? = null
    private var clock: Job? = null
    private var clockWrong = false
    private var closed = false

    /** The whole state, secrets included: for tests only. */
    internal val wholeState: S? get() = match?.state

    private val state = MutableStateFlow(HostStatus<O>(List(seats) { null }))
    val status: StateFlow<HostStatus<O>> = state.asStateFlow()

    private val changes = Channel<TableStep<E, O>>(Channel.UNLIMITED)

    /** Every state of the game as seat 0 sees it, in order. One collector. */
    val steps: Flow<TableStep<E, O>> = changes.receiveAsFlow()

    private val kept = MutableStateFlow<HostMemory?>(null)

    /** What to save so that the table survives the app being closed. */
    val remember: StateFlow<HostMemory?> = kept.asStateFlow()

    private val name = cleanName(name)

    init {
        require(seats >= 2) { "a table needs at least two seats" }
        require(memory == null || memory.players.size == seats) { "the saved table has other seats" }
    }

    /**
     * Opens the table, or opens it again. `null` if the account declined to sign its claim.
     *
     * @throws io.github.lwb89dev.circolo.engine.ReplayException if the saved game does not fit these rules
     */
    suspend fun open(): TableInvite? {
        check(worker == null) { "the table is already open" }
        if (memory == null) {
            val draft = SeatClaim.draft(account.publicKey, tableId, session.publicKey, session.publicKey, now())
            val signed = account.sign(draft)?.toJson() ?: return null
            if (SeatClaim.verify(signed, tableId, session.publicKey, session.publicKey, now()) != account.publicKey) return null
            claim = signed
            players[0] = account.publicKey
            names[0] = name
        } else {
            if (SeatClaim.verify(claim, tableId, session.publicKey, session.publicKey, now = null) != players[0]) return null
            if (memory.started) restore(memory.log)
        }
        publish()
        worker = scope.launch { for (task in inbox) task() }
        val invite = TableInvite(session.publicKey, tableId, secret, relays, game.rules.rulesId)
        transport = nearby?.open(invite, session, scope, ::enqueue)
            ?: relayTransport(requireNotNull(connector), relays, Filter(
                kinds = listOf(TableProtocol.MESSAGE_KIND), to = listOf(session.publicKey),
            ), scope, { reason ->
                if (refusedForItsTime(reason)) inbox.trySend { refusedClock() }
            }) { enqueue(it) }
        clock = scope.launch {
            while (isActive) {
                delay(TICK_MILLIS)
                inbox.trySend { watch() }
            }
        }
        // Guests of a table that was open are told where things stand without having to ask.
        if (memory != null) inbox.trySend { broadcast() }
        return invite
    }

    private fun restore(log: List<JsonElement>) {
        val actions = log.map { Json.decodeFromJsonElement(game.actionSerializer, it) }
        val restored = Match(game.rules, initialState, actions)
        match = restored
        emit(restored)
    }

    /**
     * Gives [seat] to the computer, or takes it back with `null`. Before the start it fills an empty seat; during
     * the game it also stands in for a player who is away, until they are heard again.
     */
    suspend fun setBot(seat: Int, bot: Bot<O, A>?): Boolean = command(false) {
        if (seat !in 1 until seats) return@command false
        if (bot == null) {
            bots[seat] = null
            botSeats[seat] = false
            takenOver[seat] = false
        } else {
            val restoring = botSeats[seat] && bots[seat] == null
            // A seated guest who has not started keeps the seat: only somebody who is away is stood in for.
            if (!restoring && match == null && players[seat] != null) return@command false
            bots[seat] = bot
            botSeats[seat] = true
            if (!restoring) takenOver[seat] = players[seat] != null
            away[seat] = false
        }
        changed()
        drive()
        true
    }

    /**
     * Takes a player's seat away before the start, for good: somebody who vanished, or was not meant to come.
     */
    suspend fun remove(seat: Int): Boolean = command(false) {
        val who = players.getOrNull(seat)
        if (seat !in 1 until seats || match != null || who == null) return@command false
        removed += who
        guests[seat]?.let { send(it, TableMessage.Refused(Refusal.REMOVED)) }
        free(seat)
        true
    }

    private fun free(seat: Int) {
        guests[seat] = null
        players[seat] = null
        names[seat] = null
        heard[seat] = 0
        away[seat] = false
        publish()
        sendLobby()
    }

    /** Deals the first hand. `false` while a seat is free, or if the game has already started. */
    suspend fun start(): Boolean = command(false) {
        if (match != null || !(0 until seats).all { players[it] != null || bots[it] != null }) {
            false
        } else {
            transport?.stopAdmissions()
            deal(Match(game.rules, initialState))
            true
        }
    }

    /** Another game with the same people, once this one is over. */
    suspend fun restart(initial: S): Boolean = command(false) {
        val finished = match
        if (finished == null || finished.actor != Actor.Nobody) {
            false
        } else {
            initialState = initial
            number++
            done.clear()
            deal(Match(game.rules, initial))
            true
        }
    }

    private fun deal(fresh: Match<S, A, E, O>) {
        match = fresh
        lastBy = null
        lastEvents = null
        emit(fresh)
        broadcast()
        advance()
    }

    /** The host's own move. `null` when done. */
    suspend fun play(action: A): RuleViolation? = command(RuleViolation("closed")) {
        val violation = perform(0, action, Json.encodeToJsonElement(game.actionSerializer, action))
        if (violation == null) {
            broadcast()
            advance()
        }
        violation
    }

    /** For an app coming back to the screen: connections that died while it slept are made again. */
    fun refresh() {
        inbox.trySend {
            transport?.reconnect()
            broadcast()
        }
    }

    /** Tells the guests and leaves the relays: the table is over. */
    suspend fun close() {
        command(Unit) { guests.filterNotNull().forEach { send(it, TableMessage.Closed) } }
        transport?.flush()
        suspend()
    }

    /** Leaves the relays without a word: the table can be carried on from [remember]. */
    fun suspend() {
        closed = true
        clock?.cancel()
        transport?.close()
        inbox.close()
        changes.close()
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

    private fun refusedClock() {
        if (!clockWrong) {
            clockWrong = true
            publish()
        }
    }

    private fun enqueue(event: NostrEvent): Boolean = inbox.trySend { receive(event) }.isSuccess

    private fun receive(event: NostrEvent) {
        val message = session.open(tableId, event) ?: return
        val from = event.pubkey
        if (message is TableMessage.Join) return join(from, event.createdAt, message)
        // Anything else counts only from a seated key.
        val seat = guests.indexOf(from).takeIf { it > 0 } ?: return
        if (message !is TableMessage.Leave) back(seat)
        when (message) {
            is TableMessage.Action -> act(seat, message)
            TableMessage.Sync -> sendCurrent(seat)
            TableMessage.Leave -> leave(seat)
            else -> Unit
        }
    }

    /** Heard from: whoever was away is back, and takes the seat back from the computer. */
    private fun back(seat: Int) {
        heard[seat] = now()
        val returned = away[seat] || takenOver[seat]
        away[seat] = false
        if (takenOver[seat]) {
            takenOver[seat] = false
            botSeats[seat] = false
            bots[seat] = null
        }
        if (returned) {
            changed()
            drive()
        }
    }

    private fun join(from: String, saidAt: Long, request: TableMessage.Join) {
        fun refuse(reason: String) = send(from, TableMessage.Refused(reason))
        if (request.secret != secret) return refuse(Refusal.SECRET)
        val held = guests.indexOf(from)
        // A key that already sits may repeat its claim for as long as the game lasts; a new one must be fresh.
        val age = if (nearby != null || held >= 0) null else now()
        val who = SeatClaim.verify(request.claim, tableId, session.publicKey, from, age) ?: return refuse(Refusal.CLAIM)
        // One key speaks for one account, and the host's seat is not to be taken.
        if (who == account.publicKey || (held >= 0 && players[held] != who)) return refuse(Refusal.CLAIM)
        if (who in removed) return refuse(Refusal.REMOVED)
        var seat = players.indexOf(who)
        if (seat < 0) {
            if (match != null) return refuse(Refusal.STARTED)
            // A free seat; failing that, one the computer was keeping warm.
            seat = (1 until seats).firstOrNull { players[it] == null && !botSeats[it] }
                ?: (1 until seats).firstOrNull { players[it] == null }
                ?: return refuse(Refusal.FULL)
            players[seat] = who
            botSeats[seat] = false
            bots[seat] = null
        } else if (guests[seat] != from && saidAt < joinedAt[seat]) {
            // An old message delivered again must not give the seat back to a key that was replaced.
            return
        }
        // The same account with a new key takes its seat back: its app may have restarted.
        guests[seat] = from
        joinedAt[seat] = maxOf(joinedAt[seat], saidAt)
        names[seat] = cleanName(request.name)
        publish()
        back(seat)
        // The others learn of a newcomer; whoever only repeats itself is answered alone.
        if (match == null && held < 0) sendLobby() else sendCurrent(seat)
    }

    private fun leave(seat: Int) {
        if (match == null) {
            // Before the deal the seat is free again.
            free(seat)
        } else {
            // Once the cards are dealt the seat is kept: the same account may come back.
            away[seat] = true
            changed()
        }
    }

    /** Notices who has gone quiet. */
    private fun watch() {
        var changed = false
        for (seat in 1 until seats) {
            if (players[seat] == null || botSeats[seat] || away[seat]) continue
            // Counted from when this host started listening, for guests it only remembers.
            if (heard[seat] == 0L) heard[seat] = now()
            if (now() - heard[seat] > AWAY_SECONDS) {
                away[seat] = true
                changed = true
            }
        }
        if (changed) changed()
    }

    private fun act(seat: Int, request: TableMessage.Action) {
        val match = match ?: return
        val to = guests[seat] ?: return
        fun reject(code: String) = send(to, TableMessage.Rejected(request.id, code))
        // Said again because the answer was lost: answer again, do nothing twice.
        if (done[request.id] == seat) return sendCurrent(seat, request.id)
        if (request.match != number || request.seq != match.log.size) {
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
        advance()
    }

    private fun perform(seat: Int, action: A, encoded: JsonElement): RuleViolation? {
        val match = match ?: return RuleViolation("not-started")
        if (match.actor != Actor.Player(seat) || (game.actionsNameSeat && seatOf(encoded) != seat)) return RuleViolation(ActionRejection.NOT_YOUR_TURN)
        return when (val outcome = match.submit(action)) {
            is Outcome.Rejected -> outcome.violation
            is Outcome.Accepted -> {
                lastBy = seat
                lastEvents = encode(outcome.events)
                emit(match)
                null
            }
        }
    }

    private fun encode(events: List<E>): JsonElement = Json.encodeToJsonElement(ListSerializer(game.eventSerializer), events)

    /** Deals while the dealer has to, then lets the computer move if it is its turn. */
    private fun advance() {
        val match = match ?: return
        while (match.actor == Actor.Dealer) {
            val outcome = match.dealWith(deck)
            check(outcome is Outcome.Accepted) { "the rules refused a deal: $outcome" }
            lastBy = null
            lastEvents = encode(outcome.events)
            emit(match)
            broadcast()
        }
        drive()
    }

    /** Asks the computer for its move, away from the table's own coroutine: it may think for a while. */
    private fun drive() {
        val match = match ?: return
        val seat = (match.actor as? Actor.Player)?.seat ?: return
        val bot = bots[seat] ?: return
        if (thinking) return
        thinking = true
        val observation = game.rules.observe(match.state, seat)
        val at = match.log.size
        val of = number
        // Never the same pause twice, shorter for the next move of the same turn. It depends on nothing the computer
        // holds, which the pause would otherwise give away.
        val share = if (seat == lastBy) 0.4f + Random.nextFloat() * 0.4f else 0.8f + Random.nextFloat() * 0.9f
        scope.launch {
            delay((botPaceMillis * share).toLong())
            val action = try {
                bot.decide(observation)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                null
            }
            inbox.send { botMoved(seat, bot, action, of, at) }
        }
    }

    private fun botMoved(seat: Int, bot: Bot<O, A>, action: A?, of: Int, at: Int) {
        thinking = false
        val match = match ?: return
        // The seat may have been given back, or the game moved on, while the computer was thinking.
        if (of == number && at == match.log.size && bots[seat] === bot) {
            var violation: RuleViolation? = RuleViolation("none")
            if (action != null) violation = perform(seat, action, Json.encodeToJsonElement(game.actionSerializer, action))
            // A computer that fails must not stop the table.
            if (violation != null) {
                val fallback = game.rules.legalActions(match.state).first()
                perform(seat, fallback, Json.encodeToJsonElement(game.actionSerializer, fallback))
            }
            broadcast()
            advance()
        } else {
            drive()
        }
    }

    private fun emit(match: Match<S, A, E, O>) {
        val events = lastEvents?.let { Json.decodeFromJsonElement(ListSerializer(game.eventSerializer), it) }.orEmpty()
        changes.trySend(
            TableStep(
                number,
                match.log.size,
                lastBy,
                events,
                game.rules.observe(match.state, 0),
                (match.actor as? Actor.Player)?.seat,
                match.actor == Actor.Nobody,
            ),
        )
    }

    /** Something about who is at the table changed: everybody is told. */
    private fun changed() {
        publish()
        if (match == null) sendLobby() else broadcast()
    }

    private fun broadcast(answering: Pair<Int, String>? = null) {
        publish()
        if (match == null) return sendLobby()
        for (seat in 1 until seats) sendCurrent(seat, answering?.takeIf { it.first == seat }?.second)
    }

    private fun sendCurrent(seat: Int, answers: String? = null) {
        val to = guests[seat] ?: return
        val match = match ?: return sendLobby(only = seat)
        val observation = Json.encodeToJsonElement(game.observationSerializer, game.rules.observe(match.state, seat))
        send(
            to,
            TableMessage.State(
                seat = seat,
                seq = match.log.size,
                observation = observation,
                host = claim,
                players = players.toList(),
                answers = answers,
                match = number,
                turn = (match.actor as? Actor.Player)?.seat,
                over = match.actor == Actor.Nobody,
                by = lastBy,
                events = lastEvents,
                names = names.toList(),
                bots = botSeats.toList(),
                away = away.toList(),
            ),
        )
    }

    private fun sendLobby(only: Int? = null) {
        guests.forEachIndexed { seat, to ->
            if (to != null && (only == null || only == seat)) {
                send(to, TableMessage.Lobby(seat, game.rules.rulesId, seats, claim, players.toList(), names.toList(), botSeats.toList()))
            }
        }
    }

    private fun send(to: String, message: TableMessage) {
        if (!closed) transport?.publish(session.seal(tableId, message, to, now()))
    }

    private fun publish() {
        val match = match
        state.value = HostStatus(
            players = players.toList(),
            names = names.toList(),
            bots = botSeats.toList(),
            away = away.toList(),
            started = match != null,
            match = number,
            seq = match?.log?.size ?: 0,
            observation = match?.let { game.rules.observe(it.state, 0) },
            turn = (match?.actor as? Actor.Player)?.seat,
            over = match?.actor == Actor.Nobody,
            clockWrong = clockWrong,
        )
        kept.value = HostMemory(
            table = tableId,
            secret = secret,
            sessionSecret = session.secretForMemory,
            claim = claim,
            players = players.toList(),
            names = names.toList(),
            guests = guests.toList(),
            joinedAt = joinedAt.toList(),
            bots = botSeats.toList(),
            takenOver = takenOver.toList(),
            match = number,
            started = match != null,
            log = match?.log?.map { Json.encodeToJsonElement(game.actionSerializer, it) }.orEmpty(),
            removed = removed.toList(),
        )
    }

    companion object {
        const val TICK_MILLIS = 5_000L

        /** Silence after which a guest counts as away: guests speak at least every twenty seconds. */
        const val AWAY_SECONDS = 45L

        const val BOT_PACE_MILLIS = 900L
    }
}
