package io.github.lwb89dev.circolo.burraco.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.BurracoPhase
import io.github.lwb89dev.circolo.burraco.BurracoRules
import io.github.lwb89dev.circolo.burraco.BurracoViolations
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private typealias Ui = TableUi<BurracoAction, BurracoEvent, BurracoObservation>

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class BurracoViewModelTest {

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

    private fun viewModel(setup: TableSetup?) = BurracoViewModel(
        store = store,
        launch = setup,
        pace = { 0L },
        thinkingDispatcher = dispatcher,
        seeds = { 5L },
    )

    private fun setup(players: Int = 2, target: Int = 1005) = TableSetup(
        difficulty = 3,
        deckId = "francesi",
        players = players,
        config = BurracoGame.encode(BurracoConfig(players = players, targetScore = target)),
    )

    private suspend fun TestScope.await(model: BurracoViewModel, condition: (Ui) -> Boolean): Ui =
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

    @Test
    fun `si pesca, si scarta e il computer risponde`() = runTest(dispatcher) {
        val model = viewModel(setup(players = 4))
        val first = await(model) { it.myTurn }
        assertEquals(11, first.view!!.hand.size)
        model.drawStock()
        val drawn = await(model) { it.myTurn && it.view!!.phase == BurracoPhase.PLAY }
        assertEquals(12, drawn.view!!.hand.size)
        model.toggle(drawn.view!!.hand.first())
        model.discard()
        await(model) { it.myTurn && it.view!!.phase == BurracoPhase.DRAW && it.view!!.hand.size == 11 }
    }

    @Test
    fun `un gioco sbagliato è spiegato e le carte restano scelte`() = runTest(dispatcher) {
        val model = viewModel(setup())
        await(model) { it.myTurn }
        model.drawStock()
        val ui = await(model) { it.myTurn && it.view!!.phase == BurracoPhase.PLAY }
        val hand = ui.view!!.hand
        // Due sole carte non fanno un gioco.
        model.toggle(hand[0])
        model.toggle(hand[1])
        model.lay()
        assertEquals(BurracoViolations.INVALID_MELD, model.table.value.violation)
        assertEquals(listOf(hand[0].id, hand[1].id), model.selected.value)
    }

    @Test
    fun `l'ordine scelto resta finché non si riordina`() = runTest(dispatcher) {
        val model = viewModel(setup())
        val hand = await(model) { it.myTurn }.view!!.hand
        val bySuit = sortHand(hand, SortMode.BY_SUIT)
        assertEquals(bySuit, ordered(hand, model.sortMode.value, model.order.value))
        model.toggle(bySuit.last())
        model.move(-1)
        assertEquals(bySuit.last(), ordered(hand, model.sortMode.value, model.order.value)[hand.size - 2])
        model.moveTo(bySuit.last().id, 0)
        assertEquals(bySuit.last(), ordered(hand, model.sortMode.value, model.order.value).first())
        model.sort(SortMode.BY_RANK)
        assertEquals(sortHand(hand, SortMode.BY_RANK), ordered(hand, model.sortMode.value, model.order.value))
    }

    @Test
    fun `una partita intera finisce ed entra nelle statistiche`() = runTest(dispatcher) {
        val model = viewModel(setup(target = 300))
        var turns = 0
        while (!model.table.value.finished) {
            val ui = await(model) { it.myTurn || it.finished || it.pause != null && it.shown == null }
            when {
                ui.finished -> break
                ui.pause != null -> model.proceed()
                else -> {
                    // Cala quel che può, poi scarta; in pesca prende sempre dal tallone.
                    val view = ui.view!!
                    val actions = BurracoRules.legalActions(view.asState())
                    val action = actions.firstOrNull { it is BurracoAction.DrawStock }
                        ?: actions.firstOrNull { it is BurracoAction.Lay }
                        ?: actions.firstOrNull { it is BurracoAction.Attach }
                        ?: actions.last { it is BurracoAction.Discard }
                    model.play(action)
                    await(model) { !it.busy }
                }
            }
            testScheduler.advanceUntilIdle()
            check(++turns < 3_000) { "la partita non finisce" }
        }
        await(model) { it.finished && it.shown == null }
        withContext(Dispatchers.Default) {
            withTimeout(10_000) { while (store.load(BURRACO_GAME_ID) != null) kotlinx.coroutines.delay(5) }
        }
        val result = store.allResults.first().single()
        assertTrue(result.outcome in setOf("win", "loss"))
    }
}
