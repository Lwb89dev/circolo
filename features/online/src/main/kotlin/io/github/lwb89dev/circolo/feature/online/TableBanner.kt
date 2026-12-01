package io.github.lwb89dev.circolo.feature.online

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.SharedRole
import io.github.lwb89dev.circolo.table.TableSeats

/** The name a seat goes by at the table: its player's, a key, or the computer. `null` for one's own. */
@Composable
fun seatNames(room: RoomState): List<String?> = room.seats.mapIndexed { seat, view ->
    when {
        seat == room.me -> null
        view.computer -> stringResource(R.string.online_computer, seat + 1)
        else -> view.name ?: view.key
    }
}

/**
 * A shared table: the game's own screen, told where its player sits and what the others are called, with what goes
 * wrong written over it.
 *
 * @param takeOver for the host: let the computer play for an absent seat
 */
@Composable
fun SharedTableFrame(room: RoomState, role: SharedRole, takeOver: (seat: Int) -> Unit, content: @Composable () -> Unit) {
    val names = seatNames(room)
    CompositionLocalProvider(LocalTableSeats provides TableSeats(room.me, names, role)) {
        Box {
            content()
            Column(
                Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 56.dp, start = 12.dp, end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                roomProblem(room)?.let { Notice(it) }
                val away = room.seats.indices.filter { room.seats[it].away && !room.seats[it].computer }
                away.forEach { seat ->
                    val who = names.getOrNull(seat).orEmpty()
                    if (role == SharedRole.HOST) {
                        Notice(stringResource(R.string.online_player_away, who)) {
                            TextButton({ takeOver(seat) }, Modifier.testTag("take-over-$seat")) {
                                Text(stringResource(R.string.online_take_over))
                            }
                        }
                    } else {
                        Notice(stringResource(R.string.online_player_away, who))
                    }
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String, action: (@Composable () -> Unit)? = null) {
    Surface(
        Modifier.padding(bottom = 6.dp).testTag("table-notice"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
            action?.invoke()
        }
    }
}
