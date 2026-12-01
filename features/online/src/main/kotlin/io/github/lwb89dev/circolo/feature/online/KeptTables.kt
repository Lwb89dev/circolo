package io.github.lwb89dev.circolo.feature.online

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import io.github.lwb89dev.circolo.multiplayer.HostMemory
import io.github.lwb89dev.circolo.table.TableSetup
import java.security.GeneralSecurityException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** The one table that can be taken up again after the app was closed. */
@Serializable
sealed interface KeptTable {
    val gameId: String

    /**
     * @param initialConfig the configuration the current game started from
     * @param memory what the host knows, the deck included
     */
    @Serializable
    data class Hosting(
        override val gameId: String,
        val setup: TableSetup,
        val initialConfig: JsonElement,
        val relays: List<String>,
        val memory: HostMemory,
    ) : KeptTable

    @Serializable
    data class Joined(override val gameId: String, val link: String) : KeptTable
}

/** Encrypts what is kept, or says it cannot. */
interface TableVault {
    /** @throws GeneralSecurityException when it cannot be protected */
    fun seal(plain: String): String

    fun open(sealed: String): String?
}

/** Keeps [KeptTable], only ever encrypted: a host's memory holds every card. */
class KeptTables(private val preferences: SharedPreferences, private val vault: TableVault) {

    fun read(): KeptTable? {
        val sealed = preferences.getString(TABLE, null) ?: return null
        val plain = vault.open(sealed) ?: return null
        return try {
            json.decodeFromString(KeptTable.serializer(), plain)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    // Written at once: after a crash the table must be where it was left.
    @SuppressLint("ApplySharedPref")
    fun write(table: KeptTable?) {
        val editor = preferences.edit()
        val sealed = table?.let {
            try {
                vault.seal(json.encodeToString(KeptTable.serializer(), it))
            } catch (_: GeneralSecurityException) {
                // Better not to keep the table than to keep it in the clear.
                null
            }
        }
        if (sealed == null) editor.remove(TABLE) else editor.putString(TABLE, sealed)
        editor.commit()
    }

    /** What the player likes to be called. */
    var name: String
        get() = preferences.getString(NAME, null).orEmpty()
        set(value) {
            preferences.edit().putString(NAME, value).apply()
        }

    companion object {
        /** The preference file; the backup rules of the app exclude it by this name. */
        const val PREFERENCES = "online_table"

        private const val TABLE = "table_sealed"
        private const val NAME = "name"
        private val json = Json { ignoreUnknownKeys = true }

        fun preferences(context: Context): SharedPreferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    }
}
