package io.github.lwb89dev.circolo.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenScaleTest {

    @Test
    fun `adaptive text scale shrinks on compact phones and stays balanced on tablets`() {
        assertEquals(0.85f, adaptiveTextScale(320), 0.001f)
        assertTrue(adaptiveTextScale(360) in 0.90f..0.94f)
        assertEquals(1f, adaptiveTextScale(411), 0.001f)
        assertEquals(1.06f, adaptiveTextScale(600), 0.001f)
        assertEquals(1f, adaptiveTextScale(800), 0.001f)
        assertEquals(1f, adaptiveTextScale(1024), 0.001f)
    }

    @Test
    fun `effective scale grows monotonically from compact phones to large tablets`() {
        val widths = listOf(320, 360, 390, 411, 480, 600, 720, 800, 1024)
        val effective = widths.map { w -> screenScale(w) * adaptiveTextScale(w) }
        for (i in 1 until effective.size) {
            assertTrue(
                "Expected effective scale at ${widths[i]}dp (${effective[i]}) >= ${widths[i - 1]}dp (${effective[i - 1]})",
                effective[i] >= effective[i - 1] - 0.001f,
            )
        }
    }
}
