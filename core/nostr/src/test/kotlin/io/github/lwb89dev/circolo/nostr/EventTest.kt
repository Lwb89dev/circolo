package io.github.lwb89dev.circolo.nostr

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventTest {

    /** Rows of independently produced events: canonical JSON, id and signature. */
    private val vectors: List<List<String>> = requireNotNull(javaClass.getResourceAsStream("/vectors/schnorr_v1.tsv"))
        .bufferedReader().readLines()
        .filter { it.startsWith("nostr\t") }
        .map { it.split('\t') }

    @Test
    fun `the canonical serialisation reproduces independent ids`() {
        assertEquals(6, vectors.size)
        for (fields in vectors) {
            val canonical = String(Base64.getUrlDecoder().decode(fields[7]), Charsets.UTF_8)
            val array = Json.parseToJsonElement(canonical).jsonArray
            val draft = EventDraft(
                pubkey = array[1].jsonPrimitive.content,
                createdAt = array[2].jsonPrimitive.long,
                kind = array[3].jsonPrimitive.int,
                tags = array[4].jsonArray.map { tag -> tag.jsonArray.map { it.jsonPrimitive.content } },
                content = array[5].jsonPrimitive.content,
            )
            assertEquals(fields[1], fields[5], draft.id())
            assertTrue(fields[1], draft.signed(fields[6]).verify())
        }
    }

    @Test
    fun `an event survives the trip through JSON`() {
        val key = newSecretKey()
        val content = "quote \" backslash \\ newline \n tab \t control \u0001 emoji 🃏"
        val signed = Schnorr.signEvent(EventDraft(Schnorr.publicKey(key), 1_700_000_000, 1, listOf(listOf("t", "a b")), content), key)

        val parsed = NostrEvent.parse(signed.toJson())

        assertEquals(signed, parsed)
        assertTrue(parsed!!.verify())
        assertEquals("a b", parsed.tag("t"))
        assertFalse(parsed.copy(content = "other").verify())
        assertFalse(parsed.copy(kind = 2).verify())
    }

    @Test
    fun `malformed input from a relay is dropped, never thrown`() {
        val key = newSecretKey()
        val good = Schnorr.signEvent(EventDraft(Schnorr.publicKey(key), 1, 1, emptyList(), "x"), key).toJson()
        val broken = listOf(
            "", "null", "[]", "{", good.replace("\"kind\":1", "\"kind\":\"1\""), good.replace("\"tags\":[]", "\"tags\":[[1]]"),
            good.replace("\"created_at\":1", "\"created_at\":1.5"), "[".repeat(1_000), "x".repeat(300_000),
        )
        for (input in broken) assertNull(input.take(60), NostrEvent.parse(input))

        val frames = listOf("", "{}", "[]", "[1]", "[\"EVENT\",\"a\"]", "[\"OK\",\"a\",\"yes\"]", "[\"EVENT\",1,$good]", "[\"SURPRISE\"]")
        for (frame in frames) assertNull(frame.take(60), RelayMessage.parse(frame))
        assertTrue(RelayMessage.parse("[\"EVENT\",\"a\",$good]") is RelayMessage.Event)
    }
}
