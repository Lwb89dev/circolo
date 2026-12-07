package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.nostr.EventDraft
import io.github.lwb89dev.circolo.nostr.Nip44
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.Schnorr
import io.github.lwb89dev.circolo.nostr.newSecretKey
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.abs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Constants of `docs/protocol/card-game-protocol.md`, draft 2. The kind numbers are provisional. */
object TableProtocol {
    const val VERSION = 1

    /** Signed by an account, says which session key is its own at one table. Never published. */
    const val SEAT_KIND = 24_040

    /** Everything said at a table; ephemeral. */
    const val MESSAGE_KIND = 24_041

    const val CLAIM_MAX_AGE_SECONDS = 15 * 60L

    const val MAX_NAME = 24
}

/** Why a host gives no seat. */
object Refusal {
    const val SECRET = "secret"
    const val CLAIM = "claim"
    const val FULL = "full"
    const val STARTED = "started"

    /** The host took this player's seat away before the start. */
    const val REMOVED = "removed"
}

/** Why a host does not do an action, besides the codes of the rules. */
object ActionRejection {
    const val STALE = "stale"
    const val MALFORMED = "malformed"
    const val NOT_YOUR_TURN = "not-your-turn"
}

/** What participants tell each other. `action`, `observation` and `events` are the game's own serialisation. */
@Serializable
sealed interface TableMessage {
    /** @param name how the sender wants to be called at the table */
    @Serializable
    @SerialName("join")
    data class Join(val claim: String, val secret: String, val name: String? = null) : TableMessage {
        override fun toString(): String = "Join(<redacted>)"
    }

    /** @param match which game of the table, counted from zero: a rematch starts the count of actions again */
    @Serializable
    @SerialName("action")
    data class Action(val id: String, val seq: Int, val action: JsonElement, val match: Int = 0) : TableMessage

    @Serializable
    @SerialName("sync")
    data object Sync : TableMessage

    @Serializable
    @SerialName("leave")
    data object Leave : TableMessage

    @Serializable
    @SerialName("lobby")
    data class Lobby(
        val seat: Int,
        val rules: String,
        val seats: Int,
        val host: String,
        val players: List<String?>,
        val names: List<String?> = emptyList(),
        val bots: List<Boolean> = emptyList(),
    ) : TableMessage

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
        val match: Int = 0,
        /** The seat that has to move, or `null`. */
        val turn: Int? = null,
        val over: Boolean = false,
        /** Who made the last action; `null` for a deal. */
        val by: Int? = null,
        /** What the last action did, as everybody at the table may know it. */
        val events: JsonElement? = null,
        val names: List<String?> = emptyList(),
        val bots: List<Boolean> = emptyList(),
        /** Seats whose player has not been heard from for a while. */
        val away: List<Boolean> = emptyList(),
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

    /** Only for [HostMemory], so that a host can carry its table on after a restart. */
    internal val secretForMemory: String get() = secret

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

    /** Binds a Bluetooth socket to the session key using a fresh challenge on each connection. */
    fun proveNearby(challenge: String): String = Schnorr.signHash(secret, nearbyChallengeHash(challenge))

    override fun toString(): String = "SessionKey($publicKey)"

    companion object {
        private val json = Json {
            classDiscriminator = "type"
            ignoreUnknownKeys = true
        }

        fun verifyNearby(publicKey: String, challenge: String, proof: String): Boolean =
            Schnorr.verifyHash(publicKey, nearbyChallengeHash(challenge), proof)

        private fun nearbyChallengeHash(challenge: String): String =
            MessageDigest.getInstance("SHA-256").digest("Circolo40 nearby v1:$challenge".toByteArray())
                .joinToString("") { "%02x".format(it) }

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

/** A name as it may be shown: no control or direction-changing characters, not too long. */
fun cleanName(raw: String?): String? = raw
    ?.filter { !it.isISOControl() && it.category != CharCategory.FORMAT }
    ?.trim()
    ?.take(TableProtocol.MAX_NAME)
    ?.ifBlank { null }

/** Whether a relay refused because the time on the message is wrong. */
internal fun refusedForItsTime(reason: String): Boolean =
    listOf("expired", "too early", "too old", "too late", "in the future", "too far").any { it in reason.lowercase() }
