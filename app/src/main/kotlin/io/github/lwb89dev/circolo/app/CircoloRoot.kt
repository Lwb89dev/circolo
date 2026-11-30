package io.github.lwb89dev.circolo.app

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.lwb89dev.circolo.BuildConfig
import io.github.lwb89dev.circolo.R
import io.github.lwb89dev.circolo.cards.Compatibility
import io.github.lwb89dev.circolo.cards.GameId
import io.github.lwb89dev.circolo.design.CircoloTheme
import io.github.lwb89dev.circolo.design.LocalDeckLibrary
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.Presentation
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.feature.collection.CollectionScreen
import io.github.lwb89dev.circolo.feature.collection.DeckScreen
import io.github.lwb89dev.circolo.feature.home.HomeActions
import io.github.lwb89dev.circolo.feature.home.HomeScreen
import io.github.lwb89dev.circolo.feature.home.ResumeInfo
import io.github.lwb89dev.circolo.feature.onboarding.OnboardingScreen
import io.github.lwb89dev.circolo.feature.settings.DataMessage
import io.github.lwb89dev.circolo.feature.settings.SettingsActions
import io.github.lwb89dev.circolo.feature.settings.SettingsScreen
import io.github.lwb89dev.circolo.feature.statistics.StatisticsScreen
import io.github.lwb89dev.circolo.persistence.ImportException
import io.github.lwb89dev.circolo.persistence.MatchEntity
import io.github.lwb89dev.circolo.persistence.UserSettings
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ui.SCOPA_GAME_ID
import io.github.lwb89dev.circolo.scopa.ui.ScopaRulesText
import io.github.lwb89dev.circolo.scopa.ui.ScopaSetup
import io.github.lwb89dev.circolo.scopa.ui.ScopaSetupScreen
import io.github.lwb89dev.circolo.scopa.ui.ScopaTableScreen
import io.github.lwb89dev.circolo.scopa.ui.ScopaTableViewModel
import io.github.lwb89dev.circolo.scopa.ui.ScopaTutorialScreen
import io.github.lwb89dev.circolo.scopa.ui.TableOptions
import io.github.lwb89dev.circolo.scopa.ui.difficultyName
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

private const val DEFAULT_DECK = "napoletane"
private const val STARTED = "table-started"
private const val MAX_IMPORT_BYTES = 8 * 1024 * 1024

@Composable
fun CircoloRoot(container: AppContainer) {
    val settings by container.settings.settings.collectAsStateWithLifecycle<UserSettings?>(initialValue = null)
    // Finché le preferenze non sono lette non si sa se mostrare l'onboarding.
    val current = settings
    val presentation = current?.let {
        Presentation(
            highContrast = it.highContrast,
            reducedMotion = it.reducedMotion,
            motionScale = it.animationSpeed.scale,
            cardLabels = it.cardLabels,
        )
    } ?: Presentation()

    CircoloTheme(presentation) {
        CompositionLocalProvider(LocalDeckLibrary provides container.decks) {
            if (current == null) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            } else {
                CircoloNavigation(container, current)
            }
        }
    }
}

@Composable
private fun CircoloNavigation(container: AppContainer, settings: UserSettings) {
    val navigation = rememberNavController()
    val scope = rememberCoroutineScope()
    // La destinazione iniziale si decide una volta sola.
    val start: Any = remember { if (settings.onboardingDone) HomeRoute else OnboardingRoute }
    val update: ((UserSettings) -> UserSettings) -> Unit = { change -> scope.launch { container.settings.update(change) } }

    val library = container.decks
    // Solo un mazzo con immagini e compatibile può stare sul tavolo.
    val deck = library.manifest(settings.favoriteDeck)
        ?.takeIf { it.assets != null && Compatibility.of(GameId.SCOPA, it).isPlayable }
        ?: library.manifest(DEFAULT_DECK)!!
    val composition = Compatibility.of(GameId.SCOPA, deck).playComposition!!.id
    val theme = TableTheme.ofKey(settings.tableTheme)

    fun finishOnboarding(thenTutorial: Boolean) {
        update { it.copy(onboardingDone = true) }
        navigation.navigate(HomeRoute) { popUpTo(OnboardingRoute) { inclusive = true } }
        if (thenTutorial) navigation.navigate(TutorialRoute)
    }

    NavHost(navigation, startDestination = start) {
        composable<OnboardingRoute> {
            OnboardingScreen(deck.id, onDone = { finishOnboarding(false) }, onStartScopa = { finishOnboarding(true) })
        }
        composable<HomeRoute> {
            val latest by container.store.latestMatch.collectAsStateWithLifecycle(null)
            HomeScreen(
                appName = stringResource(R.string.app_name),
                deck = deck.id,
                resume = latest?.let { resumeInfo(it) },
                actions = HomeActions(
                    onResume = { navigation.navigate(TableRoute(resume = true)) },
                    onPlayScopa = { navigation.navigate(ScopaSetupRoute) },
                    onScopaRules = { navigation.navigate(RulesRoute) },
                    onLearn = { navigation.navigate(TutorialRoute) },
                    onCollection = { navigation.navigate(CollectionRoute) },
                    onStatistics = { navigation.navigate(StatisticsRoute) },
                    onSettings = { navigation.navigate(SettingsRoute) },
                ),
            )
        }
        composable<ScopaSetupRoute> {
            val latest by container.store.latestMatch.collectAsStateWithLifecycle(null)
            ScopaSetupScreen(
                initial = ScopaSetup(
                    players = settings.scopaPlayers,
                    difficulty = settings.scopaDifficulty,
                    target = settings.scopaTarget,
                    deckId = deck.id,
                    compositionId = composition,
                ),
                deckName = deck.name,
                canResume = latest?.gameId == SCOPA_GAME_ID,
                onBack = { navigation.popBackStack() },
                onResume = { navigation.navigate(TableRoute(resume = true)) },
                onStart = { setup ->
                    update {
                        it.copy(scopaPlayers = setup.players, scopaDifficulty = setup.difficulty, scopaTarget = setup.target)
                    }
                    navigation.navigate(TableRoute.of(setup))
                },
                onTutorial = { navigation.navigate(TutorialRoute) },
            )
        }
        composable<TableRoute> { entry ->
            val route = entry.toRoute<TableRoute>()
            val pace = if (settings.reducedMotion) 600L else (850 * settings.animationSpeed.scale).toLong()
            val table: ScopaTableViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        // Dopo che il sistema ha chiuso il processo, una partita
                        // "nuova" già creata va ripresa, non ricominciata.
                        val handle = createSavedStateHandle()
                        val resume = route.resume || handle.get<Boolean>(STARTED) == true
                        handle[STARTED] = true
                        ScopaTableViewModel(
                            store = container.store,
                            launch = if (resume) null else route.setup(),
                            pace = { pace },
                        )
                    }
                },
            )
            val ui by table.ui.collectAsStateWithLifecycle()
            ScopaTableScreen(
                viewModel = table,
                options = TableOptions(theme, settings.showLegalCaptures, settings.assistant || ui.setup.openCards),
                onExit = { navigation.backToHome() },
                onRematch = { setup ->
                    navigation.navigate(TableRoute.of(setup)) { popUpTo(HomeRoute) }
                },
            )
        }
        composable<TutorialRoute> {
            ScopaTutorialScreen(
                deck = deck.id,
                theme = theme,
                onExit = { navigation.popBackStack() },
                onCompleted = { update { it.copy(completedTutorials = it.completedTutorials + SCOPA_GAME_ID) } },
                onPlay = { openCards ->
                    val setup = ScopaSetup(
                        difficulty = 1,
                        deckId = deck.id,
                        compositionId = composition,
                        openCards = openCards,
                    )
                    navigation.navigate(TableRoute.of(setup)) { popUpTo(HomeRoute) }
                },
            )
        }
        composable<RulesRoute> {
            PageScaffold(
                stringResource(io.github.lwb89dev.circolo.scopa.ui.R.string.rules_title),
                { navigation.popBackStack() },
            ) {
                ScopaRulesText()
                Spacer(Modifier.height(32.dp))
            }
        }
        composable<CollectionRoute> {
            CollectionScreen(
                library.manifests,
                favorite = deck.id,
                onBack = { navigation.popBackStack() },
                onOpen = { navigation.navigate(DeckRoute(it)) },
            )
        }
        composable<DeckRoute> { entry ->
            val manifest = library.manifest(entry.toRoute<DeckRoute>().id)
            if (manifest == null) {
                Text("?")
            } else {
                DeckScreen(
                    manifest,
                    favorite = manifest.id == deck.id,
                    onBack = { navigation.popBackStack() },
                    onFavorite = { update { it.copy(favoriteDeck = manifest.id) } },
                )
            }
        }
        composable<StatisticsRoute> {
            val results by container.store.allResults.collectAsStateWithLifecycle(emptyList())
            StatisticsScreen(results, deckName = { library.manifest(it)?.name ?: it }, onBack = { navigation.popBackStack() })
        }
        composable<SettingsRoute> {
            val context = LocalContext.current
            var message by remember { mutableStateOf<DataMessage?>(null) }

            fun export(uri: Uri) {
                scope.launch {
                    message = try {
                        val text = container.store.export(System.currentTimeMillis())
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(text) }
                        }
                        DataMessage.Exported
                    } catch (_: IOException) {
                        DataMessage.Failed
                    } catch (_: SecurityException) {
                        DataMessage.Failed
                    }
                }
            }

            fun import(uri: Uri) {
                scope.launch {
                    message = try {
                        val text = withContext(Dispatchers.IO) {
                            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(MAX_IMPORT_BYTES + 1) }
                            if (bytes.size > MAX_IMPORT_BYTES) throw ImportException("File troppo grande")
                            bytes.decodeToString()
                        }
                        val report = container.store.import(text)
                        DataMessage.Imported(report.results, report.matches)
                    } catch (_: ImportException) {
                        DataMessage.Failed
                    } catch (_: IOException) {
                        DataMessage.Failed
                    } catch (_: SecurityException) {
                        DataMessage.Failed
                    }
                }
            }

            SettingsScreen(
                settings = settings,
                version = BuildConfig.VERSION_NAME,
                message = message,
                actions = SettingsActions(
                    update = update,
                    export = ::export,
                    import = ::import,
                    clearStatistics = { scope.launch { container.store.clearStatistics() } },
                    dismissMessage = { message = null },
                ),
                onBack = { navigation.popBackStack() },
            )
        }
    }
}

private fun NavController.backToHome() {
    popBackStack(HomeRoute, inclusive = false)
}

/** `InputStream.readNBytes` esiste solo da API 33. */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val buffer = java.io.ByteArrayOutputStream()
    val chunk = ByteArray(8_192)
    while (buffer.size() < limit) {
        val read = read(chunk, 0, minOf(chunk.size, limit - buffer.size()))
        if (read < 0) break
        buffer.write(chunk, 0, read)
    }
    return buffer.toByteArray()
}

@Composable
private fun resumeInfo(match: MatchEntity): ResumeInfo? {
    if (match.gameId != SCOPA_GAME_ID) return null
    // Dettagli dalla configurazione salvata, senza rigiocare la partita.
    val saved = try {
        val root = Json.parseToJsonElement(match.configJson).jsonObject
        val config = Json.decodeFromJsonElement(ScopaConfig.serializer(), root.getValue("config"))
        config to (root["openCards"].toString() == "true")
    } catch (_: SerializationException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    } catch (_: NoSuchElementException) {
        return null
    }
    val (config, openCards) = saved
    val detail = if (openCards) {
        stringResource(R.string.resume_open_cards)
    } else {
        stringResource(R.string.resume_detail, difficultyName(match.difficulty.coerceIn(1, 5)), config.players, config.targetScore)
    }
    return ResumeInfo(stringResource(io.github.lwb89dev.circolo.scopa.ui.R.string.scopa_name), detail)
}
