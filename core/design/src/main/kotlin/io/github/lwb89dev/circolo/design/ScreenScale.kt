package io.github.lwb89dev.circolo.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** The smallest width of the physical screen, in dp, from which it counts as a tablet. */
const val TABLET_WIDTH_DP = 600

/** 1 on phones and small tablets; larger screens grow in proportion, up to a third more. */
fun screenScale(smallestWidthDp: Int): Float = (smallestWidthDp / TABLET_WIDTH_DP.toFloat()).coerceIn(1f, 4f / 3f)

/**
 * Text size multiplier adapted to phone and tablet resolutions:
 * - Compact phones (< 411 dp): scales down smoothly to 0.85x at 320 dp so labels and buttons stay legible and balanced.
 * - Standard phones (~411 dp): 1.0x.
 * - Small tablets (600 dp, where [screenScale] is still 1.0x): gently grows to 1.06x.
 * - Larger tablets (> 600 dp): tapers back to 1.0x as [screenScale] grows density up to 4/3x, avoiding double scaling.
 */
fun adaptiveTextScale(smallestWidthDp: Int): Float = when {
    smallestWidthDp <= 320 -> 0.85f
    smallestWidthDp < 411 -> 0.85f + (smallestWidthDp - 320) / (411f - 320f) * 0.15f
    smallestWidthDp <= TABLET_WIDTH_DP -> 1f + (smallestWidthDp - 411) / (TABLET_WIDTH_DP - 411f) * 0.06f
    smallestWidthDp < 800 -> 1.06f - (smallestWidthDp - TABLET_WIDTH_DP) / (800f - TABLET_WIDTH_DP) * 0.06f
    else -> 1f
}

/**
 * Tablets are held further away and have room to spare: everything, text included, grows with the screen, so that the
 * layouts fill it instead of floating in the middle of it.
 */
@Composable
fun ScaleToScreen(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scale = screenScale(LocalConfiguration.current.smallestScreenWidthDp)
    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale), content = content)
}

/** `true` on a tablet or an unfolded phone, whatever the orientation. */
@Composable
fun isTablet(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= TABLET_WIDTH_DP
