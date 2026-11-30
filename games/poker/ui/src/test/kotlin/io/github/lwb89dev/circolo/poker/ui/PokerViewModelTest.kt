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
    fun `a Texas si vede o si bussa e il computer risponde`() = runTest(dispatcher) {
        val model = viewModel(TexasGame, setup(TexasGame))
        val first = await(model) { it.mine() }
        assertEquals(2, first.view!!.hand.size)
        val before = first.view!!.history.size
        model.checkOrCall()
        await(model) { it.mine() && (it.view!!.history.size > before || it.view!!.handIndex > 0) }
    }

    @Test
    fun `la puntata scelta col cursore è quella che parte`() = runTest(dispatcher) {
        val model = viewModel(TexasGame, setup(TexasGame))
        val first = await(model) { it.mine() }
        val range = TexasGame.rules.raiseRange(first.view!!.asState())!!
        val wanted = (range.first + range.last) / 2
        model.setAmount(wanted)
        assertEquals(wanted, model.amount.value)
        model.raise(wanted)
        // Dopo la mossa il cursore torna al minimo.
        assertEquals(null, model.amount.value)
        val after = await(model) { ui -> ui.view!!.history.any { it.seat == 0 && it.to == wanted } || ui.view!!.handIndex > 0 }
        assertTrue(after.violation == null)
    }

    @Test
    fun `al poker all'italiana si scelgono al massimo quattro carte da cambiare`() = runTest(dispatcher) {
        val model = viewModel(ItalianGame, setup(ItalianGame))
        var ui = await(model) { it.mine() }
        assertEquals(5, ui.view!!.hand.size)
        var guard = 0
        // Si passa, si vede e si bussa finché non tocca cambiare.
        while (ui.view!!.phase != PokerPhase.DRAWING) {
            check(++guard < 60) { "non si arriva mai al cambio" }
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
    fun `una partita intera finisce ed entra nelle statistiche, in entrambi i poker`() = runTest(dispatcher) {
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
                        // Prudente: di rado lascia, mai rilancia, così la partita arriva in fondo.
                        val action = legal.firstOrNull { it is PokerAction.Check }
                            ?: legal.firstOrNull { it is PokerAction.Call && random.nextBoolean() }
                            ?: legal.firstOrNull { it is PokerAction.Draw }
                            ?: legal.first()
                        model.play(action)
                        await(model) { !it.busy }
                    }
                }
                testScheduler.advanceUntilIdle()
                check(++turns < 2_000) { "la partita non finisce" }
            }
            await(model) { it.finished && it.shown == null }
            withContext(Dispatchers.Default) {
                withTimeout(10_000) { while (store.load(game.gameId) != null) kotlinx.coroutines.delay(5) }
            }
            val result = store.allResults.first().single { it.gameId == game.gameId }
            assertTrue(result.outcome in setOf("win", "loss", "draw"))
            val summary = Json.decodeFromString(PokerSummary.serializer(), result.detailsJson)
            assertTrue("mani: ${summary.hands}", summary.hands in 1..6)
        }
    }
}
