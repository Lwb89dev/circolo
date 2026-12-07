package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.nostr.Filter
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.RelayConnector
import io.github.lwb89dev.circolo.nostr.RelayPool
import kotlinx.coroutines.CoroutineScope

/** Carries signed and encrypted events between the endpoints of a table. */
interface TableTransport {
    fun publish(event: NostrEvent)
    fun reconnect() {}
    fun stopAdmissions() {}
    suspend fun flush() {}
    fun close()
}

fun interface NearbyTransportFactory {
    /** The receiver returns false if the table cannot accept another event. */
    suspend fun open(
        invite: TableInvite,
        key: SessionKey,
        scope: CoroutineScope,
        receive: (NostrEvent) -> Boolean,
    ): TableTransport
}

internal fun relayTransport(
    connector: RelayConnector,
    urls: List<String>,
    filter: Filter,
    scope: CoroutineScope,
    onRefused: (String) -> Unit,
    receive: (NostrEvent) -> Unit,
): TableTransport {
    val pool = RelayPool(connector, urls, filter, scope, onRefused = { _, reason -> onRefused(reason) }, onEvent = receive)
    pool.start()
    return object : TableTransport {
        override fun publish(event: NostrEvent) = pool.publish(event)
        override fun reconnect() = pool.reconnect()
        override fun close() = pool.close()
    }
}
