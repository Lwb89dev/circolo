package io.github.lwb89dev.circolo.app

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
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

/** The main path through the real app: onboarding, home, a game. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class AppSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) = compose.waitUntilAtLeastOneExists(hasTestTag(tag), timeoutMillis = 20_000)

    /** Another test in the same process may already have skipped the onboarding. */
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
    fun `from the welcome screen to the first move and back`() {
        enterHome()
        compose.onNodeWithTag("home-collection").performScrollTo().performClick()
        waitFor("deck-napoletane")
        compose.onNodeWithTag("deck-napoletane").performScrollTo().assertIsDisplayed()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        waitFor("home-play")
        compose.onNodeWithTag("home-play").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()

        // The cards are dealt and sooner or later it is the player's turn.
        waitFor("scopa-table")
        waitFor("hand")
        compose.waitUntil(30_000) {
            compose.onAllNodesWithTag("advice").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("score").assertIsDisplayed()

        // TalkBack: every card in hand has a name and can be activated and enlarged.
        val inHand = hasContentDescription("in your hand", substring = true)
        compose.waitUntil(30_000) { compose.onAllNodes(inHand).fetchSemanticsNodes().size == 3 }
        val mine = compose.onAllNodes(inHand)
        mine.assertCountEquals(3)
        mine.onFirst().assertHasClickAction().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))

        // Menu, then leave: the game is kept and the home screen offers to resume it.
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Every shared-table game opens from the home screen and reaches the player's turn. */
    @Test
    fun `briscola opens and can be played`() = openAndPlay("briscola", "briscola-table")

    @Test
    fun `tressette opens and can be played`() = openAndPlay("tressette", "tressette-table")

    @Test
    fun `mercante shows the illustrated deck and opens the auction`() {
        enterHome()
        compose.onNodeWithTag("home-play-mercante-in-fiera").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("Ostrich"), timeoutMillis = 20_000)
        for (figure in listOf("Ostrich", "Grapes", "Painter")) {
            compose.onNodeWithText(figure).assertIsDisplayed()
        }

        compose.onNodeWithText("Start game").performScrollTo().performClick()
        val auction = hasText("Auction · lot", substring = true)
        compose.waitUntilAtLeastOneExists(auction, timeoutMillis = 30_000)
        compose.onNode(auction).assertIsDisplayed()
    }

    @Test
    fun `sette e mezzo opens and can be played`() {
        enterHome()
        compose.onNodeWithTag("home-play-setteemezzo").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("sette-table")
        // Sooner or later it is the player's turn, and then "Stand" can be pressed.
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasTestTag("stand") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("score").assertIsDisplayed()
        compose.onNodeWithTag("stand").performClick()
        compose.waitForIdle()
    }

    @Test
    fun `scala quaranta opens and a card can be drawn`() {
        enterHome()
        compose.onNodeWithTag("home-play-scala40").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("scala-table")
        compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("advice") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("draw-stock").performClick()
        val inHand = hasContentDescription("in your hand", substring = true)
        compose.waitUntil(30_000) { compose.onAllNodes(inHand).fetchSemanticsNodes().size == 14 }

        // The cards in hand, in the order they appear.
        fun order(): List<Int> = compose.onAllNodes(inHand).fetchSemanticsNodes()
            .sortedWith(compareBy({ it.boundsInRoot.top }, { it.boundsInRoot.left }))
            .map { it.id }
        val before = order()
        // Dragged to the right, the first card changes place.
        compose.onAllNodes(inHand)[0].performTouchInput {
            swipe(Offset(width * 0.2f, centerY), Offset(width * 0.2f + width * 3f, centerY), durationMillis = 400)
        }
        compose.waitForIdle()
        assertTrue("order unchanged", order().indexOf(before.first()) > 0)
    }

    @Test
    fun `burraco opens and a card can be drawn`() {
        enterHome()
        compose.onNodeWithTag("home-play-burraco").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("burraco-table")
        compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("advice") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("draw-stock").performClick()
        val inHand = hasContentDescription("in your hand", substring = true)
        compose.waitUntil(30_000) { compose.onAllNodes(inHand).fetchSemanticsNodes().size == 12 }
    }

    @Test
    fun `Texas opens and the bet can be called`() = openAndPlayPoker("texas")

    @Test
    fun `against the computer the others go by a name`() {
        enterHome()
        compose.onNodeWithTag("home-play-briscola").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("briscola-table")
        waitFor("hand")
        compose.onAllNodes(hasText("Opponent", substring = true), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `at the Texas table the dealer and the two blinds are tagged`() {
        enterHome()
        compose.onNodeWithTag("home-play-texas").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("poker-table")
        compose.waitUntil(60_000) { compose.onAllNodes(hasTestTag("call") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        for (role in listOf("Dealer", "Small blind", "Big blind")) {
            compose.onAllNodes(hasContentDescription(role), useUnmergedTree = true).assertCountEquals(1)
        }
    }

    @Test
    fun `Italian poker opens and the player can speak`() = openAndPlayPoker("poker-italiano")

    @Test
    fun `the game in progress names the chosen level, the seventh included`() {
        enterHome()
        compose.onNodeWithTag("home-play-texas").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithText("Extreme").performScrollTo().performClick()
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("poker-table")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Leave (the game stays saved)").performClick()
        waitFor("home-resume")
        compose.onNodeWithText("Extreme · 7 players").assertExists()
    }

    /** Finishing a guided game must not throw away a game left halfway. */
    @Test
    fun `a guided game leads to the settings when a game is waiting to be taken up`() {
        enterHome()
        compose.onNodeWithTag("home-play-briscola").performScrollTo().performClick()
        waitFor("start")
        compose.onNodeWithTag("start").performScrollTo().performClick()
        waitFor("briscola-table")
        waitFor("hand")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Leave (the game stays saved)").performClick()
        waitFor("home-learn")
        compose.onNodeWithTag("home-learn").performScrollTo().performClick()
        waitFor("learn-briscola")
        compose.onNodeWithTag("learn-briscola").performScrollTo().performClick()
        waitFor("lesson")
        // Every exercise is skipped, up to the last step.
        while (compose.onAllNodesWithTag("lesson-open-match").fetchSemanticsNodes().isEmpty()) {
            val skip = compose.onAllNodesWithTag("lesson-skip").fetchSemanticsNodes().isNotEmpty()
            compose.onNodeWithTag(if (skip) "lesson-skip" else "lesson-next").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithTag("lesson-open-match").performClick()
        waitFor("resume")
    }

    @Test
    fun `a Scopa left halfway is still offered after another game has been played`() {
        enterHome()
        for ((play, table) in listOf("home-play" to "scopa-table", "home-play-briscola" to "briscola-table")) {
            waitFor(play)
            compose.onNodeWithTag(play).performScrollTo().performClick()
            waitFor("start")
            compose.onNodeWithTag("start").performScrollTo().performClick()
            waitFor(table)
            waitFor("hand")
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("Leave (the game stays saved)").performClick()
            waitFor("home")
        }
        compose.onNodeWithTag("home-play").performScrollTo().performClick()
        waitFor("resume")
    }

    @Test
    fun `the preferred deck is chosen in the settings`() {
        enterHome()
        compose.onNodeWithTag("home-settings").performScrollTo().performClick()
        waitFor("deck-choice-bergamasche")
        compose.onNodeWithTag("deck-choice-bergamasche").performScrollTo().performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("deck-choice-bergamasche") and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("deck-choice-napoletane").assertIsNotSelected()
        // Back to the default, for the other tests of this process.
        compose.onNodeWithTag("deck-choice-napoletane").performScrollTo().performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("deck-choice-napoletane") and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `the account screen is reached from the settings and refuses what is not a key`() {
        enterHome()
        compose.onNodeWithTag("home-settings").performScrollTo().performClick()
        waitFor("settings-account")
        compose.onNodeWithTag("settings-account").performScrollTo().performClick()
        waitFor("account-key")
        compose.onNodeWithTag("account-key").performScrollTo().performTextInput("npub1nonsense")
        compose.onNodeWithTag("account-key-button").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("This is not an nsec private key."), timeoutMillis = 20_000)
    }

    @Test
    fun `playing online asks to sign in first, and leads there`() {
        enterHome()
        compose.onNodeWithTag("home-online").performScrollTo().performClick()
        waitFor("online-sign-in")
        compose.onNodeWithTag("online-sign-in").performScrollTo().performClick()
        waitFor("account-key")
    }

    @Test
    fun `an invite opened from outside shows the online page and waits for a tap`() {
        enterHome()
        val link = "circolo40://join?host=${"1".repeat(64)}&table=${"2".repeat(32)}&secret=${"3".repeat(32)}" +
            "&rules=briscola/1&relay=wss://one.test"
        compose.runOnUiThread {
            (compose.activity.application as CircoloApp).container.invite.value = link
        }
        // Nobody is signed in: the page says so, and nothing was joined.
        waitFor("online-sign-in")
        val tables = (compose.activity.application as CircoloApp).container.tables
        assertEquals(null, tables.current.value)
    }

    @Test
    fun `the donate button hands the Lightning address to a wallet`() {
        enterHome()
        compose.onNodeWithTag("home-settings").performScrollTo().performClick()
        waitFor("settings-donate")
        compose.onNodeWithTag("settings-donate").performScrollTo().performClick()
        compose.waitForIdle()

        val started = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("lightning:lwb89@blink.sv", started.dataString)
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
        val inHand = hasContentDescription("in your hand", substring = true)
        compose.waitUntil(30_000) { compose.onAllNodes(inHand).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(inHand).onFirst().assertHasClickAction()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        // The first playable card is played with two taps.
        compose.onAllNodes(inHand).onFirst().performClick()
        compose.onNodeWithTag("confirm").performClick()
        compose.waitForIdle()
    }
}
