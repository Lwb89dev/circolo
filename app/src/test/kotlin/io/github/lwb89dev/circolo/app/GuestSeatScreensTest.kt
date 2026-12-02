package io.github.lwb89dev.circolo.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaEvent
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.briscola.ui.BriscolaGame
import io.github.lwb89dev.circolo.briscola.ui.BriscolaTableScreen
import io.github.lwb89dev.circolo.briscola.ui.BriscolaViewModel
import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.ui.BurracoGame
import io.github.lwb89dev.circolo.burraco.ui.BurracoTableScreen
import io.github.lwb89dev.circolo.burraco.ui.BurracoViewModel
import io.github.lwb89dev.circolo.chiamata.ChiamataAction
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.chiamata.ChiamataEvent
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataGame
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataTableScreen
import io.github.lwb89dev.circolo.chiamata.ui.ChiamataViewModel
import io.github.lwb89dev.circolo.design.CircoloTheme
import io.github.lwb89dev.circolo.design.DeckLibrary
import io.github.lwb89dev.circolo.design.LocalDeckLibrary
import io.github.lwb89dev.circolo.design.Presentation
import io.github.lwb89dev.circolo.design.TableTheme
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.github.lwb89dev.circolo.feature.online.OnlineSpec
import io.github.lwb89dev.circolo.persistence.CircoloDatabase
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.ui.ItalianGame
import io.github.lwb89dev.circolo.poker.ui.PokerTableScreen
import io.github.lwb89dev.circolo.poker.ui.PokerViewModel
import io.github.lwb89dev.circolo.poker.ui.TexasGame
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaEvent
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ui.ScalaGame
import io.github.lwb89dev.circolo.scala40.ui.ScalaTableScreen
import io.github.lwb89dev.circolo.scala40.ui.ScalaViewModel
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaEvent
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ui.ScopaSetup
import io.github.lwb89dev.circolo.scopa.ui.ScopaTableScreen
import io.github.lwb89dev.circolo.scopa.ui.ScopaTableViewModel
import io.github.lwb89dev.circolo.scopa.ui.TableOptions
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.SetteEvent
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteGame
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteTableConfig
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteTableScreen
import io.github.lwb89dev.circolo.setteemezzo.ui.SetteViewModel
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.SharedRole
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.SharedUpdate
import io.github.lwb89dev.circolo.table.TableSeats
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.TressetteEvent
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.ui.TressetteGame
import io.github.lwb89dev.circolo.tressette.ui.TressetteTableScreen
import io.github.lwb89dev.circolo.tressette.ui.TressetteViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A table that runs in the test: whoever's turn it is moves, and the seat watched sees each state. */
private class Rehearsal<S : Any, A : Any, E : Any, O : Any>(
    private val spec: OnlineSpec<S, A, E, O>,
    override val setup: TableSetup,
    override val me: Int,
) : SharedTable<A, E, O> {
    private val match = Match(spec.game.rules, spec.initialState(spec.prepare(setup.config, 7)))
    private val deck = SeededDeckAuthority(11)
    private val random = SplitMix64(13)
    private val computer = spec.computer(1)
    private val states = MutableSharedFlow<SharedUpdate<E, O>>(replay = 1, extraBufferCapacity = 4_096)
    override val updates: Flow<SharedUpdate<E, O>> = states
    private var seq = 0

    val over: Boolean get() = match.actor == Actor.Nobody

    init {
        emit(null, emptyList())
    }

    private fun emit(by: Int?, events: List<E>) {
        states.tryEmit(
            SharedUpdate.Step(
                0, seq++, by, events, spec.game.rules.observe(match.state, me),
                (match.actor as? Actor.Player)?.seat, over,
            ),
        )
    }

    fun advance() {
        when (val actor = match.actor) {
            Actor.Dealer -> emit(null, (match.dealWith(deck) as Outcome.Accepted).events)
            is Actor.Player -> {
                val action = computer.decide(spec.game.rules.observe(match.state, actor.seat), ThinkingBudget(effort = 0.05), random)
                emit(actor.seat, (match.submit(action) as Outcome.Accepted).events)
            }
            Actor.Nobody -> Unit
        }
    }

    override suspend fun submit(action: A): String? = null

    override suspend fun leave() = Unit
}

/** Every game's table drawn from a seat other than the first one, as a guest sees it, for a whole game. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GuestSeatScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val store by lazy { GameStore(CircoloDatabase.open(ApplicationProvider.getApplicationContext())) }
    private val library by lazy { DeckLibrary(ApplicationProvider.getApplicationContext()) }

    @Suppress("UNCHECKED_CAST")
    private fun <S : Any, A : Any, E : Any, O : Any> rehearsal(gameId: String, setup: TableSetup, me: Int) =
        Rehearsal(ONLINE_GAMES.first { it.gameId == gameId } as OnlineSpec<S, A, E, O>, setup, me)

    private fun setup(players: Int, config: JsonElement, deck: String = "napoletane") =
        TableSetup(difficulty = 1, deckId = deck, players = players, config = config)

    /** Plays the rehearsed game through, closing the summaries, and checks the table stays drawn. */
    private fun play(
        game: Rehearsal<*, *, *, *>,
        tableTag: String,
        proceed: () -> Unit,
        pausing: () -> Boolean,
        /** What the screen believes: how it saw the game end, and how many summaries it showed. */
        finished: () -> Boolean,
        content: @Composable () -> Unit,
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CircoloTheme(Presentation(reducedMotion = true)) {
                CompositionLocalProvider(
                    LocalDeckLibrary provides library,
                    LocalTableSeats provides TableSeats(game.me, listOf("Anna", "Bruno", "Carla", "Dario", "Elena", "Fabio", "Gina"), SharedRole.GUEST),
                    content = content,
                )
            }
        }
        var steps = 0
        while (!game.over) {
            check(steps++ < 3_000) { "$tableTag never ended" }
            game.advance()
            // Drawing every state of long games would take minutes: a good sample of them, and every pause.
            if (steps % 3 == 0 || pausing()) {
                compose.mainClock.advanceTimeBy(64)
                compose.waitForIdle()
            }
            if (pausing()) proceed()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        assertTrue("the screen never saw the end of $tableTag", finished())
        assertTrue(compose.onAllNodesWithTag(tableTag).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun briscola() {
        val game = rehearsal<Any, BriscolaAction, BriscolaEvent, BriscolaObservation>(
            BriscolaGame.gameId, setup(4, BriscolaGame.encode(BriscolaConfig(players = 4))), me = 3,
        )
        val model = BriscolaViewModel(store, null, pace = { 0L }, shared = game)
        play(game, "briscola-table", model::proceed, { model.table.value.pause != null && !model.table.value.finished }, { model.table.value.finished }) {
            BriscolaTableScreen(model, TableTheme.CIRCOLO, false, {}, {})
        }
    }

    @Test
    fun briscolaChiamata() {
        val config = ChiamataGame.encode(ChiamataConfig(hands = 2))
        val game = rehearsal<Any, ChiamataAction, ChiamataEvent, ChiamataObservation>(ChiamataGame.gameId, setup(5, config), me = 3)
        val model = ChiamataViewModel(store, null, pace = { 0L }, shared = game)
        play(game, "chiamata-table", model::proceed, { model.table.value.pause != null && !model.table.value.finished }, { model.table.value.finished }) {
            ChiamataTableScreen(model, TableTheme.CIRCOLO, false, {}, {})
        }
    }

    @Test
    fun tressette() {
        val game = rehearsal<Any, TressetteAction, TressetteEvent, TressetteObservation>(
            TressetteGame.gameId, setup(4, TressetteGame.encode(TressetteConfig(targetScore = 11))), me = 1,
        )
        val model = TressetteViewModel(store, null, pace = { 0L }, shared = game)
        play(game, "tressette-table", model::proceed, { model.table.value.pause != null && !model.table.value.finished }, { model.table.value.finished }) {
            TressetteTableScreen(model, TableTheme.CIRCOLO, false, {}, {})
        }
    }

    @Test
    fun setteEMezzo() {
        val config = SetteGame.encode(SetteTableConfig(SetteConfig(players = 5, firstBanker = 0, hands = 2)))
        val game = rehearsal<Any, SetteAction, SetteEvent, SetteObservation>(SetteGame.gameId, setup(5, config), me = 3)
        val model = SetteViewModel(store, null, pace = { 0L }, shared = game)
        play(game, "sette-table", model::proceed, { model.table.value.pause != null && !model.table.value.finished }, { model.table.value.finished }) {
            SetteTableScreen(model, TableTheme.CIRCOLO, false, {}, {})
        }
    }

    @Test
    fun scalaQuaranta() {
        val config = ScalaGame.encode(ScalaConfig(players = 3, targetScore = 41))
        val game = rehearsal<Any, ScalaAction, ScalaEvent, ScalaObservation>(ScalaGame.gameId, setup(3, config, "francesi"), me = 2)
        val model = ScalaViewModel(store, null, pace = { 0L }, shared = game)
        play(game, "scala-table", model::proceed, { model.table.value.pause != null && !model.table.value.finished }, { model.table.value.finished }) {
            ScalaTableScreen(model, TableTheme.CIRCOLO, false, {}, {})
        }
    }

    @Test
    fun burracoInPairs() {
        val config = BurracoGame.encode(BurracoConfig(players = 4, targetScore = 100))
        val game = rehearsal<Any, BurracoAction, BurracoEvent, BurracoObservation>(BurracoGame.gameId, setup(4, config, "francesi"), me = 1)
        val model = BurracoViewModel(store, null, pace = { 0L }, shared = game)
        play(game, "burraco-table", model::proceed, { model.table.value.pause != null && !model.table.value.finished }, { model.table.value.finished }) {
            BurracoTableScreen(model, TableTheme.CIRCOLO, false, {}, {})
        }
    }

    @Test
    fun texasForSeven() {
        val config = TexasGame.encode(PokerConfig(PokerVariant.TEXAS, players = 7, handLimit = 4))
        val game = rehearsal<Any, PokerAction, PokerEvent, PokerObservation>(TexasGame.gameId, setup(7, config, "francesi"), me = 4)
        val model = PokerViewModel(TexasGame, store, null, pace = { 0L }, shared = game)
        play(game, "poker-table", model::proceed, { model.table.value.pause != null && !model.table.value.finished }, { model.table.value.finished }) {
            PokerTableScreen(model, TableTheme.CIRCOLO, false, {}, {})
        }
    }

    @Test
    fun italianPokerForFive() {
        val config = ItalianGame.encode(PokerConfig(PokerVariant.ITALIAN, players = 5, handLimit = 3))
        val game = rehearsal<Any, PokerAction, PokerEvent, PokerObservation>(ItalianGame.gameId, setup(5, config, "francesi"), me = 2)
        val model = PokerViewModel(ItalianGame, store, null, pace = { 0L }, shared = game)
        play(game, "poker-table", model::proceed, { model.table.value.pause != null && !model.table.value.finished }, { model.table.value.finished }) {
            PokerTableScreen(model, TableTheme.CIRCOLO, false, {}, {})
        }
    }

    /** A screen opened on a game that is already over still offers the count, and with it the rematch. */
    @Test
    fun aFinishedTableTakenUpAgainShowsItsCount() {
        val game = rehearsal<Any, BriscolaAction, BriscolaEvent, BriscolaObservation>(
            BriscolaGame.gameId, setup(2, BriscolaGame.encode(BriscolaConfig())), me = 1,
        )
        while (!game.over) game.advance()
        // Only the last state reaches whoever arrives now.
        val model = BriscolaViewModel(store, null, pace = { 0L }, shared = game)
        compose.setContent {
            CircoloTheme(Presentation(reducedMotion = true)) {
                CompositionLocalProvider(
                    LocalDeckLibrary provides library,
                    LocalTableSeats provides TableSeats(1, listOf("Anna", null), SharedRole.HOST),
                ) { BriscolaTableScreen(model, TableTheme.CIRCOLO, false, {}, {}) }
            }
        }
        compose.waitForIdle()

        assertTrue(model.table.value.finished)
        assertTrue(compose.onAllNodesWithTag("round-dialog").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun scopaInPairs() {
        val game = rehearsal<Any, ScopaAction, ScopaEvent, ScopaObservation>("scopa", scopaTableSetup(ScopaSetup(players = 4)), me = 3)
        val model = ScopaTableViewModel(store, null, pace = { 0L }, shared = game)
        play(game, "scopa-table", model::continueAfterRound, { model.ui.value.roundSummary != null && model.ui.value.winner == null }, { model.ui.value.winner != null }) {
            ScopaTableScreen(model, TableOptions(TableTheme.CIRCOLO, true, false), {}, {})
        }
    }
}
