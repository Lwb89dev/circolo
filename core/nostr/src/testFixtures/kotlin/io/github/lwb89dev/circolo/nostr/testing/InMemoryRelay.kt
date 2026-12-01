package io.github.lwb89dev.circolo.nostr.testing

import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.RelayConnector
import io.github.lwb89dev.circolo.nostr.RelayListener
import io.github.lwb89dev.circolo.nostr.RelaySocket
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * Relays that live in memory and speak the real NIP-01 frames, so that nothing has to be tried on public ones
 * first. Every URL is a separate relay. Delivery is immediate and in order: a message sent while another is
 * being handled waits its turn, as it would on a network.
 *
 * Not thread safe: one test drives it.
 */
class InMemoryRelay : RelayConnector {
    private class Connection(val url: String, val listener: RelayListener) {
        val subscriptions = LinkedHashMap<String, JsonObject>()
        var open = true
    }

    private val connections = ArrayList<Connection>()
    private val stored = HashMap<String, MutableList<NostrEvent>>()
    private val queue = ArrayDeque<() -> Unit>()
    private var delivering = false

    /** Relays that refuse every connection. */
    val unreachable = HashSet<String>()

    /** Whether the relays keep quiet about what they receive, as if they had dropped it. */
    var swallow: (NostrEvent) -> Boolean = { false }

    /** A reason to say no to an event, as relays do for a wrong clock. */
    var refuse: (NostrEvent) -> String? = { null }

    /** Whether ephemeral events are kept and handed to later subscribers, as several public relays do. */
    var keepsEphemeral = false

    /** Every event received, in order, once per relay that got it. */
    val received = ArrayList<NostrEvent>()

    val openConnections: Int get() = connections.count { it.open }

    override fun connect(url: String, listener: RelayListener): RelaySocket {
        val connection = Connection(url, listener)
        if (url in unreachable) {
            connection.open = false
        } else {
            connections += connection
        }
        later { if (connection.open) listener.onOpen() else listener.onEnded() }
        return object : RelaySocket {
            override fun send(text: String): Boolean {
                if (!connection.open) return false
                later { handle(connection, text) }
                return true
            }

            override fun close() {
                connection.open = false
                connections.remove(connection)
            }
        }
    }

    /** Cuts every connection to [url], as a relay restarting would. */
    fun drop(url: String) {
        connections.filter { it.url == url }.forEach { connection ->
            connection.open = false
            connections.remove(connection)
            later { connection.listener.onEnded() }
        }
    }

    private fun later(action: () -> Unit) {
        queue.addLast(action)
        if (delivering) return
        delivering = true
        try {
            while (queue.isNotEmpty()) queue.removeFirst()()
        } finally {
            delivering = false
        }
    }

    private fun handle(connection: Connection, text: String) {
        val frame = Json.parseToJsonElement(text).jsonArray
        when (frame[0].jsonPrimitive.content) {
            "REQ" -> {
                val id = frame[1].jsonPrimitive.content
                val filter = frame[2].jsonObject
                connection.subscriptions[id] = filter
                // Newest first, as public relays answer.
                stored[connection.url].orEmpty().asReversed().filter { matches(filter, it) }.forEach { send(connection, id, it) }
                reply(connection, """["EOSE","$id"]""")
            }
            "CLOSE" -> connection.subscriptions.remove(frame[1].jsonPrimitive.content)
            "EVENT" -> publish(connection, requireNotNull(NostrEvent.fromJson(frame[1])) { "malformed event" })
        }
    }

    private fun publish(from: Connection, event: NostrEvent) {
        if (!event.verify()) {
            reply(from, """["OK","${event.id}",false,"invalid: bad signature"]""")
            return
        }
        refuse(event)?.let { reason ->
            reply(from, """["OK","${event.id}",false,"$reason"]""")
            return
        }
        received += event
        if (swallow(event)) return
        // NIP-01: kinds 20000–29999 are ephemeral, passed on and forgotten.
        if (keepsEphemeral || event.kind !in 20_000..29_999) {
            val relay = stored.getOrPut(from.url) { ArrayList() }
            if (relay.none { it.id == event.id }) relay += event
        }
        reply(from, """["OK","${event.id}",true,""]""")
        connections.filter { it.url == from.url }.forEach { connection ->
            connection.subscriptions.filter { matches(it.value, event) }.keys.toList().forEach { send(connection, it, event) }
        }
    }

    private fun send(connection: Connection, subscription: String, event: NostrEvent) =
        reply(connection, """["EVENT","$subscription",${event.toJson()}]""")

    private fun reply(connection: Connection, text: String) {
        later { if (connection.open) connection.listener.onText(text) }
    }

    private fun matches(filter: JsonObject, event: NostrEvent): Boolean = filter.all { (name, value) ->
        when {
            name == "kinds" -> value.strings().any { it.toInt() == event.kind }
            name == "authors" -> event.pubkey in value.strings()
            name == "since" -> event.createdAt >= value.jsonPrimitive.long
            name.startsWith("#") -> {
                val wanted = value.strings()
                event.tags.any { it.size >= 2 && it[0] == name.drop(1) && it[1] in wanted }
            }
            else -> true
        }
    }

    private fun JsonElement.strings(): List<String> = (this as JsonArray).map { (it as JsonPrimitive).content }
}
