package io.github.lwb89dev.circolo.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.Flow

/** What comes from a table that runs elsewhere. */
sealed interface SharedUpdate<out E, out O> {
    /**
     * A state of the game as this seat sees it.
     *
     * @param match which game of the table: a rematch is another one
     * @param by who made the last move; `null` for a deal
     * @param turn the seat that has to move, or `null`
     */
    class Step<E, O>(
        val match: Int,
        val seq: Int,
        val by: Int?,
        val events: List<E>,
        val observation: O,
        val turn: Int?,
        val over: Boolean,
    ) : SharedUpdate<E, O>

    /** A move of this seat was not done. */
    class Rejected(val code: String) : SharedUpdate<Nothing, Nothing>
}

/** A game played with other people: whoever runs it decides what happens; the table shows it and sends moves. */
interface SharedTable<A, E, O> {
    /** This player's seat. */
    val me: Int

    /** What the table was set up with; the deck is this player's own. */
    val setup: TableSetup

    /** The latest state first, then every new one. */
    val updates: Flow<SharedUpdate<E, O>>

    /** Sends a move. The code of why it cannot be made, or `null` when it was sent. */
    suspend fun submit(action: A): String?

    /** Leaves the table for good. */
    suspend fun leave()
}

enum class SharedRole { HOST, GUEST }

/** Who is looking at the table and what the others are called. A game on the device: seat 0 and no names. */
data class TableSeats(
    val me: Int = HUMAN_SEAT,
    /** By seat; `null` where there is no name. */
    val names: List<String?> = emptyList(),
    /** `null` for a game on the device. */
    val role: SharedRole? = null,
) {
    /** The seat [places] further round the table from one's own: 1 is on the right. */
    fun seatAfter(places: Int, players: Int): Int = (me + places) % players

    /** How far round the table [seat] sits from one's own. */
    fun placeOf(seat: Int, players: Int): Int = (seat - me + players) % players

    /** The team of one's own seat, in games where the teams are the odd and even seats. */
    val team: Int get() = me % 2
}

val LocalTableSeats = compositionLocalOf { TableSeats() }

@Composable
fun mySeat(): Int = LocalTableSeats.current.me
