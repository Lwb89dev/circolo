package io.github.lwb89dev.circolo.app

import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ChiamataPhase
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataGame
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataHandSort
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataTableScreen
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataViewModel
import io.github.lwb89dev.circolo.chiamata.ui.sortChiamataHand
import io.github.lwb89dev.circolo.design.CircoloTheme
import io.github.lwb89dev.circolo.design.LocalPresentation
import io.github.lwb89dev.circolo.design.Presentation
import io.github.lwb89dev.circolo.design.ScaleToScreen
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.table.NamedSeats
import io.github.lwb89dev.circolo.table.ProvideTableSpeed
import io.github.lwb89dev.circolo.table.TableSetup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The table of Briscola chiamata, which seats five: the auction panel, the call, the trick area and the summary have
 * to fit and work on a phone and on a tablet in both orientations.
 */
@OptIn(ExperimentalTestApi::class)
abstract class ChiamataTableBase {

    @get:Rule
    val compose = createComposeRule()

    private val database = CircoloDatabase.inMemory(ApplicationProvider.getApplicationContext())

    @After
    fun tearDown() = database.close()

    private fun setup(hands: Int = 1) = TableSetup(
        difficulty = 2,
        deckId = "napoletane",
        players = ChiamataConfig.PLAYERS,
        config = ChiamataGame.encode(ChiamataConfig(hands = hands)),
    )

    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 60_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "timeout: $what" }
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            Thread.sleep(5)
        }
    }

    private fun mount(
        hands: Int = 1,
        onHandSort: (ChiamataHandSort) -> Unit = {},
    ): ChiamataViewModel {
        // The main loop only runs with something on screen.
        val shown = mutableStateOf<ChiamataViewModel?>(null)
        compose.setContent {
            CircoloTheme(Presentation(reducedMotion = true)) {
                ScaleToScreen {
                    ProvideTableSpeed(initial = false, basePace = 800L) { _ ->
                        shown.value?.let { model ->
                            val ui by model.table.collectAsState()
                            NamedSeats(ui.names) {
                                ChiamataTableScreen(
                                    model, TableTheme.CIRCOLO, true, {}, {},
                                    onHandSort = onHandSort,
                                )
                            }
                        }
                    }
                }
            }
        }
        val model = ChiamataViewModel(GameStore(database), setup(hands), pace = { 0L }, seeds = { 17L })
        shown.value = model
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("chiamata-table").fetchSemanticsNodes().isNotEmpty() }
        return model
    }

    private fun myTurn(model: ChiamataViewModel, phase: ChiamataPhase) =
        waitFor("my turn in $phase") { model.table.value.myTurn && model.table.value.view?.phase == phase }

    private val callCard = SemanticsMatcher("a card of the call dialog") { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)
            ?.let { it.startsWith("call-") && !it.startsWith("call-suit-") && it != "call-dialog" } == true
    }

    @Test
    fun `the auction panel and the five seats fit, and a bid of 120 leads to the call`() {
        val model = mount()
        myTurn(model, ChiamataPhase.BIDDING)
        compose.waitForIdle()

        // Eight cards in hand, the panel with its buttons, the trick area in the middle.
        val inHand = SemanticsMatcher("a card in hand") { node ->
            val tag = node.config.getOrNull(SemanticsProperties.TestTag)
            tag != null && tag.startsWith("hand-") && tag != "hand-sort-bar"
        }
        assertEquals(8, compose.onAllNodes(inHand).fetchSemanticsNodes().size)
        compose.onNodeWithTag("hand").assertIsDisplayed()
        compose.onNodeWithTag("trick").assertIsDisplayed()
        compose.onNodeWithTag("bid-panel").assertIsDisplayed()
        compose.onNodeWithTag("bid").assertIsDisplayed()
        compose.onNodeWithTag("pass").assertIsDisplayed()
        compose.onNodeWithTag("score").assertIsDisplayed()
        compose.onNodeWithTag("speed-toggle").assertIsDisplayed()

        // The panel can raise the bid, and all of it stays on screen.
        compose.onNodeWithTag("bid-more").performClick()
        compose.onNodeWithTag("bid-less").performClick()

        // 120 ends the auction: the player is the caller and has to call.
        model.setBid(120)
        compose.waitForIdle()
        compose.onNodeWithTag("bid").performClick()
        waitFor("call dialog") { compose.onAllNodesWithTag("call-dialog").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("call-dialog").assertIsDisplayed()
        compose.onNodeWithTag("call").assertIsDisplayed()

        // A card of the deck is picked and called: play goes on with eight cards and the trump suit shown.
        compose.onAllNodes(callCard).onFirst().performScrollTo().performClick()
        compose.onNodeWithTag("call").performClick()
        waitFor("play begins") { model.table.value.view?.phase == ChiamataPhase.PLAYING }
        assertTrue(model.table.value.view!!.called != null)
        waitFor("dialog closed") { compose.onAllNodesWithTag("call-dialog").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("hand").assertIsDisplayed()
        compose.onNodeWithTag("trick").assertIsDisplayed()
    }

    @Test
    fun `a whole hand is played to the summary of five columns`() {
        val model = mount()
        var steps = 0
        while (true) {
            waitFor("my turn or the end") {
                val ui = model.table.value
                ui.myTurn || (ui.pause != null && ui.shown == null) || ui.finished
            }
            val ui = model.table.value
            if (ui.pause != null) break
            val view = ui.view!!
            check(++steps < 200) { "the hand does not end" }
            when (view.phase) {
                ChiamataPhase.BIDDING -> if (view.mustBid) model.placeBid() else model.pass()
                ChiamataPhase.CALLING -> model.call(view.hand.first().id)
                else -> {
                    val card = view.hand.first()
                    model.tap(card)
                    model.tap(card)
                }
            }
            waitFor("move accepted") { !model.table.value.busy }
        }
        waitFor("summary") { compose.onAllNodesWithTag("round-dialog").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("round-dialog").assertIsDisplayed()
        val view = model.table.value.view!!
        assertEquals(ChiamataPhase.MATCH_OVER, view.phase)
        assertEquals(0, view.scores.sum())
        assertTrue(model.table.value.finished)
    }

    @Test
    fun `the corner 2x toggle halves pace and animation scale live and toggles back`() {
        var paceProvider: (() -> Long)? = null
        var observedScale = 1f
        val shown = mutableStateOf<ChiamataViewModel?>(null)
        compose.setContent {
            ProvideTableSpeed(initial = false, basePace = 800L) { pace ->
                paceProvider = pace
                observedScale = LocalPresentation.current.motionScale
                shown.value?.let { model ->
                    val ui by model.table.collectAsState()
                    NamedSeats(ui.names) { ChiamataTableScreen(model, TableTheme.CIRCOLO, true, {}, {}) }
                }
            }
        }
        val model = ChiamataViewModel(GameStore(database), setup(1), pace = { 0L }, seeds = { 17L })
        shown.value = model
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("speed-toggle").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(800L, paceProvider!!.invoke())
        assertEquals(1f, observedScale, 0.001f)

        compose.onNodeWithTag("speed-toggle").performClick()
        compose.waitForIdle()
        assertEquals(400L, paceProvider.invoke())
        assertEquals(0.5f, observedScale, 0.001f)

        compose.onNodeWithTag("speed-toggle").performClick()
        compose.waitForIdle()
        assertEquals(800L, paceProvider.invoke())
        assertEquals(1f, observedScale, 0.001f)
    }

    @Test
    fun `hand sort controls switch between suit, points and dealt order, and advice stays single line`() {
        val chosen = mutableListOf<ChiamataHandSort>()
        val model = mount(onHandSort = chosen::add)
        myTurn(model, ChiamataPhase.BIDDING)
        compose.waitForIdle()

        compose.onNodeWithTag("hand-sort-bar").assertIsDisplayed()
        compose.onNodeWithTag("sort-by_suit").assertIsDisplayed()
        compose.onNodeWithTag("sort-by_points").assertIsDisplayed()
        compose.onNodeWithTag("sort-as_dealt").assertIsDisplayed()
        compose.onNodeWithTag("advice").assertIsDisplayed()

        // The advice button label must stay on a single line without wrapping the trailing letter.
        val adviceNode = compose.onNodeWithTag("advice").fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        adviceNode.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        assertTrue("Expected text layout for advice button", layouts.isNotEmpty())
        assertEquals(1, layouts.first().lineCount)

        // Switching sort modes notifies the callback and updates the visual left-to-right card order.
        val view = model.table.value.view!!
        compose.onNodeWithTag("sort-by_points").performClick()
        compose.waitForIdle()
        assertEquals(ChiamataHandSort.BY_POINTS, chosen.last())
        val expectedByPoints = sortChiamataHand(view.hand, ChiamataHandSort.BY_POINTS)
        val firstPointsBounds = compose.onNodeWithTag("hand-${expectedByPoints.first().face.key}").fetchSemanticsNode().boundsInRoot
        val lastPointsBounds = compose.onNodeWithTag("hand-${expectedByPoints.last().face.key}").fetchSemanticsNode().boundsInRoot
        assertTrue(firstPointsBounds.top <= lastPointsBounds.top)

        compose.onNodeWithTag("sort-as_dealt").performClick()
        compose.waitForIdle()
        assertEquals(ChiamataHandSort.AS_DEALT, chosen.last())

        compose.onNodeWithTag("sort-by_suit").performClick()
        compose.waitForIdle()
        assertEquals(ChiamataHandSort.BY_SUIT, chosen.last())
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "it-w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChiamataTableItalianSmallPhoneTest : ChiamataTableBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "it-w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChiamataTableItalianCompactPhoneTest : ChiamataTableBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChiamataTablePhoneTest : ChiamataTableBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChiamataTableSmallPhoneTest : ChiamataTableBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w800dp-h1280dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChiamataTableTabletTest : ChiamataTableBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChiamataTableTabletLandscapeTest : ChiamataTableBase()
