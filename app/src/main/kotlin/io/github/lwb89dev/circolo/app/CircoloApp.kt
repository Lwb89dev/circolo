package io.github.lwb89dev.circolo.app

import android.app.Application
import android.content.Context
import io.github.lwb89dev.circolo.account.AccountRepository
import io.github.lwb89dev.circolo.account.KeystoreSecretBox
import io.github.lwb89dev.circolo.audio.SoundBoard
import io.github.lwb89dev.circolo.design.DeckLibrary
import io.github.lwb89dev.circolo.feature.online.KeptTables
import io.github.lwb89dev.circolo.feature.online.TableSessions
import io.github.lwb89dev.circolo.multiplayer.TableProtocol
import io.github.lwb89dev.circolo.nostr.Nip46
import io.github.lwb89dev.circolo.nostr.OkHttpRelayConnector
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.persistence.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow

/** The app's few dependencies, wired by hand (no DI framework needed). */
class AppContainer(context: Context) {
    val database: CircoloDatabase by lazy { CircoloDatabase.open(context) }
    val store: GameStore by lazy { GameStore(database) }
    val settings: SettingsRepository by lazy { SettingsRepository(context) }
    val decks: DeckLibrary by lazy { DeckLibrary(context) }
    val sounds: SoundBoard by lazy { SoundBoard(context) }
    val amber = ActivityAmberBridge()

    // No socket exists until something needs a relay.
    private val relays = lazy { OkHttpRelayConnector() }

    val account: AccountRepository by lazy {
        AccountRepository(
            preferences = AccountRepository.preferences(context),
            secrets = KeystoreSecretBox(),
            relays = relays,
            resolver = { context.contentResolver },
            amber = amber,
            // Asked once at sign-in: the only thing this app has an account sign is a seat at a table.
            permissions = Nip46.PERMISSIONS + ",sign_event:" + TableProtocol.SEAT_KIND,
            signedKinds = listOf(TableProtocol.SEAT_KIND),
        )
    }

    private val tablesWhenNeeded = lazy {
        TableSessions(
            specs = ONLINE_GAMES,
            signer = { account.signer { address -> context.openAddress(address) } },
            connector = relays,
            kept = KeptTables(KeptTables.preferences(context), KeystoreVault()),
        )
    }

    /** The table the app is at, shared with other people. */
    val tables: TableSessions by tablesWhenNeeded

    /** An invite opened from outside the app, waiting to be shown. */
    val invite = MutableStateFlow<String?>(null)

    /** The app is back on screen. */
    fun cameBack() {
        if (tablesWhenNeeded.isInitialized()) tables.refresh()
    }
}

class CircoloApp : Application() {
    val container: AppContainer by lazy { AppContainer(applicationContext) }
}
