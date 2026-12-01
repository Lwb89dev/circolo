package io.github.lwb89dev.circolo.nostr

import java.security.MessageDigest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A NIP-01 event before it is signed. */
data class EventDraft(
    val pubkey: String,
    val createdAt: Long,
    val kind: Int,
    val tags: List<List<String>>,
    val content: String,
) {
    fun id(): String = MessageDigest.getInstance("SHA-256")
        .digest(CanonicalJson.encode(listOf(0, pubkey, createdAt, kind, tags, content)).toByteArray(Charsets.UTF_8))
        .toHex()

    fun signed(signature: String): NostrEvent = NostrEvent(id(), pubkey, createdAt, kind, tags, content, signature)

    /** What a remote signer takes to sign: everything but the id and the signature. */
    fun unsignedJson(): String = CanonicalJson.encode(
        linkedMapOf("pubkey" to pubkey, "created_at" to createdAt, "kind" to kind, "tags" to tags, "content" to content),
    )
}

data class NostrEvent(
    val id: String,
    val pubkey: String,
    val createdAt: Long,
    val kind: Int,
    val tags: List<List<String>>,
    val content: String,
    val sig: String,
) {
    fun draft() = EventDraft(pubkey, createdAt, kind, tags, content)

    /** The id and the signature both match. Never throws. */
    fun verify(): Boolean = Schnorr.verifyEvent(this)

    /** First value of the tag [name], or `null`. */
    fun tag(name: String): String? = tags.firstOrNull { it.size >= 2 && it[0] == name }?.get(1)

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "pubkey" to pubkey,
        "created_at" to createdAt,
        "kind" to kind,
        "tags" to tags,
        "content" to content,
        "sig" to sig,
    )

    fun toJson(): String = CanonicalJson.encode(toMap())

    companion object {
        private val HEX_64 = Regex("[0-9a-f]{64}")
        private val HEX_128 = Regex("[0-9a-f]{128}")

        /** `null` for anything that is not a well-formed event. The signature is not checked here. */
        fun fromJson(element: JsonElement?): NostrEvent? {
            val map = element as? JsonObject ?: return null
            val id = map.text("id")?.takeIf(HEX_64::matches) ?: return null
            val pubkey = map.text("pubkey")?.takeIf(HEX_64::matches) ?: return null
            val sig = map.text("sig")?.takeIf(HEX_128::matches) ?: return null
            val createdAt = map.number("created_at") ?: return null
            val kind = map.number("kind")?.takeIf { it in 0..65_535 } ?: return null
            val content = map.text("content") ?: return null
            val tags = (map["tags"] as? JsonArray)?.map { tag ->
                (tag as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content ?: return null }
                    ?: return null
            } ?: return null
            return NostrEvent(id, pubkey, createdAt, kind.toInt(), tags, content, sig)
        }

        fun parse(text: String): NostrEvent? = fromJson(UntrustedJson.parse(text))
    }
}

internal fun JsonObject.text(name: String): String? =
    (this[name] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content

internal fun JsonObject.number(name: String): Long? =
    (this[name] as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.longOrNull

internal fun ByteArray.toHex(): String = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
