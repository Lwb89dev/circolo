package io.github.lwb89dev.circolo.app

import android.app.Activity
import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.lwb89dev.circolo.BuildConfig
import io.github.lwb89dev.circolo.R
import io.github.lwb89dev.circolo.audio.rememberTableFeedback
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Compatibility
import io.github.lwb89dev.circolo.cards.GameId
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataHandSort
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataHandSortState
import io.github.lwb89dev.circolo.chiamata.ui.LocalChiamataHandSort
import io.github.lwb89dev.circolo.design.CircoloTheme
import io.github.lwb89dev.circolo.design.DeckLibrary
import io.github.lwb89dev.circolo.design.LocalDeckLibrary
import io.github.lwb89dev.circolo.design.LocalPresentation
import io.github.lwb89dev.circolo.design.LocalTableFeedback
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.Presentation
import io.github.lwb89dev.circolo.design.ScaleToScreen
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.feature.collection.CollectionScreen
import io.github.lwb89dev.circolo.feature.collection.DeckScreen
import io.github.lwb89dev.circolo.feature.home.HomeActions
import io.github.lwb89dev.circolo.feature.home.HomeGame
import io.github.lwb89dev.circolo.feature.home.HomeScreen
import io.github.lwb89dev.circolo.feature.home.ResumeInfo
import io.github.lwb89dev.circolo.feature.onboarding.OnboardingScreen
import io.github.lwb89dev.circolo.feature.settings.DataMessage
import io.github.lwb89dev.circolo.feature.settings.DeckOption
import io.github.lwb89dev.circolo.feature.settings.SUPPORT_ADDRESS
import io.github.lwb89dev.circolo.feature.settings.SettingsActions
import io.github.lwb89dev.circolo.feature.settings.SettingsScreen
import io.github.lwb89dev.circolo.feature.statistics.GameStatistics
import io.github.lwb89dev.circolo.feature.statistics.StatisticsScreen
import io.github.lwb89dev.circolo.feature.statistics.StatsGame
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
import io.github.lwb89dev.circolo.feature.home.LearnGame
import io.github.lwb89dev.circolo.feature.home.LearnScreen
import io.github.lwb89dev.circolo.table.LessonScreen
import io.github.lwb89dev.circolo.table.LocalTutorialLink
import io.github.lwb89dev.circolo.scopa.ui.TableOptions
import io.github.lwb89dev.circolo.table.NamedSeats
import io.github.lwb89dev.circolo.table.ProvideTableSpeed
import io.github.lwb89dev.circolo.table.SavedTable
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.NAMED_LEVELS
import io.github.lwb89dev.circolo.table.difficultyName
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject

private const val DEFAULT_DECK = "napoletane"
private const val DEFAULT_FRENCH_DECK = "francesi"

/** The three cards that illustrate Scopa on the home screen. */
private val SCOPA_FAN = listOf(
    CardFace.Suited(Suit.CUPS, Rank.KNIGHT),
    CardFace.Suited(Suit.SWORDS, Rank.ACE),
    CardFace.Suited(Suit.COINS, Rank.SEVEN),
)
private const val STARTED = "table-started"
private const val MAX_IMPORT_BYTES = 8 * 1024 * 1024

@Composable
fun CircoloRoot(container: AppContainer) {
    val settings by container.settings.settings.collectAsStateWithLifecycle<UserSettings?>(initialValue = null)
    // Until the preferences are read we cannot know whether to show the onboarding.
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
        val feedback = rememberTableFeedback(container.sounds, current?.sound != false, current?.haptics != false)
        CompositionLocalProvider(LocalDeckLibrary provides container.decks, LocalTableFeedback provides feedback) {
            ScaleToScreen {
                if (current == null) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                } else {
                    CircoloNavigation(container, current)
                }
            }
        }
    }
}

@Composable
private fun CircoloNavigation(container: AppContainer, settings: UserSettings) {
    val navigation = rememberNavController()
    val scope = rememberCoroutineScope()
    // The start destination is decided only once.
    val start: Any = remember { if (settings.onboardingDone) HomeRoute else OnboardingRoute }
    val update: ((UserSettings) -> UserSettings) -> Unit = { change -> scope.launch { container.settings.update(change) } }

    val library = container.decks
    // Only a compatible deck with images can be on the table: the favourite one if it suits the game, otherwise the
    // default.
    fun deckFor(game: GameId): DeckChoice {
        val usable = listOf(settings.favoriteDeck, DEFAULT_DECK, DEFAULT_FRENCH_DECK)
            .mapNotNull(library::manifest)
            .first { it.assets != null && Compatibility.of(game, it).isPlayable }
        return DeckChoice(usable.id, usable.name, Compatibility.of(game, usable).playComposition!!.id)
    }
    fun deckFor(entry: GameEntry): DeckChoice = entry.game?.let(::deckFor) ?: DeckChoice(entry.id, "", "")
    val deck = library.manifest(deckFor(GameId.SCOPA).id)!!
    val composition = deckFor(GameId.SCOPA).compositionId
    val theme = TableTheme.ofKey(settings.tableTheme)
    val pace = if (settings.reducedMotion) 600L else (850 * settings.animationSpeed.scale).toLong()

    // The deck to draw a shared game with: one's own favourite, among those showing the cards the table uses.
    fun deckForTable(gameId: String, config: JsonElement): String {
        val game = if (gameId == SCOPA_GAME_ID) GameId.SCOPA else gameEntry(gameId)?.game ?: return gameId
        val composition = compositionOf(config)
        val preferred = listOf(settings.favoriteDeck, DEFAULT_DECK, DEFAULT_FRENCH_DECK).mapNotNull(library::manifest)
        return (preferred + library.manifests).firstOrNull { manifest ->
            val fit = Compatibility.of(game, manifest)
            manifest.assets != null && fit.isPlayable && (composition == null || fit.playComposition?.id == composition)
        }?.id ?: deckFor(game).id
    }

    // An invite opened from outside the app leads to the online page, which shows it.
    val invite by container.invite.collectAsStateWithLifecycle()
    LaunchedEffect(invite) {
        val link = invite
        if (link != null && settings.onboardingDone) {
            container.invite.value = null
            navigation.navigate(OnlineRoute(link)) { popUpTo(HomeRoute) }
        }
    }

    fun finishOnboarding(thenTutorial: Boolean) {
        update { it.copy(onboardingDone = true) }
        navigation.navigate(HomeRoute) { popUpTo(OnboardingRoute) { inclusive = true } }
        if (thenTutorial) navigation.navigate(TutorialRoute)
    }

    SystemBarIcons(navigation, theme)
    KeepScreenOnAtTheTable(navigation)

    // Screens slide; the table is approached by zooming in.
    val move = LocalPresentation.current.millis(340)
    fun NavBackStackEntry.isTable() =
        destination.hasRoute<GameTableRoute>() || destination.hasRoute<TableRoute>() || destination.hasRoute<OnlineTableRoute>()
    NavHost(
        navigation,
        startDestination = start,
        enterTransition = {
            when {
                move == 0 -> EnterTransition.None
                targetState.isTable() -> scaleIn(tween(move), initialScale = 1.18f) + fadeIn(tween(move))
                else -> slideInHorizontally(tween(move)) { it / 4 } + fadeIn(tween(move))
            }
        },
        exitTransition = {
            if (move == 0) ExitTransition.None else scaleOut(tween(move), targetScale = 0.94f) + fadeOut(tween(move / 2))
        },
        popEnterTransition = {
            if (move == 0) EnterTransition.None else scaleIn(tween(move), initialScale = 0.94f) + fadeIn(tween(move))
        },
        popExitTransition = {
            when {
                move == 0 -> ExitTransition.None
                initialState.isTable() -> scaleOut(tween(move), targetScale = 1.12f) + fadeOut(tween(move))
                else -> slideOutHorizontally(tween(move)) { it / 4 } + fadeOut(tween(move))
            }
        },
    ) {
        composable<OnboardingRoute> {
            OnboardingScreen(deck.id, onDone = { finishOnboarding(false) }, onStartScopa = { finishOnboarding(true) })
        }
        composable<HomeRoute> {
            val latest by container.store.latestMatch.collectAsStateWithLifecycle(null)
            val scopa = HomeGame(
                id = SCOPA_GAME_ID,
                title = stringResource(io.github.lwb89dev.circolo.scopa.ui.R.string.scopa_name),
                players = stringResource(R.string.players_two_or_pairs),
                description = stringResource(R.string.scopa_description),
                deck = deck.id,
                fan = SCOPA_FAN,
            )
            val others = GAME_CATALOG.map { entry ->
                HomeGame(
                    id = entry.id,
                    title = stringResource(entry.title),
                    players = stringResource(entry.players),
                    description = stringResource(entry.description),
                    deck = deckFor(entry).id,
                    fan = entry.fan,
                    customFan = entry.customFan,
                )
            }
            HomeScreen(
                appName = stringResource(R.string.app_name),
                games = listOf(scopa) + others,
                resume = latest?.let { resumeInfo(it) },
                actions = HomeActions(
                    onResume = {
                        val gameId = latest?.gameId
                        if (gameId == SCOPA_GAME_ID) {
                            navigation.navigate(TableRoute(resume = true))
                        } else if (gameId != null) {
                            navigation.navigate(GameTableRoute(gameId))
                        }
                    },
                    onPlay = { id ->
                        navigation.navigate(if (id == SCOPA_GAME_ID) ScopaSetupRoute else GameSetupRoute(id))
                    },
                    onRules = { id ->
                        navigation.navigate(if (id == SCOPA_GAME_ID) RulesRoute else GameRulesRoute(id))
                    },
                    onLearn = { navigation.navigate(LearnRoute) },
                    onCollection = { navigation.navigate(CollectionRoute) },
                    onStatistics = { navigation.navigate(StatisticsRoute) },
                    onSettings = { navigation.navigate(SettingsRoute) },
                    onOnline = { navigation.navigate(OnlineRoute()) },
                    onNearby = { navigation.navigate(NearbyRoute) },
                ),
            )
        }
        composable<ScopaSetupRoute> {
            Preload(library, deck.id)
            val canResume by produceState(false) { value = container.store.load(SCOPA_GAME_ID) != null }
            ScopaSetupScreen(
                initial = ScopaSetup(
                    players = settings.scopaPlayers,
                    difficulty = settings.scopaDifficulty,
                    target = settings.scopaTarget,
                    deckId = deck.id,
                    compositionId = composition,
                ),
                deckName = deck.name,
                canResume = canResume,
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
        composable<GameSetupRoute> { stack ->
            val entry = gameEntry(stack.toRoute<GameSetupRoute>().gameId) ?: return@composable
            val choice = deckFor(entry)
            // The deck loads while the settings are being chosen.
            if (entry.game != null) Preload(library, choice.id)
            val canResume by produceState(false, entry) { value = container.store.load(entry.id) != null }
            // The last choices made, with the current deck and composition.
            val initial = settings.lastSetups[entry.id]?.let(::decodeSetup)?.copy(deckId = choice.id, openCards = false)
                ?: entry.defaultSetup(choice)
            val handSortState = ChiamataHandSortState(ChiamataHandSort.ofKey(settings.chiamataHandSort)) { mode ->
                update { it.copy(chiamataHandSort = mode.name) }
            }
            CompositionLocalProvider(
                LocalTutorialLink provides { navigation.navigate(GameTutorialRoute(entry.id)) },
                LocalChiamataHandSort provides handSortState,
            ) {
                entry.SetupScreen(
                    initial = initial,
                    deck = choice,
                    canResume = canResume,
                    onBack = { navigation.popBackStack() },
                    onResume = { navigation.navigate(GameTableRoute(entry.id)) },
                    onRules = { navigation.navigate(GameRulesRoute(entry.id)) },
                    onStart = { setup ->
                        update { it.copy(lastSetups = it.lastSetups + (entry.id to encodeSetup(setup))) }
                        navigation.navigate(GameTableRoute(entry.id, encodeSetup(setup)))
                    },
                )
            }
        }
        composable<GameTableRoute> { stack ->
            val route = stack.toRoute<GameTableRoute>()
            val entry = gameEntry(route.gameId) ?: return@composable
            entry.game?.let { Preload(library, deckFor(it).id) }
            ProvideTableSpeed(settings.doubleSpeed, pace) { tablePace ->
                entry.TableScreen(
                    launch = route.setup.takeIf { it.isNotEmpty() }?.let(::decodeSetup),
                    dependencies = TableDependencies(
                        container.store,
                        tablePace,
                        theme,
                        settings.assistant,
                        chiamataHandSort = settings.chiamataHandSort,
                        onChiamataHandSort = { sort -> update { it.copy(chiamataHandSort = sort) } },
                    ),
                    onExit = { navigation.backToHome() },
                    onRematch = { setup ->
                        navigation.navigate(GameTableRoute(entry.id, encodeSetup(setup))) { popUpTo(HomeRoute) }
                    },
                )
            }
        }
        composable<GameRulesRoute> { stack ->
            val entry = gameEntry(stack.toRoute<GameRulesRoute>().gameId) ?: return@composable
            PageScaffold(stringResource(entry.rulesTitle), { navigation.popBackStack() }) {
                entry.RulesText()
                Spacer(Modifier.height(32.dp))
            }
        }
        composable<TableRoute> { entry ->
            val route = entry.toRoute<TableRoute>()
            ProvideTableSpeed(settings.doubleSpeed, pace) { tablePace ->
                val table: ScopaTableViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            // After the system has killed the process, a "new" game that was already created must be
                            // resumed, not restarted.
                            val handle = createSavedStateHandle()
                            val resume = route.resume || handle.get<Boolean>(STARTED) == true
                            handle[STARTED] = true
                            ScopaTableViewModel(
                                store = container.store,
                                launch = if (resume) null else route.setup(),
                                pace = tablePace,
                            )
                        }
                    },
                )
                val ui by table.ui.collectAsStateWithLifecycle()
                Preload(library, ui.setup.deckId)
                NamedSeats(ui.names) {
                    ScopaTableScreen(
                        viewModel = table,
                        options = TableOptions(theme, settings.showLegalCaptures, settings.assistant || ui.setup.openCards),
                        onExit = { navigation.backToHome() },
                        onRematch = { setup ->
                            navigation.navigate(TableRoute.of(setup)) { popUpTo(HomeRoute) }
                        },
                    )
                }
            }
        }
        composable<LearnRoute> {
            val done = settings.completedTutorials
            val scopa = LearnGame(
                SCOPA_GAME_ID,
                stringResource(io.github.lwb89dev.circolo.scopa.ui.R.string.scopa_name),
                stringResource(R.string.scopa_description),
                SCOPA_GAME_ID in done,
            )
            val others = GAME_CATALOG.map { entry ->
                LearnGame(entry.id, stringResource(entry.title), stringResource(entry.description), entry.id in done)
            }
            LearnScreen(
                listOf(scopa) + others,
                onOpen = { id ->
                    when {
                        id == SCOPA_GAME_ID -> navigation.navigate(TutorialRoute)
                        gameEntry(id)?.game == null -> navigation.navigate(GameRulesRoute(id))
                        else -> navigation.navigate(GameTutorialRoute(id))
                    }
                },
                onBack = { navigation.popBackStack() },
            )
        }
        composable<GameTutorialRoute> { stack ->
            val entry = gameEntry(stack.toRoute<GameTutorialRoute>().gameId) ?: return@composable
            val choice = deckFor(entry.game ?: return@composable)
            Preload(library, choice.id)
            val saved by produceState(false, entry) { value = container.store.load(entry.id) != null }
            LessonScreen(
                steps = remember(entry.id, choice.compositionId) { entry.lesson(choice.compositionId) },
                deck = choice.id,
                theme = theme,
                onExit = { navigation.popBackStack() },
                onCompleted = { update { it.copy(completedTutorials = it.completedTutorials + entry.id) } },
                onPlay = { openCards ->
                    if (saved) {
                        // A game left halfway is not replaced from here: the settings offer to take it up again.
                        navigation.navigate(GameSetupRoute(entry.id)) { popUpTo(HomeRoute) }
                    } else {
                        // A real game, against the beginner.
                        val setup = entry.defaultSetup(choice).copy(difficulty = 1, openCards = openCards)
                        navigation.navigate(GameTableRoute(entry.id, encodeSetup(setup))) { popUpTo(HomeRoute) }
                    }
                },
            )
        }
        composable<TutorialRoute> {
            val saved by produceState(false) { value = container.store.load(SCOPA_GAME_ID) != null }
            ScopaTutorialScreen(
                deck = deck.id,
                theme = theme,
                onExit = { navigation.popBackStack() },
                onCompleted = { update { it.copy(completedTutorials = it.completedTutorials + SCOPA_GAME_ID) } },
                onPlay = { openCards ->
                    if (saved) {
                        navigation.navigate(ScopaSetupRoute) { popUpTo(HomeRoute) }
                    } else {
                        val setup = ScopaSetup(
                            difficulty = 1,
                            deckId = deck.id,
                            compositionId = composition,
                            openCards = openCards,
                        )
                        navigation.navigate(TableRoute.of(setup)) { popUpTo(HomeRoute) }
                    }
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
            val games = listOf(scopaStatistics()) +
                GAME_CATALOG.map { entry -> StatsGame(entry.id, stringResource(entry.title)) { entry.statistics(it) } }
            StatisticsScreen(
                results,
                games,
                deckName = { library.manifest(it)?.name ?: it },
                onBack = { navigation.popBackStack() },
            )
        }
        composable<OnlineRoute> { stack ->
            OnlineRouteScreen(
                tables = container.tables,
                account = container.account,
                link = stack.toRoute<OnlineRoute>().link,
                deckFor = ::deckForTable,
                onSignIn = { navigation.navigate(AccountRoute) },
                onCreate = { navigation.navigate(OnlineSetupRoute(it)) },
                onTable = { navigation.navigate(LobbyRoute) },
                onBack = { navigation.popBackStack() },
            )
        }
        composable<NearbyRoute> {
            NearbyRouteScreen(
                tables = container.tables,
                bluetooth = container.bluetooth,
                deckFor = ::deckForTable,
                onCreate = { navigation.navigate(OnlineSetupRoute(it, nearby = true)) },
                onTable = { navigation.navigate(LobbyRoute) },
                onBack = { navigation.popBackStack() },
            )
        }
        composable<OnlineSetupRoute> { stack ->
            val (gameId, nearby) = stack.toRoute<OnlineSetupRoute>()
            val entry = gameEntry(gameId)
            if (gameId != SCOPA_GAME_ID && (entry == null || (!nearby && entry.game == null))) return@composable
            // The online page's own model, so that what goes wrong here is said there.
            val entryOwner = remember(stack) {
                if (nearby) navigation.getBackStackEntry<NearbyRoute>() else navigation.getBackStackEntry<OnlineRoute>()
            }
            val model = onlineViewModel(container.tables, entryOwner)
            val enterLobby = {
                navigation.navigate(LobbyRoute) {
                    if (nearby) popUpTo<NearbyRoute>() else popUpTo<OnlineRoute>()
                }
            }
            val open: (TableSetup) -> Unit = { setup ->
                val shared = setup.copy(openCards = false)
                if (nearby) model.createNearby(gameId, shared, container.bluetooth.host(), enterLobby)
                else model.create(gameId, shared, enterLobby)
            }
            val page by model.page.collectAsStateWithLifecycle()
            // A table that could not be opened is explained on the online page.
            LaunchedEffect(page.error) {
                if (page.error != null) {
                    if (nearby) navigation.popBackStack<NearbyRoute>(inclusive = false)
                    else navigation.popBackStack<OnlineRoute>(inclusive = false)
                }
            }
            val handSortState = ChiamataHandSortState(ChiamataHandSort.ofKey(settings.chiamataHandSort)) { mode ->
                update { it.copy(chiamataHandSort = mode.name) }
            }
            CompositionLocalProvider(LocalChiamataHandSort provides handSortState) {
            SettingUpShared {
                if (entry == null) {
                    Preload(library, deck.id)
                    ScopaSetupScreen(
                        initial = ScopaSetup(
                            players = settings.scopaPlayers,
                            difficulty = settings.scopaDifficulty,
                            target = settings.scopaTarget,
                            deckId = deck.id,
                            compositionId = composition,
                        ),
                        deckName = deck.name,
                        canResume = false,
                        onBack = { navigation.popBackStack() },
                        onResume = {},
                        onStart = { open(scopaTableSetup(it)) },
                        onTutorial = {},
                    )
                } else {
                    val choice = deckFor(entry)
                    Preload(library, choice.id)
                    val initial = settings.lastSetups[entry.id]?.let(::decodeSetup)?.copy(deckId = choice.id, openCards = false)
                        ?: entry.defaultSetup(choice)
                    entry.SetupScreen(
                        initial = initial,
                        deck = choice,
                        canResume = false,
                        onBack = { navigation.popBackStack() },
                        onResume = {},
                        onRules = { navigation.navigate(GameRulesRoute(entry.id)) },
                        onStart = open,
                    )
                }
            }
            }
        }
        composable<LobbyRoute> {
            LobbyRouteScreen(
                tables = container.tables,
                bluetooth = container.bluetooth,
                onTable = { navigation.navigate(OnlineTableRoute) { popUpTo<LobbyRoute> { inclusive = true } } },
                // Only from the waiting room itself: a table can go away while another screen is already coming.
                onGone = { if (navigation.currentDestination?.hasRoute<LobbyRoute>() == true) navigation.popBackStack() },
                onBack = { navigation.popBackStack() },
            )
        }
        composable<OnlineTableRoute> {
            val session by container.tables.current.collectAsStateWithLifecycle()
            session?.let { table ->
                if (table.state.collectAsStateWithLifecycle().value.started) Preload(library, table.setup.deckId)
            }
            ProvideTableSpeed(settings.doubleSpeed, pace) { tablePace ->
                OnlineTableScreen(
                    tables = container.tables,
                    dependencies = TableDependencies(
                        container.store,
                        tablePace,
                        theme,
                        assistant = false,
                        showLegalCaptures = settings.showLegalCaptures,
                        chiamataHandSort = settings.chiamataHandSort,
                        onChiamataHandSort = { sort -> update { it.copy(chiamataHandSort = sort) } },
                    ),
                    onGone = {
                        // Leaving from the menu already leads elsewhere; popping then would empty the whole stack.
                        if (navigation.currentDestination?.hasRoute<OnlineTableRoute>() == true) {
                            // A table that did not start any more is explained in the waiting room.
                            if (container.tables.current.value == null) {
                                navigation.popBackStack()
                            } else {
                                navigation.navigate(LobbyRoute) { popUpTo<OnlineTableRoute> { inclusive = true } }
                            }
                        }
                    },
                    onExit = { navigation.backToHome() },
                )
            }
        }
        composable<AccountRoute> {
            AccountRouteScreen(container.account, onBack = { navigation.popBackStack() })
        }
        composable<SettingsRoute> {
            val context = LocalContext.current
            val account by container.account.account.collectAsStateWithLifecycle()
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
                            if (bytes.size > MAX_IMPORT_BYTES) throw ImportException("File too large")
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
                decks = library.manifests.filter { it.assets != null }.map { DeckOption(it.id, it.name) },
                account = account?.npub,
                actions = SettingsActions(
                    update = update,
                    export = ::export,
                    import = ::import,
                    clearStatistics = { scope.launch { container.store.clearStatistics() } },
                    dismissMessage = { message = null },
                    openAccount = { navigation.navigate(AccountRoute) },
                    donate = { context.openAddress("lightning:$SUPPORT_ADDRESS") },
                    copySupportAddress = { context.copyText(SUPPORT_ADDRESS) },
                ),
                onBack = { navigation.popBackStack() },
            )
        }
    }
}

/**
 * A single owner for the system bar icons: light on the dark home header and on the dark tables, dark on the light
 * pages. If each screen set them on its own, the outgoing one could overwrite the incoming one.
 */
@Composable
private fun SystemBarIcons(navigation: NavController, theme: TableTheme) {
    val destination = navigation.currentBackStackEntryAsState().value?.destination ?: return
    val table = destination.isTable()
    val darkStatus = when {
        table -> theme == TableTheme.TERRAZZA
        destination.hasRoute<HomeRoute>() -> false
        else -> !isSystemInDarkTheme()
    }
    val darkNavigation = if (table) theme == TableTheme.TERRAZZA else !isSystemInDarkTheme()
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = darkStatus
            isAppearanceLightNavigationBars = darkNavigation
        }
    }
}

/** A table of any game, the tutorial and a table with others. */
private fun NavDestination.isTable(): Boolean =
    hasRoute<TableRoute>() || hasRoute<GameTableRoute>() || hasRoute<TutorialRoute>() || hasRoute<GameTutorialRoute>() ||
        hasRoute<OnlineTableRoute>()

/**
 * The screen stays lit while a game is on: a hand does not wait for a tap, and a dark screen in the middle of
 * somebody's turn would be maddening. It goes back to the phone's own timeout the moment one leaves the table.
 */
@Composable
private fun KeepScreenOnAtTheTable(navigation: NavController) {
    val table = navigation.currentBackStackEntryAsState().value?.destination?.isTable() == true
    val view = LocalView.current
    DisposableEffect(table, view) {
        if (table) view.keepScreenOn = true
        onDispose { if (table) view.keepScreenOn = false }
    }
}

private fun encodeSetup(setup: TableSetup): String = Json.encodeToString(TableSetup.serializer(), setup)

private fun decodeSetup(text: String): TableSetup? = try {
    Json.decodeFromString(TableSetup.serializer(), text)
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

@Composable
private fun scopaStatistics(): StatsGame {
    val name = stringResource(io.github.lwb89dev.circolo.scopa.ui.R.string.scopa_name)
    val sweeps = stringResource(R.string.stats_sweeps)
    val settebelli = stringResource(R.string.stats_settebelli)
    val primiere = stringResource(R.string.stats_primiere)
    val rounds = stringResource(R.string.stats_rounds)
    return StatsGame(SCOPA_GAME_ID, name) { results ->
        val summary = GameStatistics.of(results)?.scopa ?: return@StatsGame emptyList()
        listOf(
            sweeps to summary.sweeps.toString(),
            settebelli to summary.settebelli.toString(),
            primiere to summary.primiere.toString(),
            rounds to summary.rounds.toString(),
        )
    }
}

private fun NavController.backToHome() {
    popBackStack(HomeRoute, inclusive = false)
}

/** `InputStream.readNBytes` only exists from API 33. */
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
    gameEntry(match.gameId)?.let { entry ->
        val saved = try {
            Json.decodeFromString(SavedTable.serializer(), match.configJson)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        val detail = if (saved.openCards) {
            stringResource(R.string.resume_open_cards)
        } else {
            entry.resumeDetail(saved, match.difficulty.coerceIn(1, NAMED_LEVELS))
        }
        return ResumeInfo(stringResource(entry.title), detail)
    }
    if (match.gameId != SCOPA_GAME_ID) return null
    // Details from the saved configuration, without replaying the game.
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

/** Loads a deck's images before they are needed, so that flying cards already have them. */
@Composable
private fun Preload(library: DeckLibrary, deck: String) {
    LaunchedEffect(library, deck) { library.preload(deck) }
}
