package io.github.lwb89dev.circolo.relayprobe

import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaEvent
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.multiplayer.GuestPhase
import io.github.lwb89dev.circolo.multiplayer.GuestTable
import io.github.lwb89dev.circolo.multiplayer.HostTable
import io.github.lwb89dev.circolo.multiplayer.OnlineGame
import io.github.lwb89dev.circolo.nostr.LocalKeySigner
import io.github.lwb89dev.circolo.nostr.RelayConnector
import io.github.lwb89dev.circolo.nostr.RelayListener
import io.github.lwb89dev.circolo.nostr.RelayMessage
import io.github.lwb89dev.circolo.nostr.RelaySocket
import io.github.lwb89dev.circolo.nostr.newSecretKey
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasRules
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** A game the probe can play by itself: from what a seat sees, whose turn it is and a legal move. */
class Played<S : Any, A : Any, E : Any, O : Any>(
    val name: String,
    val game: OnlineGame<S, A, E, O>,
    val initial: S,
    val seats: Int,
    val turn: (O) -> Int,
    val move: (O) -> A,
)

internal fun briscola(players: Int) = Played(
    "briscola",
    OnlineGame(BriscolaRules, BriscolaAction.serializer(), BriscolaEvent.serializer(), BriscolaObservation.serializer()),
    BriscolaRules.newGame(BriscolaConfig(players)),
    players,
    turn = BriscolaObservation::turn,
    move = { BriscolaAction.Play(it.seat, it.hand.random().id) },
)

/** The largest table of the app: every move is told to six guests. Everybody just calls. */
internal fun texasForSeven() = Played(
    "texas",
    OnlineGame(TexasRules, PokerAction.serializer(), PokerEvent.serializer(), PokerObservation.serializer()),
    TexasRules.newGame(PokerConfig(PokerVariant.TEXAS, players = 7, refill = true)),
    seats = 7,
    turn = PokerObservation::turn,
    move = { if (it.toCall > 0) PokerAction.Call(it.seat) else PokerAction.Check(it.seat) },
)

suspend fun playBriscola(network: RelayConnector, relays: List<String>, players: Int) = play(network, relays, briscola(players))

suspend fun playTexas(network: RelayConnector, relays: List<String>) = play(network, relays, texasForSeven())

private const val PACE_MILLIS = 1_000L

private suspend fun until(millis: Long, done: () -> Boolean): Boolean = withTimeoutOrNull(millis) {
    while (!done()) delay(10)
    true
} == true

/** What the relays say against the table while it is played: refusals, notices, hang-ups. */
private class Listening(private val inner: RelayConnector) : RelayConnector {
    val said = ConcurrentHashMap<String, Int>()

    private fun note(url: String, what: String) {
        said.merge("${url.removePrefix("wss://")}: ${what.take(90)}", 1, Int::plus)
    }

    override fun connect(url: String, listener: RelayListener): RelaySocket = inner.connect(
        url,
        object : RelayListener {
            override fun onOpen() = listener.onOpen()

            override fun onText(text: String) {
                when (val message = RelayMessage.parse(text)) {
                    is RelayMessage.Ok -> if (!message.accepted) note(url, "refused: ${message.message}")
                    is RelayMessage.Notice -> note(url, "notice: ${message.message}")
                    is RelayMessage.Closed -> note(url, "closed: ${message.message}")
                    else -> Unit
                }
                listener.onText(text)
            }

            override fun onEnded() {
                note(url, "connection ended")
                listener.onEnded()
            }
        },
    )

    override fun toString(): String = said.entries.joinToString("") { "\n  ${it.value} × ${it.key}" }
}

/** Up to sixty moves through the app's own host and guests: how long until everybody has seen each one. */
private suspend fun <S : Any, A : Any, E : Any, O : Any> play(
    network: RelayConnector,
    relays: List<String>,
    played: Played<S, A, E, O>,
): String {
    val connector = Listening(network)
    val players = played.seats
    val title = "== ${played.name}, $players seats, ${relays.joinToString(" ") { it.removePrefix("wss://") }}"
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val host = HostTable(played.game, played.initial, players, relays, LocalKeySigner(newSecretKey()), connector, scope)
    val guests = ArrayList<GuestTable<A, E, O>>()
    try {
        val invite = host.open() ?: return "$title\nFAILED: the table did not open"
        val begun = System.nanoTime()
        // The host listens as soon as it can; a guest that is early repeats itself.
        delay(1_500)
        repeat(players - 1) {
            val guest = GuestTable(played.game, invite, LocalKeySigner(newSecretKey()), connector, scope)
            guests += guest
            guest.join()
        }
        val seated = until(30_000) {
            host.status.value.players.none { it == null } && guests.all { it.status.value.phase == GuestPhase.LOBBY }
        }
        if (!seated) return "$title\nFAILED: not everybody got a seat$connector"
        val seatedAfter = (System.nanoTime() - begun) / 1_000_000 - 1_500
        host.start()

        fun inStep() = guests.all { it.status.value.let { s -> s.seq == host.status.value.seq && !s.pending && s.observation != null } }

        val latencies = ArrayList<Long>()
        if (!until(30_000, ::inStep)) return "$title\nFAILED: the first deal did not reach everybody$connector"
        while (!host.status.value.over && latencies.size < 60) {
            val view = requireNotNull(host.status.value.observation)
            val turn = played.turn(view)
            val before = host.status.value.seq
            val start = System.nanoTime()
            if (turn == 0) {
                host.play(played.move(view))
            } else {
                // Guests join together: which seat each got is only known from the table.
                val guest = guests.first { it.status.value.seat == turn }
                guest.play(played.move(requireNotNull(guest.status.value.observation)))
            }
            if (!until(60_000) { host.status.value.seq > before && inStep() }) {
                val seen = guests.joinToString("") { guest ->
                    val s = guest.status.value
                    "\n  seat ${s.seat}: ${s.phase} seq ${s.seq} pending ${s.pending} rejection ${s.rejection}"
                }
                return "$title\nFAILED: stuck after ${latencies.size} moves; seat $turn was to play; " +
                    "host at seq ${host.status.value.seq}$seen$connector"
            }
            latencies += (System.nanoTime() - start) / 1_000_000
            // A quick table: a move a second. Faster than this some relays start refusing.
            delay(PACE_MILLIS)
        }
        val sorted = latencies.sorted()
        fun at(p: Double) = sorted[((sorted.size - 1) * p).toInt()]
        return "$title\nseated in $seatedAfter ms, ${latencies.size} moves, until everybody saw one: " +
            "p50 ${at(0.5)} ms, p95 ${at(0.95)} ms, max ${at(1.0)} ms; " +
            "moves that had to be repeated: ${latencies.count { it >= GuestTable.TICK_MILLIS }}$connector"
    } finally {
        host.close()
        guests.forEach { it.close() }
        scope.cancel()
    }
}
