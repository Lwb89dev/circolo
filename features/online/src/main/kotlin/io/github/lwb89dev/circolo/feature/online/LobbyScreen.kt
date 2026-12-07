package io.github.lwb89dev.circolo.feature.online

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.table.SharedRole

class LobbyActions(
    val copy: () -> Unit,
    val share: () -> Unit,
    val addComputer: (seat: Int) -> Unit,
    val removeComputer: (seat: Int) -> Unit,
    val removePlayer: (seat: Int) -> Unit,
    val fill: () -> Unit,
    val start: () -> Unit,
    val leave: () -> Unit,
)

/** The waiting room: who has sat down, and for the host the invite and the empty seats. */
@Composable
fun LobbyScreen(
    title: String,
    role: SharedRole,
    invite: String,
    room: RoomState,
    /** The level the computer would play at, by name. */
    computerLevel: String,
    actions: LobbyActions,
    onBack: () -> Unit,
    nearbyInvite: (@Composable () -> Unit)? = null,
) {
    var leaving by remember { mutableStateOf(false) }

    PageScaffold(title, onBack) {
        val problem = roomProblem(room)
        problem?.let {
            Text(it, Modifier.testTag("lobby-problem"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        }

        if (role == SharedRole.HOST && nearbyInvite != null) {
            nearbyInvite()
        } else if (role == SharedRole.HOST) {
            SectionTitle(stringResource(R.string.online_invite_title))
            Text(stringResource(R.string.online_invite_detail), style = MaterialTheme.typography.bodyMedium)
            SelectionContainer {
                Text(invite, Modifier.padding(top = 8.dp).testTag("lobby-invite"), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircoloButton(stringResource(R.string.online_share), actions.share, Modifier.weight(1f))
                CircoloOutlinedButton(stringResource(R.string.online_copy), actions.copy, Modifier.weight(1f))
            }
        }

        if (room.connecting && room.refusal == null) {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Text(stringResource(R.string.online_connecting), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (room.seats.isNotEmpty()) {
            SectionTitle(stringResource(R.string.online_seats_title))
            room.seats.forEachIndexed { seat, view ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("lobby-seat-$seat"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(seatTitle(seat, room.me, view), style = MaterialTheme.typography.titleSmall)
                        Text(seatDetail(seat, view, computerLevel), style = MaterialTheme.typography.bodySmall)
                    }
                    if (role == SharedRole.HOST && seat != room.me) {
                        if (view.computer) {
                            TextButton({ actions.removeComputer(seat) }) { Text(stringResource(R.string.online_remove)) }
                        } else if (view.taken && !room.started) {
                            TextButton({ actions.removePlayer(seat) }, Modifier.testTag("lobby-remove-$seat")) {
                                Text(stringResource(R.string.online_remove))
                            }
                        } else if (!view.taken) {
                            TextButton({ actions.addComputer(seat) }, Modifier.testTag("lobby-add-$seat")) {
                                Text(stringResource(R.string.online_add_computer))
                            }
                        }
                    }
                }
                HorizontalDivider()
            }
        }

        if (role == SharedRole.HOST) {
            if (!room.full) {
                CircoloOutlinedButton(
                    stringResource(R.string.online_fill),
                    actions.fill,
                    Modifier.fillMaxWidth().padding(top = 16.dp).testTag("lobby-fill"),
                )
            }
            CircoloButton(
                stringResource(R.string.online_start),
                actions.start,
                Modifier.fillMaxWidth().padding(top = 8.dp).testTag("lobby-start"),
                enabled = room.full,
            )
            Text(
                stringResource(R.string.online_keep_open),
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (problem == null && !room.connecting) {
            Text(stringResource(R.string.online_waiting_host), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyLarge)
        }

        TextButton(
            // Nothing to lose once the host has closed it or given no seat.
            { if (room.closed || room.refusal != null) actions.leave() else leaving = true },
            Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp).testTag("lobby-leave"),
        ) {
            Text(
                stringResource(if (role == SharedRole.HOST) R.string.online_close else R.string.online_leave),
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(32.dp))
    }

    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            text = { Text(stringResource(if (role == SharedRole.HOST) R.string.online_close_confirm else R.string.online_leave_confirm)) },
            confirmButton = {
                TextButton({
                    leaving = false
                    actions.leave()
                }) { Text(stringResource(if (role == SharedRole.HOST) R.string.online_close else R.string.online_leave)) }
            },
            dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.online_stay)) } },
        )
    }
}

/** What stands between the people at the table and the game, if anything. */
@Composable
fun roomProblem(room: RoomState): String? {
    val id = when {
        room.refusal == "secret" -> R.string.online_refused_secret
        room.refusal == "full" -> R.string.online_refused_full
        room.refusal == "started" -> R.string.online_refused_started
        room.refusal == "removed" -> R.string.online_refused_removed
        room.refusal != null -> R.string.online_refused_other
        room.closed -> R.string.online_closed
        room.clockWrong -> R.string.online_clock
        room.hostSilent -> R.string.online_host_silent
        else -> return null
    }
    return stringResource(id)
}

@Composable
private fun seatTitle(seat: Int, me: Int, view: SeatView): String = when {
    view.computer -> stringResource(R.string.online_computer, seat + 1)
    !view.taken -> stringResource(R.string.online_free_seat)
    seat == me -> stringResource(R.string.online_you, view.name ?: view.key.orEmpty())
    else -> view.name ?: view.key.orEmpty()
}

@Composable
private fun seatDetail(seat: Int, view: SeatView, computerLevel: String): String = when {
    view.computer -> computerLevel
    !view.taken -> stringResource(R.string.online_waiting_player)
    else -> listOfNotNull(
        view.key,
        if (seat == 0) stringResource(R.string.online_host_mark) else null,
        if (view.away) stringResource(R.string.online_away) else null,
    ).joinToString(" · ")
}
