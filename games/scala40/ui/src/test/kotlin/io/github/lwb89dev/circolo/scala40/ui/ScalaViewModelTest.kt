package io.github.lwb89dev.circolo.scala40.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaEvent
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaPhase
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scala40.ScalaViolations
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private typealias Ui = TableUi<ScalaAction, ScalaEvent, ScalaObservation>

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScalaViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val database = CircoloDatabase.inMemory(ApplicationProvider.getApplicationContext())
    private val store = GameStore(database)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private fun viewModel(setup: TableSetup?) = ScalaViewModel(
        store = store,
        launch = setup,
        pace = { 0L },
        thinkingDispatcher = dispatcher,
        seeds = { 5L },
    )

    private fun setup(target: Int = 101) = TableSetup(
        difficulty = 2,
        deckId = "francesi",
        players = 2,
        config = ScalaGame.encode(ScalaConfig(players = 2, targetScore = target)),
    )

    private suspend fun TestScope.await(model: ScalaViewModel, condition: (Ui) -> Boolean): Ui =
        withContext(Dispatchers.Default) {
            withTimeout(30_000) {
                var seen = model.table.value
                while (!condition(seen)) {
                    testScheduler.advanceUntilIdle()
                    kotlinx.coroutines.delay(2)
                    seen = model.table.value
                }
                seen
            }
        }

    /** Un turno semplice: pesca, cala se il consiglio lo dice, scarta. */
    private suspend fun TestScope.playTurn(model: ScalaViewModel) {
        val view = model.table.value.view!!
        if (view.phase == ScalaPhase.DRAW) {
            model.drawStock()
        } else {
            val actions = ScalaRules.legalActions(view.asState())
            val action = actions.firstOrNull { it is ScalaAction.Lay }
                ?: actions.firstOrNull { it is ScalaAction.Attach }
                ?: actions.last { it is ScalaAction.Discard }
            model.play(action)
        }
        await(model) { !it.busy }
    }

    @Test
    fun `si pesca, si scarta e il computer risponde`() = runTest(dispatcher) {
        val model = viewModel(setup())
        val first = await(model) { it.myTurn }
        assertEquals(13, first.view!!.hand.size)
        model.drawStock()
        val drawn = await(model) { it.myTurn && it.view!!.phase == ScalaPhase.PLAY }
        assertEquals(14, drawn.view!!.hand.size)
        val card = drawn.view!!.hand.first { !it.isJoker }
        model.toggle(card)
        model.discard()
        await(model) { it.myTurn && it.view!!.phase == ScalaPhase.DRAW && it.view!!.hand.size == 13 }
    }

    @Test
    fun `l'ordine scelto e le combinazioni preparate`() = runTest(dispatcher) {
        val model = viewModel(setup())
        val ui = await(model) { it.myTurn }
        val hand = ui.view!!.hand
        model.sort(SortMode.BY_RANK)
        assertEquals(sortHand(hand, SortMode.BY_RANK).map { it.id }, model.order.value)
        val last = model.order.value.last()
        model.toggle(hand.first { it.id == last })
        model.move(-1)
        assertEquals(last, model.order.value[model.order.value.size - 2])
        model.clearSelection()
        // Trascinata in testa.
        model.moveTo(last, 0)
        assertEquals(last, model.order.value.first())
        assertEquals(hand.size, model.order.value.toSet().size)
        // Tre carte a caso quasi mai formano una combinazione: l'errore è spiegato.
        val junk = listOf(hand[0], hand[1], hand[2])
        if (arrange(junk) == null) {
            junk.forEach(model::toggle)
            model.prepare()
            assertEquals(ScalaViolations.INVALID_MELD, model.table.value.violation)
        }
    }

    @Test
    fun `arrange riconosce scale con l'asso alto e il jolly`() {
        val deck = ScalaRules.deck(ScalaConfig())
        fun c(rank: Rank, suit: Suit) = deck.first { it.face == CardFace.Suited(suit, rank) }
        val joker = deck.first { it.isJoker }
        val high = arrange(listOf(c(Rank.ACE, Suit.CUPS), c(Rank.KING, Suit.CUPS), c(Rank.QUEEN, Suit.CUPS)))
        assertNotNull(high)
        assertEquals(31, high!!.points)
        assertEquals(30, arrange(listOf(c(Rank.KING, Suit.CUPS), joker, c(Rank.JACK, Suit.CUPS)))!!.points)
        assertNull(arrange(listOf(c(Rank.KING, Suit.CUPS), c(Rank.ACE, Suit.CUPS), c(Rank.TWO, Suit.CUPS))))
    }

    @Test
    fun `una partita intera finisce ed entra nelle statistiche`() = runTest(dispatcher) {
        val model = viewModel(setup(target = 20))
        var turns = 0
        while (!model.table.value.finished) {
            val ui = await(model) { it.myTurn || it.finished || it.pause != null && it.shown == null }
            when {
                ui.finished -> break
                ui.pause != null -> model.proceed()
                else -> playTurn(model)
            }
            testScheduler.advanceUntilIdle()
            check(++turns < 2_000) { "la partita non finisce" }
        }
        await(model) { it.finished && it.shown == null }
        withContext(Dispatchers.Default) {
            withTimeout(10_000) { while (store.load(SCALA_GAME_ID) != null) kotlinx.coroutines.delay(5) }
        }
        val result = store.allResults.first().single()
        assertTrue(result.outcome in setOf("win", "loss", "draw"))
    }
}
