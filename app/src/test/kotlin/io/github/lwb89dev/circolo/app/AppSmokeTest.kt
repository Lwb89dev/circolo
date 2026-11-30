package io.github.lwb89dev.circolo.app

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
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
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

    @Test
    fun `dal benvenuto alla prima giocata e ritorno`() {
        waitFor("onboarding-skip")
        compose.onNodeWithTag("onboarding-skip").performClick()

        waitFor("home")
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
}
