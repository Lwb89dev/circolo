package io.github.lwb89dev.circolo.account

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.nostr.EventDraft
import io.github.lwb89dev.circolo.nostr.LocalKeySigner
import io.github.lwb89dev.circolo.nostr.Nip19
import io.github.lwb89dev.circolo.nostr.testing.FakeRemoteSigner
import io.github.lwb89dev.circolo.nostr.testing.InMemoryRelay
import java.security.GeneralSecurityException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Stands in for the Keystore, which only exists on a device. */
private class FakeSecretBox : SecretBox {
    var broken = false
    var destroyed = false

    override fun seal(plain: String): String =
        if (broken) throw GeneralSecurityException("no key") else "sealed:" + plain.reversed()

    override fun open(sealed: String): String? =
        if (destroyed) null else sealed.removePrefix("sealed:").reversed()

    override fun destroy() {
        destroyed = true
    }
}

/** A signer app holding [key]: answers the requests it is shown. */
private class FakeAmber(key: String) : AmberBridge {
    private val signer = LocalKeySigner(key)
    val shown = ArrayList<Intent>()
    var reject = false
    var closed = false

    val publicKey get() = signer.publicKey

    override suspend fun request(intent: Intent): Intent? {
        shown += intent
        if (closed) return null
        if (reject) return Intent().putExtra("rejected", true)
        val payload = intent.dataString!!.removePrefix("nostrsigner:")
        val peer = intent.getStringExtra("pubkey").orEmpty()
        val answer = Intent()
        when (intent.getStringExtra("type")) {
            "get_public_key" -> answer.putExtra("result", publicKey).putExtra("package", "app.signer")
            "sign_event" -> {
                val json = org.json.JSONObject(payload)
                val tags = json.getJSONArray("tags")
                val draft = EventDraft(
                    json.getString("pubkey"),
                    json.getLong("created_at"),
                    json.getInt("kind"),
                    List(tags.length()) { i -> List(tags.getJSONArray(i).length()) { tags.getJSONArray(i).getString(it) } },
                    json.getString("content"),
                )
                answer.putExtra("result", signer.sign(draft)!!.sig)
            }
            "nip44_encrypt" -> answer.putExtra("result", signer.encrypt(peer, payload))
            "nip44_decrypt" -> answer.putExtra("result", signer.decrypt(peer, payload))
        }
        return answer
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class AccountTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val preferences = AccountRepository.preferences(context)
    private val secrets = FakeSecretBox()
    private val relay = InMemoryRelay()
    private val userKey = "00".repeat(31) + "05"
    private val amber = FakeAmber(userKey)
    private val peer = LocalKeySigner("00".repeat(31) + "09")

    private fun repository() = AccountRepository(
        preferences,
        secrets,
        lazy { relay },
        { context.contentResolver },
        amber,
        io = Dispatchers.Unconfined,
    )

    private fun storedValues(): String = preferences.all.values.joinToString(" ")

    /** Signs and encrypts through whatever the account signs with, and checks both from the other side. */
    private suspend fun assertSignerWorks(repository: AccountRepository) {
        val signer = repository.signer()!!
        assertEquals(amber.publicKey, signer.publicKey)
        val draft = EventDraft(signer.publicKey, 1_700_000_000, 1, listOf(listOf("t", "x")), "ace of coins")
        val signed = signer.sign(draft)
        assertNotNull(signed)
        assertTrue(signed!!.verify())
        val payload = signer.encrypt(peer.publicKey, "hand")!!
        assertEquals("hand", peer.decrypt(signer.publicKey, payload))
        assertEquals("hand", signer.decrypt(peer.publicKey, payload))
    }

    @Test
    fun `a secret key is stored only sealed, and logout forgets it`() = runBlocking {
        val repository = repository()
        val nsec = Nip19.encodePrivateKey(userKey)

        assertEquals(LoginResult.Connected, repository.loginWithSecretKey("  $nsec "))

        assertEquals(Account(amber.publicKey, LoginMethod.SECRET_KEY), repository.account.value)
        assertFalse("the key is on disk as it is", userKey in storedValues() || nsec in storedValues())
        assertSignerWorks(repository)
        assertEquals("survives a restart", repository.account.value, repository().account.value)

        repository.logout()

        assertNull(repository.account.value)
        assertTrue(preferences.all.isEmpty())
        assertTrue(secrets.destroyed)
        assertNull(repository.signer())
        assertNull(repository().account.value)
    }

    @Test
    fun `anything but an nsec is refused, and nothing is stored`() = runBlocking {
        val repository = repository()
        for (input in listOf("", userKey, Nip19.encodePublicKey(amber.publicKey), "nsec1nope")) {
            assertEquals(input, LoginResult.InvalidInput, repository.loginWithSecretKey(input))
        }
        secrets.broken = true
        assertEquals(LoginResult.NotSaved, repository.loginWithSecretKey(Nip19.encodePrivateKey(userKey)))
        assertNull(repository.account.value)
        assertTrue(preferences.all.isEmpty())
    }

    @Test
    fun `signing in with a signer app keeps no secret and addresses that app`() = runBlocking {
        val repository = repository()

        assertEquals(LoginResult.Connected, repository.loginWithAmber())

        assertEquals(Account(amber.publicKey, LoginMethod.AMBER), repository.account.value)
        assertFalse(userKey in storedValues())
        assertSignerWorks(repository)
        assertTrue(amber.shown.drop(1).all { it.`package` == "app.signer" && it.getStringExtra("current_user") == amber.publicKey })
    }

    @Test
    fun `a signer app that refuses or is closed signs nobody in`() = runBlocking {
        val repository = repository()
        amber.reject = true
        assertEquals(LoginResult.Refused, repository.loginWithAmber())
        amber.reject = false
        amber.closed = true
        assertEquals(LoginResult.NoAnswer, repository.loginWithAmber())
        assertNull(repository.account.value)
    }

    @Test
    fun `signing in with a bunker keeps this app's own key, not the account's`() = runBlocking {
        val bunker = FakeRemoteSigner(relay, "wss://relay.test", userKey, "00".repeat(31) + "07")
        val repository = repository()

        assertEquals(LoginResult.Connected, repository.loginWithBunkerLink(bunker.link) {})

        assertEquals(Account(bunker.userPublicKey, LoginMethod.BUNKER), repository.account.value)
        assertFalse(userKey in storedValues() || "open-sesame" in storedValues())
        assertSignerWorks(repository)

        repository.logout()

        assertEquals("logout", bunker.requests.last().first)
        assertNull(repository.account.value)
        assertTrue(preferences.all.isEmpty())
    }
}
