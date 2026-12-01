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
 * The name of a seat: one's own is "you", a person at a shared table has the name they gave, the others are called by
 * where they sit. Four players play in pairs unless stated otherwise ([partnership] = `false`: everyone for
 * themselves).
 */
@Composable
fun seatName(seat: Int, players: Int, partnership: Boolean = players == 4): String {
    val seats = LocalTableSeats.current
    val place = seats.placeOf(seat, players)
    val given = seats.names.getOrNull(seat)
    return when {
        seat == seats.me -> stringResource(R.string.table_you)
        given != null -> given
        players == 2 -> stringResource(R.string.table_opponent)
        !partnership -> stringResource(R.string.table_opponent_numbered, place)
        place == 1 -> stringResource(R.string.table_opponent_right)
        place == 2 -> stringResource(R.string.table_partner)
        else -> stringResource(R.string.table_opponent_left)
    }
}

/** The name of a side: with two players the team is the seat, with four it is the odd or the even seats. */
@Composable
fun teamName(team: Int, players: Int): String {
    val seats = LocalTableSeats.current
    val mine = if (players == 4) seats.team else seats.me
    return when {
        team == mine -> stringResource(if (players == 4) R.string.table_us else R.string.table_you)
        players == 4 -> stringResource(R.string.table_them)
        else -> seats.names.getOrNull(team) ?: stringResource(R.string.table_opponent)
    }
}
