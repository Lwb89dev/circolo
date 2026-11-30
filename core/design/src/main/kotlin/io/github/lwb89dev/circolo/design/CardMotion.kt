package io.github.lwb89dev.circolo.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.CardId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Le carte che si muovono. Ogni carta sul tavolo dichiara il proprio posto
 * (`cardSlot`); quando ricompare altrove, o sparisce verso una destinazione
 * nota, una sua copia vola in un livello sopra tutto il tavolo. Il gioco non
 * sa nulla delle animazioni: dichiara soltanto da dove arriva e dove va.
 */

/** Un rettangolo del tavolo, in coordinate della radice, e quanto è inclinato. */
data class Spot(val position: Offset, val size: Size, val tilt: Float = 0f) {
    val center: Offset get() = position + Offset(size.width / 2, size.height / 2)

    fun contains(point: Offset): Boolean = point.x >= position.x && point.x <= position.x + size.width &&
        point.y >= position.y && point.y <= position.y + size.height
}

/** I posti da cui le carte partono o in cui finiscono. */
object Spots {
    /** Il mazzo: da qui si distribuisce e si pesca. */
    const val STOCK = "stock"

    /** Il monte degli scarti. */
    const val DISCARD = "discard"

    /** Il piatto delle fiches. */
    const val POT = "pot"

    /** La mano di un posto. */
    fun seat(seat: Int): String = "seat:$seat"

    /** Le prese di un posto o di una squadra. */
    fun pile(seat: Int): String = "pile:$seat"
}

/** La chiave di una carta nota. */
fun motionKey(id: CardId): String = "card:${id.value}"

/** La chiave di un dorso nella mano di un altro, che non ha identità. */
fun backKey(seat: Int, index: Int): String = "back:$seat:$index"

/** Un'inclinazione piccola e stabile, perché le carte gettate non siano allineate. */
fun thrownTilt(id: CardId): Float = ((id.value * 37 + 11).mod(13) - 6).toFloat()

internal class Flight(
    val number: Long,
    val key: String,
    val deck: String,
    val face: CardFace?,
    /** Parte coperta e si scopre a metà volo. */
    val flips: Boolean,
    val from: Spot,
    val to: () -> Spot,
    /** Sta uscendo dal tavolo: svanisce arrivando. */
    val leaving: Boolean,
    /** È partita dalla mano del giocatore: si fa sentire di più. */
    val own: Boolean = false,
    /** Un gettone di questo colore al posto di una carta. */
    val chip: Color? = null,
    /** Il suono alla partenza, se diverso dal fruscio. */
    val sound: Cue? = null,
) {
    val progress = Animatable(0f)
}

class CardMotion internal constructor(
    private val scope: CoroutineScope,
    /** Durata di un volo; 0 con le animazioni ridotte: restano i suoni. */
    private val millis: Int,
    private val feedback: () -> TableFeedback,
) {
    private class Record {
        var instances = 0
        var spot by mutableStateOf<Spot?>(null)
        var face: CardFace? = null
        var deck: String = ""
        var exit: String? = null
    }

    private val anchors = HashMap<String, Spot>()
    private val records = HashMap<String, Record>()
    private val departed = LinkedHashSet<String>()
    private val hidden = mutableStateMapOf<String, Long>()
    internal val flights = mutableStateListOf<Flight>()
    internal var origin = Offset.Zero

    private var number = 0L
    private var waveStart = 0L
    private var wave = 0

    internal fun anchor(name: String, spot: Spot) {
        anchors[name] = spot
    }

    internal fun attach(key: String) {
        records.getOrPut(key, ::Record).instances++
        departed.remove(key)
    }

    internal fun detach(key: String) {
        val record = records[key] ?: return
        if (--record.instances > 0) return
        departed.add(key)
        // Dopo che la composizione ha finito: se la carta è ricomparsa non è uscita.
        scope.launch { flushDepartures() }
    }

    internal fun describe(key: String, deck: String, face: CardFace?, exit: String?) {
        val record = records.getOrPut(key, ::Record)
        record.deck = deck
        record.face = face
        record.exit = exit
    }

    /** @param arriving il primo posizionamento di questa istanza */
    internal fun place(key: String, spot: Spot, arriving: Boolean, from: String?) {
        val record = records.getOrPut(key, ::Record)
        val previous = record.spot
        record.spot = spot
        if (!arriving) return
        val source = previous ?: from?.let(anchors::get)?.let { anchor ->
            // Dal centro del punto di partenza, grande poco meno che all'arrivo.
            val size = Size(spot.size.width * 0.7f, spot.size.height * 0.7f)
            Spot(anchor.center - Offset(size.width / 2, size.height / 2), size, spot.tilt - 14f)
        } ?: return
        if (previous != null && (previous.center - spot.center).getDistance() < MIN_TRAVEL) return
        // Si scopre in volo la carta che arriva da un mazzo o da una mano altrui.
        val flips = previous == null && record.face != null && from != null && from != Spots.seat(0)
        // Uscita dalla propria mano verso il tavolo, non un semplice riassestarsi.
        val hand = anchors[Spots.seat(0)]
        val own = previous != null && hand != null && hand.contains(previous.center) && !hand.contains(spot.center)
        launch(Flight(++number, key, record.deck, record.face, flips, source, { record.spot ?: spot }, leaving = false, own = own))
    }

    /** Lancia dorsi da un punto all'altro, per le carte che non si vedono. */
    internal fun toss(key: String, deck: String, from: String, to: String) {
        val start = anchors[from] ?: return
        val end = anchors[to] ?: return
        val size = start.size
        val begin = Spot(start.center - Offset(size.width / 2, size.height / 2), size)
        val arrive = Spot(end.center - Offset(size.width * 0.3f, size.height * 0.3f), Size(size.width * 0.6f, size.height * 0.6f), 18f)
        launch(Flight(++number, "toss:$key", deck, null, false, begin, { arrive }, leaving = true))
    }

    /** Lancia [count] gettoni di lato [size] pixel da un punto all'altro. */
    internal fun chips(from: String, to: String, count: Int, size: Float, sound: Cue) {
        val start = anchors[from] ?: return
        val end = anchors[to] ?: return
        val box = Size(size, size)
        val half = Offset(size / 2, size / 2)
        repeat(count) { index ->
            // Sparsi appena, come gettoni veri.
            val scatter = Offset(((index * 37) % 11 - 5) * size / 14, ((index * 53) % 9 - 4) * size / 14)
            val begin = Spot(start.center - half + scatter, box)
            val arrive = Spot(end.center - half - scatter, box)
            val number = ++number
            launch(
                Flight(
                    number, "chip:$number", "", null, false, begin, { arrive }, leaving = true,
                    chip = CHIP_COLOURS[index % CHIP_COLOURS.size], sound = sound,
                ),
            )
        }
    }

    private fun flushDepartures() {
        val keys = departed.toList()
        departed.clear()
        for (key in keys) {
            val record = records[key] ?: continue
            if (record.instances > 0) continue
            val from = record.spot
            val target = record.exit?.let(anchors::get)
            if (from != null && target != null) {
                val size = Size(from.size.width * 0.45f, from.size.height * 0.45f)
                val to = Spot(target.center - Offset(size.width / 2, size.height / 2), size, from.tilt + 20f)
                launch(Flight(++number, "exit:$key", record.deck, record.face, false, from, { to }, leaving = true))
            }
            hidden.remove(key)
            records.remove(key)
        }
    }

    private fun launch(flight: Flight) {
        // Più carte insieme (una distribuzione) partono una dopo l'altra.
        val now = System.nanoTime()
        if (now - waveStart > WAVE_NANOS) {
            waveStart = now
            wave = 0
        }
        val wait = minOf(wave++ * STAGGER, MAX_WAIT).toLong() * millis / BASE_MILLIS
        if (millis == 0) {
            feedback().play(flight.sound ?: if (flight.leaving) Cue.GATHER else if (flight.own) Cue.OWN_PLACE else Cue.PLACE)
            return
        }
        flights.removeAll { it.key == flight.key }
        flights.add(flight)
        if (!flight.leaving) hidden[flight.key] = flight.number
        scope.launch {
            try {
                delay(wait)
                feedback().play(flight.sound ?: if (flight.leaving) Cue.GATHER else Cue.SLIDE)
                flight.progress.animateTo(1f, tween(millis, easing = THROW))
                if (!flight.leaving) feedback().play(if (flight.own) Cue.OWN_PLACE else Cue.PLACE)
            } finally {
                flights.remove(flight)
                if (hidden[flight.key] == flight.number) hidden.remove(flight.key)
            }
        }
    }

    internal fun isHidden(key: String): Boolean = key in hidden

    internal companion object {
        const val BASE_MILLIS = 380
        val CHIP_COLOURS = listOf(Color(0xFFC8912E), Color(0xFF9B2D30), Color(0xFFE9C46A), Color(0xFF2E5E4E))
        private const val STAGGER = 55
        private const val MAX_WAIT = 660
        private const val WAVE_NANOS = 40_000_000L
        private const val MIN_TRAVEL = 6f

        /** Parte decisa e si posa rimbalzando appena. */
        val THROW = CubicBezierEasing(0.2f, 0.75f, 0.25f, 1.04f)
    }
}

/** Assente fuori dai tavoli. */
val LocalCardMotion = staticCompositionLocalOf<CardMotion?> { null }

/** Il livello su cui volano le carte di [content]. */
@Composable
fun CardMotionLayer(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val presentation = LocalPresentation.current
    val millis = presentation.millis(CardMotion.BASE_MILLIS)
    val scope = rememberCoroutineScope()
    val feedback by rememberUpdatedState(LocalTableFeedback.current)
    val motion = remember(scope, millis) { CardMotion(scope, millis) { feedback } }
    CompositionLocalProvider(LocalCardMotion provides motion) {
        Box(modifier.onGloballyPositioned { motion.origin = it.positionInRoot() }) {
            content()
            motion.flights.forEach { flight -> key(flight.number) { FlyingCard(motion, flight) } }
        }
    }
}

private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t

@Composable
private fun FlyingCard(motion: CardMotion, flight: Flight) {
    val density = LocalDensity.current
    val target = flight.to()
    val faceUp by remember(flight) { derivedStateOf { !flight.flips || flight.progress.value >= 0.5f } }
    // Ogni carta ha il suo giro, sempre uguale per la stessa carta.
    val spin = if (flight.key.hashCode() % 2 == 0) 9f else -9f
    Box(
        Modifier
            .offset {
                val at = target.position - motion.origin
                IntOffset(at.x.roundToInt(), at.y.roundToInt())
            }
            .size(with(density) { target.size.width.toDp() }, with(density) { target.size.height.toDp() })
            .graphicsLayer {
                val t = flight.progress.value
                val arc = sin(PI.toFloat() * t.coerceIn(0f, 1f))
                val travel = (flight.from.center - target.center)
                // Un arco proporzionale al tragitto: le carte lanciate si alzano.
                val height = minOf(travel.getDistance() * 0.18f, 90.dp.toPx())
                translationX = travel.x * (1 - t)
                translationY = travel.y * (1 - t) - height * arc
                val start = flight.from.size.width / target.size.width
                val grow = lerp(start, 1f, t) * (1f + 0.16f * arc)
                scaleX = grow
                scaleY = grow
                rotationZ = lerp(flight.from.tilt, target.tilt, t) + spin * arc
                if (flight.flips) {
                    rotationY = if (t < 0.5f) 180f * t else 180f * (t - 1f).coerceAtMost(0f)
                    cameraDistance = 14f * this.density
                }
                shadowElevation = (2.dp + 18.dp * arc).toPx()
                shape = RoundedCornerShape(percent = 6)
                clip = false
                if (flight.leaving) alpha = 1f - (abs(t) * t).coerceIn(0f, 1f) * 0.85f
            }
            .clearAndSetSemantics {},
    ) {
        val chip = flight.chip
        if (chip != null) {
            Chip(chip, Modifier.fillMaxSize())
        } else {
            PlayingCard(flight.deck, if (faceUp) flight.face else null, Modifier.fillMaxSize(), describe = false)
        }
    }
}

/** Un gettone: bordo a tacche e cerchio al centro. */
@Composable
fun Chip(colour: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val radius = size.minDimension / 2
        drawCircle(colour, radius)
        val edge = Stroke(radius * 0.28f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(radius * 0.52f, radius * 0.52f)))
        drawCircle(Color(0xFFF4F1E8), radius * 0.84f, style = edge)
        drawCircle(Color(0xFFF4F1E8), radius * 0.45f, style = Stroke(radius * 0.1f))
    }
}

/**
 * Quando [event] cambia (e non è `null`), lancia [count] dorsi da [from] a [to]:
 * una pescata altrui, il pozzetto che arriva a un avversario.
 */
@Composable
fun CardToss(event: Any?, deck: String, from: String, to: String, count: Int = 1) {
    val motion = LocalCardMotion.current ?: return
    LaunchedEffect(event) {
        if (event != null) repeat(count) { motion.toss("${System.identityHashCode(event)}:$it", deck, from, to) }
    }
}

/** Quando [event] cambia (e non è `null`), fa volare dei gettoni da [from] a [to]. */
@Composable
fun ChipToss(event: Any?, from: String, to: String, count: Int = 3, sound: Cue = Cue.CHIPS) {
    val motion = LocalCardMotion.current ?: return
    val size = with(LocalDensity.current) { 22.dp.toPx() }
    LaunchedEffect(event) {
        if (event != null) motion.chips(from, to, count, size, sound)
    }
}

private class Instance {
    var placed = false
}

private fun LayoutCoordinates.spot(tilt: Float = 0f) = Spot(positionInRoot(), size.toSize(), tilt)

/** Segna un punto di partenza o di arrivo (vedi [Spots]). */
fun Modifier.motionAnchor(name: String): Modifier = composed {
    val motion = LocalCardMotion.current ?: return@composed this
    onGloballyPositioned { motion.anchor(name, it.spot()) }
}

/**
 * Il posto di una carta. Se la stessa [key] era altrove, la carta ci arriva
 * volando; se è nuova arriva da [from]; se poi sparisce, vola verso [exit].
 *
 * @param face `null` per un dorso
 */
fun Modifier.cardSlot(
    key: String,
    deck: String,
    face: CardFace?,
    from: String? = null,
    exit: String? = null,
    tilt: Float = 0f,
): Modifier = composed {
    val motion = LocalCardMotion.current ?: return@composed if (tilt == 0f) this else rotate(tilt)
    val instance = remember(motion, key) { Instance() }
    DisposableEffect(motion, key) {
        motion.attach(key)
        onDispose { motion.detach(key) }
    }
    SideEffect { motion.describe(key, deck, face, exit) }
    this
        .onGloballyPositioned { coordinates ->
            motion.place(key, coordinates.spot(tilt), arriving = !instance.placed, from = from)
            instance.placed = true
        }
        .graphicsLayer {
            rotationZ = tilt
            // Mentre la copia è in volo, al posto d'arrivo non si disegna nulla.
            alpha = if (motion.isHidden(key)) 0f else 1f
        }
}
