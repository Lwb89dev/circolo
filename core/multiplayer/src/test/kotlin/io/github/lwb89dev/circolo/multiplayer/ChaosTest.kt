@file:OptIn(ExperimentalCoroutinesApi::class)

package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.BurracoRules
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.nostr.testing.InMemoryRelay
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaEvent
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ScopaEvent
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.SetteEvent
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.SetteRules
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.TressetteEvent
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.TressetteRules
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Whole stretches of every game over bad conditions: relays that lose a quarter of the messages, keep old ones and
 * hang up, apps that restart on either side, a player who vanishes and is replaced. Whatever happens, the game must
 * keep moving and every guest must end up seeing exactly what its seat may see.
 */
class ChaosTest {

    private class Chaos<S : Any, A : Any, E : Any, O : Any>(
        private val test: TestScope,
        private val game: OnlineGame<S, A, E, O>,
        private val initial: S,
        private val seats: Int,
        seed: Int,
    ) {
        private val random = Random(seed)
        private val relay = InMemoryRelay().also { relay ->
            relay.keepsEphemeral = true
            relay.swallow = { random.nextInt(4) == 0 }
        }
        private val relays = listOf("wss://one.test", "wss://two.test")
        private val now = { 1_800_000_000 + test.testScheduler.currentTime / 1_000 }
        private var memory: HostMemory? = null
        private lateinit var host: HostTable<S, A, E, O>
        private lateinit var invite: TableInvite
        private val guests = HashMap<Int, GuestTable<A, E, O>>()
        private val accounts = HashMap<GuestTable<A, E, O>, Int>()
        private val computer = Bot<O, A> { observation -> pick(observation) }

        /** Computers know no strategy: any legal move, taken from the host's own state. */
        private fun pick(observation: O): A {
            val state = requireNotNull(host.wholeState)
            return game.rules.legalActions(state).random(random)
        }

        private fun pass(millis: Long) {
            test.advanceTimeBy(millis)
            test.runCurrent()
        }

        private suspend fun openHost() {
            host = HostTable(
                game, initial, seats, relays, account(5), relay, test.backgroundScope,
                now = now, memory = memory, botPaceMillis = 50,
            )
            invite = requireNotNull(host.open())
            test.runCurrent()
        }

        private suspend fun join(number: Int): GuestTable<A, E, O> {
            val guest = GuestTable(game, invite, account(number), relay, test.backgroundScope, now = now)
            assertTrue(guest.join())
            accounts[guest] = number
            test.runCurrent()
            return guest
        }

        private fun seatOfAccount(number: Int): Int = host.status.value.players.indexOf(account(number).publicKey)

        /** @param humans guests, besides the host; the remaining seats are the computer's. */
        suspend fun run(humans: Int, moves: Int) {
            openHost()
            val joined = (0 until humans).map { join(101 + it) }
            repeat(100) { if (host.status.value.players.count { it != null } < humans + 1) pass(4_000) }
            assertEquals("everybody sat down", humans + 1, host.status.value.players.count { it != null })
            for (guest in joined) guests[seatOfAccount(accounts.getValue(guest))] = guest
            for (seat in 1 until seats) if (seat !in guests) host.setBot(seat, computer)
            assertTrue(host.start())
            test.runCurrent()

            var made = 0
            var stuck = 0
            var lastSeq = -1
            while (!host.status.value.over && made < moves) {
                when (random.nextInt(60)) {
                    0 -> relay.drop(relays.random(random))
                    1 -> {
                        // A guest's app is closed and opened again: same account, new session.
                        val seat = guests.keys.randomOrNull(random)
                        if (seat != null) {
                            val old = guests.getValue(seat)
                            val number = accounts.getValue(old)
                            old.close()
                            guests[seat] = join(number)
                        }
                    }
                    2 -> {
                        // The host's app is closed and opened again.
                        memory = requireNotNull(host.remember.value)
                        host.suspend()
                        pass(random.nextLong(1_000, 30_000))
                        openHost()
                        for (seat in 1 until seats) if (host.status.value.bots[seat]) host.setBot(seat, computer)
                    }
                    3 -> {
                        // Somebody vanishes; the computer stands in; later they come back.
                        val seat = guests.keys.randomOrNull(random)
                        if (seat != null) {
                            val old = guests.getValue(seat)
                            val number = accounts.getValue(old)
                            old.close()
                            pass(60_000)
                            host.setBot(seat, computer)
                            pass(5_000)
                            guests[seat] = join(number)
                        }
                    }
                }
                val status = host.status.value
                val turn = status.turn
                if (turn == 0 && !status.bots[0]) {
                    val state = requireNotNull(host.wholeState)
                    if (game.rules.actor(state) == Actor.Player(0)) {
                        host.play(game.rules.legalActions(state).random(random))
                        made++
                    }
                } else if (turn != null && !status.bots[turn]) {
                    val guest = guests.getValue(turn)
                    val seen = guest.status.value
                    val state = requireNotNull(host.wholeState)
                    if (seen.seq == status.seq && seen.match == status.match && !seen.pending) {
                        if (guest.play(game.rules.legalActions(state).random(random))) made++
                    }
                }
                pass(1_000)
                if (host.status.value.seq == lastSeq) {
                    stuck++
                    assertTrue(
                        "stuck at ${host.status.value.seq}, turn ${host.status.value.turn}: ${guests.mapValues { it.value.status.value.let { s -> "${s.phase} ${s.seq} pending=${s.pending}" } }}",
                        stuck < 200,
                    )
                } else {
                    stuck = 0
                    lastSeq = host.status.value.seq
                }
            }

            // Everything calms down: everybody ends up on the same state.
            relay.swallow = { false }
            repeat(60) { pass(4_000) }
            val state = requireNotNull(host.wholeState)
            for ((seat, guest) in guests) {
                if (host.status.value.bots[seat]) continue
                assertEquals("seat $seat", host.status.value.seq, guest.status.value.seq)
                assertEquals("seat $seat", game.rules.observe(state, seat), guest.status.value.observation)
            }
        }
    }

    private fun <S : Any, A : Any, E : Any, O : Any> chaos(
        game: OnlineGame<S, A, E, O>,
        initial: S,
        seats: Int,
        humans: Int,
        moves: Int = 80,
    ) {
        for (seed in 1..2) {
            runTest { Chaos(this, game, initial, seats, seed * 97 + seats).run(humans, moves) }
        }
    }

    @Test
    fun scopa() = chaos(
        OnlineGame(ScopaRules, ScopaAction.serializer(), ScopaEvent.serializer(), ScopaObservation.serializer()),
        ScopaRules.newGame(ScopaConfig(players = 4)),
        seats = 4,
        humans = 2,
    )

    @Test
    fun tressette() = chaos(
        OnlineGame(TressetteRules, TressetteAction.serializer(), TressetteEvent.serializer(), TressetteObservation.serializer()),
        TressetteRules.newGame(TressetteConfig(players = 4)),
        seats = 4,
        humans = 3,
    )

    @Test
    fun setteEMezzo() = chaos(
        OnlineGame(SetteRules, SetteAction.serializer(), SetteEvent.serializer(), SetteObservation.serializer()),
        SetteRules.newGame(SetteConfig(players = 6, hands = 6)),
        seats = 6,
        humans = 3,
    )

    @Test
    fun scalaQuaranta() = chaos(
        OnlineGame(ScalaRules, ScalaAction.serializer(), ScalaEvent.serializer(), ScalaObservation.serializer()),
        ScalaRules.newGame(ScalaConfig(players = 3)),
        seats = 3,
        humans = 2,
    )

    @Test
    fun burraco() = chaos(
        OnlineGame(BurracoRules, BurracoAction.serializer(), BurracoEvent.serializer(), BurracoObservation.serializer()),
        BurracoRules.newGame(BurracoConfig(players = 4)),
        seats = 4,
        humans = 2,
    )

    @Test
    fun texas() = chaos(
        OnlineGame(TexasRules, PokerAction.serializer(), PokerEvent.serializer(), PokerObservation.serializer()),
        TexasRules.newGame(PokerConfig(PokerVariant.TEXAS, players = 7, refill = true, handLimit = 20)),
        seats = 7,
        humans = 5,
    )

    @Test
    fun italianPoker() = chaos(
        OnlineGame(ItalianPokerRules, PokerAction.serializer(), PokerEvent.serializer(), PokerObservation.serializer()),
        ItalianPokerRules.newGame(PokerConfig(PokerVariant.ITALIAN, players = 5, refill = true, handLimit = 20)),
        seats = 5,
        humans = 3,
    )
}
