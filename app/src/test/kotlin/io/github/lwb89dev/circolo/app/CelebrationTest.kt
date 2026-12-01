package io.github.lwb89dev.circolo.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.design.Celebration
import io.github.lwb89dev.circolo.design.CircoloTheme
import io.github.lwb89dev.circolo.design.Presentation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(ExperimentalTestApi::class)
class CelebrationTest {

    @get:Rule
    val compose = createComposeRule()

    private fun visible() = compose.onAllNodesWithTag("celebration").fetchSemanticsNodes().size

    /** Advances time one frame at a time, letting every state change apply. */
    private fun pass(millis: Int) = repeat(millis / 16) {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    @Test
    fun `the celebration outlasts the signal and then disappears by itself`() {
        var event by mutableStateOf<Any?>(null)
        compose.mainClock.autoAdvance = false
        compose.setContent { CircoloTheme(Presentation()) { Celebration(event, "Scopa!") } }
        pass(100)
        assertEquals(0, visible())

        compose.runOnUiThread { event = Any() }
        pass(300)
        assertEquals(1, visible())
        // The move is over, but the celebration goes on.
        compose.runOnUiThread { event = null }
        pass(300)
        assertEquals(1, visible())
        pass(2_000)
        assertEquals(0, visible())
    }
}
