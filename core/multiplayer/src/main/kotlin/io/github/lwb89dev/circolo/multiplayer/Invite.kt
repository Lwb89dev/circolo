package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.nostr.Schnorr
import io.github.lwb89dev.circolo.nostr.isSecureRelay
import java.net.URLDecoder
import java.net.URLEncoder

/** What a guest needs to reach a table. It goes out of band: whoever holds it can ask for a free seat. */
data class TableInvite(
    /** The host's session public key. */
    val host: String,
    val table: String,
    val secret: String,
    val relays: List<String>,
    /** The rule set played, for example `briscola/1`. */
    val rules: String,
) {
    fun toLink(): String = link(PREFIX)

    /** Used only inside the paired Bluetooth connection, after the host admits that device. */
    fun toNearbyLink(): String {
        require(relays.isEmpty())
        return link(NEARBY_PREFIX)
    }

    private fun link(prefix: String): String = buildString {
        append(prefix)
        append("host=").append(host)
        append("&table=").append(table)
        append("&secret=").append(secret)
        append("&rules=").append(encode(rules))
        relays.forEach { append("&relay=").append(encode(it)) }
    }

    override fun toString(): String = "TableInvite(host=$host, table=$table, rules=$rules, secret=<redacted>)"

    companion object {
        const val MAX_RELAYS = 4
        private const val PREFIX = "circolo40://join?"
        private const val NEARBY_PREFIX = "circolo40://nearby?"
        private const val MAX_LENGTH = 2_048
        private val ID = Regex("[0-9a-f]{32}")
        private val KEY = Regex("[0-9a-f]{64}")

        private val IN_TEXT = Regex("""circolo40://join\?\S+""")

        /** The invite inside a pasted message, or [text] itself: chats rarely turn these links into taps. */
        fun find(text: String): String = IN_TEXT.find(text)?.value ?: text.trim()

        /** `null` for anything that is not a complete invite with at least one `wss://` relay. */
        fun parse(link: String): TableInvite? = parse(link, PREFIX, nearby = false)

        fun parseNearby(link: String): TableInvite? = parse(link, NEARBY_PREFIX, nearby = true)

        private fun parse(link: String, prefix: String, nearby: Boolean): TableInvite? {
            val text = link.trim()
            if (text.length > MAX_LENGTH || !text.startsWith(prefix)) return null
            val values = HashMap<String, MutableList<String>>()
            for (pair in text.removePrefix(prefix).split('&')) {
                val value = try {
                    URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8")
                } catch (_: IllegalArgumentException) {
                    return null
                }
                values.getOrPut(pair.substringBefore('=')) { ArrayList() }.add(value)
            }
            fun one(name: String): String? = values[name]?.singleOrNull()
            val host = one("host")?.takeIf { KEY.matches(it) && Schnorr.isPublicKey(it) } ?: return null
            val table = one("table")?.takeIf(ID::matches) ?: return null
            val secret = one("secret")?.takeIf(ID::matches) ?: return null
            val rules = one("rules")?.takeIf { it.isNotBlank() && it.length <= 64 } ?: return null
            val relays = values["relay"].orEmpty().filter(::isSecureRelay).distinct().take(MAX_RELAYS)
            if (nearby && "relay" in values || !nearby && relays.isEmpty()) return null
            return TableInvite(host, table, secret, relays, rules)
        }

        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
