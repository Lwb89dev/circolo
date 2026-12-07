package io.github.lwb89dev.circolo.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

enum class AnimationSpeed(val scale: Float) {
    FAST(0.6f),
    NORMAL(1f),
    RELAXED(1.7f),
}

data class UserSettings(
    val onboardingDone: Boolean = false,
    val favoriteDeck: String = "napoletane",
    val tableTheme: String = "circolo",
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    val doubleSpeed: Boolean = false,
    val reducedMotion: Boolean = false,
    val highContrast: Boolean = false,
    val cardLabels: Boolean = false,
    /** Highlights the possible captures of the chosen card (it suggests no strategy). */
    val showLegalCaptures: Boolean = true,
    /** Shows the "Advice" button in games against the computer. */
    val assistant: Boolean = true,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val completedTutorials: Set<String> = emptySet(),
    val scopaPlayers: Int = 2,
    val scopaDifficulty: Int = 1,
    val scopaTarget: Int = 11,
    /** Hand ordering chosen by the player in Briscola chiamata (BY_SUIT, BY_POINTS, AS_DEALT). */
    val chiamataHandSort: String = "BY_SUIT",
    /** Last settings chosen for each shared-table game, in JSON. */
    val lastSetups: Map<String, String> = emptyMap(),
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(private val store: DataStore<Preferences>) {

    constructor(context: Context) : this(context.settingsStore)

    val settings: Flow<UserSettings> = store.data
        // An unreadable preferences file must not prevent playing.
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::read)

    suspend fun update(change: (UserSettings) -> UserSettings) {
        store.edit { preferences -> write(preferences, change(read(preferences))) }
    }

    private fun read(p: Preferences): UserSettings {
        val d = UserSettings()
        return UserSettings(
            onboardingDone = p[ONBOARDING] ?: d.onboardingDone,
            favoriteDeck = p[DECK] ?: d.favoriteDeck,
            tableTheme = p[THEME] ?: d.tableTheme,
            animationSpeed = AnimationSpeed.entries.firstOrNull { it.name == p[SPEED] } ?: d.animationSpeed,
            doubleSpeed = p[DOUBLE_SPEED] ?: d.doubleSpeed,
            reducedMotion = p[REDUCED] ?: d.reducedMotion,
            highContrast = p[CONTRAST] ?: d.highContrast,
            cardLabels = p[LABELS] ?: d.cardLabels,
            showLegalCaptures = p[CAPTURES] ?: d.showLegalCaptures,
            assistant = p[ASSISTANT] ?: d.assistant,
            sound = p[SOUND] ?: d.sound,
            haptics = p[HAPTICS] ?: d.haptics,
            completedTutorials = p[TUTORIALS] ?: d.completedTutorials,
            scopaPlayers = p[SCOPA_PLAYERS] ?: d.scopaPlayers,
            scopaDifficulty = p[SCOPA_DIFFICULTY] ?: d.scopaDifficulty,
            scopaTarget = p[SCOPA_TARGET] ?: d.scopaTarget,
            chiamataHandSort = p[CHIAMATA_HAND_SORT] ?: d.chiamataHandSort,
            lastSetups = p.asMap().entries
                .filter { it.key.name.startsWith(SETUP_PREFIX) }
                .associate { it.key.name.removePrefix(SETUP_PREFIX) to it.value.toString() },
        )
    }

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, s: UserSettings) {
        p[ONBOARDING] = s.onboardingDone
        p[DECK] = s.favoriteDeck
        p[THEME] = s.tableTheme
        p[SPEED] = s.animationSpeed.name
        p[DOUBLE_SPEED] = s.doubleSpeed
        p[REDUCED] = s.reducedMotion
        p[CONTRAST] = s.highContrast
        p[LABELS] = s.cardLabels
        p[CAPTURES] = s.showLegalCaptures
        p[ASSISTANT] = s.assistant
        p[SOUND] = s.sound
        p[HAPTICS] = s.haptics
        p[TUTORIALS] = s.completedTutorials
        p[SCOPA_PLAYERS] = s.scopaPlayers
        p[SCOPA_DIFFICULTY] = s.scopaDifficulty
        p[SCOPA_TARGET] = s.scopaTarget
        p[CHIAMATA_HAND_SORT] = s.chiamataHandSort
        s.lastSetups.forEach { (game, setup) -> p[stringPreferencesKey(SETUP_PREFIX + game)] = setup }
    }

    private companion object {
        const val SETUP_PREFIX = "setup."
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val DECK = stringPreferencesKey("favorite_deck")
        val THEME = stringPreferencesKey("table_theme")
        val SPEED = stringPreferencesKey("animation_speed")
        val DOUBLE_SPEED = booleanPreferencesKey("double_speed")
        val REDUCED = booleanPreferencesKey("reduced_motion")
        val CONTRAST = booleanPreferencesKey("high_contrast")
        val LABELS = booleanPreferencesKey("card_labels")
        val CAPTURES = booleanPreferencesKey("show_legal_captures")
        val ASSISTANT = booleanPreferencesKey("assistant")
        val SOUND = booleanPreferencesKey("sound")
        val HAPTICS = booleanPreferencesKey("haptics")
        val TUTORIALS = stringSetPreferencesKey("completed_tutorials")
        val SCOPA_PLAYERS = intPreferencesKey("scopa_players")
        val SCOPA_DIFFICULTY = intPreferencesKey("scopa_difficulty")
        val SCOPA_TARGET = intPreferencesKey("scopa_target")
        val CHIAMATA_HAND_SORT = stringPreferencesKey("chiamata_hand_sort")
    }
}
