package io.github.lwb89dev.circolo.nostr

import io.github.lwb89dev.circolo.nostr.testing.FakeRemoteSigner
import io.github.lwb89dev.circolo.nostr.testing.InMemoryRelay
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The real transport, over TLS, against a server on this machine that hands the frames to the in-memory relay. */
class OkHttpRelayTest {
    private val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    private val server = MockWebServer()
    private val relay = InMemoryRelay()
    private lateinit var url: String
    private lateinit var connector: OkHttpRelayConnector

    @Before
    fun start() {
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse.Builder().webSocketUpgrade(bridge()).build()
        }
        server.start()
        url = "wss://localhost:${server.port}"
        val trust = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        connector = OkHttpRelayConnector(
            OkHttpRelayConnector.defaultClient().newBuilder()
                .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
                .build(),
        )
    }

    @After
    fun stop() {
        server.close()
    }

    /** One server-side socket, plugged into the in-memory relay. That one is not thread safe, hence the lock. */
    private fun bridge() = object : WebSocketListener() {
        private var inner: RelaySocket? = null

        override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
            synchronized(relay) {
                inner = relay.connect(
                    "wss://inner",
                    object : RelayListener {
                        override fun onOpen() = Unit

                        override fun onText(text: String) {
                            webSocket.send(text)
                        }

                        override fun onEnded() = Unit
                    },
                )
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            synchronized(relay) { inner?.send(text) }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
            synchronized(relay) { inner?.close() }
        }
    }

    @Test
    fun `a bunker login works over a real socket`() = runBlocking {
        // The signer is on the relay behind the server; the app reaches it through the server.
        val signer = FakeRemoteSigner(relay, "wss://inner", "00".repeat(31) + "05", "00".repeat(31) + "07")

        val result = loginWithBunker(connector, signer.link.replace("wss://inner", url), timeoutMillis = 10_000)

        assertEquals(signer.userPublicKey, (result as BunkerLogin.Connected).publicKey)
    }

    @Test
    fun `what is sent just before closing still arrives`() {
        val key = newSecretKey()
        // Large enough to be still queued when the socket is closed.
        val events = List(20) { n ->
            Schnorr.signEvent(EventDraft(Schnorr.publicKey(key), 1L, 1, emptyList(), "$n " + "x".repeat(100_000)), key)
        }
        val opened = CountDownLatch(1)
        val socket = connector.connect(
            url,
            object : RelayListener {
                override fun onOpen() = opened.countDown()

                override fun onText(text: String) = Unit

                override fun onEnded() = Unit
            },
        )
        assertTrue(opened.await(10, TimeUnit.SECONDS))

        events.forEach { assertTrue(socket.send(Frames.publish(it))) }
        socket.close()

        val deadline = System.currentTimeMillis() + 10_000
        while (synchronized(relay) { relay.received.size } < events.size && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(events.size, synchronized(relay) { relay.received.size })
    }

    @Test
    fun `a server that is gone ends the connection`() {
        server.close()
        val ended = CountDownLatch(1)
        connector.connect(
            url,
            object : RelayListener {
                override fun onOpen() = Unit

                override fun onText(text: String) = Unit

                override fun onEnded() = ended.countDown()
            },
        )
        assertTrue(ended.await(15, TimeUnit.SECONDS))
    }

    @Test
    fun `plain connections are refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            connector.connect(
                "ws://localhost:1",
                object : RelayListener {
                    override fun onOpen() = Unit

                    override fun onText(text: String) = Unit

                    override fun onEnded() = Unit
                },
            )
        }
    }
}
