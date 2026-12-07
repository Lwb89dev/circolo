package io.github.lwb89dev.circolo.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.delay

/** A scoring row: a label and one value per column. */
data class ScoreLine(
    val label: String,
    val values: List<String>,
    val bold: Boolean = false,
    /** Where each column's count starts from (the previous total), if not from zero. */
    val from: List<Int>? = null,
    /** With a line above. */
    val separated: Boolean = false,
)

/** The number to count in a value such as "12", "+3" or "-45", if there is one. */
internal fun countable(value: String): Int? = value.removePrefix("+").toIntOrNull()

/** The number written like the final value (with the "+" if it had one). */
internal fun written(number: Int, like: String): String = if (like.startsWith("+") && number > 0) "+$number" else "$number"

/** The steps from [from] to [to]: one by one while they are few, then in jumps. */
internal fun countingSteps(from: Int, to: Int, most: Int = 14): List<Int> {
    val distance = to - from
    val steps = minOf(abs(distance), most)
    return List(steps) { from + distance * (it + 1) / steps }
}

private const val ROW_PAUSE = 130
private const val STEP = 55

/**
 * The end-of-hand count: rows come in one at a time and points go up one by one. A tap shows everything at once; with
 * reduced animations it is all there already.
 */
@Composable
fun ScoreSheet(
    columns: List<String>,
    lines: List<ScoreLine>,
    modifier: Modifier = Modifier,
    onCounted: () -> Unit = {},
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    val presentation = LocalPresentation.current
    val instant = presentation.millis(STEP) == 0
    var shown by remember(lines) { mutableIntStateOf(if (instant) lines.size else 0) }
    // Numbers still counting: row, column.
    val running = remember(lines) { mutableStateMapOf<Pair<Int, Int>, Int>() }
    var skipped by remember(lines) { mutableStateOf(false) }
    val feedback by rememberUpdatedState(LocalTableFeedback.current)
    val counted by rememberUpdatedState(onCounted)

    LaunchedEffect(lines, skipped) {
        if (instant || skipped) {
            running.clear()
            shown = lines.size
            counted()
            return@LaunchedEffect
        }
        delay(presentation.millis(ROW_PAUSE * 2).toLong())
        lines.forEachIndexed { row, line ->
            val paths = line.values.mapIndexed { column, value ->
                val target = countable(value) ?: return@mapIndexed emptyList()
                val start = line.from?.getOrNull(column) ?: 0
                if (start != target) running[row to column] = start
                countingSteps(start, target)
            }
            shown = row + 1
            delay(presentation.millis(ROW_PAUSE).toLong())
            for (step in 0 until (paths.maxOfOrNull { it.size } ?: 0)) {
                paths.forEachIndexed { column, path ->
                    if (step < path.size) running[row to column] = path[step]
                }
                feedback.play(Cue.TICK)
                delay(presentation.millis(STEP).toLong())
            }
            line.values.indices.forEach { running.remove(row to it) }
        }
        counted()
    }

    Column(
        modifier
            .testTag("score-sheet")
            // No semantics of its own: TalkBack reads the rows, the tap is only for the eyes.
            .pointerInput(lines) { detectTapGestures { skipped = true } },
    ) {
        ScoreRow("", columns, bold = true)
        HorizontalDivider()
        lines.forEachIndexed { row, line ->
            val visible = row < shown
            val enter = remember(lines, row) { Animatable(if (instant) 1f else 0f) }
            val pop = remember(lines, row) { Animatable(1f) }
            LaunchedEffect(visible) {
                if (visible && enter.value < 1f) enter.animateTo(1f, tween(presentation.millis(220)))
            }
            // Once the count is done, the totals give a little hop.
            val done = visible && line.values.indices.none { (row to it) in running } && row < shown
            LaunchedEffect(done) {
                if (done && line.bold && !instant) {
                    pop.snapTo(1.12f)
                    pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                }
            }
            Box(
                Modifier.graphicsLayer {
                    alpha = enter.value
                    translationX = (1f - enter.value) * -24.dp.toPx()
                    scaleX = pop.value
                    scaleY = pop.value
                },
            ) {
                Column {
                    if (line.separated) HorizontalDivider()
                    ScoreRow(
                        line.label,
                        line.values.mapIndexed { column, value ->
                            running[row to column]?.let { written(it, value) } ?: value
                        },
                        line.bold,
                    )
                }
            }
        }
        footer()
    }
}

@Composable
private fun ScoreRow(label: String, values: List<String>, bold: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 30.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val weight = if (bold) FontWeight.Bold else FontWeight.Normal
        AdaptiveText(label, Modifier.weight(1.3f), fontWeight = weight, maxLines = 2)
        values.forEach {
            AdaptiveText(
                it,
                Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontWeight = weight,
                style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                maxLines = 1,
            )
        }
    }
}
