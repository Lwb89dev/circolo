package io.github.lwb89dev.circolo.nostr

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** The JSON NIP-01 hashes: no spaces, and only the escapes it names (as `JSON.stringify` writes them). */
internal object CanonicalJson {
    fun encode(value: Any?): String = buildString { value(value) }

    private fun StringBuilder.value(value: Any?) {
        when (value) {
            null -> append("null")
            is String -> string(value)
            is Boolean -> append(if (value) "true" else "false")
            is Int, is Long -> append(value.toString())
            is List<*> -> {
                append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) append(',')
                    value(item)
                }
                append(']')
            }
            is Map<*, *> -> {
                append('{')
                value.entries.forEachIndexed { index, entry ->
                    if (index > 0) append(',')
                    string(entry.key as String)
                    append(':')
                    value(entry.value)
                }
                append('}')
            }
            else -> throw IllegalArgumentException("Unsupported JSON value")
        }
    }

    private fun StringBuilder.string(value: String) {
        append('"')
        for (character in value) {
            when (character) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\u000c' -> append("\\f")
                '\r' -> append("\\r")
                else -> if (character.code < 0x20) {
                    append("\\u").append(character.code.toString(16).padStart(4, '0'))
                } else {
                    append(character)
                }
            }
        }
        append('"')
    }
}

/** Parses JSON that comes from outside: size and nesting are bounded, and nothing throws. */
internal object UntrustedJson {
    const val MAX_LENGTH = 256 * 1024
    private const val MAX_DEPTH = 32

    fun parse(text: String): JsonElement? {
        if (text.length > MAX_LENGTH || tooDeep(text)) return null
        return try {
            Json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun tooDeep(text: String): Boolean {
        var depth = 0
        var inString = false
        var escaped = false
        for (character in text) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    character == '\\' -> escaped = true
                    character == '"' -> inString = false
                }
                continue
            }
            when (character) {
                '"' -> inString = true
                '[', '{' -> if (++depth > MAX_DEPTH) return true
                ']', '}' -> if (depth > 0) depth--
            }
        }
        return false
    }
}
