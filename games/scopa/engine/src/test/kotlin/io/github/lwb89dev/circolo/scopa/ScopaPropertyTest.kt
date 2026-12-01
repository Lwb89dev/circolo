@file:OptIn(io.kotest.common.ExperimentalKotest::class)

package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.Invariants
import io.github.lwb89dev.circolo.engine.Match
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.SeededDeckAuthority
import io.github.lwb89dev.circolo.engine.SplitMix64
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whole games played with random legal moves, checking the invariants at every step. */
class ScopaPropertyTest {

    @Test
    fun `no legal sequence breaks the invariants`() = runBlocking<Unit> {
        var rounds = 0
        var misdeals = 0
        checkAll(
            PropTestConfig(seed = 40L, iterations = 1_500),
            Arb.long(),
            Arb.element(2, 4),
            Arb.element(DeckCompositions.LATIN_40.id, DeckCompositions.FRENCH_40.id),
            Arb.int(1..16),
        ) { seed, players, composition, target ->
            val config = ScopaConfig(players = players, targetScore = target, compositionId = composition)
            val match = Match(ScopaRules, ScopaRules.newGame(config))
            val authority = SeededDeckAuthority(seed)
            val random = SplitMix64(seed)
            var steps = 0
            while (match.actor != Actor.Nobody) {
                assertTrue("game that does not end", ++steps < 5_000)
                val before = match.state
                val outcome = if (match.actor == Actor.Dealer) {
                    match.dealWith(authority)!!
                } else {
                    val legal = ScopaRules.legalActions(match.state)
                    assertTrue("no legal move", legal.isNotEmpty())
                    match.submit(legal[random.below(legal.size)])
                }
                assertTrue("legal move rejected: $outcome", outcome is Outcome.Accepted)
                val state = match.state
                assertEquals(emptyList<String>(), Invariants.cardConservation(ScopaRules.deck(state), ScopaRules.zones(state)))
                val events = (outcome as Outcome.Accepted).events
                misdeals += events.count { it is ScopaEvent.Misdeal }
                events.filterIsInstance<ScopaEvent.RoundScored>().forEach { scored ->
                    rounds++
                    val score = scored.score
                    // All 40 cards have been assigned: the last capture takes the rest.
                    assertEquals(40, score.teams.sumOf { it.cards })
                    assertEquals(10, score.teams.sumOf { it.coins })
                    assertTrue(score.settebelloWinner != null)
                    val categories = listOfNotNull(
                        score.cardsWinner, score.coinsWinner, score.settebelloWinner, score.primieraWinner,
                    ).size
                    assertEquals(categories + score.teams.sumOf { it.sweeps }, score.teams.sumOf { it.points })
                    assertEquals(scored.totals, before.totals.mapIndexed { i, t -> t + score.teams[i].points })
                }
                if (state.phase == ScopaPhase.PLAYING) {
                    assertTrue("impossible turn", state.hands[state.turn].isNotEmpty())
                }
            }
            assertTrue(match.state.totals[match.state.winner!!] >= target)

            // The statistics summary matches the points awarded.
            val summaries = (0..1).map { ScopaSummary.of(config, match.log, it) }
            summaries.forEachIndexed { team, s ->
                assertEquals(match.state.totals[team], s.sweeps + s.settebelli + s.primiere + s.cardPoints + s.coinPoints)
            }

            // Replay: the same log, even after serialisation, rebuilds the same state.
            val serializer = ListSerializer(ScopaAction.serializer())
            val restored = Json.decodeFromString(serializer, Json.encodeToString(serializer, match.log))
            assertEquals(match.state, Match(ScopaRules, ScopaRules.newGame(config), restored).state)
        }
        // The test must really have gone through many hands.
        assertTrue("too few hands: $rounds", rounds > 1_500)
        println("Scopa property test: $rounds hands, $misdeals redeals")
    }

    @Test
    fun `the observation does not change if only hidden cards change`() = runBlocking<Unit> {
        checkAll(PropTestConfig(seed = 7L, iterations = 300), Arb.long(), Arb.element(2, 4), Arb.int(0..30)) { seed, players, plies ->
            val match = Match(ScopaRules, ScopaRules.newGame(ScopaConfig(players = players)))
            val authority = SeededDeckAuthority(seed)
            val random = SplitMix64(seed)
            while (match.actor == Actor.Dealer) match.dealWith(authority)
            repeat(plies) {
                if (match.actor is Actor.Player) {
                    val legal = ScopaRules.legalActions(match.state)
                    match.submit(legal[random.below(legal.size)])
                }
            }
            val state = match.state
            if (state.phase != ScopaPhase.PLAYING) return@checkAll
            val seat = state.turn
            // Shuffles everything the seat cannot see.
            val hidden = random.shuffled(state.stock + state.hands.filterIndexed { i, _ -> i != seat }.flatten())
            var index = 0
            val hands = state.hands.mapIndexed { i, hand ->
                if (i == seat) hand else List(hand.size) { hidden[index++] }
            }
            val altered = state.copy(hands = hands, stock = hidden.drop(index))
            assertEquals(ScopaRules.observe(state, seat), ScopaRules.observe(altered, seat))
        }
    }
}
