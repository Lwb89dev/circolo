@file:OptIn(ExperimentalCoroutinesApi::class)

package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.nostr.Frames
import io.github.lwb89dev.circolo.nostr.RelayListener
import io.github.lwb89dev.circolo.nostr.testing.InMemoryRelay
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TableTest {

    private fun TestScope.briscola(relay: InMemoryRelay = InMemoryRelay(), relays: List<String> = listOf("wss://one.test")) =
        Sitting(this, BRISCOLA, BriscolaRules.newGame(BriscolaConfig()), 2, relay, relays)

    /** Says something at the table with [session], bypassing what a real guest would refrain from saying. */
    private fun TestScope.say(table: Sitting<*, *, *, *>, session: SessionKey, message: TableMessage) {
        val socket = table.relay.connect(
            "wss://one.test",
            object : RelayListener {
                override fun onOpen() = Unit

                override fun onText(text: String) = Unit

                override fun onEnded() = Unit
            },
        )
        socket.send(Frames.publish(session.seal(table.invite.table, message, table.invite.host, System.currentTimeMillis() / 1000)))
        socket.close()
        runCurrent()
    }

    private fun play(seat: Int, action: BriscolaAction.Play, seq: Int, id: String) = TableMessage.Action(
        id,
        seq,
        Json.encodeToJsonElement(BriscolaAction.serializer(), action.copy(seat = seat)),
    )

    @Test
    fun `a guest takes a seat, learns who hosts and sees only its own cards`() = runTest {
        val table = briscola()
        table.open()
        table.seat()
        val guest = table.guests.single()
        assertEquals(1, guest.status.value.seat)
        assertEquals(account(5).publicKey, guest.status.value.host)
        assertEquals(listOf(account(5).publicKey, account(101).publicKey), table.host.status.value.players)

        table.start()
        table.checkViews()

        val view = guest.status.value.observation!!
        assertEquals(3, view.hand.size)
    }

    @Test
    fun `relays and strangers learn nothing about the cards`() = runTest {
        val table = briscola()
        table.open()
        table.seat()
        table.start()
        table.playToTheEnd(Random(1), limit = 200)

        assertTrue(table.host.status.value.over)
        val ciphertext = Regex("[A-Za-z0-9+/=]+")
        for (event in table.relay.received) {
            assertEquals(TableProtocol.MESSAGE_KIND, event.kind)
            // Base64 has no braces or quotes: nothing readable gets out.
            assertTrue("clear text on a relay", ciphertext.matches(event.content))
            assertNull("opened by a stranger", SessionKey().open(table.invite.table, event))
            // No account key ever appears on the wire.
            assertFalse(event.pubkey == account(5).publicKey || event.pubkey == account(101).publicKey)
            assertEquals(listOf("p"), event.tags.map { it[0] })
        }
    }

    @Test
    fun `no seat for a wrong secret, a full table or a late comer`() = runTest {
        val table = briscola()
        table.open()

        val wrong = table.guest(101, invitation = table.invite.copy(secret = "0".repeat(32)))
        assertTrue(wrong.join())
        table.await("the wrong secret is refused") { wrong.status.value.phase == GuestPhase.REFUSED }
        assertEquals(Refusal.SECRET, wrong.status.value.refusal)

        val samePersonAsHost = table.guest(5)
        assertTrue(samePersonAsHost.join())
        table.await("the host's account is refused") { samePersonAsHost.status.value.phase == GuestPhase.REFUSED }
        assertEquals(Refusal.CLAIM, samePersonAsHost.status.value.refusal)

        assertFalse(table.host.start())
        table.seat()
        val third = table.guest(102)
        assertTrue(third.join())
        table.await("the third is refused") { third.status.value.phase == GuestPhase.REFUSED }
        assertEquals(Refusal.FULL, third.status.value.refusal)

        table.start()
        val late = table.guest(103)
        assertTrue(late.join())
        table.await("the late comer is refused") { late.status.value.phase == GuestPhase.REFUSED }
        assertEquals(Refusal.STARTED, late.status.value.refusal)

        assertFalse(table.guest(104, invitation = table.invite.copy(rules = "chess/1")).join())
    }

    @Test
    fun `leaving before the deal frees the seat`() = runTest {
        val table = briscola()
        table.open()
        table.seat()

        table.guests.single().leave()
        runCurrent()

        assertEquals(listOf(account(5).publicKey, null), table.host.status.value.players)
        assertFalse(table.host.start())
    }

    @Test
    fun `the host does only what the rules allow, to whom it is allowed`() = runTest {
        val table = briscola()
        table.open()
        val session = SessionKey()
        val guest = table.guest(101, session)
        assertTrue(guest.join())
        table.guests += guest
        table.await("seated") { guest.status.value.phase == GuestPhase.LOBBY }
        table.start()
        val random = Random(2)
        while (BriscolaRules.actor(table.host.wholeState!!) != Actor.Player(1)) table.move(random)
        table.checkViews()

        val state = table.host.wholeState!!
        val seq = table.host.status.value.seq
        val legal = BriscolaRules.legalActions(state).first() as BriscolaAction.Play
        val hostCard = BriscolaRules.observe(state, 0).hand.first().id

        say(table, SessionKey(), play(1, legal, seq, "stranger"))
        say(table, session, play(0, legal, seq, "as-the-host"))
        say(table, session, play(1, legal.copy(card = hostCard), seq, "not-my-card"))
        say(table, session, play(1, legal, seq - 1, "stale"))
        say(table, session, TableMessage.Action("garbage", seq, JsonObject(mapOf("seat" to JsonPrimitive(1)))))
        val deal = BriscolaAction.Deal(BriscolaRules.deck(state).map { it.id })
        say(table, session, TableMessage.Action("deal", seq, Json.encodeToJsonElement(BriscolaAction.serializer(), deal)))

        assertEquals("nothing of that moved the game", seq, table.host.status.value.seq)
        assertEquals(state, table.host.wholeState)

        // A real move, then the same one again, as when the answer is lost.
        say(table, session, play(1, legal, seq, "mine"))
        val after = table.host.wholeState
        say(table, session, play(1, legal, seq, "mine"))
        assertEquals(seq + 1, table.host.status.value.seq)
        assertEquals(after, table.host.wholeState)
    }

    @Test
    fun `a move that is refused is reported to who made it`() = runTest {
        val table = briscola()
        table.open()
        table.seat()
        table.start()
        val random = Random(3)
        while (BriscolaRules.actor(table.host.wholeState!!) != Actor.Player(0)) table.move(random)
        table.checkViews()
        val guest = table.guests.single()
        val seq = table.host.status.value.seq

        assertTrue(guest.play(BriscolaAction.Play(1, guest.status.value.observation!!.hand.first().id)))
        runCurrent()

        assertEquals(ActionRejection.NOT_YOUR_TURN, guest.status.value.rejection)
        assertFalse(guest.status.value.pending)
        assertEquals(seq, table.host.status.value.seq)
    }

    @Test
    fun `a game gets through relays that lose messages and drop connections`() = runTest {
        val relay = InMemoryRelay()
        relay.unreachable += "wss://dead.test"
        val random = Random(4)
        relay.swallow = { random.nextInt(3) == 0 }
        val table = briscola(relay, listOf("wss://one.test", "wss://two.test", "wss://dead.test"))
        table.open()
        table.seat()
        table.start()

        var moves = 0
        while (!table.host.status.value.over && moves < 200) {
            if (moves % 7 == 3) relay.drop("wss://one.test")
            if (moves % 11 == 5) relay.drop("wss://two.test")
            table.move(random)
            table.checkViews()
            moves++
        }

        assertTrue(table.host.status.value.over)
        assertEquals(table.host.status.value.observation!!.winner, table.guests.single().status.value.observation!!.winner)
    }

    @Test
    fun `an app that restarted takes its seat back with the same account`() = runTest {
        val table = briscola()
        table.open()
        table.seat()
        table.start()
        table.move(Random(5))
        table.guests.single().close()

        val again = table.guest(101)
        assertTrue(again.join())
        table.guests[0] = again

        table.checkViews()
        assertEquals(GuestPhase.PLAYING, again.status.value.phase)
        table.playToTheEnd(Random(5), limit = 200)
        assertTrue(table.host.status.value.over)
    }

    @Test
    fun `a table opened hours ago can still be joined`() = runTest {
        val relay = InMemoryRelay()
        var hostClock = System.currentTimeMillis() / 1000 - 3 * 3_600
        val host = HostTable(
            BRISCOLA,
            BriscolaRules.newGame(BriscolaConfig()),
            seats = 2,
            relays = listOf("wss://one.test"),
            account = account(5),
            connector = relay,
            scope = backgroundScope,
            now = { hostClock },
        )
        val invite = requireNotNull(host.open())
        hostClock = System.currentTimeMillis() / 1000
        val guest = GuestTable(BRISCOLA, invite, account(101), relay, backgroundScope)

        assertTrue(guest.join())
        runCurrent()

        assertEquals(GuestPhase.LOBBY, guest.status.value.phase)
        assertEquals(account(5).publicKey, guest.status.value.host)
    }

    @Test
    fun `closing the table tells the guests`() = runTest {
        val table = briscola()
        table.open()
        table.seat()
        table.start()

        table.host.close()
        runCurrent()

        assertEquals(GuestPhase.CLOSED, table.guests.single().status.value.phase)
        assertFalse(table.host.start())
    }
}
