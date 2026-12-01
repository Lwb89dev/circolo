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
