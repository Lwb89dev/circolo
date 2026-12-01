package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.BurracoRules
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.poker.ItalianPokerRules
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.TexasRules
import io.github.lwb89dev.circolo.scala40.MeldSpec
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaConfig
import io.github.lwb89dev.circolo.scopa.ScopaRules
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.setteemezzo.SetteRules
import io.github.lwb89dev.circolo.tressette.Signal
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteConfig
import io.github.lwb89dev.circolo.tressette.TressetteRules
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A guest can send any action that decodes: negative indexes, cards that do not exist, the same card twice,
 * absurd amounts. The rules must answer no, never throw, and never lose or duplicate a card.
 */
class HostileActionsTest {

    private class Hostile(val random: Random, private val ids: List<CardId>) {
        private val numbers = listOf(-1, 0, 1, 2, 3, 6, 7, 99, 1_000, Int.MAX_VALUE, Int.MIN_VALUE)

        fun number(): Int = if (random.nextBoolean()) numbers.random(random) else random.nextInt(0, 12)

        fun card(): CardId = if (random.nextInt(5) == 0) CardId(number()) else ids.random(random)

        fun cards(): List<CardId> {
            val size = if (random.nextInt(40) == 0) 400 else random.nextInt(0, 16)
            val picked = List(size) { card() }
            return if (picked.isNotEmpty() && random.nextInt(4) == 0) picked + picked.first() else picked
        }
    }

    private fun <S : Any, A : Any, E : Any, O : Any> attack(
        rules: GameRules<S, A, E, O>,
        initial: S,
        moves: Int,
        invent: Hostile.(seat: Int) -> A,
    ) {
        val match = Match(rules, initial)
        val deck = SeededDeckAuthority(7)
        val random = Random(11)
        val hostile = Hostile(Random(13), rules.deck(initial).map { it.id })
        val total = rules.deck(initial).size
        var played = 0
        while (played < moves && match.actor != Actor.Nobody) {
            if (match.actor == Actor.Dealer) {
                match.dealWith(deck)
                continue
            }
            val seat = (match.actor as Actor.Player).seat
            val state = match.state
            repeat(150) {
                val action = hostile.invent(seat)
                val outcome = try {
                    rules.apply(state, action)
                } catch (failure: RuntimeException) {
                    throw AssertionError("${rules.rulesId} threw on $action", failure)
                }
                if (outcome is Outcome.Accepted) {
                    val cards = rules.zones(outcome.state).values.flatten()
                    assertEquals("${rules.rulesId}: duplicated card after $action", cards.size, cards.map { it.id }.toSet().size)
                    assertEquals("${rules.rulesId}: lost card after $action", total, cards.size)
                }
            }
            val legal = rules.legalActions(state)
            match.submit(legal.random(random))
            played++
        }
    }

    @Test
    fun scopa() = attack(ScopaRules, ScopaRules.newGame(ScopaConfig(players = 4)), 80) { seat ->
        ScopaAction.Play(seat, card(), cards())
    }

    @Test
    fun briscola() = attack(BriscolaRules, BriscolaRules.newGame(BriscolaConfig(players = 4)), 40) { seat ->
        BriscolaAction.Play(seat, card())
    }

    @Test
    fun tressette() = attack(TressetteRules, TressetteRules.newGame(TressetteConfig()), 60) { seat ->
        TressetteAction.Play(seat, card(), (Signal.entries + null).random(random))
    }

    @Test
    fun setteEMezzo() = attack(SetteRules, SetteRules.newGame(SetteConfig(players = 4, hands = 4)), 80) { seat ->
        val actor = if (random.nextInt(4) == 0) number() else seat
        if (random.nextBoolean()) SetteAction.Hit(actor) else SetteAction.Stand(actor)
    }

    @Test
    fun scalaQuaranta() = attack(ScalaRules, ScalaRules.newGame(ScalaConfig(players = 3)), 150) { seat ->
        when (random.nextInt(6)) {
            0 -> ScalaAction.DrawStock(seat)
            1 -> ScalaAction.DrawDiscard(seat)
            2 -> ScalaAction.Lay(seat, List(random.nextInt(0, 5)) { MeldSpec(cards(), (Suit.entries + null).random(random)) })
            3 -> ScalaAction.Attach(seat, number(), card(), random.nextBoolean())
            4 -> ScalaAction.Swap(seat, number(), card())
            else -> ScalaAction.Discard(seat, card())
        }
    }

    @Test
    fun burraco() = attack(BurracoRules, BurracoRules.newGame(BurracoConfig(players = 4)), 150) { seat ->
        when (random.nextInt(5)) {
            0 -> BurracoAction.DrawStock(seat)
            1 -> BurracoAction.TakeDiscard(seat)
            2 -> BurracoAction.Lay(seat, cards())
            3 -> BurracoAction.Attach(seat, number(), cards())
            else -> BurracoAction.Discard(seat, card())
        }
    }

    private fun Hostile.poker(seat: Int): PokerAction = when (random.nextInt(5)) {
        0 -> PokerAction.Fold(seat)
        1 -> PokerAction.Check(seat)
        2 -> PokerAction.Call(seat)
        3 -> PokerAction.Raise(seat, if (random.nextBoolean()) number() else random.nextInt(-2_000, 20_000))
        else -> PokerAction.Draw(seat, cards())
    }

    @Test
    fun texas() = attack(TexasRules, TexasRules.newGame(PokerConfig(PokerVariant.TEXAS, players = 7)), 120) { poker(it) }

    @Test
    fun italianPoker() = attack(ItalianPokerRules, ItalianPokerRules.newGame(PokerConfig(PokerVariant.ITALIAN, players = 5)), 120) {
        poker(it)
    }
}
