package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.nostr.EventDraft
import io.github.lwb89dev.circolo.nostr.Nip44
import io.github.lwb89dev.circolo.nostr.Schnorr
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class ProtocolTest {
    private val accountKey = "00".repeat(31) + "05"
    private val guestKey = "00".repeat(31) + "06"
    private val hostKey = "00".repeat(31) + "07"
    private val table = "000102030405060708090a0b0c0d0e0f"
    private val at = 1_800_000_000L
    private val zero = "00".repeat(32)

    private val account = Schnorr.publicKey(accountKey)
    private val guest = Schnorr.publicKey(guestKey)
    private val host = Schnorr.publicKey(hostKey)

    private val draft = SeatClaim.draft(account, table, host, guest, at)
    private val claim = draft.signed(Schnorr.signHashWithAux(accountKey, draft.id(), zero))

    @Test
    fun nearbyProofIsBoundToTheKeyAndChallenge() {
        val seat = SessionKey()
        val challenge = "a".repeat(64)
        val proof = seat.proveNearby(challenge)
        assertTrue(SessionKey.verifyNearby(seat.publicKey, challenge, proof))
        assertFalse(SessionKey.verifyNearby(SessionKey().publicKey, challenge, proof))
        assertFalse(SessionKey.verifyNearby(seat.publicKey, "b".repeat(64), proof))
    }

    @Test
    fun `the vectors of the specification are what the code produces, and what the document says`() {
        val envelope = SessionKey.envelope(table, TableMessage.Sync)
        val content = Nip44.encryptWithNonce(guestKey, host, envelope, ByteArray(32))
        val message = EventDraft(guest, at, TableProtocol.MESSAGE_KIND, listOf(listOf("p", host)), content)
        val signed = message.signed(Schnorr.signHashWithAux(guestKey, message.id(), zero))

        assertEquals("""{"v":1,"table":"$table","body":{"type":"sync"}}""", envelope)
        assertEquals(TableMessage.Sync, SessionKey(hostKey).open(table, signed))

        val document = File(System.getProperty("circolo.repoRoot"), "docs/protocol/card-game-protocol.md").readText()
        val values = listOf(accountKey, guestKey, hostKey, table, account, guest, host, claim.id, claim.sig, envelope, content, signed.id)
        for (value in values) assertTrue("not in the document: $value", value in document)
    }

    @Test
    fun `a claim proves one session at one table of one host, for a while`() {
        val json = claim.toJson()

        assertEquals(account, SeatClaim.verify(json, table, host, guest, at))
        assertEquals(account, SeatClaim.verify(json, table, host, guest, at + TableProtocol.CLAIM_MAX_AGE_SECONDS))
        assertNull(SeatClaim.verify(json, table, host, guest, at + TableProtocol.CLAIM_MAX_AGE_SECONDS + 1))
        assertNull(SeatClaim.verify(json, table, host, guest, at - TableProtocol.CLAIM_MAX_AGE_SECONDS - 1))
        assertEquals("a host's claim does not age", account, SeatClaim.verify(json, table, host, guest, now = null))
        assertNull("another table", SeatClaim.verify(json, "f".repeat(32), host, guest, at))
        assertNull("another host", SeatClaim.verify(json, table, guest, guest, at))
        assertNull("another key presenting it", SeatClaim.verify(json, table, host, host, at))
        assertNull("altered", SeatClaim.verify(json.replace(account, host), table, host, guest, at))
        assertNull(SeatClaim.verify("{}", table, host, guest, at))
    }

    @Test
    fun `a message opens only for its recipient and its table`() {
        val sender = SessionKey(guestKey)
        val recipient = SessionKey(hostKey)
        val event = sender.seal(table, TableMessage.Leave, recipient.publicKey, at)

        assertEquals(TableMessage.Leave, recipient.open(table, event))
        assertNull(recipient.open("f".repeat(32), event))
        assertNull(SessionKey().open(table, event))
        assertNull(recipient.open(table, event.copy(content = event.content.reversed())))
        assertNull(recipient.open(table, event.copy(kind = 1)))
    }

    @Test
    fun `an invite survives the trip through its link`() {
        val invite = TableInvite(host, table, "a".repeat(32), listOf("wss://one.test", "wss://two.test/path?x=1&y=2"), "briscola/1")

        assertEquals(invite, TableInvite.parse("  ${invite.toLink()} "))
        assertTrue("the secret is never printed", "a".repeat(32) !in invite.toString())
    }

    @Test
    fun `links that cannot be used are refused`() {
        val good = TableInvite(host, table, "a".repeat(32), listOf("wss://one.test"), "briscola/1").toLink()
        val bad = listOf(
            "",
            "https://example.test",
            good.replace("circolo40://", "circolo://"),
            good.replace(host, "00".repeat(32)),
            good.replace(table, "12"),
            good.replace("&secret=" + "a".repeat(32), ""),
            good.replace("wss%3A", "ws%3A"),
            "$good&host=$guest",
            good.replace("wss%3A", "%zz"),
            good + "&x=" + "y".repeat(3_000),
        )
        for (link in bad) assertNull(link.take(120), TableInvite.parse(link))
    }
}
