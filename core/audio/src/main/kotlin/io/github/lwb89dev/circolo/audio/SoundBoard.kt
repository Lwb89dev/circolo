package io.github.lwb89dev.circolo.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import io.github.lwb89dev.circolo.design.Cue
import kotlin.random.Random

/**
 * I suoni del tavolo, tutti brevi e precaricati. Seguono il volume dei
 * contenuti multimediali e non interrompono la musica di nessuno.
 */
class SoundBoard(
    context: Context,
    private val clock: () -> Long = SystemClock::uptimeMillis,
) {
    private class Voice(
        val resources: List<Int>,
        val volume: Float,
        /** Quanto deve passare prima di risentirlo: una distribuzione non diventa un frastuono. */
        val gap: Long = 0,
        /** Variazione di velocità, perché due carte non suonino identiche. */
        val vary: Float = 0f,
    )

    private val voices: Map<Cue, Voice> = mapOf(
        Cue.SELECT to Voice(listOf(R.raw.audio_tick), 0.35f, gap = 40),
        Cue.SLIDE to Voice(
            listOf(R.raw.audio_slide_1, R.raw.audio_slide_2, R.raw.audio_slide_3, R.raw.audio_slide_4, R.raw.audio_slide_5),
            0.45f, gap = 45, vary = 0.08f,
        ),
        Cue.PLACE to Voice(
            listOf(R.raw.audio_place_1, R.raw.audio_place_2, R.raw.audio_place_3, R.raw.audio_place_4),
            0.5f, gap = 60, vary = 0.07f,
        ),
        Cue.OWN_PLACE to Voice(listOf(R.raw.audio_place_1, R.raw.audio_place_3), 0.95f, vary = 0.05f),
        Cue.GATHER to Voice(listOf(R.raw.audio_gather_1, R.raw.audio_gather_2, R.raw.audio_gather_3), 0.6f, gap = 200),
        Cue.SHUFFLE to Voice(listOf(R.raw.audio_shuffle), 0.7f, gap = 600),
        Cue.TICK to Voice(listOf(R.raw.audio_tick), 0.7f, gap = 30),
        Cue.CHIPS to Voice(
            listOf(R.raw.audio_chips_1, R.raw.audio_chips_2, R.raw.audio_chips_3), 0.7f, gap = 70, vary = 0.06f,
        ),
        Cue.POT to Voice(listOf(R.raw.audio_pot_1, R.raw.audio_pot_2), 0.8f, gap = 250),
        Cue.CHEER to Voice(listOf(R.raw.audio_cheer), 0.8f, gap = 600),
        Cue.WIN to Voice(listOf(R.raw.audio_win), 0.85f, gap = 1_000),
        Cue.REJECT to Voice(listOf(R.raw.audio_reject), 0.7f, gap = 150),
    )

    private val pool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val samples: Map<Int, Int> = voices.values.flatMap { it.resources }.distinct()
        .associateWith { pool.load(context, it, 1) }

    private val last = HashMap<Cue, Long>()
    private val random = Random.Default

    /** `true` se il suono va fatto sentire ora (non è troppo vicino al precedente). */
    internal fun due(cue: Cue): Boolean {
        val voice = voices.getValue(cue)
        val now = clock()
        val previous = last[cue]
        if (previous != null && now - previous < voice.gap) return false
        last[cue] = now
        return true
    }

    fun play(cue: Cue) {
        if (!due(cue)) return
        val voice = voices.getValue(cue)
        val sample = samples.getValue(voice.resources[random.nextInt(voice.resources.size)])
        val rate = 1f + (random.nextFloat() - 0.5f) * 2f * voice.vary
        pool.play(sample, voice.volume, voice.volume, 1, 0, rate)
    }
}
