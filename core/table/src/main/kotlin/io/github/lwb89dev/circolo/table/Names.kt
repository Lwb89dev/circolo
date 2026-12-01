package io.github.lwb89dev.circolo.table

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** How many levels have a name; each game uses the first ones. */
const val NAMED_LEVELS = 7

@Composable
fun difficultyName(level: Int): String = stringResource(
    listOf(
        R.string.table_level_1, R.string.table_level_2, R.string.table_level_3, R.string.table_level_4,
        R.string.table_level_5, R.string.table_level_6, R.string.table_level_7,
    )[level - 1],
)

/**
 * The name of a seat. Four players play in pairs unless stated otherwise ([partnership] = `false`: everyone for
 * themselves).
 */
@Composable
fun seatName(seat: Int, players: Int, partnership: Boolean = players == 4): String = when {
    seat == HUMAN_SEAT -> stringResource(R.string.table_you)
    players == 2 -> stringResource(R.string.table_opponent)
    !partnership -> stringResource(R.string.table_opponent_numbered, seat)
    seat == 1 -> stringResource(R.string.table_opponent_right)
    seat == 2 -> stringResource(R.string.table_partner)
    else -> stringResource(R.string.table_opponent_left)
}

@Composable
fun teamName(team: Int, players: Int): String = stringResource(
    when {
        team == 0 -> if (players == 4) R.string.table_us else R.string.table_you
        players == 4 -> R.string.table_them
        else -> R.string.table_opponent
    },
)
