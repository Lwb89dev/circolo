package io.github.lwb89dev.circolo.app

import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoPhase
import io.github.lwb89dev.circolo.burraco.BurracoViolations
import io.github.lwb89dev.circolo.burraco.Meld
import io.github.lwb89dev.circolo.burraco.MeldFinder
import io.github.lwb89dev.circolo.burraco.Melds
import io.github.lwb89dev.circolo.burraco.ui.BurracoGame
import io.github.lwb89dev.circolo.burraco.ui.BurracoTableScreen
import io.github.lwb89dev.circolo.burraco.ui.BurracoViewModel
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.table.TableSetup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Dragging a card out of the hand and letting it go on a meld of ours adds it there; on a meld that cannot take it,
 * the move is explained and the card goes back. (Reported: dragged cards seemed to vanish.)
 */
@OptIn(ExperimentalTestApi::class)
abstract class BurracoDragToMeldBase {

    @get:Rule
    val compose = createComposeRule()

    private val database = CircoloDatabase.inMemory(ApplicationProvider.getApplicationContext())

    @After
    fun tearDown() = database.close()

    private val setup = TableSetup(
        difficulty = 1,
        deckId = "francesi",
        players = 2,
        config = BurracoGame.encode(BurracoConfig(players = 2, targetScore = 1005)),
    )

    /** The game runs on background threads and on the main loop: both are given time while waiting. */
    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "timeout: $what" }
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            Thread.sleep(5)
        }
    }

    private fun waitMyTurn(model: BurracoViewModel, phase: BurracoPhase) =
        waitFor("my turn in $phase") { model.table.value.myTurn && model.table.value.view?.phase == phase }

    /** A game where, after drawing, the hand holds a meld of four: three go down, the fourth can be added. */
    private fun gameWithSpareCard(): Triple<BurracoViewModel, Meld, List<io.github.lwb89dev.circolo.cards.Card>> {
        for (seed in 1L..60L) {
            val model = BurracoViewModel(GameStore(database), setup, pace = { 0L }, seeds = { seed })
            waitMyTurn(model, BurracoPhase.DRAW)
            model.drawStock()
            waitMyTurn(model, BurracoPhase.PLAY)
            val meld = MeldFinder.candidates(model.table.value.view!!.hand).firstOrNull { it.cards.size == 4 }
            if (meld != null) return Triple(model, meld, meld.cards)
        }
        error("no seed with a meld of four")
    }

    @Test
    fun `a card dropped on a meld is added, one that does not fit is explained and comes back`() {
        // The main loop only runs with something on screen: first an empty page, while the game is looked for.
        val shownModel = mutableStateOf<BurracoViewModel?>(null)
        compose.setContent { shownModel.value?.let { BurracoTableScreen(it, TableTheme.CIRCOLO, false, {}, {}) } }
        val (model, found, cards) = gameWithSpareCard()
        shownModel.value = model
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("burraco-table").fetchSemanticsNodes().isNotEmpty() }

        // Three cards of the meld go down by hand...
        cards.take(3).forEach { card -> model.toggle(model.table.value.view!!.hand.first { it.id == card.id }) }
        model.lay()
        waitFor("meld laid") { model.table.value.view!!.melds.any { it.side == 0 } }
        val meld = model.table.value.view!!.melds.first { it.side == 0 }
        val handSize = model.table.value.view!!.hand.size

        // ...and the fourth is dragged onto it.
        val spare = model.table.value.view!!.hand.first { Melds.attach(meld, it) != null }
        drag(spare.face.key, "meld-${meld.id}")
        waitFor("card added") { model.table.value.view!!.melds.first { it.id == meld.id }.cards.size == 4 }
        assertEquals(handSize - 1, model.table.value.view!!.hand.size)
        assertEquals(found.cards.size, model.table.value.view!!.melds.first { it.id == meld.id }.cards.size)

        // A card that does not fit goes back to the hand, and the player is told why.
        val updated = model.table.value.view!!.melds.first { it.id == meld.id }
        val wrong = model.table.value.view!!.hand.firstOrNull { Melds.attach(updated, it) == null }
        assertNotNull(wrong)
        val before = model.table.value.view!!.hand.size
        drag(wrong!!.face.key, "meld-${meld.id}")
        waitFor("violation shown") { model.table.value.violation == BurracoViolations.CANNOT_ATTACH }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        assertEquals(before, model.table.value.view!!.hand.size)

        // Every card is in sight again, inside the hand.
        val hand = compose.onNodeWithTag("hand").fetchSemanticsNode().boundsInRoot
        val shown = compose.onAllNodes(hasContentDescription("in your hand", substring = true)).fetchSemanticsNodes()
        assertEquals(before, shown.size)
        shown.forEach { node ->
            val b = node.boundsInRoot
            assertTrue("card out of the hand: $b vs $hand", b.top >= hand.top - 40f && b.bottom <= hand.bottom + 40f)
        }
    }

    /** Drags the first hand card with this face onto the node with this tag, in a slanting line like a finger. */
    private fun drag(face: String, target: String) {
        val card = compose.onAllNodesWithTag("hand-$face")[0]
        val from = card.fetchSemanticsNode().boundsInRoot.center
        val to = compose.onNodeWithTag(target).fetchSemanticsNode().boundsInRoot.center
        card.performTouchInput { swipe(center, center + (to - from), durationMillis = 500) }
        compose.waitForIdle()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BurracoDragToMeldPhoneTest : BurracoDragToMeldBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w800dp-h1280dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BurracoDragToMeldTabletTest : BurracoDragToMeldBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BurracoDragToMeldTabletLandscapeTest : BurracoDragToMeldBase()
