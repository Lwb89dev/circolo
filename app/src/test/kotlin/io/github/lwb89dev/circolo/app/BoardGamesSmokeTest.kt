package io.github.lwb89dev.circolo.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class BoardGamesSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) = compose.waitUntilAtLeastOneExists(hasTestTag(tag), timeoutMillis = 20_000)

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
    fun `dama opens setup with endgrain board and level 7 Extreme and launches table`() {
        enterHome()
        compose.onNodeWithTag("home-play-dama").performScrollTo().performClick()
        waitFor("board-style-endgrain_walnut_maple")
        compose.onNodeWithTag("board-style-endgrain_walnut_maple").assertIsDisplayed()
        compose.onNodeWithText("Extreme").performScrollTo().performClick()
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("dama-table")
        compose.onNodeWithTag("dama-table").assertIsDisplayed()
    }

    @Test
    fun `scacchi opens setup with 7 board styles and level 7 Extreme and launches table`() {
        enterHome()
        compose.onNodeWithTag("home-play-scacchi").performScrollTo().performClick()
        waitFor("board-style-endgrain_walnut_maple")
        compose.onNodeWithTag("board-style-carrara_nero_marble").assertIsDisplayed()
        compose.onNodeWithText("Extreme").performScrollTo().performClick()
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("scacchi-table")
        compose.onNodeWithTag("scacchi-table").assertIsDisplayed()
    }

    @Test
    fun `backgammon opens setup with endgrain board and level 7 Extreme and launches table`() {
        enterHome()
        compose.onNodeWithTag("home-play-backgammon").performScrollTo().performClick()
        waitFor("board-style-endgrain_walnut_maple")
        compose.onNodeWithText("Extreme").performScrollTo().performClick()
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("backgammon-table")
        compose.onNodeWithTag("backgammon-table").assertIsDisplayed()
    }
}
