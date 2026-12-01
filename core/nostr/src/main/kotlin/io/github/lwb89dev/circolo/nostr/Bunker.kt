// Adapted from Roadstr (MIT, Copyright (c) 2026 Roadstr contributors).
package io.github.lwb89dev.circolo.nostr

import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** What the signer answered: [result] on success, [error] when it refused or failed, neither on silence. */
class BunkerReply(val result: String?, val error: String?) {
    val ok: Boolean get() = result != null && error == null
}

/**
 * The client side of NIP-46: asks a remote signer to do something over relays and waits for its answer. The
 * account's key never reaches this device; [clientKey] only identifies this app to the signer and encrypts the
 * conversation. Only events signed by the signer, addressed to this app and carrying the id of the request count.
 */
class BunkerClient(
    private val connector: RelayConnector,
    private val clientKey: String,
    private val signer: String,
    private val relays: List<String>,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
    /** The signer wants the person to approve in a browser first: open this address. */
    private val onAuthUrl: (String) -> Unit = {},
) {
    val clientPublicKey: String = Schnorr.publicKey(clientKey)

    suspend fun call(method: String, params: List<String>, timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS): BunkerReply {
        val requestId = ByteArray(12).also(SecureRandom()::nextBytes).toHex()
        // Too long for NIP-44, or a signer key that is not one: nothing can be sent.
        val content = runCatching { Nip44.encrypt(clientKey, signer, Nip46.request(requestId, method, params)) }.getOrNull()
            ?: return BunkerReply(null, null)
        val request = Schnorr.signEvent(
            EventDraft(clientPublicKey, now(), Nip46.KIND, listOf(listOf("p", signer)), content),
            clientKey,
        )
        val subscription = Frames.subscriptionId()
        val subscribe = Frames.subscribe(
            subscription,
            Filter(kinds = listOf(Nip46.KIND), authors = listOf(signer), to = listOf(clientPublicKey), since = now() - SLACK_SECONDS),
        )
        val publish = Frames.publish(request)
        val sockets = ArrayList<RelaySocket>()
        val targets = relays.take(BunkerUri.MAX_RELAYS)

        fun closeAll() = synchronized(sockets) {
            sockets.forEach {
                it.send(Frames.close(subscription))
                it.close()
            }
            sockets.clear()
        }

        val reply = try {
            withTimeoutOrNull(timeoutMillis) {
                suspendCancellableCoroutine { continuation ->
                    val done = AtomicBoolean(false)
                    // The same approval request arrives once from every relay: open the page only once.
                    val authOpened = AtomicBoolean(false)
                    val ended = AtomicInteger(0)
                    fun finish(value: BunkerReply) {
                        if (done.compareAndSet(false, true)) continuation.resume(value)
                    }
                    for (url in targets) {
                        val socket = AtomicReference<RelaySocket?>(null)
                        val opened = AtomicBoolean(false)
                        val sent = AtomicBoolean(false)
                        fun trySend() {
                            val open = socket.get() ?: return
                            if (opened.get() && sent.compareAndSet(false, true)) {
                                open.send(subscribe)
                                open.send(publish)
                            }
                        }
                        val listener = object : RelayListener {
                            private var seen = 0

                            override fun onOpen() {
                                opened.set(true)
                                trySend()
                            }

                            override fun onText(text: String) {
                                if (done.get() || ++seen > MAX_MESSAGES_PER_RELAY) return
                                val message = RelayMessage.parse(text) as? RelayMessage.Event ?: return
                                if (message.subscription != subscription) return
                                val answer = answer(message.event, requestId) ?: return
                                val authUrl = answer.authUrl
                                if (authUrl != null) {
                                    if (authOpened.compareAndSet(false, true)) onAuthUrl(authUrl)
                                    return
                                }
                                finish(BunkerReply(answer.result, answer.error))
                            }

                            override fun onEnded() {
                                if (ended.incrementAndGet() >= targets.size) finish(BunkerReply(null, null))
                            }
                        }
                        val connected = try {
                            connector.connect(url, listener)
                        } catch (_: IllegalArgumentException) {
                            listener.onEnded()
                            continue
                        }
                        socket.set(connected)
                        synchronized(sockets) { sockets += connected }
                        trySend()
                    }
                }
            }
        } finally {
            closeAll()
        }
        return reply ?: BunkerReply(null, null)
    }

    /** The relays the signer wants used from now on, or `null` to keep the current ones. */
    suspend fun switchRelays(): List<String>? {
        val reply = call("switch_relays", emptyList(), SWITCH_TIMEOUT_MILLIS)
        return reply.result?.takeIf { reply.ok }?.let(Nip46::relays)
    }

    /** The decoded answer if [event] is a valid reply to [requestId] from the signer, else `null`. */
    private fun answer(event: NostrEvent, requestId: String): Nip46Response? {
        if (event.kind != Nip46.KIND || event.pubkey != signer || event.tag("p") != clientPublicKey || !event.verify()) return null
        val plain = runCatching { Nip44.decrypt(clientKey, signer, event.content) }.getOrNull() ?: return null
        return Nip46.response(plain)?.takeIf { it.id == requestId }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 45_000L
        const val CONNECT_TIMEOUT_MILLIS = 90_000L
        private const val SWITCH_TIMEOUT_MILLIS = 8_000L
        private const val SLACK_SECONDS = 10L
        private const val MAX_MESSAGES_PER_RELAY = 32
    }
}

/** How a login through a remote signer ended. */
sealed interface BunkerLogin {
    /** [publicKey] is the account's; [clientKey] identifies this app to the signer. */
    data class Connected(val publicKey: String, val clientKey: String, val signer: String, val relays: List<String>) : BunkerLogin {
        override fun toString(): String = "Connected($publicKey)"
    }

    /** Not a `bunker://` link with a secure relay. */
    data object InvalidLink : BunkerLogin

    data object Refused : BunkerLogin

    /** Nobody answered in time: the signer is offline or the request was not approved. */
    data object NoAnswer : BunkerLogin
}

/** Connects to the signer of a `bunker://` link and asks which account it signs for. */
suspend fun loginWithBunker(
    connector: RelayConnector,
    link: String,
    onAuthUrl: (String) -> Unit = {},
    clientKey: String = newSecretKey(),
    timeoutMillis: Long = BunkerClient.CONNECT_TIMEOUT_MILLIS,
    permissions: String = Nip46.PERMISSIONS,
): BunkerLogin {
    val uri = BunkerUri.parse(link) ?: return BunkerLogin.InvalidLink
    val client = BunkerClient(connector, clientKey, uri.signer, uri.relays, onAuthUrl = onAuthUrl)
    val params = listOf(uri.signer, uri.secret.orEmpty(), permissions, Nip46.METADATA)
    val connect = client.call("connect", params, timeoutMillis)
    if (!connect.ok) return if (connect.error != null) BunkerLogin.Refused else BunkerLogin.NoAnswer
    if (connect.result != "ack" && connect.result != uri.secret) return BunkerLogin.Refused
    val account = client.call("get_public_key", emptyList(), timeoutMillis)
    val publicKey = account.result?.trim()?.lowercase()?.takeIf { account.ok && HEX_KEY.matches(it) }
        ?: return if (account.error != null) BunkerLogin.Refused else BunkerLogin.NoAnswer
    return BunkerLogin.Connected(publicKey, clientKey, uri.signer, client.switchRelays() ?: uri.relays)
}

private val HEX_KEY = Regex("[0-9a-f]{64}")

/** Signs and encrypts through a remote signer. Each call may wait for the person to approve on the signer. */
class BunkerSigner(private val client: BunkerClient, override val publicKey: String) : NostrSigner {

    override suspend fun sign(draft: EventDraft): NostrEvent? {
        if (draft.pubkey != publicKey) return null
        val reply = client.call("sign_event", listOf(Nip46.unsignedEvent(draft)))
        val signed = reply.result?.takeIf { reply.ok }?.let(NostrEvent::parse) ?: return null
        // The signer is trusted to sign, not to substitute: what comes back must be exactly what was asked.
        if (signed.draft() != draft || !signed.verify()) return null
        return signed
    }

    override suspend fun encrypt(peer: String, plaintext: String): String? {
        val reply = client.call("nip44_encrypt", listOf(peer, plaintext))
        return reply.result?.takeIf { reply.ok && it.isNotEmpty() }
    }

    override suspend fun decrypt(peer: String, payload: String): String? {
        val reply = client.call("nip44_decrypt", listOf(peer, payload))
        return reply.result?.takeIf { reply.ok }
    }

    /** Tells the signer this session is over. Only a courtesy: the app forgets its key whatever the answer. */
    suspend fun logout() {
        client.call("logout", emptyList(), LOGOUT_TIMEOUT_MILLIS)
    }

    private companion object {
        const val LOGOUT_TIMEOUT_MILLIS = 8_000L
    }
}
