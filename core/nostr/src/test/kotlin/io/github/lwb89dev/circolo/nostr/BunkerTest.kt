package io.github.lwb89dev.circolo.nostr

import io.github.lwb89dev.circolo.nostr.testing.FakeRemoteSigner
import io.github.lwb89dev.circolo.nostr.testing.InMemoryRelay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BunkerTest {
    private val relay = InMemoryRelay()
    private val userKey = "00".repeat(31) + "05"
    private val signer = FakeRemoteSigner(relay, "wss://relay.test", userKey, "00".repeat(31) + "07")

    @Test
    fun `a bunker link is read, and its secret never printed`() {
        val uri = BunkerUri.parse(" ${signer.link}&relay=ws://plain.test&relay=wss://second.test ")!!

        assertEquals(signer.publicKey, uri.signer)
        assertEquals(listOf("wss://relay.test", "wss://second.test"), uri.relays)
        assertEquals("open-sesame", uri.secret)
        assertFalse(uri.toString().contains("open-sesame"))
    }

    @Test
    fun `links that cannot be used are refused`() {
        val bad = listOf(
            "", "bunker://", "https://${signer.publicKey}?relay=wss://relay.test", "bunker://abc?relay=wss://relay.test",
            "bunker://${signer.publicKey}", "bunker://${signer.publicKey}?relay=ws://plain.test",
            // 64 hex digits that are not a point of the curve.
            "bunker://${"00".repeat(31)}05?relay=wss://relay.test",
        )
        for (link in bad) assertNull(link, BunkerUri.parse(link))
    }

    @Test
    fun `login asks to connect and then whose account it is`() = runTest {
        val result = loginWithBunker(relay, signer.link)

        val connected = result as BunkerLogin.Connected
        assertEquals(signer.userPublicKey, connected.publicKey)
        assertEquals(signer.publicKey, connected.signer)
        assertEquals(listOf("wss://relay.test"), connected.relays)
        assertEquals(listOf("connect", "get_public_key", "switch_relays"), signer.requests.map { it.first })
        assertEquals(listOf(signer.publicKey, "open-sesame", Nip46.PERMISSIONS, Nip46.METADATA), signer.requests[0].second)
        // Requests are encrypted and signed with this app's own key, not the account's.
        val sent = relay.received.filter { it.pubkey != signer.publicKey }
        assertTrue(sent.all { it.pubkey == Schnorr.publicKey(connected.clientKey) && "connect" !in it.content })
        assertEquals("only the signer is still listening", 1, relay.openConnections)
    }

    @Test
    fun `a wrong secret or a refusal is reported as such`() = runTest {
        assertEquals(BunkerLogin.Refused, loginWithBunker(relay, signer.link.replace("open-sesame", "wrong")))
        signer.refuse = true
        assertEquals(BunkerLogin.Refused, loginWithBunker(relay, signer.link))
        assertEquals(BunkerLogin.InvalidLink, loginWithBunker(relay, "nonsense"))
    }

    @Test
    fun `silent or unreachable relays end in no answer`() = runTest {
        relay.swallow = { true }
        assertEquals(BunkerLogin.NoAnswer, loginWithBunker(relay, signer.link, timeoutMillis = 1_000))
        relay.unreachable += "wss://relay.test"
        assertEquals(BunkerLogin.NoAnswer, loginWithBunker(relay, signer.link, timeoutMillis = 1_000))
    }

    @Test
    fun `an approval page is opened once even with several relays`() = runTest {
        val second = FakeRemoteSigner(relay, "wss://second.test", userKey, "00".repeat(31) + "07")
        second.authUrl = "https://signer.example/approve"
        signer.authUrl = "https://signer.example/approve"
        val opened = ArrayList<String>()
        val client = BunkerClient(
            relay,
            newSecretKey(),
            signer.publicKey,
            listOf("wss://relay.test", "wss://second.test"),
            onAuthUrl = opened::add,
        )

        val reply = client.call("get_public_key", emptyList())

        assertTrue(reply.ok)
        assertEquals(listOf("https://signer.example/approve"), opened)
    }

    @Test
    fun `signing returns exactly what was asked, or nothing`() = runTest {
        val connected = loginWithBunker(relay, signer.link) as BunkerLogin.Connected
        val remote = BunkerSigner(BunkerClient(relay, connected.clientKey, connected.signer, connected.relays), connected.publicKey)
        val draft = EventDraft(connected.publicKey, 1_700_000_000, 1, listOf(listOf("t", "circolo")), "hello")

        val signed = remote.sign(draft)

        assertNotNull(signed)
        assertTrue(signed!!.verify())
        assertEquals(draft, signed.draft())
        assertNull("someone else's event", remote.sign(draft.copy(pubkey = signer.publicKey)))
        signer.substitute = true
        assertNull("the signer changed the content", remote.sign(draft))
    }

    @Test
    fun `encryption through the signer matches encryption with the key`() = runTest {
        val connected = loginWithBunker(relay, signer.link) as BunkerLogin.Connected
        val remote = BunkerSigner(BunkerClient(relay, connected.clientKey, connected.signer, connected.relays), connected.publicKey)
        val peerKey = "00".repeat(31) + "09"
        val peer = LocalKeySigner(peerKey)

        val payload = remote.encrypt(peer.publicKey, "seven of coins")!!

        assertEquals("seven of coins", peer.decrypt(connected.publicKey, payload))
        assertEquals("seven of coins", remote.decrypt(peer.publicKey, payload))
    }
}
