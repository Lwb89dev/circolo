package io.github.lwb89dev.circolo.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lwb89dev.circolo.R
import io.github.lwb89dev.circolo.account.AccountRepository
import io.github.lwb89dev.circolo.feature.online.KeptTable
import io.github.lwb89dev.circolo.feature.online.LobbyActions
import io.github.lwb89dev.circolo.feature.online.NearbyInvitation
import io.github.lwb89dev.circolo.feature.online.LobbyScreen
import io.github.lwb89dev.circolo.feature.online.HostSession
import io.github.lwb89dev.circolo.feature.online.OnlineActions
import io.github.lwb89dev.circolo.feature.online.OnlineGameChoice
import io.github.lwb89dev.circolo.feature.online.OnlineScreen
import io.github.lwb89dev.circolo.feature.online.OnlineUi
import io.github.lwb89dev.circolo.feature.online.OpenResult
import io.github.lwb89dev.circolo.feature.online.SharedTableFrame
import io.github.lwb89dev.circolo.feature.online.TableError
import io.github.lwb89dev.circolo.feature.online.TableSession
import io.github.lwb89dev.circolo.feature.online.TableSessions
import io.github.lwb89dev.circolo.multiplayer.NearbyTransportFactory
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ui.SCOPA_GAME_ID
import io.github.lwb89dev.circolo.scopa.ui.ScopaSetup
import io.github.lwb89dev.circolo.scopa.ui.ScopaTableScreen
import io.github.lwb89dev.circolo.scopa.ui.ScopaTableViewModel
import io.github.lwb89dev.circolo.scopa.ui.TableOptions
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.SharedRole
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.TableSeats
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.difficultyName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What the online page is doing. */
data class OnlinePage(
    val name: String = "",
    val link: String = "",
    val busy: Boolean = false,
    val error: TableError? = null,
    /** The game of a table left open by an earlier run. */
    val saved: String? = null,
)

class OnlineViewModel(private val tables: TableSessions) : ViewModel() {
    private val mutable = MutableStateFlow(OnlinePage(name = tables.name))
    val page: StateFlow<OnlinePage> = mutable.asStateFlow()
    private var opening: Job? = null

    fun refresh() {
        viewModelScope.launch {
            val saved: KeptTable? = tables.saved()
            mutable.update { it.copy(saved = saved?.gameId) }
        }
    }

    fun rename(name: String) {
        val short = name.take(MAX_NAME)
        tables.name = short
        mutable.update { it.copy(name = short) }
    }

    fun editLink(link: String) = mutable.update { it.copy(link = link, error = null) }

    fun create(gameId: String, setup: TableSetup, then: () -> Unit) = open(then) { tables.host(gameId, setup) }

    internal fun createNearby(gameId: String, setup: TableSetup, transport: NearbyTransportFactory, then: () -> Unit) =
        open(then) { tables.hostNearby(gameId, setup, transport) }

    internal fun joinNearby(
        connect: suspend (CoroutineScope) -> NearbyInvitation,
        deckFor: (String, JsonElement) -> String,
        then: () -> Unit,
    ) = open(then) { tables.joinNearby(connect, deckFor) }

    internal fun clearError() = mutable.update { it.copy(error = null) }

    internal fun cancelOpening() {
        opening?.cancel()
        mutable.update { it.copy(busy = false, error = null) }
    }

    fun join(deckFor: (String, JsonElement) -> String, then: () -> Unit) = open(then) { tables.join(mutable.value.link, deckFor) }

    fun resume(deckFor: (String, JsonElement) -> String, then: () -> Unit) = open(then) { tables.resume(deckFor) }

    fun forget() {
        viewModelScope.launch {
            tables.forgetSaved()
            mutable.update { it.copy(saved = null, error = null) }
        }
    }

    private fun open(then: () -> Unit, attempt: suspend () -> OpenResult) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true, error = null) }
        opening = viewModelScope.launch {
            when (val result = attempt()) {
                is OpenResult.Opened -> {
                    mutable.update { it.copy(busy = false, link = "") }
                    then()
                }
                is OpenResult.Failed -> mutable.update { it.copy(busy = false, error = result.error) }
            }
        }
    }

    private companion object {
        const val MAX_NAME = 24
    }
}

@Composable
fun onlineTitle(gameId: String): String = when (gameId) {
    SCOPA_GAME_ID -> stringResource(io.github.lwb89dev.circolo.scopa.ui.R.string.scopa_name)
    else -> gameEntry(gameId)?.let { stringResource(it.title) }.orEmpty()
}

@Composable
fun onlineViewModel(
    tables: TableSessions,
    owner: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current),
): OnlineViewModel = viewModel(owner, factory = viewModelFactory { initializer { OnlineViewModel(tables) } })

@Composable
fun OnlineRouteScreen(
    tables: TableSessions,
    account: AccountRepository,
    link: String,
    deckFor: (String, JsonElement) -> String,
    onSignIn: () -> Unit,
    onCreate: (gameId: String) -> Unit,
    onTable: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val model = onlineViewModel(tables)
    val page by model.page.collectAsStateWithLifecycle()
    val signedIn by account.account.collectAsStateWithLifecycle()
    val current by tables.current.collectAsStateWithLifecycle()

    LaunchedEffect(model) { model.refresh() }
    // An invite opened from outside: shown once, and never followed without a tap.
    var shown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(link) {
        if (link.isNotEmpty() && !shown) {
            shown = true
            model.editLink(link)
        }
    }

    val games = listOf(SCOPA_GAME_ID) + GAME_CATALOG.filter { it.game != null }.map { it.id }
    OnlineScreen(
        ui = OnlineUi(
            signedIn = signedIn != null,
            name = page.name,
            link = page.link,
            games = games.map { OnlineGameChoice(it, onlineTitle(it)) },
            saved = page.saved?.let { onlineTitle(it) },
            current = current?.let { onlineTitle(it.spec.gameId) },
            busy = page.busy,
            error = page.error,
        ),
        actions = OnlineActions(
            signIn = onSignIn,
            rename = model::rename,
            editLink = model::editLink,
            paste = { context.pastedText()?.let(model::editLink) },
            join = { model.join(deckFor, onTable) },
            create = onCreate,
            back = onTable,
            resume = { model.resume(deckFor, onTable) },
            forget = model::forget,
        ),
        onBack = onBack,
    )
}

/** The settings screens of the games, used to open a table: they know they are setting one up. */
@Composable
fun SettingUpShared(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTableSeats provides TableSeats(role = SharedRole.HOST), content = content)
}

/** A Scopa table as its own screen sets it up, in the form every table uses. */
fun scopaTableSetup(setup: ScopaSetup): TableSetup = TableSetup(
    difficulty = setup.difficulty,
    deckId = setup.deckId,
    players = setup.players,
    config = Json.encodeToJsonElement(
        ScopaConfig.serializer(),
        ScopaConfig(players = setup.players, targetScore = setup.target, compositionId = setup.compositionId),
    ),
)

/** The cards a configuration is played with, if it says. */
fun compositionOf(config: JsonElement): String? = (config as? JsonObject)?.get("compositionId")?.jsonPrimitive?.content

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/**
 * Asks to show the notification of a table kept open. Without it the table stays reachable all the same; only the
 * reminder is missing.
 */
@Composable
private fun AskToNotify() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // The notification posted before the answer was dropped by the system: it is posted again.
        if (granted) TableService.start(context.applicationContext)
    }
    LaunchedEffect(Unit) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
internal fun LobbyRouteScreen(
    tables: TableSessions,
    bluetooth: BluetoothTables,
    onTable: () -> Unit,
    onGone: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val session = tables.current.collectAsStateWithLifecycle().value
    if (session == null) {
        LaunchedEffect(Unit) { onGone() }
        return
    }
    val room by session.state.collectAsStateWithLifecycle()
    LaunchedEffect(room.started) { if (room.started) onTable() }
    KeepScreenOn()
    if (session.role == SharedRole.HOST) AskToNotify()

    LobbyScreen(
        title = onlineTitle(session.spec.gameId),
        role = session.role,
        invite = session.invite,
        room = room,
        computerLevel = if (session is HostSession<*, *, *, *>) difficultyName(session.setup.difficulty) else "",
        actions = LobbyActions(
            copy = { context.copyText(session.invite) },
            share = { context.shareText(resources.getString(R.string.share_invite_text, session.invite)) },
            addComputer = { seat -> scope.launch { (session as? HostSession<*, *, *, *>)?.addComputer(seat) } },
            removeComputer = { seat -> scope.launch { (session as? HostSession<*, *, *, *>)?.removeComputer(seat) } },
            removePlayer = { seat -> scope.launch { (session as? HostSession<*, *, *, *>)?.removePlayer(seat) } },
            fill = { scope.launch { (session as? HostSession<*, *, *, *>)?.fillWithComputers() } },
            start = { scope.launch { (session as? HostSession<*, *, *, *>)?.start() } },
            // Once left, the session is gone and the screen leaves by itself.
            leave = { scope.launch { tables.leave() } },
        ),
        onBack = onBack,
        nearbyInvite = if (session.nearby) ({ BluetoothAdmissions(bluetooth) }) else null,
    )
}

/** The game's own table, fed by the shared one. */
@Composable
fun OnlineTableScreen(
    tables: TableSessions,
    dependencies: TableDependencies,
    onGone: () -> Unit,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val session = tables.current.collectAsStateWithLifecycle().value
    if (session == null) {
        LaunchedEffect(Unit) { onGone() }
        return
    }
    val room by session.state.collectAsStateWithLifecycle()
    if (!room.started) {
        // The host closed the table or took the seat away: the waiting room says why.
        LaunchedEffect(Unit) { onGone() }
        return
    }
    KeepScreenOn()
    val rematch: () -> Unit = { scope.launch { (session as? HostSession<*, *, *, *>)?.rematch() } }
    SharedTableFrame(room, session.role, takeOver = { seat -> scope.launch { (session as? HostSession<*, *, *, *>)?.takeOver(seat) } }) {
        val entry = gameEntry(session.spec.gameId)
        if (entry != null) {
            entry.SharedScreen(session, dependencies, onExit, rematch)
        } else {
            ScopaShared(session, dependencies, onExit, rematch)
        }
    }
}

@Suppress("UNCHECKED_CAST")
fun <A, E, O> TableSession<*, *, *, *>.table(): SharedTable<A, E, O> = this as SharedTable<A, E, O>

@Composable
private fun ScopaShared(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit) {
    val model: ScopaTableViewModel = viewModel(
        key = "online-${session.id}",
        factory = viewModelFactory {
            initializer {
                ScopaTableViewModel(
                    store = dependencies.store,
                    launch = null,
                    pace = dependencies.pace,
                    shared = session.table(),
                )
            }
        },
    )
    // Against other people there is no adviser.
    ScopaTableScreen(model, TableOptions(dependencies.theme, dependencies.showLegalCaptures, assistant = false), onExit, { onRematch() })
}

private fun Context.pastedText(): String? =
    getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

private fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        startActivity(Intent.createChooser(send, getString(R.string.share_invite)))
    } catch (_: ActivityNotFoundException) {
        copyText(text)
    }
}
