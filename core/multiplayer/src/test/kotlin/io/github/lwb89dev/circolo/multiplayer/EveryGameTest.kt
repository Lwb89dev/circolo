@file:OptIn(ExperimentalCoroutinesApi::class)

package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoEvent
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.BurracoRules
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerEvent
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaEvent
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaEvent
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteEvent
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.SetteRules
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteEvent
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.TressetteRules
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every game of the app goes through the same table, with as many guests as it seats. */
class EveryGameTest {

    private suspend fun <S : Any, A : Any, E : Any, O : Any> TestScope.sitDown(
        game: OnlineGame<S, A, E, O>,
        initial: S,
        seats: Int,
        moves: Int,
    ) {
        val table = Sitting(this, game, initial, seats)
        table.open()
        table.seat()
        table.start()
        table.checkViews()
        assertTrue(table.playToTheEnd(Random(seats * 31 + moves), moves) > 0)
        // Public relays accept messages of 128 KB at least; NIP-44 stops at 64 KB of clear text.
        val largest = table.relay.received.maxOf { it.content.length }
        println("${game.rules.rulesId} with $seats seats: largest content $largest characters")
        assertTrue(largest < 48_000)
    }

    @Test
    fun scopaInPairs() = runTest {
        sitDown(
            OnlineGame(ScopaRules, ScopaAction.serializer(), ScopaEvent.serializer(), ScopaObservation.serializer()),
            ScopaRules.newGame(ScopaConfig(players = 4)),
            seats = 4,
            moves = 60,
        )
    }

    @Test
    fun tressetteInPairs() = runTest {
        sitDown(
            OnlineGame(TressetteRules, TressetteAction.serializer(), TressetteEvent.serializer(), TressetteObservation.serializer()),
            TressetteRules.newGame(TressetteConfig(players = 4)),
            seats = 4,
            moves = 48,
        )
    }

    @Test
    fun setteEMezzo() = runTest {
        sitDown(
            OnlineGame(SetteRules, SetteAction.serializer(), SetteEvent.serializer(), SetteObservation.serializer()),
            SetteRules.newGame(SetteConfig(players = 6, hands = 3)),
            seats = 6,
            moves = 50,
        )
    }

    @Test
    fun scalaQuaranta() = runTest {
        sitDown(
            OnlineGame(ScalaRules, ScalaAction.serializer(), ScalaEvent.serializer(), ScalaObservation.serializer()),
            ScalaRules.newGame(ScalaConfig(players = 4)),
            seats = 4,
            moves = 90,
        )
    }

    @Test
    fun burracoInPairs() = runTest {
        sitDown(
            OnlineGame(BurracoRules, BurracoAction.serializer(), BurracoEvent.serializer(), BurracoObservation.serializer()),
            BurracoRules.newGame(BurracoConfig(players = 4)),
            seats = 4,
            moves = 120,
        )
    }

    @Test
    fun texasForSeven() = runTest {
        sitDown(
            OnlineGame(TexasRules, PokerAction.serializer(), PokerEvent.serializer(), PokerObservation.serializer()),
            TexasRules.newGame(PokerConfig(PokerVariant.TEXAS, players = 7)),
            seats = 7,
            moves = 60,
        )
    }

    @Test
    fun italianPokerForSeven() = runTest {
        sitDown(
            OnlineGame(ItalianPokerRules, PokerAction.serializer(), PokerEvent.serializer(), PokerObservation.serializer()),
            ItalianPokerRules.newGame(PokerConfig(PokerVariant.ITALIAN, players = 7)),
            seats = 7,
            moves = 60,
        )
    }
}
