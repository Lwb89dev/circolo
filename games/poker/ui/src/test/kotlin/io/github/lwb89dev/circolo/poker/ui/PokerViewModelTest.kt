package io.github.lwb89dev.circolo.poker.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerVariant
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.random.Random

private typealias Ui = TableUi<PokerAction, PokerEvent, PokerObservation>

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PokerViewModelTest {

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

    private fun viewModel(game: PokerTableGame, setup: TableSetup?) = PokerViewModel(
        pokerGame = game,
        store = store,
        launch = setup,
        pace = { 0L },
        thinkingDispatcher = dispatcher,
        seeds = { 11L },
    )

    private fun setup(
        game: PokerTableGame,
        players: Int = 2,
        difficulty: Int = 7,
        handLimit: Int = 0,
    ): TableSetup {
        val variant = if (game == ItalianGame) PokerVariant.ITALIAN else PokerVariant.TEXAS
        val config = PokerConfig(variant, players = players, handLimit = handLimit)
        return TableSetup(difficulty = difficulty, deckId = "francesi", players = players, config = game.encode(config))
    }

    private suspend fun TestScope.await(model: PokerViewModel, condition: (Ui) -> Boolean): Ui =
        withContext(Dispatchers.Default) {
            withTimeout(60_000) {
                var seen = model.table.value
                while (!condition(seen)) {
                    testScheduler.advanceUntilIdle()
                    kotlinx.coroutines.delay(2)
                    seen = model.table.value
                }
                seen
            }
        }

    private fun Ui.mine() = myTurn && pause == null

    @Test
    fun `in Texas one calls or checks and the computer answers`() = runTest(dispatcher) {
        val model = viewModel(TexasGame, setup(TexasGame))
        val first = await(model) { it.mine() }
        assertEquals(2, first.view!!.hand.size)
        val before = first.view!!.history.size
        model.checkOrCall()
        await(model) { it.mine() && (it.view!!.history.size > before || it.view!!.handIndex > 0) }
    }

    @Test
    fun `the bet chosen with the slider is the one that goes`() = runTest(dispatcher) {
        val model = viewModel(TexasGame, setup(TexasGame))
        val first = await(model) { it.mine() }
        val range = TexasGame.rules.raiseRange(first.view!!.asState())!!
        val wanted = (range.first + range.last) / 2
        model.setAmount(wanted)
        assertEquals(wanted, model.amount.value)
        model.raise(wanted)
        // After the move the slider goes back to the minimum.
        assertEquals(null, model.amount.value)
        val after = await(model) { ui -> ui.view!!.history.any { it.seat == 0 && it.to == wanted } || ui.view!!.handIndex > 0 }
        assertTrue(after.violation == null)
    }

    @Test
    fun `in Italian poker at most four cards can be chosen for the draw`() = runTest(dispatcher) {
        val model = viewModel(ItalianGame, setup(ItalianGame))
        var ui = await(model) { it.mine() }
        assertEquals(5, ui.view!!.hand.size)
        var guard = 0
        // Pass, call and check until it is time to draw.
        while (ui.view!!.phase != PokerPhase.DRAWING) {
            check(++guard < 60) { "the draw is never reached" }
            if (ui.pause != null) model.proceed() else model.checkOrCall()
            testScheduler.advanceUntilIdle()
            ui = await(model) { !it.busy && (it.myTurn || it.pause != null) }
        }
        ui.view!!.hand.forEach(model::toggleDiscard)
        assertEquals(4, model.discards.value.size)
        model.toggleDiscard(ui.view!!.hand.first())
        assertEquals(3, model.discards.value.size)
        val kept = ui.view!!.hand.filter { it.id !in model.discards.value }
        model.draw()
        assertTrue(model.discards.value.isEmpty())
        val after = await(model) { ui -> ui.view!!.drawn[0] == 3 || ui.view!!.handIndex > 0 }
        if (after.view!!.handIndex == 0) assertTrue(after.view!!.hand.containsAll(kept))
    }

    @Test
    fun `a whole game ends and enters the statistics, in both pokers`() = runTest(dispatcher) {
        val random = Random(4)
        for ((game, players) in listOf(TexasGame to 4, ItalianGame to 2)) {
            val model = viewModel(game, setup(game, players = players, difficulty = 6, handLimit = 6))
            var turns = 0
            await(model) { it.view != null }
            while (!model.table.value.finished) {
                val ui = await(model) { it.myTurn || it.finished || it.pause != null && it.shown == null }
                when {
                    ui.finished -> break
                    ui.pause != null -> model.proceed()
                    else -> {
                        val legal = game.rules.legalActions(ui.view!!.asState())
                        // Cautious: rarely folds, never raises, so the game gets to the end.
                        val action = legal.firstOrNull { it is PokerAction.Check }
                            ?: legal.firstOrNull { it is PokerAction.Call && random.nextBoolean() }
                            ?: legal.firstOrNull { it is PokerAction.Draw }
                            ?: legal.first()
                        model.play(action)
                        await(model) { !it.busy }
                    }
                }
                testScheduler.advanceUntilIdle()
                check(++turns < 2_000) { "the game does not end" }
            }
            await(model) { it.finished && it.shown == null }
            withContext(Dispatchers.Default) {
                withTimeout(10_000) { while (store.load(game.gameId) != null) kotlinx.coroutines.delay(5) }
            }
            val result = store.allResults.first().single { it.gameId == game.gameId }
            assertTrue(result.outcome in setOf("win", "loss", "draw"))
            val summary = Json.decodeFromString(PokerSummary.serializer(), result.detailsJson)
            assertTrue("hands: ${summary.hands}", summary.hands in 1..6)
        }
    }
}
