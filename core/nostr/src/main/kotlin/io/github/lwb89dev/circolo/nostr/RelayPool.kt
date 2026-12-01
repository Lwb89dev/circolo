package io.github.lwb89dev.circolo.nostr

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One subscription kept open on several relays: publishes to all of them, delivers each event once, and
 * reconnects those that drop. Relays are not trusted: what arrives is verified before [onEvent] sees it.
 * [onEvent] and [onRefused] are called from the connections' threads.
 *
 * @param onRefused a relay said no to something published, with its reason
 */
class RelayPool(
    private val connector: RelayConnector,
    urls: List<String>,
    private val filter: Filter,
    private val scope: CoroutineScope,
    private val onRefused: (url: String, reason: String) -> Unit = { _, _ -> },
    private val onEvent: (NostrEvent) -> Unit,
) {
    private inner class Link(val url: String) {
        var socket: RelaySocket? = null
        var open = false
        var attempt = 0
        var retry: Job? = null

        /** Which connection is the current one: what older ones say is ignored. */
        var generation = 0

        /** Published while not connected: sent as soon as the relay answers. */
        val waiting = ArrayDeque<String>()
    }

    private val subscription = Frames.subscriptionId()
    private val links = urls.distinct().map(::Link)
    private val seen = object : LinkedHashMap<String, Unit>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>?): Boolean = size > REMEMBERED
    }
    private val lock = Any()
    private var closed = false

    fun start() {
        links.forEach(::connect)
    }

    fun publish(event: NostrEvent) {
        val frame = Frames.publish(event)
        links.forEach { link ->
            val socket = synchronized(lock) {
                if (closed) return
                link.socket?.takeIf { link.open }
            }
            if (socket == null || !socket.send(frame)) {
                synchronized(lock) {
                    if (link.waiting.size >= WAITING) link.waiting.removeFirst()
                    link.waiting.addLast(frame)
                }
            }
        }
    }

    /** Drops every connection and opens it again: for an app that was asleep and cannot know what it missed. */
    fun reconnect() {
        val old = synchronized(lock) {
            if (closed) return
            links.map { link ->
                link.retry?.cancel()
                link.generation++
                link.attempt = 0
                link.open = false
                link.socket.also { link.socket = null }
            }
        }
        old.forEach { it?.close() }
        links.forEach(::connect)
    }

    fun close() {
        val sockets = synchronized(lock) {
            closed = true
            links.forEach { it.retry?.cancel() }
            links.mapNotNull { it.socket }.also { links.forEach { link -> link.socket = null } }
        }
        sockets.forEach {
            it.send(Frames.close(subscription))
            it.close()
        }
    }

    private fun connect(link: Link) {
        // Guarded by the lock: the callbacks come from the connection's threads, possibly before connect returns.
        var socket: RelaySocket? = null
        var ready = false
        var begun = false
        var ended = false
        val generation = synchronized(lock) { ++link.generation }
        fun current() = synchronized(lock) { generation == link.generation }

        // Subscribes once both the socket is known and the relay has answered, whichever comes second.
        fun begin() {
            val opened: RelaySocket
            val queued: List<String>
            synchronized(lock) {
                opened = socket ?: return
                if (!ready || begun || ended || closed || generation != link.generation) return
                begun = true
                link.open = true
                link.attempt = 0
                queued = link.waiting.toList()
                link.waiting.clear()
            }
            opened.send(Frames.subscribe(subscription, filter))
            queued.forEach { opened.send(it) }
        }

        val listener = object : RelayListener {
            override fun onOpen() {
                synchronized(lock) { ready = true }
                begin()
            }

            override fun onText(text: String) {
                val message = when (val parsed = RelayMessage.parse(text)) {
                    is RelayMessage.Event -> parsed
                    is RelayMessage.Ok -> {
                        if (!parsed.accepted && current()) onRefused(link.url, parsed.message.take(200))
                        return
                    }
                    else -> return
                }
                if (message.subscription != subscription) return
                val id = message.event.id
                val fresh = synchronized(lock) { !closed && seen.put(id, Unit) == null }
                if (!fresh) return
                // Only what verifies is remembered: a forged copy must not make the real event look seen.
                if (message.event.verify()) onEvent(message.event) else synchronized(lock) { seen.remove(id) }
            }

            override fun onEnded() {
                synchronized(lock) { ended = true }
                if (current()) retry(link)
            }
        }
        synchronized(lock) { if (closed) return }
        val connected = try {
            connector.connect(link.url, listener)
        } catch (_: IllegalArgumentException) {
            return
        }
        synchronized(lock) {
            if (closed || generation != link.generation) {
                connected.close()
                return
            }
            if (ended) return
            socket = connected
            link.socket = connected
        }
        begin()
    }

    private fun retry(link: Link) {
        synchronized(lock) {
            if (closed) return
            link.open = false
            link.socket = null
            val wait = FIRST_RETRY_MILLIS shl minOf(link.attempt, MAX_DOUBLINGS)
            link.attempt++
            link.retry?.cancel()
            link.retry = scope.launch {
                delay(wait)
                connect(link)
            }
        }
    }

    private companion object {
        const val REMEMBERED = 2_048
        const val WAITING = 64
        const val FIRST_RETRY_MILLIS = 1_000L
        const val MAX_DOUBLINGS = 5
    }
}
