package io.github.lwb89dev.circolo.app

import io.github.lwb89dev.circolo.account.KeystoreSecretBox
import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.backgammon.BackgammonConfig
import io.github.lwb89dev.circolo.backgammon.BackgammonEvent
import io.github.lwb89dev.circolo.backgammon.BackgammonGame
import io.github.lwb89dev.circolo.backgammon.BackgammonView
import io.github.lwb89dev.circolo.briscola.BriscolaEvent
import io.github.lwb89dev.circolo.dama.DamaConfig
import io.github.lwb89dev.circolo.dama.DamaEvent
import io.github.lwb89dev.circolo.dama.DamaGame
import io.github.lwb89dev.circolo.dama.DamaView
import io.github.lwb89dev.circolo.scacchi.ScacchiConfig
import io.github.lwb89dev.circolo.scacchi.ScacchiEvent
import io.github.lwb89dev.circolo.scacchi.ScacchiGame
import io.github.lwb89dev.circolo.scacchi.ScacchiView
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.briscola.ui.BriscolaGame
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.ui.BurracoGame
import io.github.lwb89dev.circolo.chiamata.ChiamataEvent
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataGame
import io.github.lwb89dev.circolo.feature.online.OnlineSpec
import io.github.lwb89dev.circolo.feature.online.TableVault
import io.github.lwb89dev.circolo.mahjong.MahjongConfig
import io.github.lwb89dev.circolo.mahjong.MahjongEvent
import io.github.lwb89dev.circolo.mahjong.MahjongGame
import io.github.lwb89dev.circolo.mahjong.MahjongView
import io.github.lwb89dev.circolo.mercante.MercanteConfig
import io.github.lwb89dev.circolo.mercante.MercanteEvent
import io.github.lwb89dev.circolo.mercante.MercanteGame
import io.github.lwb89dev.circolo.mercante.MercanteView
import io.github.lwb89dev.circolo.multiplayer.OnlineGame
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.ui.ItalianGame
import io.github.lwb89dev.circolo.poker.ui.TexasGame
import io.github.lwb89dev.circolo.scala40.ScalaEvent
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ui.ScalaGame
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ScopaEvent
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.scopa.ai.ScopaAgents
import io.github.lwb89dev.circolo.scopa.ui.SCOPA_GAME_ID
import io.github.lwb89dev.circolo.setteemezzo.SetteEvent
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteGame
import io.github.lwb89dev.circolo.table.TableGame
import io.github.lwb89dev.circolo.tressette.TressetteEvent
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.ui.TressetteGame
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private fun <S : Any, A : Any, E : Any, O : Any> online(
    game: TableGame<S, A, E, O>,
    events: KSerializer<E>,
    observations: KSerializer<O>,
): OnlineSpec<S, A, E, O> = OnlineSpec(
    gameId = game.gameId,
    game = OnlineGame(game.rules, game.actionSerializer, events, observations),
    prepare = game::prepareSharedConfig,
    initialState = game::initialState,
    computer = game::opponent,
)

/** Scopa has no [TableGame]: its table is its own. */
private val scopa = OnlineSpec(
    gameId = SCOPA_GAME_ID,
    game = OnlineGame(ScopaRules, ScopaAction.serializer(), ScopaEvent.serializer(), ScopaObservation.serializer()),
    prepare = { config: JsonElement, random: Long ->
        val chosen = Json.decodeFromJsonElement(ScopaConfig.serializer(), config)
        val dealer = (random.ushr(1) % chosen.players).toInt()
        Json.encodeToJsonElement(ScopaConfig.serializer(), chosen.copy(firstDealer = dealer))
    },
    initialState = { ScopaRules.newGame(Json.decodeFromJsonElement(ScopaConfig.serializer(), it)) },
    computer = { level ->
        val agent = ScopaAgents.of(Difficulty.ofLevel(level))
        Agent<ScopaObservation, ScopaAction> { observation, budget, random -> agent.decide(observation, budget, random) }
    },
)

/** Every game of the app, as it is played with other people. */
val ONLINE_GAMES: List<OnlineSpec<*, *, *, *>> = listOf(
    scopa,
    online(BriscolaGame, BriscolaEvent.serializer(), BriscolaObservation.serializer()),
    online(TressetteGame, TressetteEvent.serializer(), TressetteObservation.serializer()),
    online(SetteGame, SetteEvent.serializer(), SetteObservation.serializer()),
    online(ScalaGame, ScalaEvent.serializer(), ScalaObservation.serializer()),
    online(BurracoGame, BurracoEvent.serializer(), BurracoObservation.serializer()),
    online(ChiamataGame, ChiamataEvent.serializer(), ChiamataObservation.serializer()),
    online(ItalianGame, PokerEvent.serializer(), PokerObservation.serializer()),
    online(TexasGame, PokerEvent.serializer(), PokerObservation.serializer()),
    OnlineSpec(
        gameId = MahjongGame.gameId,
        game = OnlineGame(
            MahjongGame.rules, MahjongGame.actionSerializer, MahjongEvent.serializer(), MahjongView.serializer(),
            actionsNameSeat = false,
        ),
        prepare = MahjongGame::prepareConfig,
        initialState = MahjongGame::initialState,
        computer = MahjongGame::opponent,
        publicConfig = { MahjongGame.encode(MahjongConfig(variant = it.variant)) },
        nearbyOnly = true,
    ),
    OnlineSpec(
        gameId = MercanteGame.gameId,
        game = OnlineGame(
            MercanteGame.rules, MercanteGame.actionSerializer, MercanteEvent.serializer(), MercanteView.serializer(),
            actionsNameSeat = false,
        ),
        prepare = { config, random ->
            MercanteGame.encode(MercanteGame.decode(config).copy(seed = random, allowBotTrades = false))
        },
        initialState = MercanteGame::initialState,
        computer = MercanteGame::opponent,
        publicConfig = { MercanteGame.encode(MercanteConfig(players = it.hands.size, allowBotTrades = false)) },
        nearbyOnly = true,
    ),
    OnlineSpec(
        gameId = DamaGame.gameId,
        game = OnlineGame(
            DamaGame.rules, DamaGame.actionSerializer, DamaEvent.serializer(), DamaView.serializer(),
            actionsNameSeat = false,
        ),
        prepare = DamaGame::prepareSharedConfig,
        initialState = DamaGame::initialState,
        computer = DamaGame::opponent,
        publicConfig = { DamaGame.encode(DamaConfig(boardStyle = it.boardStyle, humanWhite = it.humanWhite)) },
        nearbyOnly = true,
    ),
    OnlineSpec(
        gameId = ScacchiGame.gameId,
        game = OnlineGame(
            ScacchiGame.rules, ScacchiGame.actionSerializer, ScacchiEvent.serializer(), ScacchiView.serializer(),
            actionsNameSeat = false,
        ),
        prepare = ScacchiGame::prepareSharedConfig,
        initialState = ScacchiGame::initialState,
        computer = ScacchiGame::opponent,
        publicConfig = { ScacchiGame.encode(ScacchiConfig(boardStyle = it.boardStyle, humanWhite = it.humanWhite)) },
        nearbyOnly = true,
    ),
    OnlineSpec(
        gameId = BackgammonGame.gameId,
        game = OnlineGame(
            BackgammonGame.rules, BackgammonGame.actionSerializer, BackgammonEvent.serializer(), BackgammonView.serializer(),
            actionsNameSeat = false,
        ),
        prepare = BackgammonGame::prepareConfig,
        initialState = BackgammonGame::initialState,
        computer = BackgammonGame::opponent,
        publicConfig = { BackgammonGame.encode(BackgammonConfig(boardStyle = it.boardStyle, targetPoints = it.targetPoints)) },
        nearbyOnly = true,
    ),
)

/** The kept table, which holds the deck, is encrypted with a key of its own. */
class KeystoreVault : TableVault {
    private val box = KeystoreSecretBox("circolo.table")

    override fun seal(plain: String): String = box.seal(plain)

    override fun open(sealed: String): String? = box.open(sealed)
}
