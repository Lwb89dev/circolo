package io.github.lwb89dev.circolo.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lwb89dev.circolo.account.AccountRepository
import io.github.lwb89dev.circolo.account.Amber
import io.github.lwb89dev.circolo.account.AmberBridge
import io.github.lwb89dev.circolo.account.LoginMethod
import io.github.lwb89dev.circolo.account.LoginResult
import io.github.lwb89dev.circolo.feature.settings.AccountActions
import io.github.lwb89dev.circolo.feature.settings.AccountError
import io.github.lwb89dev.circolo.feature.settings.AccountMethod
import io.github.lwb89dev.circolo.feature.settings.AccountScreen
import io.github.lwb89dev.circolo.feature.settings.AccountUi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Takes requests to the signer app through whatever activity is on screen, one at a time. The activity can be
 * recreated while the signer is in front: the new one attaches itself and receives the answer.
 */
class ActivityAmberBridge : AmberBridge {
    private val gate = Mutex()
    private var launch: ((Intent) -> Unit)? = null
    private var pending: CompletableDeferred<Intent?>? = null

    fun attach(launcher: (Intent) -> Unit) {
        launch = launcher
    }

    fun detach(launcher: (Intent) -> Unit) {
        if (launch === launcher) launch = null
    }

    fun deliver(answer: Intent?) {
        pending?.complete(answer)
    }

    override suspend fun request(intent: Intent): Intent? = gate.withLock {
        withContext(Dispatchers.Main.immediate) {
            val open = launch ?: return@withContext null
            val reply = CompletableDeferred<Intent?>()
            pending = reply
            try {
                open(intent)
                withTimeoutOrNull(ANSWER_TIMEOUT_MILLIS) { reply.await() }
            } catch (_: ActivityNotFoundException) {
                null
            } finally {
                pending = null
            }
        }
    }

    private companion object {
        const val ANSWER_TIMEOUT_MILLIS = 5 * 60_000L
    }
}

data class AccountProgress(val waiting: AccountMethod? = null, val error: AccountError? = null)

/** Keeps a login going across rotations; leaving the screen gives it up. */
class AccountViewModel(private val repository: AccountRepository) : ViewModel() {
    private val state = MutableStateFlow(AccountProgress())
    private val addresses = Channel<String>(Channel.CONFLATED)
    private var login: Job? = null

    val progress: StateFlow<AccountProgress> = state.asStateFlow()

    /** Pages a remote signer wants opened. */
    val authUrls = addresses.receiveAsFlow()

    fun signInWithApp() = signIn(AccountMethod.SIGNER_APP) { repository.loginWithAmber() }

    fun signInWithBunker(link: String) =
        signIn(AccountMethod.BUNKER) { repository.loginWithBunkerLink(link) { addresses.trySend(it) } }

    fun signInWithKey(nsec: String) = signIn(AccountMethod.SECRET_KEY) { repository.loginWithSecretKey(nsec) }

    fun cancel() {
        login?.cancel()
        state.value = AccountProgress()
    }

    fun signOut() {
        viewModelScope.launch { repository.logout() }
    }

    fun dismissError() = state.update { it.copy(error = null) }

    private fun signIn(method: AccountMethod, attempt: suspend () -> LoginResult) {
        if (login?.isActive == true) return
        state.value = AccountProgress(waiting = method)
        login = viewModelScope.launch {
            val error = when (attempt()) {
                LoginResult.Connected -> null
                LoginResult.InvalidInput ->
                    if (method == AccountMethod.BUNKER) AccountError.INVALID_BUNKER_LINK else AccountError.INVALID_SECRET_KEY
                LoginResult.Refused -> AccountError.REFUSED
                LoginResult.NoAnswer -> AccountError.NO_ANSWER
                LoginResult.NotSaved -> AccountError.NOT_SAVED
            }
            state.value = AccountProgress(error = error)
        }
    }
}

@Composable
fun AccountRouteScreen(repository: AccountRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val model: AccountViewModel = viewModel(factory = viewModelFactory { initializer { AccountViewModel(repository) } })
    val account by repository.account.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    val signerInstalled = remember { Amber.isInstalled(context) }

    LaunchedEffect(model) { model.authUrls.collect { context.openAddress(it) } }

    AccountScreen(
        ui = AccountUi(
            npub = account?.npub,
            method = when (account?.method) {
                LoginMethod.AMBER -> AccountMethod.SIGNER_APP
                LoginMethod.BUNKER -> AccountMethod.BUNKER
                LoginMethod.SECRET_KEY -> AccountMethod.SECRET_KEY
                null -> null
            },
            signerAppInstalled = signerInstalled,
            waiting = progress.waiting,
            error = progress.error,
        ),
        actions = AccountActions(
            signInWithApp = model::signInWithApp,
            signInWithBunker = model::signInWithBunker,
            signInWithKey = model::signInWithKey,
            cancel = model::cancel,
            signOut = model::signOut,
            copy = { context.copyText(it) },
            dismissError = model::dismissError,
        ),
        onBack = onBack,
    )
}

/** `false` when no installed app can open [address]. */
fun Context.openAddress(address: String): Boolean = try {
    val view = Intent(Intent.ACTION_VIEW, address.toUri())
    // Outside an activity, as when a signer asks for approval while a table is being opened, a new task is needed.
    if (this !is Activity) view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(view)
    true
} catch (_: ActivityNotFoundException) {
    false
}

fun Context.copyText(text: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(text, text))
}
