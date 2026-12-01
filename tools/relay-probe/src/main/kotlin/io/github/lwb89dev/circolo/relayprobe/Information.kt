package io.github.lwb89dev.circolo.relayprobe

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

private val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

/** What a relay declares about itself (NIP-11). */
fun information(url: String): String {
    val name = url.padEnd(36)
    return try {
        val request = Request.Builder().url("https://" + url.removePrefix("wss://")).header("Accept", "application/nostr+json").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return "$name HTTP ${response.code}"
            val root = Json.parseToJsonElement(response.body.string()) as? JsonObject ?: return "$name not a document"
            val limits = root["limitation"] as? JsonObject
            fun text(from: JsonObject?, key: String) = (from?.get(key) as? JsonPrimitive)?.content
            val software = text(root, "software")?.substringAfterLast('/') ?: "?"
            val declared = listOf(
                "max_message_length",
                "max_content_length",
                "auth_required",
                "payment_required",
                "restricted_writes",
                "min_pow_difficulty",
            ).mapNotNull { key -> text(limits, key)?.let { "$key=$it" } }
            "$name $software ${text(root, "version").orEmpty()}  ${declared.joinToString(" ")}"
        }
    } catch (error: IOException) {
        "$name ${error.javaClass.simpleName}"
    } catch (_: SerializationException) {
        "$name not a document"
    } catch (_: IllegalArgumentException) {
        "$name not a document"
    }
}
