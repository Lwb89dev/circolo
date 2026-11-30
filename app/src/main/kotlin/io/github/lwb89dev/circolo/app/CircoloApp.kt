package io.github.lwb89dev.circolo.app

import android.app.Application
import android.content.Context
import io.github.lwb89dev.circolo.audio.SoundBoard
import io.github.lwb89dev.circolo.design.DeckLibrary
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.persistence.SettingsRepository

/** Le poche dipendenze dell'app, costruite a mano (non serve un framework di DI). */
class AppContainer(context: Context) {
    val database: CircoloDatabase by lazy { CircoloDatabase.open(context) }
    val store: GameStore by lazy { GameStore(database) }
    val settings: SettingsRepository by lazy { SettingsRepository(context) }
    val decks: DeckLibrary by lazy { DeckLibrary(context) }
    val sounds: SoundBoard by lazy { SoundBoard(context) }
}

class CircoloApp : Application() {
    val container: AppContainer by lazy { AppContainer(applicationContext) }
}
