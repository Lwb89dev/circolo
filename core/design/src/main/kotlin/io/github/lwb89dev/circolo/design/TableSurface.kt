package io.github.lwb89dev.circolo.design

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.random.Random

/** The four table settings. */
enum class TableTheme(val key: String) {
    CIRCOLO("circolo"),
    OSTERIA("osteria"),
    CAFFE("caffe"),
    TERRAZZA("terrazza"),
    ;

    /** Colour of text lying directly on the table. */
    val onTable: Color get() = if (this == TERRAZZA) Palette.Ink else Palette.Paper

    /** Accent for the turn and the selections. */
    val accent: Color
        get() = when (this) {
            CIRCOLO -> Palette.BrassLight
            OSTERIA -> Color(0xFFF2CF8D)
            CAFFE -> Color(0xFFE9CF9A)
            TERRAZZA -> Color(0xFF6B2D25)
        }

    val base: Color
        get() = when (this) {
            CIRCOLO -> Palette.Felt
            OSTERIA -> Color(0xFF5C3A24)
            CAFFE -> Color(0xFF3F2C23)
            TERRAZZA -> Color(0xFFDCC49A)
        }

    companion object {
        fun ofKey(key: String): TableTheme = entries.firstOrNull { it.key == key } ?: CIRCOLO
    }
}

/**
 * The playing surface. It is drawn once (no ambient animation) and redrawn only if its size changes.
 *
 * @param followDisplay the surface fills the window: the brass frame then takes the rounded corners of the display, so
 * that the curves of a modern phone do not swallow it
 */
@Composable
fun TableSurface(
    theme: TableTheme,
    modifier: Modifier = Modifier,
    followDisplay: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val plain = LocalPresentation.current.highContrast
    val view = LocalView.current
    // What lies on a table is a table's card: a game that wants another back (poker) has set it already.
    val backStyle = LocalCardBackStyle.current.let { if (it == CardBackStyle.DECK) CardBackStyle.TABLE else it }
    CompositionLocalProvider(LocalContentColor provides theme.onTable, LocalCardBackStyle provides backStyle) {
        Box(
            modifier.drawWithCache {
                val grain = if (plain) emptyList() else grain(theme, size, density)
                val light = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = if (plain) 0f else 0.09f), Color.Transparent),
                    center = Offset(size.width * 0.3f, size.height * 0.2f),
                    radius = max(size.width, size.height) * 0.8f,
                )
                val shade = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = if (plain || theme == TableTheme.TERRAZZA) 0f else 0.32f)),
                    center = center(size),
                    radius = max(size.width, size.height) * 0.75f,
                )
                val frame = if (theme == TableTheme.CIRCOLO) {
                    val inset = 5.dp.toPx()
                    val corners = if (followDisplay) displayCorners(view, minimum = 12.dp.toPx()) else FloatArray(4)
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = inset,
                                top = inset,
                                right = size.width - inset,
                                bottom = size.height - inset,
                                topLeftCornerRadius = CornerRadius(corners[0]),
                                topRightCornerRadius = CornerRadius(corners[1]),
                                bottomRightCornerRadius = CornerRadius(corners[2]),
                                bottomLeftCornerRadius = CornerRadius(corners[3]),
                            ),
                        )
                    }
                } else {
                    null
                }
                onDrawBehind {
                    drawRect(theme.base)
                    grain.forEach { it(this) }
                    drawRect(light)
                    drawRect(shade)
                    frame?.let {
                        drawPath(it, Palette.Brass.copy(alpha = 0.55f), style = Stroke(width = 1.dp.toPx()))
                    }
                }
            },
            content = content,
        )
    }
}

private fun center(size: Size) = Offset(size.width / 2f, size.height / 2f)

/**
 * Radii of the four corners of the display (top left, top right, bottom right, bottom left), in pixels. The frame is
 * drawn with the same radius, 5 dp inside the edge, so it stays inside the curve. Before Android 12 the phone does not
 * say: [minimum] is used, a gentle curve that does no harm on square corners.
 */
private fun displayCorners(view: View, minimum: Float): FloatArray {
    val corners = FloatArray(4) { minimum }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val insets = view.rootWindowInsets ?: return corners
        intArrayOf(
            RoundedCorner.POSITION_TOP_LEFT,
            RoundedCorner.POSITION_TOP_RIGHT,
            RoundedCorner.POSITION_BOTTOM_RIGHT,
            RoundedCorner.POSITION_BOTTOM_LEFT,
        ).forEachIndexed { index, position ->
            corners[index] = max(minimum, insets.getRoundedCorner(position)?.radius?.toFloat() ?: 0f)
        }
    }
    return corners
}

/** Material texture, generated with a fixed seed: always the same. */
private fun grain(theme: TableTheme, size: Size, density: Float): List<DrawScope.() -> Unit> {
    val random = Random(theme.ordinal + 40)
    return when (theme) {
        TableTheme.CIRCOLO -> {
            // The nap of the cloth: light and dark strokes.
            val count = (size.width * size.height / (90 * density * density)).toInt().coerceAtMost(5_000)
            List(count) {
                val start = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
                val end = start + Offset(random.nextFloat() * 3 - 1.5f, random.nextFloat() * 3 - 1.5f) * density
                val color = if (random.nextBoolean()) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.10f)
                val draw: DrawScope.() -> Unit = { drawLine(color, start, end, strokeWidth = density) }
                draw
            }
        }
        TableTheme.CAFFE -> veins(random, size, density, Color(0xFFEDE1C5).copy(alpha = 0.07f), count = 14, wobble = 70f)
        TableTheme.OSTERIA -> planks(size, density, Color.Black.copy(alpha = 0.35f)) +
            veins(random, size, density, Color.Black.copy(alpha = 0.14f), count = 60, wobble = 10f)
        TableTheme.TERRAZZA -> planks(size, density, Color(0xFF8A6B3F).copy(alpha = 0.45f)) +
            veins(random, size, density, Color(0xFF8A6B3F).copy(alpha = 0.18f), count = 60, wobble = 8f)
    }
}

private fun planks(size: Size, density: Float, color: Color): List<DrawScope.() -> Unit> {
    val width = 96 * density
    return generateSequence(width) { it + width }.takeWhile { it < size.width }.map { x ->
        val draw: DrawScope.() -> Unit = {
            drawLine(color, Offset(x, 0f), Offset(x, this.size.height), strokeWidth = 1.5f * density)
        }
        draw
    }.toList()
}

private fun veins(
    random: Random,
    size: Size,
    density: Float,
    color: Color,
    count: Int,
    wobble: Float,
): List<DrawScope.() -> Unit> = List(count) {
    val x = random.nextFloat() * size.width
    val path = Path().apply {
        moveTo(x, 0f)
        var y = 0f
        var current = x
        while (y < size.height) {
            val step = 60 * density + random.nextFloat() * 80 * density
            val next = current + (random.nextFloat() - 0.5f) * wobble * density
            quadraticTo(current + (random.nextFloat() - 0.5f) * wobble * density, y + step / 2, next, y + step)
            current = next
            y += step
        }
    }
    val stroke = Stroke(width = (0.5f + random.nextFloat()) * density)
    val draw: DrawScope.() -> Unit = { drawPath(path, color, style = stroke) }
    draw
}
