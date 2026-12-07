package io.github.lwb89dev.circolo.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.feature.online.TableSession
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
import io.github.lwb89dev.circolo.mahjong.R as MahjongR
import io.github.lwb89dev.circolo.mercante.R as MercanteR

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
