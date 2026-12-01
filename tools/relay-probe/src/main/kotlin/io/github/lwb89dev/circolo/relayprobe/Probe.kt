// Run it with:  ./gradlew :tools:relay-probe:run --args="info|load|trace|idle|drops|clock|game|together|seven [wss://…]"
// Go easy: some relays limit or ban an address that publishes a lot, and the ban outlasts the run.
// Every key is made for the run and thrown away; the events are the table's ephemeral kind, encrypted, with filler.
package io.github.lwb89dev.circolo.relayprobe

import io.github.lwb89dev.circolo.multiplayer.SessionKey
import io.github.lwb89dev.circolo.multiplayer.TableMessage
import io.github.lwb89dev.circolo.multiplayer.TableProtocol
import io.github.lwb89dev.circolo.nostr.Filter
import io.github.lwb89dev.circolo.nostr.Frames
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.OkHttpRelayConnector
import io.github.lwb89dev.circolo.nostr.RelayListener
import io.github.lwb89dev.circolo.nostr.RelayMessage
import io.github.lwb89dev.circolo.nostr.RelaySocket
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.system.exitProcess
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * Public relays to try when none is named. Many are expected to refuse: that is part of the answer.
 * `relay.coinos.io` is left out: it refuses the table's kind and bans the address that sends it.
 */
val CANDIDATES = listOf(
    "wss://relay.damus.io",
    "wss://nos.lol",
    "wss://relay.primal.net",
    "wss://nostr.oxtr.dev",
    "wss://purplerelay.com",
    "wss://nostr.mom",
    "wss://offchain.pub",
    "wss://relay.snort.social",
    "wss://relay.nostr.net",
    "wss://nostr-pub.wellorder.net",
    "wss://relay.nostr.band",
    "wss://relay.mostr.pub",
    "wss://nostr.bitcoiner.social",
    "wss://relay.nos.social",
    "wss://relay.0xchat.com",
    "wss://relay.ditto.pub",
    "wss://nostr.data.haus",
    "wss://yabu.me",
    "wss://nostr.einundzwanzig.space",
    "wss://theforest.nostr1.com",
    "wss://nostr21.com",
    "wss://relay.fountain.fm",
    "wss://relay.noswhere.com",
    "wss://nostr.wine",
    "wss://nostr.land",
    "wss://nostr.sathoarder.com",
    "wss://temp.iris.to",
    "wss://nostr.liberty.fans",
    "wss://nostr-01.yakihonne.com",
    "wss://bucket.coracle.social",
    "wss://relay.nostrcheck.me",
    "wss://relay.minibits.cash",
    "wss://relay.nostrplebs.com",
    "wss://relay.freeplace.nl",
    "wss://relay.nostr.wirednet.jp",
)

private val connector = OkHttpRelayConnector()

private fun now() = System.currentTimeMillis() / 1000

private fun millisSince(start: Long) = (System.nanoTime() - start) / 1_000_000

/** One connection, remembering what arrived and when. */
class Wire(val url: String, private val trace: ((String) -> Unit)? = null) {
    private val opened = CompletableDeferred<Boolean>()
    private val eose = CompletableDeferred<Unit>()

    /** Event id to arrival time (nanoseconds). */
    val received = ConcurrentHashMap<String, Long>()

    /** Event id to the relay's answer. */
    val answers = ConcurrentHashMap<String, RelayMessage.Ok>()
    val notices = CopyOnWriteArrayList<String>()

    @Volatile
    var ended = false

    private var socket: RelaySocket? = null

    suspend fun open(): Boolean {
        socket = connector.connect(
            url,
            object : RelayListener {
                override fun onOpen() {
                    opened.complete(true)
                }

                override fun onText(text: String) {
                    trace?.invoke(text)
                    when (val message = RelayMessage.parse(text)) {
                        is RelayMessage.Event -> if (message.event.verify()) received.putIfAbsent(message.event.id, System.nanoTime())
                        is RelayMessage.Ok -> answers[message.eventId] = message
                        is RelayMessage.Eose -> eose.complete(Unit)
                        is RelayMessage.Notice -> notices += message.message
                        is RelayMessage.Closed -> notices += "CLOSED ${message.message}"
                        null -> if (text.startsWith("[\"AUTH\"")) notices += "AUTH requested"
                    }
                }

                override fun onEnded() {
                    ended = true
                    opened.complete(false)
                }
            },
        )
        return withTimeoutOrNull(8_000) { opened.await() } == true
    }

    /** `false` if the relay never said it had nothing more stored. */
    suspend fun subscribe(filter: Filter): Boolean {
        socket?.send(Frames.subscribe(Frames.subscriptionId(), filter))
        return withTimeoutOrNull(8_000) { eose.await() } != null
    }

    fun publish(event: NostrEvent): Boolean = socket?.send(Frames.publish(event)) == true

    fun close() {
        socket?.close()
    }
}

/** A pair of connections to one relay: what [sender] publishes should reach [receiver]. */
class Line(val url: String) {
    private val from = SessionKey()
    private val to = SessionKey()
    private val table = "0".repeat(32)
    var sender = Wire(url)
        private set
    val receiver = Wire(url)
    val filter = Filter(kinds = listOf(TableProtocol.MESSAGE_KIND), to = listOf(to.publicKey))

    /** A table message with [filler] characters of clear text, as large as the state of a game. */
    fun message(filler: Int, skewSeconds: Long = 0): NostrEvent = from.seal(
        table,
        TableMessage.State(1, 0, JsonPrimitive("x".repeat(filler)), "", listOf(null, null)),
        to.publicKey,
        now() + skewSeconds,
    )

    suspend fun open(): String? = when {
        !receiver.open() -> "does not connect"
        !receiver.subscribe(filter) -> "no end of stored events" + receiver.notices.joinToString(prefix = " ")
        !sender.open() -> "second connection refused"
        else -> null
    }

    suspend fun reconnectSender(): Boolean {
        sender = Wire(url)
        return sender.open()
    }

    fun close() {
        sender.close()
        receiver.close()
    }
}

data class Phase(val name: String, val sent: Int, val accepted: Int, val delivered: Int, val latencies: List<Long>, val refusals: Set<String>) {
    fun percentile(p: Double): Long =
        latencies.sorted().let { if (it.isEmpty()) -1 else it[((it.size - 1) * p).toInt()] }

    override fun toString() = "%-9s sent %3d  ok %3d  delivered %3d  p50 %5d ms  p95 %5d ms  max %5d ms%s".format(
        name,
        sent,
        accepted,
        delivered,
        percentile(0.5),
        percentile(0.95),
        percentile(1.0),
        if (refusals.isEmpty()) "" else "  refused: " + refusals.joinToString(" | "),
    )
}

/** Publishes [groups] bursts of [size] messages, [gapMillis] apart, and waits for what comes back. */
private suspend fun Line.measure(name: String, groups: Int, size: Int, gapMillis: Long, filler: Int): Phase {
    val prepared = List(groups) { List(size) { message(filler) } }
    val times = HashMap<String, Long>()
    for (group in prepared) {
        for (event in group) {
            times[event.id] = System.nanoTime()
            sender.publish(event)
        }
        delay(gapMillis)
    }
    withTimeoutOrNull(6_000) {
        while (times.keys.any { !receiver.received.containsKey(it) || !sender.answers.containsKey(it) }) delay(50)
    }
    return Phase(
        name,
        times.size,
        times.keys.count { sender.answers[it]?.accepted == true },
        times.keys.count(receiver.received::containsKey),
        times.mapNotNull { (id, sent) -> receiver.received[id]?.let { (it - sent) / 1_000_000 } },
        times.keys.mapNotNull { id -> sender.answers[id]?.takeIf { !it.accepted }?.message?.take(80) }.toSet(),
    )
}

private suspend fun load(url: String): String {
    val line = Line(url)
    val report = StringBuilder("== $url\n")
    try {
        val start = System.nanoTime()
        line.open()?.let { return report.append("FAILED: $it\n").toString() }
        report.append("open and subscribe: ${millisSince(start)} ms\n")
        // A turn at a time; a state of 14 000 and of 40 000 characters; a table of seven told six times at once;
        // and ten seconds at eight messages a second.
        val phases = listOf<suspend () -> Phase>(
            { line.measure("steady", 20, 1, 250, 1_500) },
            { line.measure("large", 1, 1, 500, 10_000) },
            { line.measure("huge", 1, 1, 500, 30_000) },
            { line.measure("bursts", 10, 6, 1_000, 1_500) },
            { line.measure("sustained", 80, 1, 125, 1_500) },
        )
        for (run in phases) {
            val phase = run()
            report.append(phase).append('\n')
            // A relay that refuses is not asked again: some ban whoever insists.
            if (phase.delivered == 0 || phase.refusals.isNotEmpty()) {
                report.append("STOPPED: nothing more was sent\n")
                break
            }
        }
        // An ephemeral event must not be handed to who subscribes afterwards.
        val late = Wire(url)
        if (late.open() && late.subscribe(line.filter)) {
            delay(500)
            report.append("kept by the relay: ${late.received.size} of the events above\n")
        }
        late.close()
        val said = (line.sender.notices + line.receiver.notices).map { it.take(100) }.toSet()
        if (said.isNotEmpty()) report.append("said: ${said.take(4).joinToString(" | ")}\n")
        if (line.sender.ended || line.receiver.ended) report.append("DROPPED the connection during the test\n")
    } finally {
        line.close()
    }
    return report.toString()
}

/** Every frame two connections get when one publishes two table messages and the other listens: to see why. */
private suspend fun trace(url: String) {
    println("== $url")
    val line = Line(url)
    val receiver = Wire(url) { println("receiver got ${it.take(160)}") }
    val sender = Wire(url) { println("sender   got ${it.take(160)}") }
    if (!receiver.open() || !receiver.subscribe(line.filter) || !sender.open()) println("FAILED to open")
    repeat(2) {
        val event = line.message(100)
        println("sent ${event.id}: ${sender.publish(event)}")
        delay(2_000)
    }
    delay(3_000)
    println("sender ended: ${sender.ended}, receiver ended: ${receiver.ended}")
    sender.close()
    receiver.close()
}

/** Messages dated wrong, as a phone with a wrong clock would send them: which still arrive? */
private suspend fun clock(url: String): String {
    val line = Line(url)
    try {
        line.open()?.let { return "${url.padEnd(36)} FAILED: $it" }
        val results = listOf(-900L, -120L, -45L, 45L, 120L, 900L).map { skew ->
            val event = line.message(100, skew)
            line.sender.publish(event)
            val arrived = withTimeoutOrNull(3_000) {
                while (!line.receiver.received.containsKey(event.id)) delay(50)
                true
            } == true
            val why = line.sender.answers[event.id]?.takeIf { !it.accepted }?.message.orEmpty()
            "%+d s %s".format(skew, if (arrived) "arrives" else "LOST ${why.take(50)}")
        }
        return "${url.padEnd(36)} ${results.joinToString("; ")}"
    } finally {
        line.close()
    }
}

/** Quiet subscriptions watched for a while: when does a relay hang up? */
private suspend fun drops(urls: List<String>, watchMillis: Long) = coroutineScope {
    urls.map { url ->
        async {
            val line = Line(url)
            val start = System.nanoTime()
            // Only the connection with a subscription counts: the app opens no other kind.
            val failure = line.open()
            line.sender.close()
            val verdict = failure ?: withTimeoutOrNull(watchMillis) {
                while (!line.receiver.ended) delay(1_000)
                "hung up after ${millisSince(start) / 1000} s"
            } ?: "still connected after ${watchMillis / 1000} s"
            line.close()
            "${url.padEnd(36)} $verdict"
        }
    }.awaitAll().forEach(::println)
}

/** Connections left alone for [minutes], as at a table where someone is thinking; then one more message. */
private suspend fun idle(urls: List<String>, minutes: Int) = coroutineScope {
    val lines = urls.map { url -> async { Line(url).let { line -> line to line.open().also { line.sender.close() } } } }.awaitAll()
    delay(minutes * 60_000L)
    lines.map { (line, failure) ->
        async {
            val verdict = when {
                failure != null -> "FAILED: $failure"
                line.receiver.ended -> "DROPPED while idle"
                !line.reconnectSender() -> "the publisher could not reconnect"
                else -> line.measure("after", 1, 1, 500, 1_500).toString()
            }
            line.close()
            "${line.url.padEnd(36)} $verdict"
        }
    }.awaitAll().forEach(::println)
}

private fun run(mode: String, urls: List<String>) = runBlocking(Dispatchers.IO) {
    println("# $mode, ${Instant.now()}")
    when (mode) {
        "info" -> urls.map { url -> async { information(url) } }.awaitAll().forEach(::println)
        "load" -> {
            // A few at a time, so that this machine does not slow down what it measures.
            val gate = Semaphore(4)
            urls.map { url -> async { gate.withPermit { load(url) } } }.awaitAll().forEach(::println)
        }
        "trace" -> urls.forEach { trace(it) }
        "idle" -> idle(urls, minutes = 6)
        "drops" -> drops(urls, System.getenv("RELAY_PROBE_SECONDS")?.toLongOrNull()?.times(1000) ?: 600_000)
        "clock" -> urls.forEach { println(clock(it)) }
        "game", "together" -> {
            // Each relay alone, then all of them together as the app uses them.
            val together = if (urls.size > 1) listOf(urls.take(4)) else emptyList()
            val sets = if (mode == "game") urls.map { listOf(it) } + together else together
            for (set in sets) {
                for (players in listOf(2, 4)) println(playBriscola(connector, set, players))
            }
        }
        "seven" -> println(playTexas(connector, urls.take(4)))
        "join" -> counterpartJoin(connector, urls[0], urls.getOrNull(1)?.toLongOrNull() ?: 5)
        "host" -> counterpartHost(connector, urls[0], urls[1].toInt(), urls.getOrNull(2)?.toLongOrNull() ?: 5)
        else -> println("modes: info, load, trace, idle, drops, clock, game, together, seven, join, host")
    }
}

fun main(args: Array<String>) {
    run(args.firstOrNull() ?: "help", args.drop(1).ifEmpty { CANDIDATES })
    // OkHttp's threads would keep the process alive for a minute.
    exitProcess(0)
}
