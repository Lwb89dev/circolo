package io.github.lwb89dev.circolo.chiamata.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.chiamata.ChiamataAction
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ChiamataEvent
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ChiamataPhase
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.persistence.MatchEntity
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
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private typealias Ui = TableUi<ChiamataAction, ChiamataEvent, ChiamataObservation>

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ChiamataViewModelTest {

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

    private fun setup(hands: Int = 1, difficulty: Int = 2, openCards: Boolean = false) = TableSetup(
        difficulty = difficulty,
        deckId = "napoletane",
        players = ChiamataConfig.PLAYERS,
        config = ChiamataGame.encode(ChiamataConfig(hands = hands)),
        openCards = openCards,
    )

    private fun viewModel(setup: TableSetup?) = ChiamataViewModel(
        store = store,
        launch = setup,
        pace = { 0L },
        thinkingDispatcher = dispatcher,
        seeds = { 4321L },
    )

    private suspend fun TestScope.await(model: ChiamataViewModel, condition: (Ui) -> Boolean): Ui =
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

    /** The player's move for whatever phase it is: pass or bid the minimum, call an own card, play the first card. */
    private fun actFor(model: ChiamataViewModel) {
        val view = model.table.value.view!!
        when (view.phase) {
            ChiamataPhase.BIDDING -> if (view.mustBid) model.placeBid() else model.pass()
            ChiamataPhase.CALLING -> model.call(view.hand.first().id)
            else -> {
                val card = view.hand.first()
                model.tap(card)
                assertEquals(card.id, model.selected.value)
                model.confirm()
            }
        }
    }

    @Test
    fun `the game is saved at every move and resumes identical`() = runTest(dispatcher) {
        val first = viewModel(setup())
        await(first) { it.myTurn }
        actFor(first)
        val after = await(first) { it.myTurn && it.view!!.phase != ChiamataPhase.BIDDING || it.finished }
        val saved = store.load(CHIAMATA_GAME_ID)!!
        assertTrue(saved.actions.size >= 2)

        val second = viewModel(null)
        val restored = await(second) { it.myTurn }
        assertEquals(after.view, restored.view)
        assertEquals(ChiamataConfig.PLAYERS, restored.setup!!.players)
    }

    @Test
    fun `a double tap does not play twice, and a card cannot be played during the auction`() = runTest(dispatcher) {
        val model = viewModel(setup())
        val bidding = await(model) { it.myTurn }
        // Tapping a card during the auction does nothing.
        model.tap(bidding.view!!.hand.first())
        assertNull(model.selected.value)
        // The bid is held in range.
        model.setBid(5)
        assertEquals(ChiamataConfig.MIN_BID, model.bid.value)
        model.setBid(500)
        assertEquals(ChiamataConfig.MAX_BID, model.bid.value)
        model.pass()
        model.pass()
        await(model) { it.myTurn }
        val passes = store.load(CHIAMATA_GAME_ID)!!.actions
            .map { Json.decodeFromString(ChiamataAction.serializer(), it) }
            .filterIsInstance<ChiamataAction.Pass>()
            .count { it.seat == 0 }
        assertEquals(1, passes)
    }

    @Test
    fun `a card is thrown only once the auction is over`() = runTest(dispatcher) {
        val model = viewModel(setup())
        val bidding = await(model) { it.myTurn }
        assertTrue(!model.throwCard(bidding.view!!.hand.first()))
        var turns = 0
        while (model.table.value.view!!.phase != ChiamataPhase.PLAYING) {
            actFor(model)
            await(model) { it.myTurn || it.finished || it.pause != null && it.shown == null }
            if (model.table.value.pause != null) model.proceed()
            check(++turns < 40) { "the auction does not end" }
        }
        await(model) { it.myTurn }
        val card = model.table.value.view!!.hand.last()
        assertTrue(model.throwCard(card))
        assertTrue(!model.throwCard(card))
        await(model) { it.view!!.hand.none { held -> held.id == card.id } }
    }

    @Test
    fun `a finished game enters the statistics with the player's points`() = runTest(dispatcher) {
        val model = viewModel(setup(hands = 2, difficulty = 1))
        var turns = 0
        while (!model.table.value.finished) {
            val ui = await(model) { it.myTurn || it.finished || it.pause != null && it.shown == null }
            when {
                ui.finished -> break
                ui.pause != null -> model.proceed()
                else -> actFor(model)
            }
            testScheduler.advanceUntilIdle()
            check(++turns < 800) { "the game does not end" }
        }
        await(model) { it.finished && it.shown == null }
        withContext(Dispatchers.Default) {
            withTimeout(10_000) { while (store.load(CHIAMATA_GAME_ID) != null) kotlinx.coroutines.delay(5) }
        }
        val result = store.allResults.first().single()
        val summary = Json.decodeFromString(ChiamataSummary.serializer(), result.detailsJson)
        assertEquals(2, summary.handsWon + summary.handsLost)
        assertTrue(result.outcome in listOf("win", "loss", "draw"))
        assertNotNull(model.table.value.pause)
        val view = model.table.value.view!!
        assertEquals(view.scores[0], result.score)
        assertEquals(0, view.scores.sum())
    }

    @Test
    fun `with open cards the hands are visible and nothing is recorded`() = runTest(dispatcher) {
        val model = viewModel(setup(openCards = true))
        val ui = await(model) { it.myTurn }
        assertEquals(ChiamataConfig.PLAYERS, ui.openHands!!.size)
        (1 until ChiamataConfig.PLAYERS).forEach { assertEquals(ui.view!!.handSizes[it], ui.openHands!![it].size) }
        assertNull(viewModel(setup()).table.value.openHands)
    }

    @Test
    fun `the advice is a legal move for the phase`() = runTest(dispatcher) {
        val model = viewModel(setup())
        await(model) { it.myTurn }
        model.advise()
        val ui = await(model) { it.advice != null }
        val view = ui.view!!
        when (val advice = ui.advice) {
            is ChiamataAction.Bid -> assertTrue(advice.points in view.lowestBid..ChiamataConfig.MAX_BID)
            is ChiamataAction.Pass -> assertTrue(!view.mustBid)
            else -> error("unexpected advice $advice")
        }
    }

    @Test
    fun `an unreadable game stays saved until it is deleted`() = runTest(dispatcher) {
        val id = store.start(
            MatchEntity(
                gameId = CHIAMATA_GAME_ID, rulesId = "briscola-chiamata/1", configJson = "{not json", seed = 1,
                deckId = "napoletane", difficulty = 1, createdAt = 1, updatedAt = 1,
            ),
        )
        val model = viewModel(null)
        await(model) { it.corrupted }
        assertEquals(id, store.load(CHIAMATA_GAME_ID)!!.match.id)
        var left = false
        model.abandon { left = true }
        withContext(Dispatchers.Default) {
            withTimeout(10_000) {
                while (!left) {
                    testScheduler.advanceUntilIdle()
                    kotlinx.coroutines.delay(2)
                }
            }
        }
        assertNull(store.load(CHIAMATA_GAME_ID))
    }
}
