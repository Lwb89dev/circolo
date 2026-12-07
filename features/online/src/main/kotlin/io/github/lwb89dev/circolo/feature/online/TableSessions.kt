package io.github.lwb89dev.circolo.feature.online

import io.github.lwb89dev.circolo.engine.ReplayException
import io.github.lwb89dev.circolo.multiplayer.GuestTable
import io.github.lwb89dev.circolo.multiplayer.NearbyTransportFactory
import io.github.lwb89dev.circolo.multiplayer.HostTable
import io.github.lwb89dev.circolo.multiplayer.TableInvite
import io.github.lwb89dev.circolo.multiplayer.SessionKey
import io.github.lwb89dev.circolo.multiplayer.cleanName
import io.github.lwb89dev.circolo.nostr.DEFAULT_RELAYS
import io.github.lwb89dev.circolo.nostr.LocalKeySigner
import io.github.lwb89dev.circolo.nostr.NostrSigner
import io.github.lwb89dev.circolo.nostr.newSecretKey
import io.github.lwb89dev.circolo.nostr.RelayConnector
import io.github.lwb89dev.circolo.table.TableSetup
import java.io.IOException
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement

/** Why a table could not be opened or joined. */
enum class TableError {
    /** Nobody is signed in, or what was stored cannot be read. */
    NOT_SIGNED_IN,

    /** The signer did not sign. */
    NOT_SIGNED,
    BAD_INVITE,

    /** The invite is for a game, or a version of its rules, this app does not have. */
    UNKNOWN_GAME,

    /** The saved table does not fit the rules of this version. */
    OLD_TABLE,
    NEARBY_CONNECTION,
}

data class NearbyInvitation(val invite: TableInvite, val transport: NearbyTransportFactory, val session: SessionKey)

sealed interface OpenResult {
    data class Opened(val session: TableSession<*, *, *, *>) : OpenResult

    data class Failed(val error: TableError) : OpenResult
}

/**
 * The table the app is at, one at a time.
 *
 * @param signer signs for the account that is signed in, or `null`
 * @param connector made only when a table is
 */
class TableSessions(
    private val specs: List<OnlineSpec<*, *, *, *>>,
    private val signer: suspend () -> NostrSigner?,
    private val connector: Lazy<RelayConnector>,
    private val kept: KeptTables,
    private val relays: List<String> = DEFAULT_RELAYS,
    private val parent: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val thinking: CoroutineDispatcher = Dispatchers.Default,
    private val botPaceMillis: Long = COMPUTER_PACE_MILLIS,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    private val random = SecureRandom()
    private val gate = Mutex()
    private var scope: CoroutineScope? = null
    private val active = MutableStateFlow<TableSession<*, *, *, *>?>(null)

    /** The table the app is at, or `null`. */
    val current: StateFlow<TableSession<*, *, *, *>?> = active.asStateFlow()

    var name: String
        get() = kept.name
        set(value) {
            kept.name = value
        }

    /** A table left behind by an earlier run of the app. */
    suspend fun saved(): KeptTable? = withContext(io) { kept.read() }

    suspend fun forgetSaved() = withContext(io) { kept.write(null) }

    private fun spec(gameId: String): OnlineSpec<*, *, *, *>? = specs.firstOrNull { it.gameId == gameId }

    /** Opens a new table for the game [gameId] with the choices of [setup]. */
    suspend fun host(gameId: String, setup: TableSetup): OpenResult = gate.withLock {
        val spec = spec(gameId)?.takeUnless { it.nearbyOnly } ?: return@withLock OpenResult.Failed(TableError.UNKNOWN_GAME)
        close()
        val account = signer() ?: return@withLock OpenResult.Failed(TableError.NOT_SIGNED_IN)
        host(spec, setup, spec.prepare(setup.config, random.nextLong()), relays, account, memory = null)
    }

    private suspend fun <S : Any, A : Any, E : Any, O : Any> host(
        spec: OnlineSpec<S, A, E, O>,
        setup: TableSetup,
        config: JsonElement,
        relays: List<String>,
        account: NostrSigner,
        memory: KeptTable.Hosting?,
        nearby: NearbyTransportFactory? = null,
    ): OpenResult {
        val own = ownScope()
        val table = HostTable(
            spec.game,
            spec.initialState(config),
            setup.players,
            relays,
            account,
            if (nearby == null) connector.value else null,
            own,
            name = cleanName(kept.name),
            memory = memory?.memory,
            botPaceMillis = botPaceMillis,
            now = now,
            nearby = nearby,
        )
        val invite = table.open()
        if (invite == null) {
            own.cancel()
            return OpenResult.Failed(TableError.NOT_SIGNED)
        }
        val session = HostSession(
            spec, table, if (nearby == null) invite.toLink() else "", setup, config, relays, own, thinking,
            nearby = nearby != null,
        ) { kept.write(it) }
        if (memory != null) session.restoreComputers(memory.memory.bots)
        show(session)
        return OpenResult.Opened(session)
    }

    /** Starts an offline table with a throwaway identity created on this device. */
    suspend fun hostNearby(gameId: String, setup: TableSetup, transport: NearbyTransportFactory): OpenResult = gate.withLock {
        if (active.value != null) return@withLock OpenResult.Failed(TableError.NEARBY_CONNECTION)
        val spec = spec(gameId) ?: return@withLock OpenResult.Failed(TableError.UNKNOWN_GAME)
        nearbyAttempt {
            host(
                spec, setup, spec.prepare(setup.config, random.nextLong()), emptyList(),
                LocalKeySigner(newSecretKey()), memory = null, nearby = transport,
            )
        }
    }

    suspend fun joinNearby(
        connect: suspend (CoroutineScope) -> NearbyInvitation,
        deckFor: (gameId: String, config: JsonElement) -> String,
    ): OpenResult = gate.withLock {
        if (active.value != null) return@withLock OpenResult.Failed(TableError.NEARBY_CONNECTION)
        nearbyAttempt {
            val own = ownScope()
            val (invite, transport, session) = connect(own)
            val spec = specs.firstOrNull { it.rulesId == invite.rules }
                ?: return@nearbyAttempt OpenResult.Failed(TableError.UNKNOWN_GAME)
            join(spec, invite, "", LocalKeySigner(newSecretKey()), own, transport, session) { deckFor(spec.gameId, it) }
        }
    }

    private suspend fun nearbyAttempt(open: suspend () -> OpenResult): OpenResult {
        try {
            return open()
        } catch (_: IOException) {
            return OpenResult.Failed(TableError.NEARBY_CONNECTION)
        } catch (_: SecurityException) {
            return OpenResult.Failed(TableError.NEARBY_CONNECTION)
        } finally {
            if (active.value == null) close()
        }
    }

    /**
     * Joins the table [link] invites to.
     *
     * @param deckFor the deck to draw a game with, from its configuration
     */
    suspend fun join(link: String, deckFor: (gameId: String, config: JsonElement) -> String): OpenResult = gate.withLock {
        val found = TableInvite.find(link)
        val invite = TableInvite.parse(found) ?: return@withLock OpenResult.Failed(TableError.BAD_INVITE)
        val spec = specs.firstOrNull { it.rulesId == invite.rules && !it.nearbyOnly }
            ?: return@withLock OpenResult.Failed(TableError.UNKNOWN_GAME)
        close()
        val account = signer() ?: return@withLock OpenResult.Failed(TableError.NOT_SIGNED_IN)
        join(spec, invite, found, account, ownScope()) { deckFor(spec.gameId, it) }
    }

    private suspend fun <S : Any, A : Any, E : Any, O : Any> join(
        spec: OnlineSpec<S, A, E, O>,
        invite: TableInvite,
        link: String,
        account: NostrSigner,
        own: CoroutineScope,
        nearby: NearbyTransportFactory? = null,
        sessionKey: SessionKey = SessionKey(),
        deckFor: (JsonElement) -> String,
    ): OpenResult {
        val table = GuestTable(
            spec.game, invite, account, if (nearby == null) connector.value else null, own,
            session = sessionKey, name = cleanName(kept.name), now = now, nearby = nearby,
        )
        // Listening before asking: the answer may be quick.
        val session = GuestSession(spec, table, link, deckFor, own, nearby = nearby != null) { kept.write(it) }
        if (!table.join()) {
            own.cancel()
            return OpenResult.Failed(TableError.NOT_SIGNED)
        }
        show(session)
        return OpenResult.Opened(session)
    }

    private fun show(session: TableSession<*, *, *, *>) {
        val own = scope
        session.onLeft = {
            if (active.value === session) {
                active.value = null
                own?.cancel()
            }
        }
        active.value = session
    }

    /** Takes up the saved table again. */
    suspend fun resume(deckFor: (gameId: String, config: JsonElement) -> String): OpenResult {
        val saved = saved() ?: return OpenResult.Failed(TableError.OLD_TABLE)
        return when (saved) {
            is KeptTable.Joined -> join(saved.link, deckFor)
            is KeptTable.Hosting -> gate.withLock {
                val spec = spec(saved.gameId) ?: return@withLock OpenResult.Failed(TableError.UNKNOWN_GAME)
                close()
                val account = signer() ?: return@withLock OpenResult.Failed(TableError.NOT_SIGNED_IN)
                try {
                    host(spec, saved.setup, saved.initialConfig, saved.relays, account, saved)
                } catch (_: ReplayException) {
                    OpenResult.Failed(TableError.OLD_TABLE)
                } catch (_: SerializationException) {
                    OpenResult.Failed(TableError.OLD_TABLE)
                } catch (_: IllegalArgumentException) {
                    OpenResult.Failed(TableError.OLD_TABLE)
                }
            }
        }
    }

    /** Leaves the current table for good: the host closes it, a guest gives up the seat. */
    suspend fun leave() = gate.withLock {
        active.value?.leave()
        Unit
    }

    /** Keeps connections alive after the app was in the background. */
    fun refresh() {
        active.value?.refresh()
    }

    private fun ownScope(): CoroutineScope {
        val own = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
        scope = own
        return own
    }

    private companion object {
        /** Slow enough for the animations of the table to keep up with several computers in a row. */
        const val COMPUTER_PACE_MILLIS = 1_600L
    }

    /** Lets go of the current session without telling anybody; a host's table stays saved. */
    private fun close() {
        when (val session = active.value) {
            is HostSession<*, *, *, *> -> session.suspendTable()
            is GuestSession<*, *, *, *> -> session.closeTable()
            null -> Unit
        }
        active.value = null
        scope?.cancel()
        scope = null
    }
}
