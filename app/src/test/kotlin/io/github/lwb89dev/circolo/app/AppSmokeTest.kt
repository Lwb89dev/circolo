package io.github.lwb89dev.circolo.app

import org.junit.Assert.assertTrue
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Il percorso principale attraverso l'app vera: onboarding, home, partita. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "it-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class AppSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) = compose.waitUntilAtLeastOneExists(hasTestTag(tag), timeoutMillis = 20_000)

    /** L'onboarding può essere già stato saltato da un altro test dello stesso processo. */
    private fun enterHome() {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("onboarding-skip").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithTag("home").fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodesWithTag("onboarding-skip").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("onboarding-skip").performClick()
        }
        waitFor("home")
    }

    @Test
    fun `dal benvenuto alla prima giocata e ritorno`() {
        enterHome()
        compose.onNodeWithTag("home-collection").performScrollTo().performClick()
        waitFor("deck-napoletane")
        compose.onNodeWithTag("deck-napoletane").performScrollTo().assertIsDisplayed()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        waitFor("home-play")
        compose.onNodeWithTag("home-play").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()

        // La partita è distribuita e tocca (prima o poi) al giocatore.
        waitFor("scopa-table")
        waitFor("hand")
        compose.waitUntil(30_000) {
            compose.onAllNodesWithTag("advice").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("score").assertIsDisplayed()

        // TalkBack: ogni carta in mano ha un nome, si può attivare e ingrandire.
        val inHand = hasContentDescription("nella tua mano", substring = true)
        compose.waitUntil(30_000) { compose.onAllNodes(inHand).fetchSemanticsNodes().size == 3 }
        val mine = compose.onAllNodes(inHand)
        mine.assertCountEquals(3)
        mine.onFirst().assertHasClickAction().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))

        // Menu → esci: la partita resta e la home propone di riprenderla.
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Ogni gioco del tavolo comune si apre dalla home e arriva al turno del giocatore. */
    @Test
    fun `la briscola si apre e si gioca`() = openAndPlay("briscola", "briscola-table")

    @Test
    fun `il tressette si apre e si gioca`() = openAndPlay("tressette", "tressette-table")

    @Test
    fun `il sette e mezzo si apre e si gioca`() {
        enterHome()
        compose.onNodeWithTag("home-play-setteemezzo").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("sette-table")
        // Prima o poi tocca al giocatore: allora «Sto» si può premere.
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasTestTag("stand") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("score").assertIsDisplayed()
        compose.onNodeWithTag("stand").performClick()
        compose.waitForIdle()
    }

    @Test
    fun `la scala quaranta si apre e si pesca`() {
        enterHome()
        compose.onNodeWithTag("home-play-scala40").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("scala-table")
        compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("advice") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("draw-stock").performClick()
        val inHand = hasContentDescription("nella tua mano", substring = true)
        compose.waitUntil(30_000) { compose.onAllNodes(inHand).fetchSemanticsNodes().size == 14 }

        // Le carte della mano, nell'ordine in cui si vedono.
        fun order(): List<Int> = compose.onAllNodes(inHand).fetchSemanticsNodes()
            .sortedWith(compareBy({ it.boundsInRoot.top }, { it.boundsInRoot.left }))
            .map { it.id }
        val before = order()
        // Trascinata verso destra, la prima carta cambia posto.
        compose.onAllNodes(inHand)[0].performTouchInput {
            swipe(Offset(width * 0.2f, centerY), Offset(width * 0.2f + width * 3f, centerY), durationMillis = 400)
        }
        compose.waitForIdle()
        assertTrue("ordine invariato", order().indexOf(before.first()) > 0)
    }

    @Test
    fun `il burraco si apre e si pesca`() {
        enterHome()
        compose.onNodeWithTag("home-play-burraco").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("burraco-table")
        compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("advice") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("draw-stock").performClick()
        val inHand = hasContentDescription("nella tua mano", substring = true)
        compose.waitUntil(30_000) { compose.onAllNodes(inHand).fetchSemanticsNodes().size == 12 }
    }

    @Test
    fun `il texas si apre e si vede la puntata`() = openAndPlayPoker("texas")

    @Test
    fun `il poker all'italiana si apre e si parla`() = openAndPlayPoker("poker-italiano")

    @Test
    fun `la partita in sospeso dice il livello scelto, anche il settimo`() {
        enterHome()
        compose.onNodeWithTag("home-play-texas").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithText("Estremo").performScrollTo().performClick()
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("poker-table")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Esci (la partita resta salvata)").performClick()
        waitFor("home-resume")
        compose.onNodeWithText("Estremo · 4 giocatori").assertExists()
    }

    private fun openAndPlayPoker(game: String) {
        enterHome()
        compose.onNodeWithTag("home-play-$game").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("poker-table")
        compose.waitUntil(60_000) { compose.onAllNodes(hasTestTag("call") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("call").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("pot").assertExists()
    }

    private fun openAndPlay(game: String, table: String) {
        enterHome()
        compose.onNodeWithTag("home-play-$game").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor(table)
        waitFor("hand")
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("advice").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("score").assertIsDisplayed()
        val inHand = hasContentDescription("nella tua mano", substring = true)
        compose.waitUntil(30_000) { compose.onAllNodes(inHand).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(inHand).onFirst().assertHasClickAction()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        // La prima carta giocabile si gioca con due tocchi.
        compose.onAllNodes(inHand).onFirst().performClick()
        compose.onNodeWithTag("confirm").performClick()
        compose.waitForIdle()
    }
}
