package io.github.lwb89dev.circolo.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The face-down deck, with a bit of thickness: cards are dealt and drawn from here. */
@Composable
fun DeckStack(deck: String, count: Int, cardHeight: Dp, description: String, modifier: Modifier = Modifier) {
    val layers = ((count + 9) / 10).coerceIn(0, 4)
    Box(modifier.motionAnchor(Spots.STOCK).semantics { contentDescription = description }) {
        // Its place remains even when the deck is empty.
        Box(Modifier.height(cardHeight).width(cardHeight * deckStyle(deck).ratio))
        repeat(layers) { index ->
            PlayingCard(
                deck, null,
                Modifier.offset(x = (index * 1.5f).dp, y = (index * -2f).dp).height(cardHeight),
                describe = false,
            )
        }
    }
}

private class Spark(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val spin: Float,
    val shape: Int,
    val color: Color,
)

private val SPARKS = listOf(Color(0xFFE9C46A), Color(0xFFFFE8A3), Color(0xFFC8912E), Color(0xFFF4F1E8), Color(0xFFB8424F))

private fun sparks(seed: Int): List<Spark> {
    val random = Random(seed)
    return List(42) { index ->
        Spark(
            angle = (index / 42f + random.nextFloat() * 0.04f) * 2f * PI.toFloat(),
            speed = 0.35f + random.nextFloat() * 0.65f,
            size = 5f + random.nextFloat() * 7f,
            spin = (random.nextFloat() - 0.5f) * 720f,
            shape = random.nextInt(3),
            color = SPARKS[random.nextInt(SPARKS.size)],
        )
    }
}

private fun DrawScope.spark(spark: Spark, center: Offset, size: Float, alpha: Float, turn: Float) {
    val color = spark.color.copy(alpha = alpha)
    rotate(turn, center) {
        when (spark.shape) {
            // Coin diamond, disc, shard.
            0 -> drawPath(
                Path().apply {
                    moveTo(center.x, center.y - size)
                    lineTo(center.x + size * 0.65f, center.y)
                    lineTo(center.x, center.y + size)
                    lineTo(center.x - size * 0.65f, center.y)
                    close()
                },
                color,
            )
            1 -> drawCircle(color, size * 0.55f, center)
            else -> drawLine(color, center - Offset(0f, size), center + Offset(0f, size), size * 0.35f)
        }
    }
}

/**
 * A word that pops up on the table amid a shower of suits: scopa, burraco, sette e mezzo. Shown once for each new
 * [event]; the news is already in the status line, so for TalkBack it does not exist.
 */
@Composable
fun Celebration(event: Any?, text: String, modifier: Modifier = Modifier) {
    val duration = LocalPresentation.current.millis(1300)
    var running by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val progress = remember { Animatable(0f) }
    // The signal is shorter than the celebration: every new event is counted and the animation is left to finish even
    // when [event] goes back to `null`.
    var times by remember { mutableIntStateOf(0) }
    val seen = remember { arrayOfNulls<Any>(1) }
    SideEffect {
        if (event != null && event !== seen[0]) {
            seen[0] = event
            times++
        }
    }
    val feedback by rememberUpdatedState(LocalTableFeedback.current)
    LaunchedEffect(times) {
        if (times == 0) return@LaunchedEffect
        feedback.play(Cue.CHEER)
        if (duration == 0) return@LaunchedEffect
        running = times to text
        progress.snapTo(0f)
        progress.animateTo(1f, tween(duration, easing = LinearEasing))
        running = null
    }
    val (seed, label) = running ?: return
    val pieces = remember(seed) { sparks(seed) }
    Box(modifier.fillMaxSize().clearAndSetSemantics { testTag = "celebration" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val t = progress.value
            // They shoot out, slow down and fall back.
            val burst = 1f - (1f - t) * (1f - t) * (1f - t)
            val reach = size.minDimension * 0.55f
            val fade = (1f - t) * 1.6f
            pieces.forEach { piece ->
                val distance = reach * piece.speed * burst
                val at = center + Offset(
                    cos(piece.angle) * distance,
                    sin(piece.angle) * distance * 0.75f + size.minDimension * 0.3f * t * t,
                )
                spark(piece, at, piece.size.dp.toPx() * 0.8f, fade.coerceIn(0f, 1f), piece.spin * t)
            }
        }
        Text(
            label,
            Modifier.graphicsLayer {
                val t = progress.value
                // Comes in with a rush, overshoots, settles, then fades.
                val enter = (t / 0.28f).coerceAtMost(1f)
                val over = 1f + 0.35f * sin(PI.toFloat() * enter) * (1f - enter * 0.4f)
                val grow = if (t < 0.28f) 0.2f + 0.8f * enter * over else 1f + 0.06f * (t - 0.28f)
                scaleX = grow
                scaleY = grow
                rotationZ = -6f * (1f - enter) - 3f
                alpha = if (t > 0.78f) (1f - t) / 0.22f else 1f
            },
            style = MaterialTheme.typography.displayMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 52.sp,
                shadow = Shadow(Color(0xB0000000), Offset(0f, 6f), 14f),
            ),
            color = Color(0xFFFFE8A3),
            textAlign = TextAlign.Center,
        )
    }
}
