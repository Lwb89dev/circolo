package io.github.lwb89dev.circolo.tressette.ai

import io.github.lwb89dev.circolo.ai.WorldModel
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.tressette.Signal
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import io.github.lwb89dev.circolo.tressette.TressettePhase
import io.github.lwb89dev.circolo.tressette.TressetteRules
import io.github.lwb89dev.circolo.tressette.TressetteState
import io.github.lwb89dev.circolo.tressette.TressetteValues
import io.github.lwb89dev.circolo.tressette.Trick
import io.github.lwb89dev.circolo.tressette.TrickPlay
import kotlin.random.Random

/** Il seme chiesto dal compagno bussando, finché nessuno della coppia lo ha ripreso. */
private fun partnerSuit(tricks: List<Trick>, seat: Int, players: Int): Suit? {
    if (players != 4) return null
    val partner = (seat + 2) % players
    var wanted: Suit? = null
    for (trick in tricks) {
        val lead = trick.plays.first()
        if (lead.seat == partner && lead.signal == Signal.BUSSO) wanted = lead.card.suit
        if (lead.seat == seat && lead.card.suit == wanted) wanted = null
    }
    return wanted
}

internal fun situationOf(observation: TressetteObservation): Situation {
    val played = observation.tricks.flatMap { it.plays } + observation.current
    val gone = played.mapTo(HashSet()) { it.card }
    gone.addAll(observation.hand)
    return Situation(
        seat = observation.seat,
        players = observation.config.players,
        playable = TressetteRules.playable(observation.hand, observation.current),
        hand = observation.hand,
        current = observation.current,
        outstanding = TressetteRules.deck(observation.config).filterNot { it in gone },
        voids = observation.voids(),
        partnerSuit = partnerSuit(observation.tricks, observation.seat, observation.config.players),
        handSizes = observation.handSizes,
    )
}

/** La stessa situazione vista da chi muove in un mondo ipotizzato. */
private fun situationOf(state: TressetteState, voids: List<Set<Suit>>): Situation {
    val seat = state.turn
    val outstanding = ArrayList<Card>()
    state.hands.forEachIndexed { other, hand -> if (other != seat) outstanding.addAll(hand) }
    outstanding.addAll(state.stock)
    return Situation(
        seat = seat,
        players = state.config.players,
        playable = TressetteRules.playable(state.hands[seat], state.current),
        hand = state.hands[seat],
        current = state.current,
        outstanding = outstanding,
        voids = voids,
        partnerSuit = partnerSuit(state.tricks, seat, state.config.players),
        handSizes = state.hands.map { it.size },
    )
}

/**
 * Le simulazioni passano dalle stesse regole della partita vera.
 *
 * @param voids semi mancanti già noti al momento della decisione
 */
internal class TressetteWorld(
    private val careful: Boolean,
    private val voids: List<Set<Suit>>,
) : WorldModel<TressetteState, TressetteAction> {

    override fun player(state: TressetteState): Int = if (state.phase == TressettePhase.PLAYING) state.turn else -1

    override fun actions(state: TressetteState): List<TressetteAction> {
        val hand = TressetteRules.playable(state.hands[state.turn], state.current)
        // Nella ricerca i segni non cambiano le carte: si trascurano.
        return distinct(hand).map { TressetteAction.Play(state.turn, it.id) }
    }

    override fun next(state: TressetteState, action: TressetteAction): TressetteState =
        when (val outcome = TressetteRules.apply(state, action)) {
            is Outcome.Accepted -> outcome.state
            is Outcome.Rejected -> error("mossa illegale in simulazione: ${outcome.violation.code}")
        }

    override fun value(state: TressetteState, seat: Int): Double {
        val result = requireNotNull(state.lastHand)
        val team = state.config.teamOf(seat)
        var value = (result.thirds[team] - result.thirds[1 - team]) / (TressetteValues.TOTAL_THIRDS.toDouble()) +
            (result.declared[team] - result.declared[1 - team]) / 11.0
        state.winner?.let { value += if (it == team) MATCH_BONUS else -MATCH_BONUS }
        return value
    }

    override fun sameSide(a: Int, b: Int): Boolean = a % 2 == b % 2

    override fun policy(state: TressetteState, random: Random): TressetteAction {
        val situation = situationOf(state, voids)
        val card = when {
            situation.playable.size == 1 -> situation.playable[0]
            careful -> expertChoice(situation, random)
            random.nextDouble() < 0.1 -> situation.playable[random.nextInt(situation.playable.size)]
            else -> casualChoice(situation)
        }
        return TressetteAction.Play(state.turn, card.id)
    }

    private companion object {
        const val MATCH_BONUS = 1.0
    }
}

/**
 * Tra carte equivalenti (stesso seme, stessi punti, contigue in forza) basta
 * provarne una: si accorcia molto l'albero del finale.
 */
internal fun distinct(cards: List<Card>): List<Card> {
    val sorted = cards.sortedWith(compareBy({ it.suit!!.ordinal }, { TressetteValues.strength(it) }))
    val result = ArrayList<Card>(sorted.size)
    var previous: Card? = null
    for (card in sorted) {
        val last = previous
        val same = last != null && last.suit == card.suit &&
            TressetteValues.thirds(last) == TressetteValues.thirds(card) &&
            TressetteValues.strength(card) - TressetteValues.strength(last) == 1
        if (!same) result.add(card)
        previous = card
    }
    return result
}

/**
 * Costruisce mondi compatibili con ciò che si sa: carte mostrate al posto giusto,
 * semi mancanti rispettati, nessuna accusa che non è stata fatta.
 */
internal class Determinizer(private val observation: TressetteObservation) {

    private val players = observation.config.players
    private val known = observation.knownCards()
    private val voids = observation.voids()
    private val unseen = observation.unseen()
    private val others = (0 until players).filter { it != observation.seat }

    fun sample(random: Random): TressetteState {
        var fallback: TressetteState? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            val world = deal(random) ?: return@repeat
            if (fallback == null) fallback = world
            if (consistentDeclarations(world)) return world
        }
        // Dopo molti tentativi si accetta un mondo che rispetti almeno i semi mancanti.
        return fallback ?: requireNotNull(deal(random, ignoreVoids = true))
    }

    private fun deal(random: Random, ignoreVoids: Boolean = false): TressetteState? {
        val hands = List(players) { ArrayList<Card>() }
        hands[observation.seat].addAll(observation.hand)
        val room = IntArray(players)
        others.forEach { seat ->
            hands[seat].addAll(known[seat].orEmpty())
            room[seat] = observation.handSizes[seat] - hands[seat].size
        }
        var stockRoom = observation.stockSize
        val stock = ArrayList<Card>(stockRoom)
        // Prima le carte con meno posti possibili, per non restare bloccati.
        val ordered = unseen.shuffled(random).sortedBy { card ->
            others.count { room[it] > 0 && (ignoreVoids || card.suit !in voids[it]) }
        }
        for (card in ordered) {
            val open = others.filter { room[it] > 0 && (ignoreVoids || card.suit !in voids[it]) }
            val total = open.sumOf { room[it] } + stockRoom
            if (total == 0) return null
            var pick = random.nextInt(total)
            val owner = open.firstOrNull { seat ->
                if (pick < room[seat]) true else {
                    pick -= room[seat]
                    false
                }
            }
            if (owner != null) {
                hands[owner].add(card)
                room[owner]--
            } else {
                stock.add(card)
                stockRoom--
            }
        }
        if (others.any { room[it] != 0 }) return null
        return TressetteState(
            config = observation.config,
            phase = TressettePhase.PLAYING,
            handIndex = observation.handIndex,
            dealer = observation.dealer,
            turn = observation.turn,
            stock = stock.shuffled(random),
            hands = hands,
            current = observation.current,
            tricks = observation.tricks,
            declarations = observation.declarations,
            draws = observation.draws,
            totals = observation.totals,
        )
    }

    /**
     * In quattro le accuse sono dette alla fine della prima presa: chi non ha
     * accusato non aveva, nella mano di partenza, combinazioni da accusare.
     */
    private fun consistentDeclarations(world: TressetteState): Boolean {
        if (players != 4 || !observation.config.declarations || observation.tricks.isEmpty()) return true
        return others.all { seat ->
            val played: List<TrickPlay> = observation.tricks.flatMap { it.plays } + observation.current
            val original = world.hands[seat] + played.filter { it.seat == seat }.map { it.card }
            TressetteValues.declarations(original, seat).size == observation.declarations.count { it.seat == seat }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 40
    }
}
