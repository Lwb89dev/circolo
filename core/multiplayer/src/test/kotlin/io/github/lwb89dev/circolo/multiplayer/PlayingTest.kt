@file:OptIn(ExperimentalCoroutinesApi::class)

package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaEvent
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.nostr.Frames
import io.github.lwb89dev.circolo.nostr.RelayListener
import io.github.lwb89dev.circolo.nostr.testing.InMemoryRelay
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private typealias Host = HostTable<io.github.lwb89dev.circolo.briscola.BriscolaState, BriscolaAction, BriscolaEvent, BriscolaObservation>
private typealias Guest = GuestTable<BriscolaAction, BriscolaEvent, BriscolaObservation>
private typealias Step = TableStep<BriscolaEvent, BriscolaObservation>

private val SILENT = object : RelayListener {
    override fun onOpen() = Unit

    override fun onText(text: String) = Unit

    override fun onEnded() = Unit
}

/** A computer that plays the first card it holds. */
private val FIRST_CARD = Bot<BriscolaObservation, BriscolaAction> { view -> view.legalPlays().first() }

/** What it takes to actually play: computers, absences, rematches, restarts. */
class PlayingTest {

    private val relay = InMemoryRelay()
    private val relays = listOf("wss://one.test")

    /** The table's clock follows the test's. */
    private fun TestScope.clock(): () -> Long = { 1_800_000_000 + testScheduler.currentTime / 1_000 }

    private fun TestScope.host(
        seats: Int = 2,
        name: String? = "Anna",
        memory: HostMemory? = null,
    ): Host = HostTable(
        BRISCOLA,
        BriscolaRules.newGame(BriscolaConfig(players = seats)),
        seats,
        relays,
        account(5),
        relay,
        backgroundScope,
        now = clock(),
        name = name,
        memory = memory,
        botPaceMillis = 100,
    )

    private fun TestScope.guest(invite: TableInvite, number: Int = 101, name: String? = "Bruno"): Guest =
        GuestTable(BRISCOLA, invite, account(number), relay, backgroundScope, now = clock(), name = name)

    private fun TestScope.collect(guest: Guest): List<Step> {
        val steps = ArrayList<Step>()
        backgroundScope.launch { guest.steps.collect { steps += it } }
        return steps
    }

    private fun TestScope.pass(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    /** Plays the human seats at random until the game is over; the computer takes care of its own. */
    private suspend fun TestScope.finish(host: Host, vararg guests: Guest, random: Random = Random(1)) {
        repeat(600) {
            if (host.status.value.over) return
            val status = host.status.value
            if (status.turn == 0 && !status.bots[0]) {
                host.play(status.observation!!.legalPlays().random(random))
            } else {
                guests.firstOrNull { it.status.value.seat == status.turn && it.status.value.seq == status.seq }?.let { guest ->
                    guest.play(guest.status.value.observation!!.legalPlays().random(random))
                }
            }
            pass(500)
        }
        error("the game never ended")
    }

    @Test
    fun `the computer fills the seats nobody takes, and plays them`() = runTest {
        val host = host(seats = 4)
        val invite = requireNotNull(host.open())
        val guest = guest(invite)
        val steps = collect(guest)
        assertTrue(guest.join())
        runCurrent()
        assertFalse(host.start())

        val seat = guest.status.value.seat!!
        for (free in (1..3) - seat) assertTrue(host.setBot(free, FIRST_CARD))
        assertTrue(host.status.value.full)
        runCurrent()
        assertEquals(List(4) { it != 0 && it != seat }, guest.status.value.bots)
        assertTrue(host.start())
        runCurrent()
        finish(host, guest)

        pass(1_000)
        assertTrue(guest.status.value.over)
        assertEquals(host.status.value.seq, guest.status.value.seq)
        // Every state the guest saw came with what led to it.
        assertTrue(steps.drop(1).all { it.events.isNotEmpty() })
        assertEquals(steps.map { it.seq }, steps.map { it.seq }.distinct().sorted())
        assertNotNull(steps.firstOrNull { step -> step.by != null && step.events.any { it is BriscolaEvent.Played } })
    }

    @Test
    fun `a friend who arrives takes the place of a computer`() = runTest {
        val host = host(seats = 2)
        val invite = requireNotNull(host.open())
        assertTrue(host.setBot(1, FIRST_CARD))

        val guest = guest(invite)
        assertTrue(guest.join())
        runCurrent()

        assertEquals(1, guest.status.value.seat)
        assertEquals(listOf(false, false), host.status.value.bots)
        assertEquals(listOf<String?>("Anna", "Bruno"), host.status.value.names)
        assertEquals(listOf<String?>("Anna", "Bruno"), guest.status.value.names)
    }

    @Test
    fun `whoever goes quiet is shown as away, the computer can stand in, and they take the seat back`() = runTest {
        val host = host()
        val invite = requireNotNull(host.open())
        val guest = guest(invite)
        assertTrue(guest.join())
        runCurrent()
        assertTrue(host.start())
        runCurrent()
        // A guest that is only thinking keeps being heard.
        pass(120_000)
        assertEquals(listOf(false, false), host.status.value.away)

        guest.close()
        pass(70_000)
        assertEquals(listOf(false, true), host.status.value.away)

        assertTrue(host.setBot(1, FIRST_CARD))
        runCurrent()
        assertEquals(listOf(false, true), host.status.value.bots)
        val before = host.status.value.seq
        if (host.status.value.turn == 0) host.play(host.status.value.observation!!.legalPlays().first())
        pass(2_000)
        assertTrue("the computer did not move for the absent seat", host.status.value.seq > before)

        // The same account, from a restarted app.
        val again = guest(invite)
        assertTrue(again.join())
        runCurrent()
        assertEquals(listOf(false, false), host.status.value.bots)
        assertEquals(listOf(false, false), host.status.value.away)
        finish(host, again)
        pass(1_000)
        assertTrue(again.status.value.over)
    }

    @Test
    fun `a rematch starts over with the same people`() = runTest {
        val host = host()
        val invite = requireNotNull(host.open())
        val guest = guest(invite)
        val steps = collect(guest)
        assertTrue(guest.join())
        runCurrent()
        assertTrue(host.start())
        runCurrent()
        assertFalse("not over yet", host.restart(BriscolaRules.newGame(BriscolaConfig())))
        finish(host, guest)
        pass(1_000)

        assertTrue(host.restart(BriscolaRules.newGame(BriscolaConfig(firstDealer = 1))))
        runCurrent()

        assertEquals(1, guest.status.value.match)
        assertFalse(guest.status.value.over)
        assertEquals(3, guest.status.value.observation!!.hand.size)
        assertTrue(steps.any { it.match == 1 })
        finish(host, guest)
    }

    @Test
    fun `a host that was closed carries its table on from what it remembered`() = runTest {
        relay.keepsEphemeral = true
        val first = host()
        val invite = requireNotNull(first.open())
        val guest = guest(invite)
        assertTrue(guest.join())
        runCurrent()
        assertTrue(first.start())
        runCurrent()
        val random = Random(3)
        repeat(7) {
            val status = first.status.value
            if (status.turn == 0) {
                first.play(status.observation!!.legalPlays().random(random))
            } else {
                guest.play(guest.status.value.observation!!.legalPlays().random(random))
            }
            pass(500)
        }
        val memory = requireNotNull(first.remember.value)
        val seq = first.status.value.seq
        val whole = first.wholeState
        assertFalse(memory.toString().contains(memory.sessionSecret))
        first.suspend()
        pass(60_000)
        assertTrue(guest.status.value.silent)

        val second = host(memory = memory)
        val sameInvite = requireNotNull(second.open())
        runCurrent()

        assertEquals(invite, sameInvite)
        assertEquals(seq, second.status.value.seq)
        assertEquals(whole, second.wholeState)
        pass(10_000)
        assertFalse(guest.status.value.silent)
        // The old messages the relays still hold changed nothing.
        assertEquals(seq, second.status.value.seq)
        finish(second, guest)
        pass(1_000)
        assertTrue(guest.status.value.over)
    }

    @Test
    fun `an old request to join does not take a seat back from the newer one`() = runTest {
        relay.keepsEphemeral = true
        val first = host()
        val invite = requireNotNull(first.open())
        val old = guest(invite)
        assertTrue(old.join())
        runCurrent()
        old.close()
        pass(5_000)
        val newer = guest(invite)
        assertTrue(newer.join())
        runCurrent()
        assertTrue(first.start())
        runCurrent()
        val memory = requireNotNull(first.remember.value)
        first.suspend()

        // The relay hands the new host both requests again, the newest first.
        val second = host(memory = memory)
        requireNotNull(second.open())
        pass(10_000)
        val status = second.status.value
        if (status.turn == 0) second.play(status.observation!!.legalPlays().first())
        pass(1_000)

        assertEquals(second.status.value.seq, newer.status.value.seq)
    }

    @Test
    fun `a state that does not hold together is ignored, whoever sends it`() = runTest {
        val session = SessionKey()
        val host = HostTable(
            BRISCOLA, BriscolaRules.newGame(BriscolaConfig()), 2, relays, account(5), relay, backgroundScope,
            session = session, now = clock(),
        )
        val invite = requireNotNull(host.open())
        val guestSession = SessionKey()
        val guest = GuestTable(BRISCOLA, invite, account(101), relay, backgroundScope, guestSession, now = clock())
        assertTrue(guest.join())
        runCurrent()
        assertTrue(host.start())
        runCurrent()
        val honest = guest.status.value
        val claim = requireNotNull(host.remember.value).claim
        val view = Json.encodeToJsonElement(BriscolaObservation.serializer(), honest.observation!!)
        fun forged(change: (TableMessage.State) -> TableMessage.State) {
            val state = TableMessage.State(1, honest.seq + 1, view, claim, honest.players)
            val socket = relay.connect(relays.single(), SILENT)
            socket.send(Frames.publish(session.seal(invite.table, change(state), guestSession.publicKey, clock()())))
            socket.close()
            runCurrent()
        }

        forged { it.copy(seat = 5) }
        forged { it.copy(turn = 9) }
        forged { it.copy(by = -1) }
        forged { it.copy(players = List(40) { null }) }
        // An observation of another seat than the one it says.
        forged { it.copy(seat = 0) }

        assertEquals(honest.seq, guest.status.value.seq)
        assertEquals(1, guest.status.value.seat)
        // The same message left as it is gets through: the ones above were dropped for what they said.
        forged { it }
        assertEquals(honest.seq + 1, guest.status.value.seq)
    }

    @Test
    fun `the host can free the seat of somebody who should not be there, for good`() = runTest {
        val host = host()
        val invite = requireNotNull(host.open())
        val unwanted = guest(invite)
        assertTrue(unwanted.join())
        runCurrent()
        assertFalse("not the host's own seat", host.remove(0))

        assertTrue(host.remove(1))
        runCurrent()

        assertEquals(GuestPhase.REFUSED, unwanted.status.value.phase)
        assertEquals(Refusal.REMOVED, unwanted.status.value.refusal)
        assertEquals(listOf(account(5).publicKey, null), host.status.value.players)
        // The same account with a new key is refused; another one sits down.
        val back = guest(invite)
        assertTrue(back.join())
        pass(5_000)
        assertEquals(Refusal.REMOVED, back.status.value.refusal)
        val other = guest(invite, number = 102)
        assertTrue(other.join())
        runCurrent()
        assertEquals(GuestPhase.LOBBY, other.status.value.phase)
        assertTrue(host.start())
        assertFalse("not after the start", host.remove(1))
    }

    @Test
    fun `an invite is found inside the message it was shared with`() = runTest {
        val invite = requireNotNull(host().open())
        val message = "Giochiamo!\nOpen the app and paste this.\n\n${invite.toLink()}\n"

        assertEquals(invite, TableInvite.parse(TableInvite.find(message)))
        assertEquals("nothing here", TableInvite.find("  nothing here "))
    }

    @Test
    fun `names are cleaned before they are shown`() {
        assertEquals("Anna", cleanName("  Anna \n"))
        assertEquals("Annaoz", cleanName("Anna‮oz​"))
        assertEquals(TableProtocol.MAX_NAME, cleanName("x".repeat(200))!!.length)
        assertNull(cleanName(" \t "))
        assertNull(cleanName(null))
    }

    @Test
    fun `a relay that refuses for the time tells both sides their clock is wrong`() = runTest {
        val host = host()
        val invite = requireNotNull(host.open())
        relay.refuse = { "invalid: ephemeral event expired" }
        val guest = guest(invite)
        assertTrue(guest.join())
        pass(10_000)

        assertTrue(guest.status.value.clockWrong)
        assertEquals(GuestPhase.JOINING, guest.status.value.phase)
        assertFalse(host.status.value.clockWrong)
        assertTrue(refusedForItsTime("invalid: created_at too early"))
        assertFalse(refusedForItsTime("rate-limited: slow down"))
    }

    @Test
    fun `the host sees its own game step by step`() = runTest {
        val host = host()
        val steps = ArrayList<Step>()
        backgroundScope.launch { host.steps.collect { steps += it } }
        val invite = requireNotNull(host.open())
        val guest = guest(invite)
        assertTrue(guest.join())
        runCurrent()
        assertTrue(host.start())
        runCurrent()
        finish(host, guest)

        assertTrue(steps.last().over)
        assertEquals((0..host.status.value.seq).toList(), steps.map { it.seq })
        assertTrue(steps.all { it.observation.seat == 0 })
        assertEquals(BriscolaRules.actor(host.wholeState!!), Actor.Nobody)
    }
}
