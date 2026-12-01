package io.github.lwb89dev.circolo.nostr

import java.security.SecureRandom

/**
 * Signing and NIP-44 encryption for one account: a key held by the app, the Amber signer app, or a remote
 * signer. Callers never see key material. Every method returns `null` when it is declined or fails.
 */
interface NostrSigner {
    val publicKey: String

    suspend fun sign(draft: EventDraft): NostrEvent?

    suspend fun encrypt(peer: String, plaintext: String): String?

    suspend fun decrypt(peer: String, payload: String): String?
}

/** The account's private key is on this device: the least safe way, offered because some people have nothing else. */
class LocalKeySigner(private val secretKey: String) : NostrSigner {
    override val publicKey: String = Schnorr.publicKey(secretKey)

    override suspend fun sign(draft: EventDraft): NostrEvent? =
        if (draft.pubkey != publicKey) null else Schnorr.signEvent(draft, secretKey)

    override suspend fun encrypt(peer: String, plaintext: String): String? =
        runCatching { Nip44.encrypt(secretKey, peer, plaintext) }.getOrNull()

    override suspend fun decrypt(peer: String, payload: String): String? =
        runCatching { Nip44.decrypt(secretKey, peer, payload) }.getOrNull()

    override fun toString(): String = "LocalKeySigner($publicKey)"
}

/** A fresh private key, for this app's own identity towards a remote signer and for game sessions. */
fun newSecretKey(random: SecureRandom = SecureRandom()): String {
    while (true) {
        val candidate = ByteArray(32).also(random::nextBytes).toHex()
        if (runCatching { Schnorr.publicKey(candidate) }.isSuccess) return candidate
    }
}
