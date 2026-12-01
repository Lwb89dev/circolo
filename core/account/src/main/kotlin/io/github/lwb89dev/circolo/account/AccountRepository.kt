package io.github.lwb89dev.circolo.account

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import io.github.lwb89dev.circolo.nostr.BunkerClient
import io.github.lwb89dev.circolo.nostr.BunkerLogin
import io.github.lwb89dev.circolo.nostr.BunkerSigner
import io.github.lwb89dev.circolo.nostr.LocalKeySigner
import io.github.lwb89dev.circolo.nostr.Nip19
import io.github.lwb89dev.circolo.nostr.Nip46
import io.github.lwb89dev.circolo.nostr.NostrSigner
import io.github.lwb89dev.circolo.nostr.RelayConnector
import io.github.lwb89dev.circolo.nostr.Schnorr
import io.github.lwb89dev.circolo.nostr.isSecureRelay
import io.github.lwb89dev.circolo.nostr.loginWithBunker
import java.security.GeneralSecurityException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How the person signed in, from the safest to the least safe. */
enum class LoginMethod(val stored: String) {
    /** The key is in a signer app on this phone. */
    AMBER("amber"),

    /** The key is in a remote signer, reached through relays. */
    BUNKER("bunker"),

    /** The key itself is on this phone, encrypted. */
    SECRET_KEY("key"),
}

data class Account(val publicKey: String, val method: LoginMethod) {
    val npub: String get() = Nip19.encodePublicKey(publicKey)
}

sealed interface LoginResult {
    data object Connected : LoginResult

    /** Not an nsec, or not a bunker link. */
    data object InvalidInput : LoginResult

    data object Refused : LoginResult

    data object NoAnswer : LoginResult

    /** The device could not protect the secret, so nothing was stored. */
    data object NotSaved : LoginResult
}

/**
 * Who is signed in with Nostr, and how to sign for them. Signing in publishes nothing. Everything is kept in a
 * preference file of its own, which is excluded from backups; secrets are in it only encrypted.
 *
 * @param permissions what a bunker is asked to allow when it connects
 * @param signedKinds the event kinds a signer app is asked to allow when it connects
 */
class AccountRepository(
    private val preferences: SharedPreferences,
    private val secrets: SecretBox,
    private val relays: Lazy<RelayConnector>,
    private val resolver: () -> ContentResolver,
    private val amber: AmberBridge,
    private val permissions: String = Nip46.PERMISSIONS,
    private val signedKinds: List<Int> = emptyList(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val writes = Mutex()
    private val state = MutableStateFlow(stored())

    /** `null` when nobody is signed in. */
    val account: StateFlow<Account?> = state.asStateFlow()

    /** Accepts an `nsec1…` only: a bare hexadecimal string could just as well be a public key. */
    suspend fun loginWithSecretKey(text: String): LoginResult {
        val key = runCatching { Nip19.decodePrivateKey(text.trim()) }.getOrNull() ?: return LoginResult.InvalidInput
        val publicKey = runCatching { Schnorr.publicKey(key) }.getOrNull() ?: return LoginResult.InvalidInput
        return save(Account(publicKey, LoginMethod.SECRET_KEY), secret = key) { this }
    }

    suspend fun loginWithAmber(): LoginResult {
        val answer = amber.request(Amber.loginRequest(signedKinds)) ?: return LoginResult.NoAnswer
        val login = Amber.readLogin(answer) ?: return LoginResult.Refused
        return save(Account(login.publicKey, LoginMethod.AMBER), secret = null) {
            putString(SIGNER_PACKAGE, login.signerPackage)
        }
    }

    /** @param onAuthUrl the signer wants the person to approve in a browser: open this address */
    suspend fun loginWithBunkerLink(link: String, onAuthUrl: (String) -> Unit): LoginResult {
        val result = withContext(io) { loginWithBunker(relays.value, link, onAuthUrl, permissions = permissions) }
        return when (result) {
            is BunkerLogin.Connected -> save(Account(result.publicKey, LoginMethod.BUNKER), secret = result.clientKey) {
                putString(BUNKER_SIGNER, result.signer)
                putString(BUNKER_RELAYS, result.relays.joinToString("\n"))
            }
            BunkerLogin.InvalidLink -> LoginResult.InvalidInput
            BunkerLogin.Refused -> LoginResult.Refused
            BunkerLogin.NoAnswer -> LoginResult.NoAnswer
        }
    }

    /** Signs for the account, or `null` when nobody is signed in or what was stored cannot be read any more. */
    suspend fun signer(onAuthUrl: (String) -> Unit = {}): NostrSigner? = withContext(io) {
        val account = state.value ?: return@withContext null
        when (account.method) {
            LoginMethod.AMBER -> preferences.getString(SIGNER_PACKAGE, null)?.let {
                AmberSigner(resolver(), amber, it, account.publicKey, io)
            }
            LoginMethod.BUNKER -> bunkerSigner(account, onAuthUrl)
            LoginMethod.SECRET_KEY -> openSecret()?.let(::LocalKeySigner)?.takeIf { it.publicKey == account.publicKey }
        }
    }

    /** Forgets the account and every secret. A remote signer is told, if it can be reached. */
    // Written at once: a secret that was meant to be gone must not survive the process being killed.
    @SuppressLint("ApplySharedPref")
    suspend fun logout() {
        val account = state.value ?: return
        val bunker = if (account.method == LoginMethod.BUNKER) withContext(io) { bunkerSigner(account) {} } else null
        writes.withLock {
            withContext(io) {
                preferences.edit().clear().commit()
                secrets.destroy()
            }
            state.value = null
        }
        // Forgotten first: whatever the signer answers, or if it never does, this app no longer holds the session.
        bunker?.let { withContext(io) { it.logout() } }
    }

    private fun bunkerSigner(account: Account, onAuthUrl: (String) -> Unit): BunkerSigner? {
        val clientKey = openSecret() ?: return null
        val remote = preferences.getString(BUNKER_SIGNER, null) ?: return null
        val addresses = preferences.getString(BUNKER_RELAYS, null)?.split('\n')?.filter(::isSecureRelay)
        if (addresses.isNullOrEmpty()) return null
        return BunkerSigner(BunkerClient(relays.value, clientKey, remote, addresses, onAuthUrl = onAuthUrl), account.publicKey)
    }

    private fun openSecret(): String? = preferences.getString(SECRET, null)?.let(secrets::open)

    // The editor is committed below, with the details added: lint does not follow it there.
    @SuppressLint("CommitPrefEdits")
    private suspend fun save(
        account: Account,
        secret: String?,
        details: SharedPreferences.Editor.() -> SharedPreferences.Editor,
    ): LoginResult = writes.withLock {
        val saved = withContext(io) {
            val sealed = try {
                secret?.let(secrets::seal)
            } catch (_: GeneralSecurityException) {
                return@withContext false
            }
            val editor = preferences.edit()
                .clear()
                .putString(PUBLIC_KEY, account.publicKey)
                .putString(METHOD, account.method.stored)
            sealed?.let { editor.putString(SECRET, it) }
            editor.details().commit()
        }
        if (saved) state.value = account
        if (saved) LoginResult.Connected else LoginResult.NotSaved
    }

    private fun stored(): Account? {
        val publicKey = preferences.getString(PUBLIC_KEY, null) ?: return null
        val method = LoginMethod.entries.firstOrNull { it.stored == preferences.getString(METHOD, null) } ?: return null
        return Account(publicKey, method)
    }

    companion object {
        /** The preference file; the backup rules of the app exclude it by this name. */
        const val PREFERENCES = "nostr_account"

        private const val PUBLIC_KEY = "public_key"
        private const val METHOD = "method"
        private const val SECRET = "secret_sealed"
        private const val SIGNER_PACKAGE = "signer_package"
        private const val BUNKER_SIGNER = "bunker_signer"
        private const val BUNKER_RELAYS = "bunker_relays"

        fun preferences(context: Context): SharedPreferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    }
}
