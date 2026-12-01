@file:OptIn(ExperimentalCoroutinesApi::class)

package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaEvent
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.nostr.LocalKeySigner
import io.github.lwb89dev.circolo.nostr.testing.InMemoryRelay
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

val BRISCOLA = OnlineGame(BriscolaRules, BriscolaAction.serializer(), BriscolaEvent.serializer(), BriscolaObservation.serializer())

/** Account `n` of the tests; 5 is the host's. */
fun account(n: Int) = LocalKeySigner("%064x".format(n))

/** A table on relays in memory: the host in seat 0 and a guest in every other seat. */
class Sitting<S : Any, A : Any, E : Any, O : Any>(
    private val test: TestScope,
    val game: OnlineGame<S, A, E, O>,
    initial: S,
    val seats: Int,
    val relay: InMemoryRelay = InMemoryRelay(),
    val relays: List<String> = listOf("wss://one.test"),
) {
    val host = HostTable(game, initial, seats, relays, account(5), relay, test.backgroundScope)
    lateinit var invite: TableInvite
    val guests = ArrayList<GuestTable<A, E, O>>()

    suspend fun open() {
        invite = requireNotNull(host.open())
        test.runCurrent()
    }

    fun guest(account: Int, session: SessionKey = SessionKey(), invitation: TableInvite = invite): GuestTable<A, E, O> =
        GuestTable(game, invitation, account(account), relay, test.backgroundScope, session)

    suspend fun seat() {
        for (n in 1 until seats) {
            val guest = guest(100 + n)
            assertTrue(guest.join())
            guests += guest
            await("guest $n is seated") { guest.status.value.phase == GuestPhase.LOBBY }
        }
    }

    suspend fun start() {
        await("every seat is taken") { host.status.value.players.none { it == null } }
        assertTrue(host.start())
        test.runCurrent()
    }

    /** Lets time pass until [done]: what was lost gets repeated. */
    fun await(what: String, done: () -> Boolean) {
        test.runCurrent()
        repeat(200) {
            if (done()) return
            test.advanceTimeBy(GuestTable.TICK_MILLIS)
            test.runCurrent()
        }
        error("gave up waiting until $what")
    }

    private fun inStep(guest: GuestTable<A, E, O>) =
        guest.status.value.let { it.seq == host.status.value.seq && !it.pending && it.observation != null }

    /** Every guest sees exactly what its seat may see. */
    fun checkViews() {
        val state = requireNotNull(host.wholeState)
        guests.forEachIndexed { index, guest ->
            await("guest ${index + 1} is up to date") { inStep(guest) }
            assertEquals(game.rules.observe(state, index + 1), guest.status.value.observation)
        }
    }

    /** One move of whoever's turn it is, chosen among the legal ones. */
    suspend fun move(random: Random) {
        val state = requireNotNull(host.wholeState)
        val seat = (game.rules.actor(state) as Actor.Player).seat
        val action = game.rules.legalActions(state).random(random)
        val before = host.status.value.seq
        if (seat == 0) {
            assertNull(host.play(action))
        } else {
            val guest = guests[seat - 1]
            await("seat $seat has the state") { inStep(guest) }
            assertTrue(guest.play(action))
        }
        await("the move of seat $seat is in") { host.status.value.seq > before }
    }

    /** @return the number of moves made */
    suspend fun playToTheEnd(random: Random, limit: Int, check: Boolean = true): Int {
        var moves = 0
        while (!host.status.value.over && moves < limit) {
            move(random)
            moves++
            if (check) checkViews()
        }
        return moves
    }
}
