package io.github.lwb89dev.circolo.app

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.ui.BRISCOLA_GAME_ID
import io.github.lwb89dev.circolo.briscola.ui.BriscolaGame
import io.github.lwb89dev.circolo.briscola.ui.BriscolaRulesText
import io.github.lwb89dev.circolo.briscola.ui.BriscolaSetupScreen
import io.github.lwb89dev.circolo.briscola.ui.BriscolaSummary
import io.github.lwb89dev.circolo.briscola.ui.BriscolaTableScreen
import io.github.lwb89dev.circolo.briscola.ui.BriscolaViewModel
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ui.CHIAMATA_GAME_ID
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataGame
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataHandSort
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataRulesText
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataSetupScreen
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataSummary
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataTableScreen
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataViewModel
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.ui.BURRACO_GAME_ID
import io.github.lwb89dev.circolo.burraco.ui.BurracoGame
import io.github.lwb89dev.circolo.burraco.ui.BurracoRulesText
import io.github.lwb89dev.circolo.burraco.ui.BurracoSetupScreen
import io.github.lwb89dev.circolo.burraco.ui.BurracoSummary
import io.github.lwb89dev.circolo.burraco.ui.BurracoTableScreen
import io.github.lwb89dev.circolo.burraco.ui.BurracoViewModel
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.GameId
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.feature.online.TableSession
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.persistence.ResultEntity
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.ui.ItalianGame
import io.github.lwb89dev.circolo.poker.ui.ItalianPokerRulesText
import io.github.lwb89dev.circolo.poker.ui.POKER_GAME_ID
import io.github.lwb89dev.circolo.poker.ui.PokerSetupScreen
import io.github.lwb89dev.circolo.poker.ui.PokerSummary
import io.github.lwb89dev.circolo.poker.ui.PokerTableGame
import io.github.lwb89dev.circolo.poker.ui.PokerTableScreen
import io.github.lwb89dev.circolo.poker.ui.PokerViewModel
import io.github.lwb89dev.circolo.poker.ui.TEXAS_GAME_ID
import io.github.lwb89dev.circolo.poker.ui.TexasGame
import io.github.lwb89dev.circolo.poker.ui.TexasRulesText
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ui.SCALA_GAME_ID
import io.github.lwb89dev.circolo.scala40.ui.ScalaGame
import io.github.lwb89dev.circolo.scala40.ui.ScalaRulesText
import io.github.lwb89dev.circolo.scala40.ui.ScalaSetupScreen
import io.github.lwb89dev.circolo.scala40.ui.ScalaSummary
import io.github.lwb89dev.circolo.scala40.ui.ScalaTableScreen
import io.github.lwb89dev.circolo.scala40.ui.ScalaViewModel
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.ui.SETTE_GAME_ID
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteGame
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteRulesText
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteSetupScreen
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteSummary
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteTableConfig
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteTableScreen
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteViewModel
import io.github.lwb89dev.circolo.briscola.ui.briscolaLesson
import io.github.lwb89dev.circolo.burraco.ui.burracoLesson
import io.github.lwb89dev.circolo.chiamata.ui.chiamataLesson
import io.github.lwb89dev.circolo.poker.ui.italianPokerLesson
import io.github.lwb89dev.circolo.poker.ui.texasLesson
import io.github.lwb89dev.circolo.scala40.ui.scalaLesson
import io.github.lwb89dev.circolo.setteemezzo.ui.setteLesson
import io.github.lwb89dev.circolo.table.LessonStep
import io.github.lwb89dev.circolo.tressette.ui.tressetteLesson
import io.github.lwb89dev.circolo.table.NamedSeats
import io.github.lwb89dev.circolo.table.SavedTable
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.difficultyName
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.ui.TRESSETTE_GAME_ID
import io.github.lwb89dev.circolo.tressette.ui.TressetteGame
import io.github.lwb89dev.circolo.tressette.ui.TressetteRulesText
import io.github.lwb89dev.circolo.tressette.ui.TressetteSetupScreen
import io.github.lwb89dev.circolo.tressette.ui.TressetteSummary
import io.github.lwb89dev.circolo.tressette.ui.TressetteTableScreen
import io.github.lwb89dev.circolo.tressette.ui.TressetteViewModel
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import io.github.lwb89dev.circolo.R
import io.github.lwb89dev.circolo.briscola.ui.R as BriscolaR
import io.github.lwb89dev.circolo.chiamata.ui.R as ChiamataR
import io.github.lwb89dev.circolo.burraco.ui.R as BurracoR
import io.github.lwb89dev.circolo.poker.ui.R as PokerR
import io.github.lwb89dev.circolo.scala40.ui.R as ScalaR
import io.github.lwb89dev.circolo.setteemezzo.ui.R as SetteR
import io.github.lwb89dev.circolo.tressette.ui.R as TressetteR

/** The deck to play with: the favourite one if compatible, otherwise the default. */
data class DeckChoice(val id: String, val name: String, val compositionId: String)

/** What a table needs besides the game settings. */
class TableDependencies(
    val store: GameStore,
    val pace: () -> Long,
    val theme: TableTheme,
    val assistant: Boolean,
    val showLegalCaptures: Boolean = true,
    val chiamataHandSort: String = ChiamataHandSort.BY_SUIT.name,
    val onChiamataHandSort: (String) -> Unit = {},
)

/** A game on the shared table, described for home, navigation and statistics. */
interface GameEntry {
    val id: String
    val game: GameId?

    @get:StringRes val title: Int

    @get:StringRes val players: Int

    @get:StringRes val description: Int

    /** Three cards of the deck that illustrate the home card. */
    val fan: List<CardFace>
    val customFan: (@Composable () -> Unit)? get() = null

    fun defaultSetup(deck: DeckChoice): TableSetup

    /** The steps of the guided game, laid out with the cards of [compositionId]. */
    fun lesson(compositionId: String): List<LessonStep>

    @Composable
    fun SetupScreen(
        initial: TableSetup,
        deck: DeckChoice,
        canResume: Boolean,
        onBack: () -> Unit,
        onResume: () -> Unit,
        onRules: () -> Unit,
        onStart: (TableSetup) -> Unit,
    )

    /** @param launch `null` to resume the saved game */
    @Composable
    fun TableScreen(launch: TableSetup?, dependencies: TableDependencies, onExit: () -> Unit, onRematch: (TableSetup) -> Unit)

    /** The same table, fed by one that is shared with other people. */
    @Composable
    fun SharedScreen(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit)

    @Composable
    fun RulesText()

    @get:StringRes val rulesTitle: Int

    /** One line describing the game in progress. */
    @Composable
    fun resumeDetail(saved: SavedTable, difficulty: Int): String

    /** Game-specific statistics rows, as (label, value). */
    @Composable
    fun statistics(results: List<ResultEntity>): List<Pair<String, String>>
}

private const val STARTED = "table-started"

object BriscolaEntry : GameEntry {
    override val id = BRISCOLA_GAME_ID
    override val game = GameId.BRISCOLA
    override val title = BriscolaR.string.briscola_name
    override val players = R.string.players_two_or_pairs
    override val description = R.string.briscola_description
    override val fan = listOf(
        CardFace.Suited(Suit.CLUBS, Rank.THREE),
        CardFace.Suited(Suit.COINS, Rank.ACE),
        CardFace.Suited(Suit.CUPS, Rank.KING),
    )
    override val rulesTitle = BriscolaR.string.briscola_rules_title

    override fun lesson(compositionId: String) = briscolaLesson(compositionId)

    override fun defaultSetup(deck: DeckChoice) = TableSetup(
        difficulty = 1,
        deckId = deck.id,
        players = 2,
        config = BriscolaGame.encode(BriscolaConfig(compositionId = deck.compositionId)),
    )

    @Composable
    override fun SetupScreen(
        initial: TableSetup,
        deck: DeckChoice,
        canResume: Boolean,
        onBack: () -> Unit,
        onResume: () -> Unit,
        onRules: () -> Unit,
        onStart: (TableSetup) -> Unit,
    ) = BriscolaSetupScreen(initial, deck.name, deck.compositionId, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?,
        dependencies: TableDependencies,
        onExit: () -> Unit,
        onRematch: (TableSetup) -> Unit,
    ) {
        val model: BriscolaViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    BriscolaViewModel(dependencies.store, resumeOr(launch), pace = dependencies.pace)
                }
            },
        )
        val ui by model.table.collectAsStateWithLifecycle()
        NamedSeats(ui.names) { BriscolaTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch) }
    }

    @Composable
    override fun SharedScreen(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit) {
        val model: BriscolaViewModel = sharedModel(session) {
            BriscolaViewModel(dependencies.store, null, pace = dependencies.pace, shared = session.table())
        }
        BriscolaTableScreen(model, dependencies.theme, false, onExit, { onRematch() })
    }

    @Composable
    override fun RulesText() = BriscolaRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String =
        stringResource(R.string.resume_players, difficultyName(difficulty), saved.players)

    @Composable
    override fun statistics(results: List<ResultEntity>): List<Pair<String, String>> {
        val summaries = results.mapNotNull { decodeOrNull(BriscolaSummary.serializer(), it.detailsJson) }
        return listOf(
            stringResource(R.string.stats_hands_won) to summaries.sumOf { it.handsWon }.toString(),
            stringResource(R.string.stats_hands_lost) to summaries.sumOf { it.handsLost }.toString(),
            stringResource(R.string.stats_hands_drawn) to summaries.sumOf { it.handsDrawn }.toString(),
            stringResource(R.string.stats_best_hand) to (summaries.maxOfOrNull { it.bestHand } ?: 0).toString(),
        )
    }
}

object ChiamataEntry : GameEntry {
    override val id = CHIAMATA_GAME_ID
    override val game = GameId.BRISCOLA_CHIAMATA
    override val title = ChiamataR.string.chiamata_name
    override val players = R.string.players_five
    override val description = R.string.chiamata_description
    override val fan = listOf(
        CardFace.Suited(Suit.COINS, Rank.ACE),
        CardFace.Suited(Suit.SWORDS, Rank.THREE),
        CardFace.Suited(Suit.CUPS, Rank.KING),
    )
    override val rulesTitle = ChiamataR.string.chiamata_rules_title

    override fun lesson(compositionId: String) = chiamataLesson(compositionId)

    override fun defaultSetup(deck: DeckChoice) = TableSetup(
        difficulty = 1,
        deckId = deck.id,
        players = ChiamataConfig.PLAYERS,
        config = ChiamataGame.encode(ChiamataConfig(compositionId = deck.compositionId)),
    )

    @Composable
    override fun SetupScreen(
        initial: TableSetup,
        deck: DeckChoice,
        canResume: Boolean,
        onBack: () -> Unit,
        onResume: () -> Unit,
        onRules: () -> Unit,
        onStart: (TableSetup) -> Unit,
    ) = ChiamataSetupScreen(initial, deck.name, deck.compositionId, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?,
        dependencies: TableDependencies,
        onExit: () -> Unit,
        onRematch: (TableSetup) -> Unit,
    ) {
        val model: ChiamataViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    ChiamataViewModel(dependencies.store, resumeOr(launch), pace = dependencies.pace)
                }
            },
        )
        val ui by model.table.collectAsStateWithLifecycle()
        NamedSeats(ui.names) {
            ChiamataTableScreen(
                model,
                dependencies.theme,
                dependencies.assistant,
                onExit,
                onRematch,
                handSort = ChiamataHandSort.ofKey(dependencies.chiamataHandSort),
                onHandSort = { dependencies.onChiamataHandSort(it.name) },
            )
        }
    }

    @Composable
    override fun SharedScreen(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit) {
        val model: ChiamataViewModel = sharedModel(session) {
            ChiamataViewModel(dependencies.store, null, pace = dependencies.pace, shared = session.table())
        }
        ChiamataTableScreen(
            model,
            dependencies.theme,
            false,
            onExit,
            { onRematch() },
            handSort = ChiamataHandSort.ofKey(dependencies.chiamataHandSort),
            onHandSort = { dependencies.onChiamataHandSort(it.name) },
        )
    }

    @Composable
    override fun RulesText() = ChiamataRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String =
        stringResource(R.string.resume_players, difficultyName(difficulty), saved.players)

    @Composable
    override fun statistics(results: List<ResultEntity>): List<Pair<String, String>> {
        val summaries = results.mapNotNull { decodeOrNull(ChiamataSummary.serializer(), it.detailsJson) }
        return listOf(
            stringResource(R.string.stats_hands_won) to summaries.sumOf { it.handsWon }.toString(),
            stringResource(R.string.stats_hands_lost) to summaries.sumOf { it.handsLost }.toString(),
            stringResource(R.string.stats_best_hand) to (summaries.maxOfOrNull { it.bestHand } ?: 0).toString(),
        )
    }
}

object TressetteEntry : GameEntry {
    override val id = TRESSETTE_GAME_ID
    override val game = GameId.TRESSETTE
    override val title = TressetteR.string.tressette_name
    override val players = R.string.players_four_or_two
    override val description = R.string.tressette_description
    override val fan = listOf(
        CardFace.Suited(Suit.SWORDS, Rank.TWO),
        CardFace.Suited(Suit.CUPS, Rank.THREE),
        CardFace.Suited(Suit.CLUBS, Rank.ACE),
    )
    override val rulesTitle = TressetteR.string.tressette_rules_title

    override fun lesson(compositionId: String) = tressetteLesson(compositionId)

    override fun defaultSetup(deck: DeckChoice) = TableSetup(
        difficulty = 1,
        deckId = deck.id,
        players = 4,
        config = TressetteGame.encode(TressetteConfig(compositionId = deck.compositionId)),
    )

    @Composable
    override fun SetupScreen(
        initial: TableSetup,
        deck: DeckChoice,
        canResume: Boolean,
        onBack: () -> Unit,
        onResume: () -> Unit,
        onRules: () -> Unit,
        onStart: (TableSetup) -> Unit,
    ) = TressetteSetupScreen(initial, deck.name, deck.compositionId, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?,
        dependencies: TableDependencies,
        onExit: () -> Unit,
        onRematch: (TableSetup) -> Unit,
    ) {
        val model: TressetteViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    TressetteViewModel(dependencies.store, resumeOr(launch), pace = dependencies.pace)
                }
            },
        )
        val ui by model.table.collectAsStateWithLifecycle()
        NamedSeats(ui.names) { TressetteTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch) }
    }

    @Composable
    override fun SharedScreen(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit) {
        val model: TressetteViewModel = sharedModel(session) {
            TressetteViewModel(dependencies.store, null, pace = dependencies.pace, shared = session.table())
        }
        TressetteTableScreen(model, dependencies.theme, false, onExit, { onRematch() })
    }

    @Composable
    override fun RulesText() = TressetteRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String =
        stringResource(R.string.resume_players, difficultyName(difficulty), saved.players)

    @Composable
    override fun statistics(results: List<ResultEntity>): List<Pair<String, String>> {
        val summaries = results.mapNotNull { decodeOrNull(TressetteSummary.serializer(), it.detailsJson) }
        return listOf(
            stringResource(R.string.stats_hands) to summaries.sumOf { it.hands }.toString(),
            stringResource(R.string.stats_napoletane) to summaries.sumOf { it.napoletane }.toString(),
            stringResource(R.string.stats_declaration_points) to summaries.sumOf { it.declarationPoints }.toString(),
            stringResource(R.string.stats_last_tricks) to summaries.sumOf { it.lastTricks }.toString(),
        )
    }
}

object SetteEntry : GameEntry {
    override val id = SETTE_GAME_ID
    override val game = GameId.SETTE_E_MEZZO
    override val title = SetteR.string.sette_name
    override val players = R.string.players_two_to_six
    override val description = R.string.sette_description
    override val fan = listOf(
        CardFace.Suited(Suit.CLUBS, Rank.JACK),
        CardFace.Suited(Suit.COINS, Rank.KING),
        CardFace.Suited(Suit.CUPS, Rank.SEVEN),
    )
    override val rulesTitle = SetteR.string.sette_rules_title

    override fun lesson(compositionId: String) = setteLesson(compositionId)

    override fun defaultSetup(deck: DeckChoice) = TableSetup(
        difficulty = 1,
        deckId = deck.id,
        players = 4,
        config = SetteGame.encode(SetteTableConfig(SetteConfig(players = 4, firstBanker = 0, compositionId = deck.compositionId))),
    )

    @Composable
    override fun SetupScreen(
        initial: TableSetup,
        deck: DeckChoice,
        canResume: Boolean,
        onBack: () -> Unit,
        onResume: () -> Unit,
        onRules: () -> Unit,
        onStart: (TableSetup) -> Unit,
    ) = SetteSetupScreen(initial, deck.name, deck.compositionId, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?,
        dependencies: TableDependencies,
        onExit: () -> Unit,
        onRematch: (TableSetup) -> Unit,
    ) {
        val model: SetteViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    SetteViewModel(dependencies.store, resumeOr(launch), pace = dependencies.pace)
                }
            },
        )
        val ui by model.table.collectAsStateWithLifecycle()
        NamedSeats(ui.names) { SetteTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch) }
    }

    @Composable
    override fun SharedScreen(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit) {
        val model: SetteViewModel = sharedModel(session) {
            SetteViewModel(dependencies.store, null, pace = dependencies.pace, shared = session.table())
        }
        SetteTableScreen(model, dependencies.theme, false, onExit, { onRematch() })
    }

    @Composable
    override fun RulesText() = SetteRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String =
        stringResource(R.string.resume_players, difficultyName(difficulty), saved.players)

    @Composable
    override fun statistics(results: List<ResultEntity>): List<Pair<String, String>> {
        val summaries = results.mapNotNull { decodeOrNull(SetteSummary.serializer(), it.detailsJson) }
        return listOf(
            stringResource(R.string.stats_hands) to summaries.sumOf { it.hands }.toString(),
            stringResource(R.string.stats_hands_banker) to summaries.sumOf { it.handsAsBanker }.toString(),
            stringResource(R.string.stats_reali) to summaries.sumOf { it.reali }.toString(),
            stringResource(R.string.stats_busts) to summaries.sumOf { it.busts }.toString(),
        )
    }
}

object ScalaEntry : GameEntry {
    override val id = SCALA_GAME_ID
    override val game = GameId.SCALA_QUARANTA
    override val title = ScalaR.string.scala_name
    override val players = R.string.players_two_to_four
    override val description = R.string.scala_description
    override val fan = listOf(
        CardFace.Suited(Suit.CUPS, Rank.JACK),
        CardFace.Suited(Suit.CUPS, Rank.QUEEN),
        CardFace.Suited(Suit.CUPS, Rank.KING),
    )
    override val rulesTitle = ScalaR.string.scala_rules_title

    override fun lesson(compositionId: String) = scalaLesson(compositionId)

    override fun defaultSetup(deck: DeckChoice) = TableSetup(
        difficulty = 1,
        deckId = deck.id,
        players = 2,
        config = ScalaGame.encode(ScalaConfig(players = 2)),
    )

    @Composable
    override fun SetupScreen(
        initial: TableSetup,
        deck: DeckChoice,
        canResume: Boolean,
        onBack: () -> Unit,
        onResume: () -> Unit,
        onRules: () -> Unit,
        onStart: (TableSetup) -> Unit,
    ) = ScalaSetupScreen(initial, deck.name, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?,
        dependencies: TableDependencies,
        onExit: () -> Unit,
        onRematch: (TableSetup) -> Unit,
    ) {
        val model: ScalaViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    ScalaViewModel(dependencies.store, resumeOr(launch), pace = dependencies.pace)
                }
            },
        )
        val ui by model.table.collectAsStateWithLifecycle()
        NamedSeats(ui.names) { ScalaTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch) }
    }

    @Composable
    override fun SharedScreen(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit) {
        val model: ScalaViewModel = sharedModel(session) {
            ScalaViewModel(dependencies.store, null, pace = dependencies.pace, shared = session.table())
        }
        ScalaTableScreen(model, dependencies.theme, false, onExit, { onRematch() })
    }

    @Composable
    override fun RulesText() = ScalaRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String =
        stringResource(R.string.resume_players, difficultyName(difficulty), saved.players)

    @Composable
    override fun statistics(results: List<ResultEntity>): List<Pair<String, String>> {
        val summaries = results.mapNotNull { decodeOrNull(ScalaSummary.serializer(), it.detailsJson) }
        return listOf(
            stringResource(R.string.stats_hands) to summaries.sumOf { it.hands }.toString(),
            stringResource(R.string.stats_closed) to summaries.sumOf { it.closed }.toString(),
            stringResource(R.string.stats_penalty) to summaries.sumOf { it.penalty }.toString(),
        )
    }
}

object BurracoEntry : GameEntry {
    override val id = BURRACO_GAME_ID
    override val game = GameId.BURRACO
    override val title = BurracoR.string.burraco_name
    override val players = R.string.players_four_or_two
    override val description = R.string.burraco_description
    override val fan = listOf(
        CardFace.Suited(Suit.SWORDS, Rank.SEVEN),
        CardFace.Suited(Suit.SWORDS, Rank.EIGHT),
        CardFace.Joker(0),
    )
    override val rulesTitle = BurracoR.string.burraco_rules_title

    override fun lesson(compositionId: String) = burracoLesson(compositionId)

    override fun defaultSetup(deck: DeckChoice) = TableSetup(
        difficulty = 1,
        deckId = deck.id,
        players = 4,
        config = BurracoGame.encode(BurracoConfig(players = 4)),
    )

    @Composable
    override fun SetupScreen(
        initial: TableSetup,
        deck: DeckChoice,
        canResume: Boolean,
        onBack: () -> Unit,
        onResume: () -> Unit,
        onRules: () -> Unit,
        onStart: (TableSetup) -> Unit,
    ) = BurracoSetupScreen(initial, deck.name, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?,
        dependencies: TableDependencies,
        onExit: () -> Unit,
        onRematch: (TableSetup) -> Unit,
    ) {
        val model: BurracoViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    BurracoViewModel(dependencies.store, resumeOr(launch), pace = dependencies.pace)
                }
            },
        )
        val ui by model.table.collectAsStateWithLifecycle()
        NamedSeats(ui.names) { BurracoTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch) }
    }

    @Composable
    override fun SharedScreen(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit) {
        val model: BurracoViewModel = sharedModel(session) {
            BurracoViewModel(dependencies.store, null, pace = dependencies.pace, shared = session.table())
        }
        BurracoTableScreen(model, dependencies.theme, false, onExit, { onRematch() })
    }

    @Composable
    override fun RulesText() = BurracoRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String =
        stringResource(R.string.resume_players, difficultyName(difficulty), saved.players)

    @Composable
    override fun statistics(results: List<ResultEntity>): List<Pair<String, String>> {
        val summaries = results.mapNotNull { decodeOrNull(BurracoSummary.serializer(), it.detailsJson) }
        return listOf(
            stringResource(R.string.stats_hands) to summaries.sumOf { it.hands }.toString(),
            stringResource(R.string.stats_closed) to summaries.sumOf { it.closed }.toString(),
            stringResource(R.string.stats_burraco_clean) to summaries.sumOf { it.clean }.toString(),
            stringResource(R.string.stats_burraco_other) to summaries.sumOf { it.semi + it.dirty }.toString(),
        )
    }
}

/** The two poker games: rules, names and card artwork differ. */
sealed class PokerEntry(
    private val table: PokerTableGame,
    private val variant: PokerVariant,
) : GameEntry {
    override val players = R.string.players_two_to_seven_poker

    override fun defaultSetup(deck: DeckChoice) = TableSetup(
        difficulty = 1,
        deckId = deck.id,
        players = PokerConfig.MAX_PLAYERS,
        config = table.encode(PokerConfig(variant, players = PokerConfig.MAX_PLAYERS, handLimit = 20)),
    )

    @Composable
    override fun SetupScreen(
        initial: TableSetup,
        deck: DeckChoice,
        canResume: Boolean,
        onBack: () -> Unit,
        onResume: () -> Unit,
        onRules: () -> Unit,
        onStart: (TableSetup) -> Unit,
    ) = PokerSetupScreen(table, initial, deck.name, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?,
        dependencies: TableDependencies,
        onExit: () -> Unit,
        onRematch: (TableSetup) -> Unit,
    ) {
        val model: PokerViewModel = viewModel(
            factory = viewModelFactory {
                initializer {
                    PokerViewModel(table, dependencies.store, resumeOr(launch), pace = dependencies.pace)
                }
            },
        )
        val ui by model.table.collectAsStateWithLifecycle()
        NamedSeats(ui.names) { PokerTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch) }
    }

    @Composable
    override fun SharedScreen(session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit) {
        val model: PokerViewModel = sharedModel(session) {
            PokerViewModel(table, dependencies.store, null, pace = dependencies.pace, shared = session.table())
        }
        PokerTableScreen(model, dependencies.theme, false, onExit, { onRematch() })
    }

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String =
        stringResource(R.string.resume_players, difficultyName(difficulty), saved.players)

    @Composable
    override fun statistics(results: List<ResultEntity>): List<Pair<String, String>> {
        val summaries = results.mapNotNull { decodeOrNull(PokerSummary.serializer(), it.detailsJson) }
        return listOf(
            stringResource(PokerR.string.poker_stats_hands) to summaries.sumOf { it.hands }.toString(),
            stringResource(PokerR.string.poker_stats_won) to summaries.sumOf { it.won }.toString(),
            stringResource(PokerR.string.poker_stats_showdowns) to summaries.sumOf { it.showdowns }.toString(),
            stringResource(PokerR.string.poker_stats_biggest) to (summaries.maxOfOrNull { it.biggest } ?: 0).toString(),
        )
    }
}

object TexasEntry : PokerEntry(TexasGame, PokerVariant.TEXAS) {
    override val id = TEXAS_GAME_ID
    override val game = GameId.TEXAS
    override val title = PokerR.string.poker_texas_name
    override val description = R.string.texas_description
    override val fan = listOf(
        CardFace.Suited(Suit.SWORDS, Rank.ACE),
        CardFace.Suited(Suit.SWORDS, Rank.KING),
        CardFace.Suited(Suit.CUPS, Rank.TEN),
    )
    override val rulesTitle = PokerR.string.poker_texas_rules_title

    override fun lesson(compositionId: String) = texasLesson(compositionId)

    @Composable
    override fun RulesText() = TexasRulesText()
}

object ItalianPokerEntry : PokerEntry(ItalianGame, PokerVariant.ITALIAN) {
    override val id = POKER_GAME_ID
    override val game = GameId.POKER_ITALIANO
    override val title = PokerR.string.poker_italian_name
    override val description = R.string.poker_description
    override val fan = listOf(
        CardFace.Suited(Suit.CUPS, Rank.QUEEN),
        CardFace.Suited(Suit.COINS, Rank.QUEEN),
        CardFace.Suited(Suit.CLUBS, Rank.QUEEN),
    )
    override val rulesTitle = PokerR.string.poker_italian_rules_title

    override fun lesson(compositionId: String) = italianPokerLesson(compositionId)

    @Composable
    override fun RulesText() = ItalianPokerRulesText()
}

/** One view model for each shared table the app sits at. */
@Composable
private inline fun <reified M : androidx.lifecycle.ViewModel> sharedModel(session: TableSession<*, *, *, *>, crossinline create: () -> M): M =
    viewModel(key = "online-${session.id}", factory = viewModelFactory { initializer { create() } })

/** After the system has killed the process, a "new" game that was already created must be resumed, not restarted. */
internal fun androidx.lifecycle.viewmodel.CreationExtras.resumeOr(launch: TableSetup?): TableSetup? {
    val handle = createSavedStateHandle()
    val started = handle.get<Boolean>(STARTED) == true
    handle[STARTED] = true
    return if (started) null else launch
}

private fun <T> decodeOrNull(serializer: kotlinx.serialization.KSerializer<T>, text: String): T? = try {
    Json.decodeFromString(serializer, text)
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

/** The games on the shared table, in home screen order. Scopa has its own screens. */
val GAME_CATALOG: List<GameEntry> =
    listOf(BriscolaEntry, ChiamataEntry, TressetteEntry, SetteEntry, ScalaEntry, BurracoEntry, ItalianPokerEntry, TexasEntry,
        MahjongEntry, MercanteEntry, DamaEntry, ScacchiEntry, BackgammonEntry)

fun gameEntry(id: String): GameEntry? = GAME_CATALOG.firstOrNull { it.id == id }
