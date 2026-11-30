package io.github.lwb89dev.circolo.audio

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.design.Cue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SoundBoardTest {

    private var now = 1_000L
    private val board = SoundBoard(ApplicationProvider.getApplicationContext()) { now }

    @Test
    fun `ogni segnale ha un suono`() {
        Cue.entries.forEach { cue ->
            now += 5_000
            assertEquals("$cue", true, board.due(cue))
            board.play(cue)
        }
    }

    @Test
    fun `le carte distribuite di fila non si accavallano, la propria si sente sempre`() {
        assertEquals(true, board.due(Cue.SLIDE))
        now += 20
        assertEquals(false, board.due(Cue.SLIDE))
        now += 30
        assertEquals(true, board.due(Cue.SLIDE))
        assertEquals(true, board.due(Cue.OWN_PLACE))
        assertEquals(true, board.due(Cue.OWN_PLACE))
    }

    @Test
    fun `vibrano solo i gesti propri e le notizie`() {
        listOf(Cue.SELECT, Cue.OWN_PLACE, Cue.CHEER, Cue.WIN, Cue.REJECT).forEach { assertNotNull("$it", hapticFor(it)) }
        listOf(Cue.SLIDE, Cue.PLACE, Cue.GATHER, Cue.SHUFFLE, Cue.TICK).forEach { assertNull("$it", hapticFor(it)) }
    }
}
