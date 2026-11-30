package io.github.lwb89dev.circolo.audio

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import io.github.lwb89dev.circolo.design.Cue
import io.github.lwb89dev.circolo.design.TableFeedback

/**
 * La vibrazione di un segnale, o `null`. Si usa il riscontro tattile della vista:
 * non servono permessi e rispetta le impostazioni di sistema. Le carte degli
 * altri non vibrano.
 */
internal fun hapticFor(cue: Cue, sdk: Int = Build.VERSION.SDK_INT): Int? = when (cue) {
    Cue.SELECT -> HapticFeedbackConstants.CLOCK_TICK
    Cue.OWN_PLACE -> HapticFeedbackConstants.KEYBOARD_TAP
    Cue.CHEER, Cue.WIN ->
        if (sdk >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
    Cue.REJECT ->
        if (sdk >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
    Cue.SLIDE, Cue.PLACE, Cue.GATHER, Cue.SHUFFLE, Cue.TICK, Cue.CHIPS, Cue.POT -> null
}

private fun vibrate(view: View, cue: Cue) {
    hapticFor(cue)?.let(view::performHapticFeedback)
}

/** Suono e vibrazione secondo le impostazioni scelte. */
@Composable
fun rememberTableFeedback(board: SoundBoard, sound: Boolean, haptics: Boolean): TableFeedback {
    val view = LocalView.current
    return remember(board, view, sound, haptics) {
        TableFeedback { cue ->
            if (sound) board.play(cue)
            if (haptics) vibrate(view, cue)
        }
    }
}
