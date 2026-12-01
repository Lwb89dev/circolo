package io.github.lwb89dev.circolo.nostr

import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** One open (or opening) connection to a relay. */
interface RelaySocket {
    /** Queues [text]; `false` when the socket is closed. */
    fun send(text: String): Boolean

    fun close()
}

interface RelayListener {
    fun onOpen()

    fun onText(text: String)

    /** The connection ended or never opened. Called at most once. */
    fun onEnded()
}

fun interface RelayConnector {
    /** Starts connecting and returns at once; what happens arrives on [listener]. */
    fun connect(url: String, listener: RelayListener): RelaySocket
}

/** What a relay says (NIP-01). */
sealed interface RelayMessage {
    data class Event(val subscription: String, val event: NostrEvent) : RelayMessage

    data class Eose(val subscription: String) : RelayMessage

    data class Ok(val eventId: String, val accepted: Boolean, val message: String) : RelayMessage

    data class Notice(val message: String) : RelayMessage

    data class Closed(val subscription: String, val message: String) : RelayMessage

    companion object {
        /** `null` for anything unexpected: relays are not trusted. */
        fun parse(text: String): RelayMessage? {
            val array = UntrustedJson.parse(text) as? JsonArray ?: return null
            fun string(index: Int): String? = (array.getOrNull(index) as? JsonPrimitive)?.takeIf { it.isString }?.content
            return when (string(0)) {
                "EVENT" -> {
                    val subscription = string(1) ?: return null
                    NostrEvent.fromJson(array.getOrNull(2))?.let { Event(subscription, it) }
                }
                "EOSE" -> string(1)?.let(::Eose)
                "OK" -> {
                    val id = string(1) ?: return null
                    val accepted = (array.getOrNull(2) as? JsonPrimitive)?.booleanOrNull ?: return null
                    Ok(id, accepted, string(3).orEmpty())
                }
                "NOTICE" -> Notice(string(1).orEmpty())
                "CLOSED" -> string(1)?.let { Closed(it, string(2).orEmpty()) }
                else -> null
            }
        }
    }
}

/** The subset of NIP-01 filters the app uses. */
data class Filter(
    val kinds: List<Int>,
    val authors: List<String>? = null,
    /** `#p` tag: addressed to these keys. */
    val to: List<String>? = null,
    val since: Long? = null,
) {
    internal fun toMap(): Map<String, Any?> = linkedMapOf<String, Any?>("kinds" to kinds).also { map ->
        authors?.let { map["authors"] = it }
        to?.let { map["#p"] = it }
        since?.let { map["since"] = it }
    }
}

/** The frames a client sends. */
object Frames {
    private val random = SecureRandom()

    fun subscriptionId(): String = ByteArray(8).also(random::nextBytes).toHex()

    fun publish(event: NostrEvent): String = CanonicalJson.encode(listOf("EVENT", event.toMap()))

    fun subscribe(subscription: String, filter: Filter): String = CanonicalJson.encode(listOf("REQ", subscription, filter.toMap()))

    fun close(subscription: String): String = CanonicalJson.encode(listOf("CLOSE", subscription))
}

/** Only encrypted relay connections are accepted. */
fun isSecureRelay(url: String): Boolean = url.startsWith("wss://") && url.length <= 256 && url.none { it.isWhitespace() }

/**
 * Relays used when the user has not chosen any. Chosen by trying them (docs/benchmarks/relays-2026-12-01.txt), with
 * two different behaviours on purpose: the first and the third accept messages from a phone whose clock is wrong.
 * Four is also the most an invite carries.
 */
val DEFAULT_RELAYS = listOf(
    "wss://relay.snort.social",
    "wss://purplerelay.com",
    "wss://relay.ditto.pub",
    "wss://nostr.sathoarder.com",
)

/** WebSocket connections to relays, over TLS only. */
class OkHttpRelayConnector(private val client: OkHttpClient = defaultClient()) : RelayConnector {
    override fun connect(url: String, listener: RelayListener): RelaySocket {
        require(isSecureRelay(url)) { "Relays must use wss://" }
        val ended = AtomicBoolean(false)
        val opened = AtomicBoolean(false)
        fun end() {
            if (ended.compareAndSet(false, true)) listener.onEnded()
        }
        val socket = client.newWebSocket(
            Request.Builder().url(url).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    opened.set(true)
                    listener.onOpen()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    // A relay sending oversized frames is cut off, not just ignored.
                    if (text.length > UntrustedJson.MAX_LENGTH) {
                        webSocket.cancel()
                        end()
                        return
                    }
                    listener.onText(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                    end()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = end()

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = end()
            },
        )
        return object : RelaySocket {
            override fun send(text: String): Boolean = socket.send(text)

            // An orderly close sends what is still queued first (a "table closed", a sign-out); cancelling would
            // throw it away. A socket that never opened has nothing to send and is simply cancelled.
            override fun close() {
                if (!opened.get() || !socket.close(NORMAL_CLOSURE, null)) socket.cancel()
            }
        }
    }

    companion object {
        private const val NORMAL_CLOSURE = 1_000

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            // A relay may stay quiet for minutes; the ping notices a dead connection.
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}
