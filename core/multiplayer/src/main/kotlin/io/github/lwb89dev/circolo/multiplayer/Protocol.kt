package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.nostr.EventDraft
import io.github.lwb89dev.circolo.nostr.Nip44
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.Schnorr
import io.github.lwb89dev.circolo.nostr.newSecretKey
import java.security.SecureRandom
import kotlin.math.abs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Constants of `docs/protocol/card-game-protocol.md`, draft 1. The kind numbers are provisional. */
object TableProtocol {
    const val VERSION = 1

    /** Signed by an account, says which session key is its own at one table. Never published. */
    const val SEAT_KIND = 24_040

    /** Everything said at a table; ephemeral. */
    const val MESSAGE_KIND = 24_041

    const val CLAIM_MAX_AGE_SECONDS = 15 * 60L
}

/** Why a host gives no seat. */
object Refusal {
    const val SECRET = "secret"
    const val CLAIM = "claim"
    const val FULL = "full"
    const val STARTED = "started"
}

/** Why a host does not do an action, besides the codes of the rules. */
object ActionRejection {
    const val STALE = "stale"
    const val MALFORMED = "malformed"
    const val NOT_YOUR_TURN = "not-your-turn"
}

/** What participants tell each other. `action` and `observation` are the game's own serialisation. */
@Serializable
sealed interface TableMessage {
    @Serializable
    @SerialName("join")
    data class Join(val claim: String, val secret: String) : TableMessage {
        override fun toString(): String = "Join(<redacted>)"
    }

    @Serializable
    @SerialName("action")
    data class Action(val id: String, val seq: Int, val action: JsonElement) : TableMessage

    @Serializable
    @SerialName("sync")
    data object Sync : TableMessage

    @Serializable
    @SerialName("leave")
    data object Leave : TableMessage

    @Serializable
    @SerialName("lobby")
    data class Lobby(val seat: Int, val rules: String, val seats: Int, val host: String, val players: List<String?>) : TableMessage

    @Serializable
    @SerialName("state")
    data class State(
        val seat: Int,
        val seq: Int,
        val observation: JsonElement,
        val host: String,
        val players: List<String?>,
        /** The id of the recipient's action this state answers. */
        val answers: String? = null,
    ) : TableMessage

    @Serializable
    @SerialName("rejected")
    data class Rejected(val id: String, val code: String) : TableMessage

    @Serializable
    @SerialName("refused")
    data class Refused(val reason: String) : TableMessage

    @Serializable
    @SerialName("closed")
    data object Closed : TableMessage
}

@Serializable
private data class Envelope(val v: Int, val table: String, val body: TableMessage)

/** A key made for one table: it signs the messages and encrypts them. */
class SessionKey(private val secret: String = newSecretKey()) {
    val publicKey: String = Schnorr.publicKey(secret)

    fun seal(table: String, message: TableMessage, to: String, now: Long): NostrEvent {
        val content = Nip44.encrypt(secret, to, envelope(table, message))
        return Schnorr.signEvent(EventDraft(publicKey, now, TableProtocol.MESSAGE_KIND, listOf(listOf("p", to)), content), secret)
    }

    /** The message in [event], or `null` unless it is a valid one, for this key, about this [table]. */
    fun open(table: String, event: NostrEvent): TableMessage? {
        if (event.kind != TableProtocol.MESSAGE_KIND || event.tag("p") != publicKey || !event.verify()) return null
        val plain = runCatching { Nip44.decrypt(secret, event.pubkey, event.content) }.getOrNull() ?: return null
        val envelope = try {
            json.decodeFromString(Envelope.serializer(), plain)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        return envelope.body.takeIf { envelope.v == TableProtocol.VERSION && envelope.table == table }
    }

    override fun toString(): String = "SessionKey($publicKey)"

    companion object {
        private val json = Json {
            classDiscriminator = "type"
            ignoreUnknownKeys = true
        }

        /** The clear text a message is encrypted from. */
        fun envelope(table: String, message: TableMessage): String =
            json.encodeToString(Envelope.serializer(), Envelope(TableProtocol.VERSION, table, message))
    }
}

/** The link between an account and a session key, at one table of one host. */
object SeatClaim {
    fun draft(account: String, table: String, host: String, session: String, now: Long): EventDraft = EventDraft(
        account,
        now,
        TableProtocol.SEAT_KIND,
        listOf(listOf("table", table), listOf("host", host), listOf("session", session)),
        "",
    )

    /**
     * The public key of the account that made [claim], or `null` if it does not prove what it should.
     *
     * @param now the receiver's clock, to refuse an old claim; `null` for the host's own claim, which is made when
     *   the table opens and stays good as long as the table does
     */
    fun verify(claim: String, table: String, host: String, session: String, now: Long?): String? {
        val event = NostrEvent.parse(claim) ?: return null
        val fits = event.kind == TableProtocol.SEAT_KIND &&
            event.tag("table") == table &&
            event.tag("host") == host &&
            event.tag("session") == session &&
            (now == null || abs(now - event.createdAt) <= TableProtocol.CLAIM_MAX_AGE_SECONDS)
        return event.pubkey.takeIf { fits && event.verify() }
    }
}

internal fun randomHex(bytes: Int): String =
    ByteArray(bytes).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }

internal fun unixNow(): Long = System.currentTimeMillis() / 1000
