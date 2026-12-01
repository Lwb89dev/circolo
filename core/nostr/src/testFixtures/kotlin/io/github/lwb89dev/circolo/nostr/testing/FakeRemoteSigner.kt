package io.github.lwb89dev.circolo.nostr.testing

import io.github.lwb89dev.circolo.nostr.EventDraft
import io.github.lwb89dev.circolo.nostr.Filter
import io.github.lwb89dev.circolo.nostr.Frames
import io.github.lwb89dev.circolo.nostr.Nip44
import io.github.lwb89dev.circolo.nostr.Nip46
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.RelayConnector
import io.github.lwb89dev.circolo.nostr.RelayListener
import io.github.lwb89dev.circolo.nostr.RelayMessage
import io.github.lwb89dev.circolo.nostr.RelaySocket
import io.github.lwb89dev.circolo.nostr.Schnorr
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/** A NIP-46 bunker good enough for tests: it holds [userKey] and answers on [relay]. */
class FakeRemoteSigner(
    connector: RelayConnector,
    val relay: String,
    private val userKey: String,
    private val signerKey: String,
    private val secret: String = "open-sesame",
) {
    val publicKey: String = Schnorr.publicKey(signerKey)
    val userPublicKey: String = Schnorr.publicKey(userKey)
    val link: String = "bunker://$publicKey?relay=$relay&secret=$secret"

    /** The methods received, in order, with their parameters. */
    val requests = ArrayList<Pair<String, List<String>>>()

    /** Answers every request with an error. */
    var refuse = false

    /** Signs something else than what was asked. */
    var substitute = false

    /** Asks for approval in a browser before answering. */
    var authUrl: String? = null

    private var socket: RelaySocket? = null

    init {
        socket = connector.connect(
            relay,
            object : RelayListener {
                override fun onOpen() = Unit

                override fun onText(text: String) {
                    val message = RelayMessage.parse(text) as? RelayMessage.Event ?: return
                    answer(message.event)
                }

                override fun onEnded() = Unit
            },
        )
        socket!!.send(Frames.subscribe("bunker", Filter(listOf(Nip46.KIND), to = listOf(publicKey))))
    }

    private fun answer(event: NostrEvent) {
        val request = Json.parseToJsonElement(Nip44.decrypt(signerKey, event.pubkey, event.content)).jsonObject
        val id = request.getValue("id").jsonPrimitive.content
        val method = request.getValue("method").jsonPrimitive.content
        val params = request.getValue("params").jsonArray.map { it.jsonPrimitive.content }
        requests += method to params
        authUrl?.let { respond(event.pubkey, id, "auth_url", it) }
        if (refuse) return respond(event.pubkey, id, null, "no")
        val result = when (method) {
            "connect" -> if (params.getOrNull(1) == secret) "ack" else return respond(event.pubkey, id, null, "bad secret")
            "get_public_key" -> userPublicKey
            "sign_event" -> sign(Json.parseToJsonElement(params[0]).jsonObject)
            "nip44_encrypt" -> Nip44.encrypt(userKey, params[0], params[1])
            "nip44_decrypt" -> Nip44.decrypt(userKey, params[0], params[1])
            "switch_relays" -> "null"
            "logout" -> "ack"
            else -> return respond(event.pubkey, id, null, "unsupported")
        }
        respond(event.pubkey, id, result, null)
    }

    private fun sign(draft: JsonObject): String {
        val content = draft.getValue("content").jsonPrimitive.content
        val signed = Schnorr.signEvent(
            EventDraft(
                pubkey = userPublicKey,
                createdAt = draft.getValue("created_at").jsonPrimitive.long,
                kind = draft.getValue("kind").jsonPrimitive.int,
                tags = draft.getValue("tags").jsonArray.map { tag -> tag.jsonArray.map { it.jsonPrimitive.content } },
                content = if (substitute) "$content (changed)" else content,
            ),
            userKey,
        )
        return signed.toJson()
    }

    private fun respond(client: String, id: String, result: String?, error: String?) {
        val body = buildJsonObject {
            put("id", id)
            put("result", result?.let(::JsonPrimitive) ?: JsonPrimitive(""))
            if (error != null) put("error", error)
        }.toString()
        val event = Schnorr.signEvent(
            EventDraft(
                publicKey,
                System.currentTimeMillis() / 1000,
                Nip46.KIND,
                listOf(listOf("p", client)),
                Nip44.encrypt(signerKey, client, body),
            ),
            signerKey,
        )
        socket!!.send(Frames.publish(event))
    }
}
