package io.github.lwb89dev.circolo.design

import androidx.compose.runtime.staticCompositionLocalOf

/** Ciò che al tavolo si sente (e a volte si sente sotto le dita). */
enum class Cue {
    /** Una carta scelta dalla mano. */
    SELECT,

    /** Una carta che parte. */
    SLIDE,

    /** Una carta che si posa. */
    PLACE,

    /** La propria carta gettata che arriva sul tavolo. */
    OWN_PLACE,

    /** Le carte raccolte da chi le prende. */
    GATHER,

    /** Il mazzo all'inizio di una distribuzione. */
    SHUFFLE,

    /** Un punto contato a fine mano. */
    TICK,

    /** Fiches puntate. */
    CHIPS,

    /** Il piatto raccolto da chi vince. */
    POT,

    /** Scopa, burraco, sette e mezzo… */
    CHEER,

    /** Partita vinta. */
    WIN,

    /** Mossa non ammessa. */
    REJECT,
}

/** Chi trasforma un [Cue] in suono e vibrazione. Il tavolo non sa come. */
fun interface TableFeedback {
    fun play(cue: Cue)
}

/** Muto finché l'app non ne fornisce uno (anteprime, test). */
val LocalTableFeedback = staticCompositionLocalOf { TableFeedback { } }
