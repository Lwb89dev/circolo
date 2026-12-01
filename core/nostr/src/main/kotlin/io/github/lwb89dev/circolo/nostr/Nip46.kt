// Adapted from Roadstr (MIT, Copyright (c) 2026 Roadstr contributors).
package io.github.lwb89dev.circolo.nostr

import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a `bunker://` link says: who signs, where to reach them, and the one-time secret that proves the link was
 * given to this app.
 */
class BunkerUri(val signer: String, val relays: List<String>, val secret: String?) {

    override fun toString(): String = "BunkerUri(signer=$signer, relays=$relays, secret=<redacted>)"

    companion object {
        const val MAX_RELAYS = 4
        private const val MAX_LENGTH = 2_048
        private val HEX_64 = Regex("[0-9a-f]{64}")

        /** `null` for anything that is not a well-formed link with at least one `wss://` relay. */
        fun parse(text: String): BunkerUri? = runCatching {
            val trimmed = text.trim()
            require(trimmed.length in 1..MAX_LENGTH && trimmed.startsWith("bunker://", ignoreCase = true))
            val uri = URI(trimmed.replaceFirst(Regex("^bunker://", RegexOption.IGNORE_CASE), "bunker://"))
            val signer = (uri.host ?: uri.authority ?: error("no signer")).lowercase(Locale.ROOT)
            require(HEX_64.matches(signer) && Schnorr.isPublicKey(signer))
            val relays = LinkedHashSet<String>()
            var secret: String? = null
            for (pair in (uri.rawQuery ?: "").split('&')) {
                if (pair.isEmpty()) continue
                val name = percentDecode(pair.substringBefore('='))
                val value = percentDecode(pair.substringAfter('=', ""))
                when (name) {
                    "relay" -> if (isSecureRelay(value) && relays.size < MAX_RELAYS) relays += value
                    "secret" -> if (value.isNotEmpty() && value.length <= 256) secret = value
                }
            }
            require(relays.isNotEmpty())
            BunkerUri(signer, relays.toList(), secret)
        }.getOrNull()

        private fun percentDecode(raw: String): String = URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
    }
}

/** A decoded NIP-46 answer. */
class Nip46Response(val id: String, val result: String?, val error: String?) {
    /** Set when the signer wants the person to approve in a browser first. */
    val authUrl: String? get() = error?.takeIf { result == "auth_url" && it.startsWith("https://") }
}

/** The JSON-RPC layer of NIP-46 (Nostr Connect). */
object Nip46 {
    const val KIND = 24_133

    /** The least the app asks permission for when it connects; callers add the kinds they sign. */
    const val PERMISSIONS = "get_public_key"

    /** How the app introduces itself to the signer: a label, nothing about the person. */
    const val METADATA = "{\"name\":\"Circolo 40\"}"

    /** The event to sign, as `sign_event` takes it: the signer knows whose it is. */
    fun unsignedEvent(draft: EventDraft): String = CanonicalJson.encode(
        linkedMapOf("kind" to draft.kind, "content" to draft.content, "tags" to draft.tags, "created_at" to draft.createdAt),
    )

    /** The relays in a `switch_relays` answer, or `null` when there is nothing to change. */
    fun relays(result: String): List<String>? {
        val array = UntrustedJson.parse(result) as? JsonArray ?: return null
        return array.mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }
            .filter(::isSecureRelay)
            .distinct()
            .take(BunkerUri.MAX_RELAYS)
            .ifEmpty { null }
    }

    fun request(id: String, method: String, params: List<String>): String =
        CanonicalJson.encode(linkedMapOf("id" to id, "method" to method, "params" to params))

    fun response(json: String): Nip46Response? {
        val map = UntrustedJson.parse(json) as? JsonObject ?: return null
        val id = map.text("id") ?: return null
        fun optional(name: String): Pair<Boolean, String?> = when (val value = map[name]) {
            null, JsonNull -> true to null
            is JsonPrimitive -> value.isString to value.content
            else -> false to null
        }
        val (resultOk, result) = optional("result")
        val (errorOk, error) = optional("error")
        if (!resultOk || !errorOk) return null
        return Nip46Response(id, result, error?.takeIf { it.isNotEmpty() })
    }
}
