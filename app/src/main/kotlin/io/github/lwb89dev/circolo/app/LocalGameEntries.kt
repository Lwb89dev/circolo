package io.github.lwb89dev.circolo.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lwb89dev.circolo.backgammon.BACKGAMMON_GAME_ID
import io.github.lwb89dev.circolo.backgammon.BackgammonConfig
import io.github.lwb89dev.circolo.backgammon.BackgammonFan
import io.github.lwb89dev.circolo.backgammon.BackgammonGame
import io.github.lwb89dev.circolo.backgammon.BackgammonRulesText
import io.github.lwb89dev.circolo.backgammon.BackgammonSetupScreen
import io.github.lwb89dev.circolo.backgammon.BackgammonTableScreen
import io.github.lwb89dev.circolo.backgammon.BackgammonViewModel
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.dama.DAMA_GAME_ID
import io.github.lwb89dev.circolo.dama.DamaConfig
import io.github.lwb89dev.circolo.dama.DamaFan
import io.github.lwb89dev.circolo.dama.DamaGame
import io.github.lwb89dev.circolo.dama.DamaRulesText
import io.github.lwb89dev.circolo.dama.DamaSetupScreen
import io.github.lwb89dev.circolo.dama.DamaTableScreen
import io.github.lwb89dev.circolo.dama.DamaViewModel
import io.github.lwb89dev.circolo.feature.online.TableSession
import io.github.lwb89dev.circolo.scacchi.SCACCHI_GAME_ID
import io.github.lwb89dev.circolo.scacchi.ScacchiConfig
import io.github.lwb89dev.circolo.scacchi.ScacchiFan
import io.github.lwb89dev.circolo.scacchi.ScacchiGame
import io.github.lwb89dev.circolo.scacchi.ScacchiRulesText
import io.github.lwb89dev.circolo.scacchi.ScacchiSetupScreen
import io.github.lwb89dev.circolo.scacchi.ScacchiTableScreen
import io.github.lwb89dev.circolo.scacchi.ScacchiViewModel
import io.github.lwb89dev.circolo.table.difficultyName
import io.github.lwb89dev.circolo.mahjong.MAHJONG_GAME_ID
import io.github.lwb89dev.circolo.mahjong.MahjongConfig
import io.github.lwb89dev.circolo.mahjong.MahjongFan
import io.github.lwb89dev.circolo.mahjong.MahjongGame
import io.github.lwb89dev.circolo.mahjong.MahjongRulesText
import io.github.lwb89dev.circolo.mahjong.MahjongSetupScreen
import io.github.lwb89dev.circolo.mahjong.MahjongTableScreen
import io.github.lwb89dev.circolo.mahjong.MahjongViewModel
import io.github.lwb89dev.circolo.mahjong.mahjongVariantName
import io.github.lwb89dev.circolo.mercante.MERCANTE_GAME_ID
import io.github.lwb89dev.circolo.mercante.MercanteConfig
import io.github.lwb89dev.circolo.mercante.MercanteFan
import io.github.lwb89dev.circolo.mercante.MercanteGame
import io.github.lwb89dev.circolo.mercante.MercanteRulesText
import io.github.lwb89dev.circolo.mercante.MercanteSetupScreen
import io.github.lwb89dev.circolo.mercante.MercanteTableScreen
import io.github.lwb89dev.circolo.mercante.MercanteViewModel
import io.github.lwb89dev.circolo.persistence.ResultEntity
import io.github.lwb89dev.circolo.table.LessonStep
import io.github.lwb89dev.circolo.table.SavedTable
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.backgammon.R as BackgammonR
import io.github.lwb89dev.circolo.dama.R as DamaR
import io.github.lwb89dev.circolo.mahjong.R as MahjongR
import io.github.lwb89dev.circolo.mercante.R as MercanteR
import io.github.lwb89dev.circolo.scacchi.R as ScacchiR

/** Games with their own playing pieces. */
internal abstract class LocalGameEntry : GameEntry {
    final override val game = null
    final override val fan = emptyList<CardFace>()
    final override fun lesson(compositionId: String) = emptyList<LessonStep>()

    @Composable
    final override fun statistics(results: List<ResultEntity>) = emptyList<Pair<String, String>>()
}

internal object MahjongEntry : LocalGameEntry() {
    override val id = MAHJONG_GAME_ID
    override val title = MahjongR.string.mahjong_title
    override val players = MahjongR.string.mahjong_players
    override val description = MahjongR.string.mahjong_description
    override val rulesTitle = title
    override val customFan: @Composable () -> Unit = { MahjongFan() }

    override fun defaultSetup(deck: DeckChoice) = TableSetup(3, id, 4, MahjongGame.encode(MahjongConfig()))

    @Composable
    override fun SetupScreen(
        initial: TableSetup, deck: DeckChoice, canResume: Boolean, onBack: () -> Unit, onResume: () -> Unit,
        onRules: () -> Unit, onStart: (TableSetup) -> Unit,
    ) = MahjongSetupScreen(initial, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?, dependencies: TableDependencies, onExit: () -> Unit, onRematch: (TableSetup) -> Unit,
    ) {
        val model: MahjongViewModel = viewModel(factory = viewModelFactory {
            initializer { MahjongViewModel(dependencies.store, resumeOr(launch), dependencies.pace) }
        })
        MahjongTableScreen(model, dependencies.theme, onExit, onRematch)
    }

    @Composable
    override fun SharedScreen(
        session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit,
    ) {
        val model: MahjongViewModel = viewModel(key = "nearby-${session.id}", factory = viewModelFactory {
            initializer { MahjongViewModel(dependencies.store, null, dependencies.pace, session.table()) }
        })
        MahjongTableScreen(model, dependencies.theme, onExit) { onRematch() }
    }

    @Composable
    override fun RulesText() = MahjongRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int) = mahjongVariantName(MahjongGame.decode(saved.config).variant)
}

internal object MercanteEntry : LocalGameEntry() {
    override val id = MERCANTE_GAME_ID
    override val title = MercanteR.string.mercante_title
    override val players = MercanteR.string.mercante_players
    override val description = MercanteR.string.mercante_description
    override val rulesTitle = title
    override val customFan: @Composable () -> Unit = { MercanteFan() }

    override fun defaultSetup(deck: DeckChoice) = TableSetup(3, id, 4, MercanteGame.encode(MercanteConfig()))

    @Composable
    override fun SetupScreen(
        initial: TableSetup, deck: DeckChoice, canResume: Boolean, onBack: () -> Unit, onResume: () -> Unit,
        onRules: () -> Unit, onStart: (TableSetup) -> Unit,
    ) = MercanteSetupScreen(initial, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?, dependencies: TableDependencies, onExit: () -> Unit, onRematch: (TableSetup) -> Unit,
    ) {
        val model: MercanteViewModel = viewModel(factory = viewModelFactory {
            initializer { MercanteViewModel(dependencies.store, resumeOr(launch), dependencies.pace) }
        })
        MercanteTableScreen(model, dependencies.theme, onExit, onRematch)
    }

    @Composable
    override fun SharedScreen(
        session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit,
    ) {
        val model: MercanteViewModel = viewModel(key = "nearby-${session.id}", factory = viewModelFactory {
            initializer { MercanteViewModel(dependencies.store, null, dependencies.pace, session.table()) }
        })
        MercanteTableScreen(model, dependencies.theme, onExit) { onRematch() }
    }

    @Composable
    override fun RulesText() = MercanteRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int) = stringResource(MercanteR.string.mercante_player_count, saved.players)
}

internal object DamaEntry : LocalGameEntry() {
    override val id = DAMA_GAME_ID
    override val title = DamaR.string.dama_title
    override val players = DamaR.string.dama_players
    override val description = DamaR.string.dama_description
    override val rulesTitle = DamaR.string.dama_rules_title
    override val customFan: @Composable () -> Unit = { DamaFan() }

    override fun defaultSetup(deck: DeckChoice) = TableSetup(3, id, 2, DamaGame.encode(DamaConfig()))

    @Composable
    override fun SetupScreen(
        initial: TableSetup, deck: DeckChoice, canResume: Boolean, onBack: () -> Unit, onResume: () -> Unit,
        onRules: () -> Unit, onStart: (TableSetup) -> Unit,
    ) = DamaSetupScreen(initial, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?, dependencies: TableDependencies, onExit: () -> Unit, onRematch: (TableSetup) -> Unit,
    ) {
        val model: DamaViewModel = viewModel(factory = viewModelFactory {
            initializer { DamaViewModel(dependencies.store, resumeOr(launch), dependencies.pace) }
        })
        DamaTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch)
    }

    @Composable
    override fun SharedScreen(
        session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit,
    ) {
        val model: DamaViewModel = viewModel(key = "nearby-${session.id}", factory = viewModelFactory {
            initializer { DamaViewModel(dependencies.store, null, dependencies.pace, session.table()) }
        })
        DamaTableScreen(model, dependencies.theme, false, onExit) { onRematch() }
    }

    @Composable
    override fun RulesText() = DamaRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String {
        val style = stringResource(DamaGame.decode(saved.config).boardStyle.titleRes)
        return "${difficultyName(difficulty.coerceIn(1, 7))} · $style"
    }
}

internal object ScacchiEntry : LocalGameEntry() {
    override val id = SCACCHI_GAME_ID
    override val title = ScacchiR.string.scacchi_title
    override val players = ScacchiR.string.scacchi_players
    override val description = ScacchiR.string.scacchi_description
    override val rulesTitle = ScacchiR.string.scacchi_rules_title
    override val customFan: @Composable () -> Unit = { ScacchiFan() }

    override fun defaultSetup(deck: DeckChoice) = TableSetup(3, id, 2, ScacchiGame.encode(ScacchiConfig()))

    @Composable
    override fun SetupScreen(
        initial: TableSetup, deck: DeckChoice, canResume: Boolean, onBack: () -> Unit, onResume: () -> Unit,
        onRules: () -> Unit, onStart: (TableSetup) -> Unit,
    ) = ScacchiSetupScreen(initial, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?, dependencies: TableDependencies, onExit: () -> Unit, onRematch: (TableSetup) -> Unit,
    ) {
        val model: ScacchiViewModel = viewModel(factory = viewModelFactory {
            initializer { ScacchiViewModel(dependencies.store, resumeOr(launch), dependencies.pace) }
        })
        ScacchiTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch)
    }

    @Composable
    override fun SharedScreen(
        session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit,
    ) {
        val model: ScacchiViewModel = viewModel(key = "nearby-${session.id}", factory = viewModelFactory {
            initializer { ScacchiViewModel(dependencies.store, null, dependencies.pace, session.table()) }
        })
        ScacchiTableScreen(model, dependencies.theme, false, onExit) { onRematch() }
    }

    @Composable
    override fun RulesText() = ScacchiRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String {
        val style = stringResource(ScacchiGame.decode(saved.config).boardStyle.titleRes)
        return "${difficultyName(difficulty.coerceIn(1, 7))} · $style"
    }
}

internal object BackgammonEntry : LocalGameEntry() {
    override val id = BACKGAMMON_GAME_ID
    override val title = BackgammonR.string.backgammon_title
    override val players = BackgammonR.string.backgammon_players
    override val description = BackgammonR.string.backgammon_description
    override val rulesTitle = BackgammonR.string.backgammon_rules_title
    override val customFan: @Composable () -> Unit = { BackgammonFan() }

    override fun defaultSetup(deck: DeckChoice) = TableSetup(3, id, 2, BackgammonGame.encode(BackgammonConfig()))

    @Composable
    override fun SetupScreen(
        initial: TableSetup, deck: DeckChoice, canResume: Boolean, onBack: () -> Unit, onResume: () -> Unit,
        onRules: () -> Unit, onStart: (TableSetup) -> Unit,
    ) = BackgammonSetupScreen(initial, canResume, onBack, onResume, onRules, onStart)

    @Composable
    override fun TableScreen(
        launch: TableSetup?, dependencies: TableDependencies, onExit: () -> Unit, onRematch: (TableSetup) -> Unit,
    ) {
        val model: BackgammonViewModel = viewModel(factory = viewModelFactory {
            initializer { BackgammonViewModel(dependencies.store, resumeOr(launch), dependencies.pace) }
        })
        BackgammonTableScreen(model, dependencies.theme, dependencies.assistant, onExit, onRematch)
    }

    @Composable
    override fun SharedScreen(
        session: TableSession<*, *, *, *>, dependencies: TableDependencies, onExit: () -> Unit, onRematch: () -> Unit,
    ) {
        val model: BackgammonViewModel = viewModel(key = "nearby-${session.id}", factory = viewModelFactory {
            initializer { BackgammonViewModel(dependencies.store, null, dependencies.pace, session.table()) }
        })
        BackgammonTableScreen(model, dependencies.theme, false, onExit) { onRematch() }
    }

    @Composable
    override fun RulesText() = BackgammonRulesText()

    @Composable
    override fun resumeDetail(saved: SavedTable, difficulty: Int): String {
        val style = stringResource(BackgammonGame.decode(saved.config).boardStyle.titleRes)
        return "${difficultyName(difficulty.coerceIn(1, 7))} · $style"
    }
}
