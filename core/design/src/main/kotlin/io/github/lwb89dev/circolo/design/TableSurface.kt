package io.github.lwb89dev.circolo.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.random.Random

/** Le quattro ambientazioni del tavolo. */
enum class TableTheme(val key: String) {
    CIRCOLO("circolo"),
    OSTERIA("osteria"),
    CAFFE("caffe"),
    TERRAZZA("terrazza"),
    ;

    /** Colore del testo appoggiato direttamente sul tavolo. */
    val onTable: Color get() = if (this == TERRAZZA) Palette.Ink else Palette.Paper

    /** Accento per il turno e le selezioni. */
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
 * Il piano di gioco. È disegnato una volta sola (nessuna animazione ambientale)
 * e ridisegnato solo se cambia dimensione.
 */
@Composable
fun TableSurface(theme: TableTheme, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val plain = LocalPresentation.current.highContrast
    CompositionLocalProvider(LocalContentColor provides theme.onTable) {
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
                onDrawBehind {
                    drawRect(theme.base)
                    grain.forEach { it(this) }
                    drawRect(light)
                    drawRect(shade)
                    if (theme == TableTheme.CIRCOLO) {
                        val inset = 5.dp.toPx()
                        drawRect(
                            color = Palette.Brass.copy(alpha = 0.55f),
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2, size.height - inset * 2),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                }
            },
            content = content,
        )
    }
}

private fun center(size: Size) = Offset(size.width / 2f, size.height / 2f)

/** Trama del materiale, generata con un seme fisso: sempre uguale. */
private fun grain(theme: TableTheme, size: Size, density: Float): List<DrawScope.() -> Unit> {
    val random = Random(theme.ordinal + 40)
    return when (theme) {
        TableTheme.CIRCOLO -> {
            // Peluria del panno: trattini chiari e scuri.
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
