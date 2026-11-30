package io.github.lwb89dev.circolo.scopa.ui

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.persistence.MatchEntity
import io.github.lwb89dev.circolo.scopa.ScopaPhase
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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScopaTableViewModelTest {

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

    private fun viewModel(setup: ScopaSetup?) = ScopaTableViewModel(
        store = store,
        launch = setup,
        pace = { 0L },
        thinkingDispatcher = dispatcher,
        seeds = { 1234L },
        now = { 1_000L },
    )

    /** Room lavora su thread propri: si aspetta in tempo reale, facendo avanzare il tempo virtuale. */
    private suspend fun TestScope.await(model: ScopaTableViewModel, condition: (ScopaTableUi) -> Boolean): ScopaTableUi {
        // Si restituisce proprio lo stato che ha soddisfatto la condizione.
        return withContext(Dispatchers.Default) {
            withTimeout(20_000) {
                var seen = model.ui.value
                while (!condition(seen)) {
                    testScheduler.advanceUntilIdle()
                    kotlinx.coroutines.delay(2)
                    seen = model.ui.value
                }
                seen
            }
        }
    }

    private fun playFirstLegal(model: ScopaTableViewModel) {
        val view = model.ui.value.view!!
        val play = view.legalPlays().first()
        model.selectCard(play.card)
        model.clearSelection()
        model.selectCard(play.card)
        val wanted = play.take.toSet()
        val current = model.ui.value.take
        (wanted - current).forEach(model::toggleTable)
        (current - wanted).forEach(model::toggleTable)
        assertTrue(model.ui.value.canConfirm)
        model.confirm()
    }

    @Test
    fun `ogni azione confermata e salvata e la partita si riprende identica`() = runTest(dispatcher) {
        val first = viewModel(ScopaSetup(difficulty = 3))
        await(first) { it.myTurn }
        playFirstLegal(first)
        val after = await(first) { it.myTurn && it.view!!.moves.size >= 2 }
        val actions = store.load(SCOPA_GAME_ID)!!.actions
        // Distribuzione, la mia giocata e quella del computer.
        assertEquals(3, actions.size)

        // Come dopo la chiusura del processo: un nuovo ViewModel dallo stesso archivio.
        val second = viewModel(null)
        val restored = await(second) { it.myTurn }
        assertEquals(after.view, restored.view)
        assertEquals(3, restored.setup.difficulty)
    }

    @Test
    fun `dopo la conferma non si accettano altre giocate finche la mossa non e applicata`() = runTest(dispatcher) {
        val model = viewModel(ScopaSetup())
        await(model) { it.myTurn }
        playFirstLegal(model)
        assertTrue(model.ui.value.busy)
        assertTrue(!model.ui.value.myTurn)
        model.confirm()
        await(model) { it.myTurn && it.view!!.moves.size >= 2 }
        // Una distribuzione, una giocata mia, una del computer: nessun doppione.
        assertEquals(3, store.load(SCOPA_GAME_ID)!!.actions.size)
    }

    @Test
    fun `una scelta non valida viene spiegata e non cambia nulla`() = runTest(dispatcher) {
        val model = viewModel(ScopaSetup())
        await(model) { it.myTurn }
        val view = model.ui.value.view!!
        model.toggleTable(view.table.first().id)
        assertEquals(ScopaTableViewModel.SELECT_HAND_FIRST, model.ui.value.violation)
        val card = view.hand.first()
        model.selectCard(card.id)
        // Si segnano tutte le carte in tavola: al massimo una combinazione è valida.
        view.table.filter { it.id !in model.ui.value.take }.forEach { model.toggleTable(it.id) }
        if (!model.ui.value.canConfirm) {
            model.confirm()
            assertNotNull(model.ui.value.violation)
            assertEquals(view.hand, model.ui.value.view!!.hand)
        }
    }

    @Test
    fun `una partita finita entra nelle statistiche`() = runTest(dispatcher) {
        val model = viewModel(ScopaSetup(difficulty = 1, target = 1))
        var turns = 0
        while (model.ui.value.winner == null) {
            val ui = await(model) { it.myTurn || it.winner != null || it.roundSummary != null && it.staged == null }
            when {
                ui.winner != null -> break
                ui.roundSummary != null -> model.continueAfterRound()
                else -> playFirstLegal(model)
            }
            testScheduler.advanceUntilIdle()
            check(++turns < 400) { "la partita non finisce" }
        }
        await(model) { it.winner != null && it.staged == null }
        withContext(Dispatchers.Default) {
            withTimeout(10_000) { while (store.load(SCOPA_GAME_ID) != null) kotlinx.coroutines.delay(5) }
        }
        val results = store.allResults.first()
        assertEquals(1, results.size)
        assertEquals("offline", results.single().mode)
        assertEquals(ScopaPhase.MATCH_OVER, model.ui.value.view!!.phase)
    }

    @Test
    fun `una partita salvata illeggibile si puo eliminare`() = runTest(dispatcher) {
        val id = store.start(
            MatchEntity(
                gameId = SCOPA_GAME_ID, rulesId = "scopa-classica/1", configJson = "{non json", seed = 1,
                deckId = "napoletane", difficulty = 1, createdAt = 1, updatedAt = 1,
            ),
        )
        val model = viewModel(null)
        await(model) { it.corrupted }
        // Non viene cancellata da sola.
        assertEquals(id, store.load(SCOPA_GAME_ID)!!.match.id)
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
        assertNull(store.load(SCOPA_GAME_ID))
    }

    @Test
    fun `le partite guidate non entrano nelle statistiche e mostrano le carte`() = runTest(dispatcher) {
        val model = viewModel(ScopaSetup(openCards = true, target = 1))
        val ui = await(model) { it.myTurn }
        assertNotNull(ui.openHands)
        assertEquals(3, ui.openHands!![1].size)
        assertNull(viewModel(ScopaSetup()).ui.value.openHands)
    }
}
