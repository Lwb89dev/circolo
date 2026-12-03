package io.github.lwb89dev.circolo.app

import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.ui.BriscolaGame
import io.github.lwb89dev.circolo.briscola.ui.BriscolaTableScreen
import io.github.lwb89dev.circolo.briscola.ui.BriscolaViewModel
import io.github.lwb89dev.circolo.briscola.ui.briscolaLesson
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.scopa.ui.ScopaSetup
import io.github.lwb89dev.circolo.scopa.ui.ScopaTableScreen
import io.github.lwb89dev.circolo.scopa.ui.ScopaTableViewModel
import io.github.lwb89dev.circolo.scopa.ui.TableOptions
import io.github.lwb89dev.circolo.table.LessonScreen
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.throwStep
import io.github.lwb89dev.circolo.table.endStep
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A card of the hand swiped upwards is played; one that is only nudged stays where it is. */
@OptIn(ExperimentalTestApi::class)
abstract class ThrowCardBase {

    @get:Rule
    val compose = createComposeRule()

    private val database = CircoloDatabase.inMemory(ApplicationProvider.getApplicationContext())

    @After
    fun tearDown() = database.close()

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

    private fun shown(tag: String) =
        compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    /** Slides a finger from the middle of the card by [cardHeights] of it, upwards when positive. */
    private fun slide(tag: String, cardHeights: Float, millis: Long) {
        compose.onAllNodesWithTag(tag)[0].performTouchInput {
            swipe(center, center - Offset(0f, height * cardHeights), durationMillis = millis)
        }
        compose.waitForIdle()
    }

    @Test
    fun `at the Briscola table a swipe plays the card, a nudge does not`() {
        val setup = TableSetup(2, "napoletane", 2, BriscolaGame.encode(BriscolaConfig(players = 2, handsToWin = 1)))
        // The main loop only runs with something on screen: first an empty page.
        val screen = mutableStateOf<BriscolaViewModel?>(null)
        compose.setContent { screen.value?.let { BriscolaTableScreen(it, TableTheme.CIRCOLO, false, {}, {}) } }
        val model = BriscolaViewModel(GameStore(database), setup, pace = { 0L }, seeds = { 11L })
        waitFor("my turn") { model.table.value.myTurn }
        screen.value = model
        shown("briscola-table")
        val card = model.table.value.view!!.hand[1]

        slide("hand-${card.face.key}", cardHeights = 0.15f, millis = 600)
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(3, model.table.value.view!!.hand.size)
        assertTrue(model.table.value.myTurn)

        slide("hand-${card.face.key}", cardHeights = 1.2f, millis = 200)
        waitFor("card played") { model.table.value.view!!.hand.none { it.id == card.id } }
        // The computer answers and saves: the database is closed only after that.
        waitFor("my turn again") { model.table.value.myTurn }
    }

    @Test
    fun `at the Scopa table a swipe plays a card that leaves no choice`() {
        val screen = mutableStateOf<ScopaTableViewModel?>(null)
        compose.setContent { screen.value?.let { ScopaTableScreen(it, TableOptions(), {}, {}) } }
        val model = ScopaTableViewModel(GameStore(database), ScopaSetup(), pace = { 0L }, seeds = { 1234L })
        waitFor("my turn") { model.ui.value.myTurn }
        screen.value = model
        shown("scopa-table")
        val view = model.ui.value.view!!
        val card = view.hand.first { held -> view.legalPlays().count { it.card == held.id } == 1 }

        slide("hand-${card.face.key}", cardHeights = 1.2f, millis = 200)
        waitFor("card played") { model.ui.value.view!!.hand.none { it.id == card.id } }
        waitFor("my turn again") { model.ui.value.myTurn }
    }

    @Test
    fun `in a guided game the card is thrown with a swipe or with a second tap`() {
        val lesson = briscolaLesson("latin-40")
        val hand = lesson.first { it.task?.swipe == true }.zones.first { it.selectable }.cards
        val steps = listOf(throwStep(hand), endStep())
        var completed = false
        compose.setContent { LessonScreen(steps, "napoletane", TableTheme.CIRCOLO, {}, { completed = true }, {}) }
        shown("lesson")
        val zone = "lesson-1-${hand.first().face.key}"

        slide(zone, cardHeights = 1.0f, millis = 200)
        compose.onNodeWithTag("lesson-next").assertIsEnabled()
        // The card has gone to the table.
        assertEquals(1, compose.onAllNodesWithTag("lesson-0-${hand.first().face.key}").fetchSemanticsNodes().size)
        compose.onNodeWithTag("lesson-next").performClick()
        waitFor("last step") { completed }
        compose.onNodeWithTag("lesson-open-match").assertIsEnabled()
    }

    @Test
    fun `in a guided game a second tap on the chosen card plays it`() {
        val hand = briscolaLesson("latin-40").first { it.task?.swipe == true }.zones.first { it.selectable }.cards
        compose.setContent { LessonScreen(listOf(throwStep(hand), endStep()), "napoletane", TableTheme.CIRCOLO, {}, {}, {}) }
        shown("lesson")
        val zone = "lesson-1-${hand.last().face.key}"
        compose.onNodeWithTag(zone).performClick()
        compose.onNodeWithTag("lesson-button-0").assertIsEnabled()
        compose.onNodeWithTag(zone).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("lesson-next").assertIsEnabled()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThrowCardPhoneTest : ThrowCardBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w800dp-h1280dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThrowCardTabletTest : ThrowCardBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThrowCardTabletLandscapeTest : ThrowCardBase()
