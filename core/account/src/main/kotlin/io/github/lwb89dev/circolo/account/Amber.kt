package io.github.lwb89dev.circolo.account

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import io.github.lwb89dev.circolo.nostr.EventDraft
import io.github.lwb89dev.circolo.nostr.Nip19
import io.github.lwb89dev.circolo.nostr.NostrEvent
import io.github.lwb89dev.circolo.nostr.NostrSigner
import io.github.lwb89dev.circolo.nostr.Schnorr
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Opens the signer app for one request and returns the extras it answered with, or `null` when it could not be
 * opened or was closed without an answer. The activity implements it.
 */
fun interface AmberBridge {
    suspend fun request(intent: Intent): Intent?
}

/** The account a signer app handed over, and the app to address from now on. */
data class AmberAccount(val publicKey: String, val signerPackage: String)

/**
 * NIP-55, the protocol of Android signer apps such as Amber: the account's key stays inside the signer and the
 * app only sends it requests.
 */
object Amber {
    private const val SCHEME = "nostrsigner:"
    private val HEX_KEY = Regex("[0-9a-f]{64}")

    fun isInstalled(context: Context): Boolean =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(SCHEME)), 0).isNotEmpty()

    /** Asks whose account it is, pre-authorising the signature of the given event [kinds]. */
    fun loginRequest(kinds: List<Int> = emptyList()): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(SCHEME)).apply {
            putExtra("type", "get_public_key")
            if (kinds.isNotEmpty()) {
                putExtra("permissions", kinds.joinToString(",", "[", "]") { """{"type":"sign_event","kind":$it}""" })
            }
        }

    /** `null` when the person refused or the answer makes no sense. */
    fun readLogin(answer: Intent?): AmberAccount? {
        if (answer == null || answer.getBooleanExtra("rejected", false)) return null
        // Older versions answered in "signature" and with an npub.
        val raw = (answer.getStringExtra("result") ?: answer.getStringExtra("signature"))?.trim() ?: return null
        val publicKey = if (raw.startsWith("npub1")) {
            runCatching { Nip19.decodePublicKey(raw) }.getOrNull() ?: return null
        } else {
            raw.lowercase()
        }
        val signerPackage = answer.getStringExtra("package")?.takeIf { it.isNotBlank() } ?: return null
        if (!HEX_KEY.matches(publicKey) || !Schnorr.isPublicKey(publicKey)) return null
        return AmberAccount(publicKey, signerPackage)
    }
}

/**
 * Signs and encrypts through the signer app. It is first asked quietly, through its content provider, which only
 * answers what the person chose to always allow; otherwise its screen is opened.
 */
class AmberSigner(
    private val resolver: ContentResolver,
    private val bridge: AmberBridge,
    private val signerPackage: String,
    override val publicKey: String,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : NostrSigner {
    private class Answer(val result: String?, val event: String?)

    override suspend fun sign(draft: EventDraft): NostrEvent? {
        if (draft.pubkey != publicKey) return null
        val answer = ask("sign_event", draft.unsignedJson(), peer = null) ?: return null
        val signature = answer.result?.takeIf { it.length == SIGNATURE_LENGTH }
            ?: answer.event?.let(NostrEvent::parse)?.sig
            ?: return null
        // Rebuilt from our own draft: the signer can never change what gets published.
        return draft.signed(signature).takeIf(NostrEvent::verify)
    }

    override suspend fun encrypt(peer: String, plaintext: String): String? =
        ask("nip44_encrypt", plaintext, peer)?.result?.takeIf { it.isNotEmpty() }

    override suspend fun decrypt(peer: String, payload: String): String? = ask("nip44_decrypt", payload, peer)?.result

    private suspend fun ask(type: String, payload: String, peer: String?): Answer? {
        when (val quiet = withContext(io) { askQuietly(type, payload, peer) }) {
            is Quiet.Answered -> return quiet.answer
            // Refused for good: the person must not be asked again.
            Quiet.Rejected -> return null
            Quiet.Unavailable -> Unit
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SCHEME + payload)).apply {
            setPackage(signerPackage)
            putExtra("type", type)
            putExtra("id", ByteArray(8).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) })
            putExtra("current_user", publicKey)
            if (peer != null) {
                // The specification says "pubkey"; some versions of Amber read "pubKey".
                putExtra("pubkey", peer)
                putExtra("pubKey", peer)
            }
        }
        val extras = bridge.request(intent) ?: return null
        if (extras.getBooleanExtra("rejected", false)) return null
        return Answer(extras.getStringExtra("result") ?: extras.getStringExtra("signature"), extras.getStringExtra("event"))
    }

    private sealed interface Quiet {
        class Answered(val answer: Answer) : Quiet

        data object Rejected : Quiet

        data object Unavailable : Quiet
    }

    private fun askQuietly(type: String, payload: String, peer: String?): Quiet {
        val uri = Uri.parse("content://$signerPackage.${type.uppercase()}")
        val cursor: Cursor = try {
            resolver.query(uri, arrayOf(payload, peer.orEmpty(), publicKey), null, null, null)
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return Quiet.Unavailable
        return cursor.use {
            fun column(name: String): String? = it.getColumnIndex(name).takeIf { index -> index >= 0 }?.let(it::getString)
            when {
                it.getColumnIndex("rejected") >= 0 -> Quiet.Rejected
                !it.moveToFirst() -> Quiet.Unavailable
                else -> {
                    val result = column("result") ?: column("signature")
                    if (result == null) Quiet.Unavailable else Quiet.Answered(Answer(result, column("event")))
                }
            }
        }
    }

    private companion object {
        const val SCHEME = "nostrsigner:"
        const val SIGNATURE_LENGTH = 128
    }
}
