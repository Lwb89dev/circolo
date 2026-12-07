@file:OptIn(ExperimentalCoroutinesApi::class)

package io.github.lwb89dev.circolo.app

import android.app.Notification
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.ui.BriscolaGame
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.ui.BurracoGame
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataGame
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.feature.online.HostSession
import io.github.lwb89dev.circolo.feature.online.KeptTable
import io.github.lwb89dev.circolo.feature.online.KeptTables
import io.github.lwb89dev.circolo.feature.online.NearbyInvitation
import io.github.lwb89dev.circolo.feature.online.OnlineSpec
import io.github.lwb89dev.circolo.feature.online.OpenResult
import io.github.lwb89dev.circolo.feature.online.TableError
import io.github.lwb89dev.circolo.feature.online.TableSession
import io.github.lwb89dev.circolo.feature.online.TableSessions
import io.github.lwb89dev.circolo.feature.online.TableVault
import io.github.lwb89dev.circolo.mahjong.MahjongConfig
import io.github.lwb89dev.circolo.mahjong.MahjongGame
import io.github.lwb89dev.circolo.mahjong.MahjongVariant
import io.github.lwb89dev.circolo.mahjong.MahjongView
import io.github.lwb89dev.circolo.mercante.MercanteAction
import io.github.lwb89dev.circolo.mercante.MercanteConfig
import io.github.lwb89dev.circolo.mercante.MercanteGame
import io.github.lwb89dev.circolo.mercante.MercanteView
import io.github.lwb89dev.circolo.multiplayer.NearbyTransportFactory
import io.github.lwb89dev.circolo.multiplayer.SessionKey
import io.github.lwb89dev.circolo.multiplayer.TableInvite
import io.github.lwb89dev.circolo.multiplayer.TableTransport
import io.github.lwb89dev.circolo.nostr.LocalKeySigner
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.testing.InMemoryRelay
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.ui.ItalianGame
import io.github.lwb89dev.circolo.poker.ui.TexasGame
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ui.ScalaGame
import io.github.lwb89dev.circolo.scopa.ui.ScopaSetup
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteGame
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteTableConfig
import io.github.lwb89dev.circolo.table.SharedUpdate
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.ui.TressetteGame
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Where a test keeps tables: as the app does, without a Keystore. */
private object PlainVault : TableVault {
    override fun seal(plain: String) = "sealed:$plain"

    override fun open(sealed: String) = sealed.removePrefix("sealed:")
}

/**
 * Every game of the app played between two phones, through the app's own table sessions, over a relay in memory:
 * one hosts, the other joins from a link, the computer takes what is left.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class OnlinePlayTest {

    private val relay = InMemoryRelay()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val deck: (String, JsonElement) -> String = { _, _ -> "napoletane" }

    @Test
    fun aGuestIsToldWhichCardsTheTableUses() = runTest {
        val asked = ArrayList<String?>()
        val host = phone(5, "Anna")
        val guest = phone(101, "Bruno")
        // The composition left at its default must reach the guest too, or a French favourite deck could be chosen
        // for Italian cards.
        val setup = game(BriscolaGame.gameId, 2, BriscolaGame.encode(BriscolaConfig()))
        val hosting = (host.host(BriscolaGame.gameId, setup) as OpenResult.Opened).session as HostSession<*, *, *, *>
        runCurrent()
        val joined = guest.join(hosting.invite) { _, config ->
            asked += compositionOf(config)
            "napoletane"
        } as OpenResult.Opened
        pass()
        assertTrue(hosting.start())
        pass()

        assertEquals(listOf<String?>("latin-40"), asked)
        assertEquals("napoletane", joined.session.setup.deckId)
    }

    private fun TestScope.phone(account: Int, name: String, offline: Boolean = false): TableSessions {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val kept = KeptTables(context.getSharedPreferences("phone-$account", Context.MODE_PRIVATE), PlainVault)
        kept.write(null)
        return TableSessions(
            specs = ONLINE_GAMES,
            signer = {
                check(!offline) { "Bluetooth must not access an account" }
                LocalKeySigner("%064x".format(account))
            },
            connector = lazy {
                check(!offline) { "Bluetooth must not open a relay" }
                relay
            },
            kept = kept,
            relays = listOf("wss://one.test"),
            parent = backgroundScope,
            io = dispatcher,
            thinking = dispatcher,
            botPaceMillis = 10,
            now = { 1_800_000_000 + testScheduler.currentTime / 1_000 },
        ).also { it.name = name }
    }

    private fun TestScope.pass(millis: Long = 100) {
        advanceTimeBy(millis)
        runCurrent()
    }

    /** What one phone sees, and the move its person would make now. */
    private inner class Player<A : Any, E : Any, O : Any>(
        private val session: TableSession<*, A, E, O>,
        private val spec: OnlineSpec<*, A, E, O>,
        scope: TestScope,
    ) {
        var seen: SharedUpdate.Step<E, O>? = null
        var refused: String? = null
        private val random = SplitMix64(session.id)
        private var answered = -1 to -1

        init {
            session.updates.onEach { update ->
                when (update) {
                    is SharedUpdate.Step -> seen = update
                    is SharedUpdate.Rejected -> refused = update.code
                }
            }.launchIn(scope.backgroundScope)
        }

        suspend fun play() {
            val step = seen ?: return
            if (step.over || step.turn != session.me || answered == step.match to step.seq) return
            answered = step.match to step.seq
            val move = spec.computer(1).decide(step.observation, ThinkingBudget(effort = 0.1), random)
            assertNull(session.submit(move))
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <A : Any, E : Any, O : Any> TestScope.playerFor(session: TableSession<*, *, *, *>) =
        Player(session as TableSession<*, A, E, O>, session.spec as OnlineSpec<*, A, E, O>, this)

    private suspend fun TestScope.sitDown(
        gameId: String,
        setup: TableSetup,
        host: TableSessions,
        guest: TableSessions,
    ): Pair<HostSession<*, *, *, *>, TableSession<*, *, *, *>> {
        val opened = host.host(gameId, setup) as OpenResult.Opened
        val hosting = opened.session as HostSession<*, *, *, *>
        runCurrent()
        val joined = guest.join(hosting.invite, deck) as OpenResult.Opened
        pass()
        assertEquals("$gameId: the guest sat down", 2, hosting.state.value.seats.count { it.key != null })
        hosting.fillWithComputers()
        runCurrent()
        assertTrue("$gameId: the table is full", hosting.state.value.full)
        assertTrue("$gameId: the game started", hosting.start())
        pass()
        assertTrue(joined.session.state.value.started)
        return hosting to joined.session
    }

    private suspend fun TestScope.toTheEnd(
        gameId: String,
        hosting: TableSession<*, *, *, *>,
        joined: TableSession<*, *, *, *>,
        players: List<Player<*, *, *>>,
    ) {
        var turns = 0
        while (!(hosting.state.value.over && players.all { it.seen?.over == true })) {
            check(turns++ < 20_000) { "$gameId never ended; refused: ${players.map { it.refused }}" }
            players.forEach { it.play() }
            pass(20)
        }
        assertTrue(joined.state.value.over)
        assertEquals("$gameId: no move of a person was refused", List(players.size) { null }, players.map { it.refused })
        assertEquals(1, players.map { it.seen!!.seq }.distinct().size)
    }

    private suspend fun TestScope.wholeGame(gameId: String, setup: TableSetup, rematch: Boolean = false) {
        val host = phone(5, "Anna")
        val guest = phone(101, "Bruno")
        val (hosting, joined) = sitDown(gameId, setup, host, guest)
        val players = listOf(playerFor<Any, Any, Any>(hosting), playerFor<Any, Any, Any>(joined))
        runCurrent()
        assertEquals(1, joined.me)
        assertEquals(setup.players, joined.setup.players)
        toTheEnd(gameId, hosting, joined, players)
        if (rematch) {
            assertTrue(hosting.rematch())
            pass()
            assertEquals(1, players[1].seen!!.match)
            toTheEnd(gameId, hosting, joined, players)
        }
        joined.leave()
        hosting.leave()
        runCurrent()
        assertNull(host.current.value)
        assertNull(guest.current.value)
        assertNull(host.saved())
        assertNull(guest.saved())
    }

    /** Routes the actual signed events by public key, in place of the Android sockets. */
    private class NearbyBus {
        private val endpoints = mutableMapOf<String, (NostrEvent) -> Boolean>()
        var dropFor: String? = null
        var admitting = true
        lateinit var invite: TableInvite
        val closed: Boolean get() = endpoints.isEmpty()

        private fun endpoint(key: SessionKey, receive: (NostrEvent) -> Boolean): TableTransport {
            endpoints[key.publicKey] = receive
            return object : TableTransport {
                override fun publish(event: NostrEvent) {
                    val to = event.tag("p")
                    if (key.publicKey != dropFor && to != dropFor) endpoints[to]?.invoke(event)
                }

                override fun stopAdmissions() {
                    admitting = false
                }

                override fun close() {
                    endpoints.remove(key.publicKey)
                }
            }
        }

        val host = NearbyTransportFactory { invite, key, _, receive ->
            // The same invitation codec is used on the Bluetooth connection.
            assertNull(TableInvite.parse(invite.toNearbyLink()))
            this.invite = checkNotNull(TableInvite.parseNearby(invite.toNearbyLink()))
            endpoint(key, receive)
        }

        fun guest(key: SessionKey) = NearbyInvitation(invite, NearbyTransportFactory { _, session, _, receive ->
            assertEquals(key.publicKey, session.publicKey)
            endpoint(key, receive)
        }, key)
    }

    @Test
    fun chiamataViaNearbyWithFivePlayersAndAReconnection() = runTest {
        val bus = NearbyBus()
        val hostPhone = phone(5, "Anna", offline = true)
        val setup = game(ChiamataGame.gameId, 5, ChiamataGame.encode(ChiamataConfig(hands = 1)))
        val host = (hostPhone.hostNearby(ChiamataGame.gameId, setup, bus.host) as OpenResult.Opened)
            .session as HostSession<*, *, *, *>
        val keys = List(4) { SessionKey() }
        val guests = keys.mapIndexed { index, key ->
            val phone = phone(11 + index, "Guest ${index + 1}", offline = true)
            val result = phone.joinNearby({ bus.guest(key) }, deck) as OpenResult.Opened
            pass()
            assertNull(phone.saved())
            result.session
        }
        assertEquals(listOf(1, 2, 3, 4), guests.map { it.me })
        assertEquals(5, host.state.value.seats.count { it.taken && !it.computer })
        assertTrue(host.start())
        pass()
        assertFalse(bus.admitting)

        val players = (listOf(host) + guests).map { playerFor<Any, Any, Any>(it) }
        runCurrent()
        bus.dropFor = keys.last().publicKey
        pass(52_000)
        assertTrue(guests.last().state.value.hostSilent)
        assertTrue(host.state.value.seats.last().away)
        bus.dropFor = null
        guests.last().refresh()
        pass()
        assertFalse(guests.last().state.value.hostSilent)
        assertFalse(host.state.value.seats.last().away)

        toTheEnd(ChiamataGame.gameId, host, guests.last(), players)
        host.leave()
        pass()
        guests.forEach {
            assertTrue(it.state.value.closed)
            it.leave()
        }
        assertTrue(bus.closed)
        assertNull(hostPhone.saved())
    }

    @Test
    fun mahjongAndMercanteStartViaNearbyWithTheirOwnGuestViews() = runTest {
        // The Romagnolo scoring path can run on the JVM without the Android JNI library.
        val mahjong = game(MahjongGame.gameId, 4, MahjongGame.encode(MahjongConfig(MahjongVariant.ROMAGNOLO)))
        val mercante = game(MercanteGame.gameId, 8, MercanteGame.encode(MercanteConfig(players = 8)))
        for ((id, setup) in listOf(MahjongGame.gameId to mahjong, MercanteGame.gameId to mercante)) {
            val bus = NearbyBus()
            val hostPhone = phone(30, "Host", offline = true)
            val host = (hostPhone.hostNearby(id, setup, bus.host) as OpenResult.Opened).session as HostSession<*, *, *, *>
            val guests = (1 until setup.players).map { seat ->
                val phone = phone(40 + seat, "Guest $seat", offline = true)
                val result = phone.joinNearby({ bus.guest(SessionKey()) }) { game, _ -> game } as OpenResult.Opened
                pass()
                result.session
            }
            assertTrue(host.start())
            val players = (listOf(host) + guests).map { playerFor<Any, Any, Any>(it) }
            pass()
            val guest = guests.first()
            assertEquals(1, guest.me)
            assertEquals(setup.players, guest.setup.players)
            assertEquals(id, guest.setup.deckId)
            val seen = checkNotNull(players[1].seen)
            when (val view = seen.observation) {
                is MahjongView -> {
                    assertEquals(1, view.me)
                    assertTrue(view.hand.isNotEmpty())
                    assertTrue(view.seats.all { it.hand == null })
                    assertEquals(MahjongVariant.ROMAGNOLO, MahjongGame.decode(guest.setup.config).variant)
                    assertEquals(0L, MahjongGame.decode(guest.setup.config).seed)
                }
                is MercanteView -> {
                    assertEquals(1, view.me)
                    assertEquals(8, view.hands.size)
                    assertFalse(view.allowBotTrades)
                    assertEquals(0L, MercanteGame.decode(guest.setup.config).seed)
                }
                else -> error("Wrong observation for $id")
            }
            val turn = checkNotNull(seen.turn)
            val actor = (listOf(host) + guests)[turn].table<Any, Any, Any>()
            val observation = checkNotNull(players[turn].seen).observation
            val action = if (observation is MahjongView) observation.legal.first() else MercanteAction.Pass
            val otherSeat = if (turn == 1) 2 else 1
            assertNull(guests[otherSeat - 1].table<Any, Any, Any>().submit(action))
            pass()
            assertEquals("not-your-turn", players[otherSeat].refused)
            assertNull(actor.submit(action))
            pass()
            assertTrue(checkNotNull(players[1].seen).seq > seen.seq)
            host.leave()
            guests.forEach { it.leave() }
        }
    }

    private fun game(gameId: String, players: Int, config: JsonElement, level: Int = 1) =
        TableSetup(difficulty = level, deckId = "napoletane", players = players, config = config)

    @Test
    fun scopaInPairs() = runTest {
        wholeGame("scopa", scopaTableSetup(ScopaSetup(players = 4, target = 11)), rematch = true)
    }

    @Test
    fun briscola() = runTest {
        wholeGame(BriscolaGame.gameId, game(BriscolaGame.gameId, 2, BriscolaGame.encode(BriscolaConfig())))
    }

    @Test
    fun tressetteInPairs() = runTest {
        wholeGame(TressetteGame.gameId, game(TressetteGame.gameId, 4, TressetteGame.encode(TressetteConfig())))
    }

    @Test
    fun setteEMezzo() = runTest {
        val config = SetteTableConfig(SetteConfig(players = 5, firstBanker = 0, hands = 3))
        wholeGame(SetteGame.gameId, game(SetteGame.gameId, 5, SetteGame.encode(config)))
    }

    @Test
    fun scalaQuaranta() = runTest {
        wholeGame(ScalaGame.gameId, game(ScalaGame.gameId, 3, ScalaGame.encode(ScalaConfig(players = 3, targetScore = 41))))
    }

    @Test
    fun burraco() = runTest {
        wholeGame(BurracoGame.gameId, game(BurracoGame.gameId, 4, BurracoGame.encode(BurracoConfig(players = 4, targetScore = 100))))
    }

    @Test
    fun briscolaChiamataForFiveWithARematch() = runTest {
        val config = ChiamataConfig(hands = 2)
        wholeGame(ChiamataGame.gameId, game(ChiamataGame.gameId, 5, ChiamataGame.encode(config)), rematch = true)
    }

    @Test
    fun texasForSevenWithTheStrongestComputers() = runTest {
        val config = PokerConfig(PokerVariant.TEXAS, players = 7, handLimit = 3)
        wholeGame(TexasGame.gameId, game(TexasGame.gameId, 7, TexasGame.encode(config), level = 7))
    }

    @Test
    fun italianPokerForFive() = runTest {
        val config = PokerConfig(PokerVariant.ITALIAN, players = 5, handLimit = 3)
        wholeGame(ItalianGame.gameId, game(ItalianGame.gameId, 5, ItalianGame.encode(config), level = 7))
    }

    @Test
    fun aHostWhoseAppWasClosedTakesTheTableUpAgain() = runTest {
        val setup = game(BriscolaGame.gameId, 4, BriscolaGame.encode(BriscolaConfig(players = 4)))
        val host = phone(5, "Anna")
        val guest = phone(101, "Bruno")
        val (hosting, joined) = sitDown(BriscolaGame.gameId, setup, host, guest)
        val first = listOf(playerFor<Any, Any, Any>(hosting), playerFor<Any, Any, Any>(joined))
        repeat(60) {
            first.forEach { it.play() }
            pass(20)
        }
        val seq = first[1].seen!!.seq
        assertTrue(seq > 0)
        val saved = host.saved()
        assertNotNull(saved as KeptTable.Hosting)

        // The app is gone and comes back: a new set of sessions over the same preferences.
        val dispatcher = StandardTestDispatcher(testScheduler)
        val kept = KeptTables(context.getSharedPreferences("phone-5", Context.MODE_PRIVATE), PlainVault)
        val again = TableSessions(
            specs = ONLINE_GAMES,
            signer = { LocalKeySigner("%064x".format(5)) },
            connector = lazy { relay },
            kept = kept,
            relays = listOf("wss://one.test"),
            parent = backgroundScope,
            io = dispatcher,
            thinking = dispatcher,
            botPaceMillis = 10,
            now = { 1_800_000_000 + testScheduler.currentTime / 1_000 },
        )
        kept.write(saved)
        val resumed = (again.resume(deck) as OpenResult.Opened).session as HostSession<*, *, *, *>
        pass(2_000)

        assertTrue(resumed.state.value.started)
        val players = listOf(playerFor<Any, Any, Any>(resumed), first[1])
        runCurrent()
        toTheEnd(BriscolaGame.gameId, resumed, joined, players)
    }

    @Test
    fun anInviteThatLeadsNowhereKeepsTheTableAlreadyKept() = runTest {
        val setup = game(BriscolaGame.gameId, 2, BriscolaGame.encode(BriscolaConfig()))
        val host = phone(5, "Anna")
        val first = (host.host(BriscolaGame.gameId, setup) as OpenResult.Opened).session
        runCurrent()
        val other = phone(101, "Bruno")
        val own = (other.host(BriscolaGame.gameId, setup) as OpenResult.Opened).session
        runCurrent()
        val before = other.saved()
        assertNotNull(before)

        // A wrong secret: refused.
        val wrong = first.invite.replace(Regex("secret=[0-9a-f]+"), "secret=" + "0".repeat(32))
        val tried = (other.join(wrong, deck) as OpenResult.Opened).session
        pass(5_000)

        assertEquals("secret", tried.state.value.refusal)
        assertEquals(before, other.saved())
        assertTrue(own.invite.isNotEmpty())
    }

    @Test
    fun onlyAHostedTableNeedsThePhoneToStayAwake() = runTest {
        val setup = game(BriscolaGame.gameId, 2, BriscolaGame.encode(BriscolaConfig()))
        val host = phone(5, "Anna")
        val guest = phone(101, "Bruno")
        var hostStarts = 0
        var guestStarts = 0
        backgroundScope.launch { whileHosting(host.current) { hostStarts++ } }
        backgroundScope.launch { whileHosting(guest.current) { guestStarts++ } }
        runCurrent()
        assertEquals(0, hostStarts)

        val first = (host.host(BriscolaGame.gameId, setup) as OpenResult.Opened).session
        guest.join(first.invite, deck)
        pass(2_000)

        assertEquals(1, hostStarts)
        assertEquals(0, guestStarts)

        host.leave()
        host.host(BriscolaGame.gameId, setup)
        runCurrent()
        assertEquals(2, hostStarts)
    }

    @Test
    fun theServiceShowsItsNotificationAndEndsByItselfWithoutATable() {
        val service = Robolectric.buildService(TableService::class.java).create()
        service.startCommand(0, 1)
        shadowOf(Looper.getMainLooper()).idle()

        val shadow = shadowOf(service.get())
        // The notification comes first, even when there is nothing to keep open any more.
        val notification = shadow.lastForegroundNotification
        assertNotNull(notification)
        assertEquals("Your table is open", notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue(shadow.isStoppedBySelf)
        service.destroy()
    }

    @Test
    fun aBadInviteOrNoAccountIsSaidPlainly() = runTest {
        val phone = phone(101, "Bruno")
        assertEquals(OpenResult.Failed(TableError.BAD_INVITE), phone.join("https://example.org", deck))
        val unknown = "circolo40://join?host=${"1".repeat(64)}&table=${"2".repeat(32)}&secret=${"3".repeat(32)}" +
            "&rules=chess/1&relay=wss://one.test"
        val result = phone.join(unknown, deck)
        assertTrue(result is OpenResult.Failed)
    }
}
