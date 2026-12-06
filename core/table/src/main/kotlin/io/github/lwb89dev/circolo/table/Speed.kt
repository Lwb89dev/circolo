package io.github.lwb89dev.circolo.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.LocalPresentation
import io.github.lwb89dev.circolo.design.TableTheme
import java.util.concurrent.atomic.AtomicLong

/** Live 2× speed state for a single match: initialized from Settings, togglable on/off during play. */
data class TableSpeed(
    val doubleSpeed: Boolean = false,
    val onToggle: () -> Unit = {},
)

/** Absent outside a live game table (e.g. tutorials or standalone previews). */
val LocalTableSpeed = compositionLocalOf<TableSpeed?> { null }

/**
 * Provides a per-match 2× speed toggle initialized from [initial], halving both animation durations
 * (`LocalPresentation.motionScale`) and the table's [basePace] immediately while active.
 */
@Composable
fun ProvideTableSpeed(
    initial: Boolean,
    basePace: Long,
    content: @Composable (pace: () -> Long) -> Unit,
) {
    var fast by rememberSaveable(initial) { mutableStateOf(initial) }
    val effective = if (fast) basePace / 2L else basePace
    val holder = remember { AtomicLong(effective) }
    SideEffect { holder.set(effective) }
    val paceProvider = remember(holder) { { holder.get() } }
    val presentation = LocalPresentation.current
    val adjusted = if (fast) presentation.copy(motionScale = presentation.motionScale / 2f) else presentation
    CompositionLocalProvider(
        LocalPresentation provides adjusted,
        LocalTableSpeed provides TableSpeed(doubleSpeed = fast, onToggle = { fast = !fast }),
    ) {
        content(paceProvider)
    }
}

/** Compact corner toggle pill ("2×") shown in the top-right corner of every game table. */
@Composable
fun SpeedToggleButton(theme: TableTheme, modifier: Modifier = Modifier) {
    val speed = LocalTableSpeed.current ?: return
    val active = speed.doubleSpeed
    val label = stringResource(R.string.table_speed_2x)
    val state = stringResource(if (active) R.string.table_speed_on else R.string.table_speed_off)
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .clip(shape)
            .clickable(role = Role.Switch, onClickLabel = label, onClick = speed.onToggle)
            .semantics {
                contentDescription = label
                stateDescription = state
            }
            .testTag("speed-toggle"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .then(
                    if (active) {
                        Modifier.background(theme.accent, shape)
                    } else {
                        Modifier.border(1.dp, theme.onTable.copy(alpha = 0.45f), shape)
                    },
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "2×",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (active) theme.onAccent else theme.onTable.copy(alpha = 0.8f),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
