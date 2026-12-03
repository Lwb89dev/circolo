package io.github.lwb89dev.circolo.briscola.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaEvent
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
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

private typealias Ui = TableUi<BriscolaAction, BriscolaEvent, BriscolaObservation>

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class BriscolaViewModelTest {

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

    private fun setup(players: Int = 2, hands: Int = 1, difficulty: Int = 2, openCards: Boolean = false) = TableSetup(
        difficulty = difficulty,
        deckId = "napoletane",
        players = players,
        config = BriscolaGame.encode(BriscolaConfig(players = players, handsToWin = hands)),
        openCards = openCards,
    )

    private fun viewModel(setup: TableSetup?) = BriscolaViewModel(
        store = store,
        launch = setup,
        pace = { 0L },
        thinkingDispatcher = dispatcher,
        seeds = { 4321L },
    )

    /** Room works on its own threads: we wait in real time while advancing virtual time. */
    private suspend fun TestScope.await(model: BriscolaViewModel, condition: (Ui) -> Boolean): Ui =
        withContext(Dispatchers.Default) {
            withTimeout(20_000) {
                var seen = model.table.value
                while (!condition(seen)) {
                    testScheduler.advanceUntilIdle()
                    kotlinx.coroutines.delay(2)
                    seen = model.table.value
                }
                seen
            }
        }

    private fun playFirst(model: BriscolaViewModel) {
        val card = model.table.value.view!!.hand.first()
        model.tap(card)
        assertEquals(card.id, model.selected.value)
        model.confirm()
    }

    @Test
    fun `the game is saved at every move and resumes identical`() = runTest(dispatcher) {
        val first = viewModel(setup(players = 4))
        await(first) { it.myTurn }
        playFirst(first)
        val after = await(first) { it.myTurn && it.view!!.tricks.isNotEmpty() }
        val saved = store.load(BRISCOLA_GAME_ID)!!
        assertTrue(saved.actions.size >= 5)

        val second = viewModel(null)
        val restored = await(second) { it.myTurn }
        assertEquals(after.view, restored.view)
        assertEquals(4, restored.setup!!.players)
    }

    @Test
    fun `a double tap does not play twice`() = runTest(dispatcher) {
        val model = viewModel(setup())
        await(model) { it.myTurn }
        val card = model.table.value.view!!.hand.first()
        model.tap(card)
        model.tap(card)
        assertTrue(model.table.value.busy)
        model.tap(card)
        model.confirm()
        await(model) { it.myTurn && it.view!!.tricks.isNotEmpty() }
        val mine = store.load(BRISCOLA_GAME_ID)!!.actions
            .map { Json.decodeFromString(BriscolaAction.serializer(), it) }
            .filterIsInstance<BriscolaAction.Play>()
            .count { it.card == card.id }
        assertEquals(1, mine)
    }

    @Test
    fun `a thrown card is played at once, whichever was selected`() = runTest(dispatcher) {
        val model = viewModel(setup())
        await(model) { it.myTurn }
        val hand = model.table.value.view!!.hand
        model.tap(hand[0])
        assertTrue(model.throwCard(hand[1]))
        assertTrue(model.table.value.busy)
        // A second swipe while the move is on its way changes nothing.
        assertTrue(!model.throwCard(hand[0]))
        await(model) { it.myTurn && it.view!!.tricks.isNotEmpty() }
        val played = store.load(BRISCOLA_GAME_ID)!!.actions
            .map { Json.decodeFromString(BriscolaAction.serializer(), it) }
            .filterIsInstance<BriscolaAction.Play>()
            .map { it.card }
            .filter { id -> hand.any { it.id == id } }
        assertEquals(listOf(hand[1].id), played)
    }

    @Test
    fun `a finished game enters the statistics with its points`() = runTest(dispatcher) {
        val model = viewModel(setup(hands = 2, difficulty = 1))
        var turns = 0
        while (!model.table.value.finished) {
            val ui = await(model) { it.myTurn || it.finished || it.pause != null && it.shown == null }
            when {
                ui.finished -> break
                ui.pause != null -> model.proceed()
                else -> playFirst(model)
            }
            testScheduler.advanceUntilIdle()
            check(++turns < 400) { "the game does not end" }
        }
        await(model) { it.finished && it.shown == null }
        withContext(Dispatchers.Default) {
            withTimeout(10_000) { while (store.load(BRISCOLA_GAME_ID) != null) kotlinx.coroutines.delay(5) }
        }
        val result = store.allResults.first().single()
        val summary = Json.decodeFromString(BriscolaSummary.serializer(), result.detailsJson)
        assertTrue(summary.handsWon == 2 || summary.handsLost == 2)
        assertEquals(0, (result.score + result.opponentScore) % 120)
        assertEquals(if (summary.handsWon == 2) "win" else "loss", result.outcome)
        assertNotNull(model.table.value.pause)
    }

    @Test
    fun `with open cards the hands are visible and nothing is recorded`() = runTest(dispatcher) {
        val model = viewModel(setup(openCards = true))
        val ui = await(model) { it.myTurn }
        // The opponent may already have played: the cards shown are the ones they really have.
        assertEquals(ui.view!!.handSizes[1], ui.openHands!![1].size)
        assertTrue(ui.openHands!![1].isNotEmpty())
        assertNull(viewModel(setup()).table.value.openHands)
    }

    @Test
    fun `the advice points to a card in hand`() = runTest(dispatcher) {
        val model = viewModel(setup())
        await(model) { it.myTurn }
        model.advise()
        val ui = await(model) { it.advice != null }
        val advice = ui.advice as BriscolaAction.Play
        assertTrue(ui.view!!.hand.any { it.id == advice.card })
        // The explanation is derived only from what the player sees.
        explain(ui.view!!, ui.view!!.hand.first { it.id == advice.card })
    }

    @Test
    fun `an unreadable game stays saved until it is deleted`() = runTest(dispatcher) {
        val id = store.start(
            MatchEntity(
                gameId = BRISCOLA_GAME_ID, rulesId = "briscola-classica/1", configJson = "{not json", seed = 1,
                deckId = "napoletane", difficulty = 1, createdAt = 1, updatedAt = 1,
            ),
        )
        val model = viewModel(null)
        await(model) { it.corrupted }
        assertEquals(id, store.load(BRISCOLA_GAME_ID)!!.match.id)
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
        assertNull(store.load(BRISCOLA_GAME_ID))
    }
}
