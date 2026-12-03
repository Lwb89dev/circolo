package io.github.lwb89dev.circolo.table

import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.design.LocalCardMotion
import io.github.lwb89dev.circolo.design.LocalPresentation
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * What a hand needs for its cards to be swiped up onto the table.
 *
 * @param ready it is the player's turn to play a card
 * @param pending a move is on its way: the thrown card waits where it was let go
 * @param play plays the card; `false` if nothing was played, and the card goes back
 */
class Throwing(val ready: Boolean, val pending: Boolean, val play: (Card) -> Boolean)

/** Where one card of the hand is while it is being swiped up. */
@Stable
class Flick internal constructor() {
    internal var drag by mutableStateOf(Offset.Zero)
    internal var thrown by mutableStateOf(false)

    /** Out of its place: it has to be drawn over its neighbours. */
    val lifted: Boolean get() = drag != Offset.Zero

    internal suspend fun slideBack(millis: Int) {
        if (millis > 0) {
            animate(Offset.VectorConverter, drag, Offset.Zero, animationSpec = tween(millis)) { value, _ -> drag = value }
        }
        drag = Offset.Zero
        thrown = false
    }
}

@Composable
fun rememberFlick(key: Any): Flick = remember(key) { Flick() }

/**
 * The card follows a finger that moves it up; let go high enough, or with a quick flick, it is thrown on the table,
 * otherwise it slides back. Tapping and long pressing keep working, and so does scrolling downwards.
 *
 * To be put before `cardSlot` in the chain, so that the card flies on from where it was let go.
 *
 * @param slot the motion key of the card, if it has one
 */
@Composable
fun Modifier.flickUp(flick: Flick, ready: Boolean, pending: Boolean, slot: String?, onThrow: () -> Boolean): Modifier {
    val canStart by rememberUpdatedState(ready)
    val busy by rememberUpdatedState(pending)
    val throwIt by rememberUpdatedState(onThrow)
    val motion by rememberUpdatedState(LocalCardMotion.current)
    val back = LocalPresentation.current.millis(200)
    val scope = rememberCoroutineScope()
    LaunchedEffect(flick.thrown) {
        if (!flick.thrown) return@LaunchedEffect
        // Normally the card leaves the hand well before this. If it is still here once nothing is pending any more,
        // the move was refused.
        delay(THROW_SETTLE_MILLIS)
        snapshotFlow { busy }.first { !it }
        flick.slideBack(back)
    }
    return pointerInput(flick) {
        val quick = QUICK_SPEED.toPx()
        var returning: Job? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!canStart || flick.thrown) return@awaitEachGesture
            val speed = VelocityTracker()
            speed.addPointerInputChange(down)
            var completed = false
            var began = false
            try {
                val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                    // Only upwards: a downward movement stays with whatever scrolls.
                    if (over < 0) {
                        change.consume()
                        returning?.cancel()
                        flick.drag = Offset(0f, over)
                    }
                } ?: return@awaitEachGesture
                began = true
                speed.addPointerInputChange(start)
                completed = drag(start.id) { change ->
                    flick.drag += change.positionChange()
                    speed.addPointerInputChange(change)
                    change.consume()
                }
            } finally {
                if (began) {
                    val rise = -flick.drag.y
                    val far = rise >= size.height * THROW_RISE
                    val flung = rise > 0 && speed.calculateVelocity().y <= -quick
                    if (completed && (far || flung) && throwIt()) {
                        slot?.let { motion?.thrown(it) }
                        flick.thrown = true
                    } else {
                        returning = scope.launch { flick.slideBack(back) }
                    }
                }
            }
        }
    }.offset { IntOffset(flick.drag.x.roundToInt(), flick.drag.y.roundToInt()) }
}

/** How much of its own height a card has to rise to be thrown when let go slowly. */
private const val THROW_RISE = 0.4f

/** Upward speed (per second) that throws the card even after a short movement. */
private val QUICK_SPEED = 700.dp

private const val THROW_SETTLE_MILLIS = 600L
