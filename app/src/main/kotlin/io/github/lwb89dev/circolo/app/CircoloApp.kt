package io.github.lwb89dev.circolo.app

import android.app.Application
import android.content.Context
import io.github.lwb89dev.circolo.account.AccountRepository
import io.github.lwb89dev.circolo.account.KeystoreSecretBox
import io.github.lwb89dev.circolo.audio.SoundBoard
import io.github.lwb89dev.circolo.design.DeckLibrary
import io.github.lwb89dev.circolo.nostr.OkHttpRelayConnector
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.persistence.SettingsRepository

/** The app's few dependencies, wired by hand (no DI framework needed). */
class AppContainer(context: Context) {
    val database: CircoloDatabase by lazy { CircoloDatabase.open(context) }
    val store: GameStore by lazy { GameStore(database) }
    val settings: SettingsRepository by lazy { SettingsRepository(context) }
    val decks: DeckLibrary by lazy { DeckLibrary(context) }
    val sounds: SoundBoard by lazy { SoundBoard(context) }
    val amber = ActivityAmberBridge()
    val account: AccountRepository by lazy {
        AccountRepository(
            preferences = AccountRepository.preferences(context),
            secrets = KeystoreSecretBox(),
            // No socket exists until something needs a relay.
            relays = lazy { OkHttpRelayConnector() },
            resolver = { context.contentResolver },
            amber = amber,
        )
    }
}

class CircoloApp : Application() {
    val container: AppContainer by lazy { AppContainer(applicationContext) }
}
