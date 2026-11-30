package io.github.lwb89dev.circolo.tressette.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableUi
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.TressetteEvent
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.TressetteRules
import io.github.lwb89dev.circolo.tressette.TressetteViolations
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

private typealias Ui = TableUi<TressetteAction, TressetteEvent, TressetteObservation>

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TressetteViewModelTest {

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

    private fun setup(players: Int = 4, target: Int = 11) = TableSetup(
        difficulty = 1,
        deckId = "napoletane",
        players = players,
        config = TressetteGame.encode(TressetteConfig(players = players, targetScore = target)),
    )

    private fun viewModel(setup: TableSetup?) = TressetteViewModel(
        store = store,
        launch = setup,
        pace = { 0L },
        thinkingDispatcher = dispatcher,
        seeds = { 99L },
    )

    private suspend fun TestScope.await(model: TressetteViewModel, condition: (Ui) -> Boolean): Ui =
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

    private fun playLegal(model: TressetteViewModel) {
        val view = model.table.value.view!!
        val card = TressetteRules.playable(view.hand, view.current).first()
        model.tap(card)
        model.confirm()
    }

    @Test
    fun `rispondere con un altro seme viene spiegato e non costa nulla`() = runTest(dispatcher) {
        val model = viewModel(setup())
        var guard = 0
        // Si gioca finché capita di dover rispondere avendo anche altri semi.
        while (true) {
            val ui = await(model) { it.myTurn }
            val view = ui.view!!
            val playable = TressetteRules.playable(view.hand, view.current)
            if (playable.size < view.hand.size) {
                val forbidden = view.hand.first { it !in playable }
                model.tap(forbidden)
                assertEquals(TressetteViolations.MUST_FOLLOW, model.table.value.violation)
                assertEquals(null, model.selected.value)
                break
            }
            playLegal(model)
            await(model) { !it.myTurn || it.view!!.hand.size < view.hand.size }
            check(guard++ < 10) { "mai obbligato a rispondere" }
        }
    }

    @Test
    fun `una partita intera finisce ed entra nelle statistiche`() = runTest(dispatcher) {
        val model = viewModel(setup(players = 2, target = 11))
        var turns = 0
        while (!model.table.value.finished) {
            val ui = await(model) { it.myTurn || it.finished || it.pause != null && it.shown == null }
            when {
                ui.finished -> break
                ui.pause != null -> model.proceed()
                else -> playLegal(model)
            }
            testScheduler.advanceUntilIdle()
            check(++turns < 400) { "la partita non finisce" }
        }
        await(model) { it.finished && it.shown == null }
        withContext(Dispatchers.Default) {
            withTimeout(10_000) { while (store.load(TRESSETTE_GAME_ID) != null) kotlinx.coroutines.delay(5) }
        }
        val result = store.allResults.first().single()
        assertTrue(maxOf(result.score, result.opponentScore) >= 11)
        assertEquals(if (result.score > result.opponentScore) "win" else "loss", result.outcome)
    }
}
