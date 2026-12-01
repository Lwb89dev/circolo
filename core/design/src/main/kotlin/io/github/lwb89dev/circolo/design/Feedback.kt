package io.github.lwb89dev.circolo.design

import androidx.compose.runtime.staticCompositionLocalOf

/** What is heard at the table (and sometimes felt under the fingers). */
enum class Cue {
    /** A card chosen from the hand. */
    SELECT,

    /** A card leaving. */
    SLIDE,

    /** A card landing. */
    PLACE,

    /** Your own thrown card reaching the table. */
    OWN_PLACE,

    /** Cards collected by whoever takes them. */
    GATHER,

    /** The deck at the start of a deal. */
    SHUFFLE,

    /** A point counted at the end of a hand. */
    TICK,

    /** Chips bet. */
    CHIPS,

    /** The pot collected by the winner. */
    POT,

    /** Scopa, burraco, sette e mezzo… */
    CHEER,

    /** Game won. */
    WIN,

    /** Move not allowed. */
    REJECT,
}

/** Whatever turns a [Cue] into sound and vibration. The table does not know how. */
fun interface TableFeedback {
    fun play(cue: Cue)
}

/** Silent until the app provides one (previews, tests). */
val LocalTableFeedback = staticCompositionLocalOf { TableFeedback { } }
