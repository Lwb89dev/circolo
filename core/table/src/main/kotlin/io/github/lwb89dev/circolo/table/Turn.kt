package io.github.lwb89dev.circolo.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.LocalPresentation
import io.github.lwb89dev.circolo.design.TableTheme
import kotlin.random.Random

/** What somebody is for this hand: shown as a coloured tag by their name. */
enum class SeatRole(internal val colour: Color, internal val full: Int, internal val short: Int) {
    DEALER(Color(0xFFF4F1E8), R.string.table_role_dealer, R.string.table_role_dealer_short),
    SMALL_BLIND(Color(0xFF9FD0F0), R.string.table_role_small_blind, R.string.table_role_small_blind_short),
    BIG_BLIND(Color(0xFFF2B63C), R.string.table_role_big_blind, R.string.table_role_big_blind_short),
    BANK(Color(0xFFF2B63C), R.string.table_role_bank, R.string.table_role_bank),
    OPENER(Color(0xFFF29B82), R.string.table_role_opener, R.string.table_role_opener),
    PARTNER(Color(0xFFB7DFA5), R.string.table_role_partner, R.string.table_role_partner),
}

private val TAG_INK = Color(0xFF1F1D19)

/** The text that stays readable on the accent of a table setting. */
val TableTheme.onAccent: Color get() = if (this == TableTheme.TERRAZZA) Color.White else TAG_INK

/** One tag. [short] writes the initials, where there is no room for the word; it is always read out in full. */
@Composable
fun RoleBadge(role: SeatRole, modifier: Modifier = Modifier, short: Boolean = false) {
    val name = stringResource(role.full)
    Box(
        modifier
            .background(role.colour, RoundedCornerShape(50))
            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .testTag("role-${role.name.lowercase()}")
            .clearAndSetSemantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(if (short) role.short else role.full),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = TAG_INK,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun RoleBadges(roles: List<SeatRole>, modifier: Modifier = Modifier, short: Boolean = false) {
    if (roles.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        roles.forEach { RoleBadge(it, short = short) }
    }
}

/**
 * Lights up whoever has the turn: tinted and framed in the accent of the table. It blinks a few times as the turn
 * arrives, unless motion is reduced, and then stays lit: nothing keeps drawing while somebody thinks.
 */
fun Modifier.turnHighlight(active: Boolean, theme: TableTheme, corner: Dp = 10.dp): Modifier = composed {
    val still = LocalPresentation.current.reducedMotion
    val glow = remember { Animatable(1f) }
    LaunchedEffect(active) {
        if (active && !still) {
            repeat(BLINKS) {
                glow.animateTo(0.2f, tween(BLINK_MILLIS))
                glow.animateTo(1f, tween(BLINK_MILLIS))
            }
        }
    }
    if (!active) {
        Modifier
    } else {
        Modifier.drawBehind {
            val radius = CornerRadius(corner.toPx())
            val line = 3.dp.toPx()
            drawRoundRect(theme.accent.copy(alpha = 0.10f + 0.14f * glow.value), cornerRadius = radius)
            drawRoundRect(
                theme.accent.copy(alpha = glow.value),
                topLeft = Offset(line / 2, line / 2),
                size = Size(size.width - line, size.height - line),
                cornerRadius = radius,
                style = Stroke(line),
            )
        }
    }
}

private const val BLINKS = 3
private const val BLINK_MILLIS = 260

/** A name; on a filled tag when it is its turn, so that the turn does not rest on colour alone. */
@Composable
fun NameTag(
    name: String,
    active: Boolean,
    theme: TableTheme,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    /** More than one at the side seats, which are narrow: there a name goes over several lines. */
    lines: Int = 1,
) {
    Text(
        name,
        modifier.then(
            if (active) {
                Modifier.background(theme.accent, RoundedCornerShape(if (lines == 1) 50 else 20)).padding(horizontal = 8.dp)
            } else {
                Modifier
            },
        ),
        style = if (active) style.copy(fontWeight = FontWeight.Bold) else style,
        color = if (active) theme.onAccent else theme.onTable,
        textAlign = TextAlign.Center,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * How long a computer lets pass before it moves, in multiples of the table's pace: about what somebody takes to look
 * at their cards, never the same twice. The next move of the same turn comes quicker. It depends on nothing the
 * computer holds, which a pause would otherwise give away.
 */
fun computerPonder(sameTurn: Boolean, random: Random = Random.Default): Float =
    if (sameTurn) 0.8f + random.nextFloat() * 0.7f else 1.5f + random.nextFloat() * 1.5f
