package io.github.lwb89dev.circolo.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.design.CardMotionLayer
import io.github.lwb89dev.circolo.design.CircoloTheme
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.Presentation
import io.github.lwb89dev.circolo.design.Spots
import io.github.lwb89dev.circolo.design.TableFeedback
import io.github.lwb89dev.circolo.design.cardSlot
import io.github.lwb89dev.circolo.design.motionAnchor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(ExperimentalTestApi::class)
class CardMotionTest {

    @get:Rule
    val compose = createComposeRule()

    private val heard = mutableListOf<Cue>()
    private var thrown by mutableStateOf(false)

    /** A hand at the bottom and a table at the top: the same card goes from one to the other. */
    private fun table(presentation: Presentation) {
        compose.setContent {
            CircoloTheme(presentation) {
                CompositionLocalProvider(LocalTableFeedback provides TableFeedback { heard.add(it) }) {
                    CardMotionLayer(Modifier.size(300.dp, 600.dp)) {
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.align(Alignment.BottomCenter).motionAnchor(Spots.seat(0)).size(200.dp, 100.dp)) {
                                if (!thrown) Box(Modifier.cardSlot("card:1", "napoletane", null).size(40.dp, 60.dp))
                            }
                            if (thrown) {
                                Box(Modifier.align(Alignment.TopCenter).cardSlot("card:1", "napoletane", null).size(40.dp, 60.dp))
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals(emptyList<Cue>(), heard)
    }

    @Test
    fun `a thrown card swishes and then lands with its own knock`() {
        table(Presentation())
        compose.runOnUiThread { thrown = true }
        compose.waitForIdle()
        assertEquals(listOf(Cue.SLIDE, Cue.OWN_PLACE), heard)
    }

    @Test
    fun `with reduced animations only the knock remains`() {
        table(Presentation(reducedMotion = true))
        compose.runOnUiThread { thrown = true }
        compose.waitForIdle()
        assertEquals(listOf(Cue.OWN_PLACE), heard)
    }
}
