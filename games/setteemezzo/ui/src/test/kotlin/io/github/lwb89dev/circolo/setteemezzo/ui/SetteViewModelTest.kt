package io.github.lwb89dev.circolo.setteemezzo.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.SetteEvent
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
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

private typealias Ui = TableUi<SetteAction, SetteEvent, SetteObservation>

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SetteViewModelTest {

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

    private fun setup(players: Int = 3, startAsBanker: Boolean = false) = TableSetup(
        difficulty = 3,
        deckId = "napoletane",
        players = players,
        config = SetteGame.encode(SetteTableConfig(SetteConfig(players = players, hands = 10, firstBanker = 0), startAsBanker)),
    )

    private fun viewModel(setup: TableSetup?) = SetteViewModel(
        store = store,
        launch = setup,
        pace = { 0L },
        thinkingDispatcher = dispatcher,
        seeds = { 31L },
    )

    private suspend fun TestScope.await(model: SetteViewModel, condition: (Ui) -> Boolean): Ui =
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

    @Test
    fun `una partita di dieci mani finisce ed entra nelle statistiche`() = runTest(dispatcher) {
        val model = viewModel(setup())
        var turns = 0
        while (!model.table.value.finished) {
            val ui = await(model) { it.myTurn || it.finished || it.pause != null && it.shown == null }
            when {
                ui.finished -> break
                ui.pause != null -> model.proceed()
                ui.view!!.total() < 10 -> model.hit()
                else -> model.stand()
            }
            testScheduler.advanceUntilIdle()
            check(++turns < 400) { "la partita non finisce" }
        }
        await(model) { it.finished && it.shown == null }
        withContext(Dispatchers.Default) {
            withTimeout(10_000) { while (store.load(SETTE_GAME_ID) != null) kotlinx.coroutines.delay(5) }
        }
        val result = store.allResults.first().single()
        assertEquals(3, result.players)
        assertTrue(result.outcome in setOf("win", "loss", "draw"))
    }

    @Test
    fun `si può cominciare al banco`() = runTest(dispatcher) {
        val model = viewModel(setup(startAsBanker = true))
        val ui = await(model) { it.myTurn || it.pause != null }
        assertEquals(0, ui.view!!.banker)
    }

    @Test
    fun `i totali si scrivono con la mezza`() {
        assertEquals("½", formatHalves(1))
        assertEquals("7½", formatHalves(15))
        assertEquals("5", formatHalves(10))
    }
}
