package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.scala40.MeldFinder
import io.github.lwb89dev.circolo.scala40.Melds
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaPhase
import io.github.lwb89dev.circolo.scala40.ScalaRules
import io.github.lwb89dev.circolo.scala40.ScalaState
import kotlin.random.Random

/** Decide una mossa alla volta, guardando solo l'osservazione del proprio posto. */
internal class Player(
    private val observation: ScalaObservation,
    private val level: Difficulty,
    private val random: Random,
) {
    private val state: ScalaState = observation.asState()
    private val seat = observation.seat
    private val hand = observation.hand
    private val opened = observation.opened[seat]

    private fun legal(action: ScalaAction): Boolean = ScalaRules.apply(state, action) is Outcome.Accepted

    fun decide(): ScalaAction = if (observation.phase == ScalaPhase.DRAW) draw() else play()

    // --- Pescare -------------------------------------------------------------

    private fun draw(): ScalaAction {
        val stock = ScalaAction.DrawStock(seat)
        val take = ScalaAction.DrawDiscard(seat)
        val top = observation.topDiscard()
        if (top == null || !legal(take)) return stock
        val worth = when (level) {
            Difficulty.BEGINNER -> false
            // Prende dal pozzo solo se ci fa subito una combinazione nuova.
            Difficulty.CASUAL -> MeldFinder.candidates(hand + top).any { m -> m.cards.any { it.id == top.id } }
            else -> {
                // Conviene se, tolta la carta peggiore, la mano migliora sensibilmente.
                val now = HandValue.distance(hand, observation.melds, opened)
                val after = hand.minOf { drop -> HandValue.distance(hand - drop + top, observation.melds, opened) }
                after < now - 5
            }
        }
        return if (worth || !legal(stock)) take else stock
    }

    // --- Giocare -------------------------------------------------------------

    private fun play(): ScalaAction {
        if (observation.obligations.isNotEmpty()) return useObligation()
        if (level != Difficulty.BEGINNER || random.nextInt(10) < 6) {
            opening()?.let { return it }
            if (opened) {
                if (level >= Difficulty.EXPERT) swap()?.let { return it }
                meld()?.let { return it }
                attach()?.let { return it }
            }
        }
        return discard()
    }

    /** La carta presa dal pozzo o il jolly ripreso vanno messi in tavola. */
    private fun useObligation(): ScalaAction {
        val options = ScalaRules.legalActions(state).filter { action ->
            action !is ScalaAction.Discard && uses(action, observation.obligations)
        }
        // Meglio una combinazione nuova che un attacco.
        return options.maxByOrNull { if (it is ScalaAction.Lay) 2 else if (it is ScalaAction.Attach) 1 else 0 }
            ?: ScalaRules.legalActions(state).first()
    }

    private fun uses(action: ScalaAction, ids: List<io.github.lwb89dev.circolo.cards.CardId>): Boolean = when (action) {
        is ScalaAction.Lay -> action.melds.any { spec -> spec.cards.any { it in ids } }
        is ScalaAction.Attach -> action.card in ids
        is ScalaAction.Swap -> action.card in ids
        else -> false
    }

    private fun opening(): ScalaAction? {
        if (opened) return null
        val best = MeldFinder.best(hand, ScalaRules.keepAtLeast(state))
        if (best.sumOf { it.points } < ScalaConfig.OPENING) return null
        return ScalaAction.Lay(seat, best.map(MeldFinder::spec)).takeIf(::legal)
    }

    private fun meld(): ScalaAction? {
        // Il jolly si spende volentieri solo quando serve ad avvicinarsi alla chiusura.
        val spendJoker = hand.size <= 6 || level <= Difficulty.CASUAL
        return MeldFinder.candidates(hand)
            .filter { spendJoker || !it.hasJoker || it.cards.size >= 4 }
            .sortedByDescending { it.cards.sumOf(Melds::handPoints) }
            .map { ScalaAction.Lay(seat, listOf(MeldFinder.spec(it))) }
            .firstOrNull(::legal)
    }

    private fun attach(): ScalaAction? {
        val keepJoker = hand.size > 3 && level >= Difficulty.EXPERT
        for (card in hand.sortedByDescending(Melds::handPoints)) {
            if (card.isJoker && keepJoker) continue
            // Una carta utile a una combinazione in mano si può tenere ancora un giro.
            if (level >= Difficulty.EXPERT && hand.size > 4 && potential(card) >= 3.0) continue
            for (meld in observation.melds) {
                val action = ScalaAction.Attach(seat, meld.id, card.id)
                if (legal(action)) return action
            }
        }
        return null
    }

    private fun swap(): ScalaAction? {
        for (meld in observation.melds.filter { it.hasJoker }) {
            for (card in hand) {
                val action = ScalaAction.Swap(seat, meld.id, card.id)
                if (legal(action)) return action
            }
        }
        return null
    }

    // --- Scartare ------------------------------------------------------------

    private fun discard(): ScalaAction {
        val legalCards = hand.filter { legal(ScalaAction.Discard(seat, it.id)) }
        check(legalCards.isNotEmpty()) { "nessuno scarto legale" }
        val card = when (level) {
            Difficulty.BEGINNER -> {
                val plain = legalCards.filterNot { it.isJoker }.ifEmpty { legalCards }
                // Aperto, butta le carte pesanti; prima, una a caso (le alte servono a fare 40).
                if (opened) plain.sortedByDescending(Melds::handPoints).take(4).random(random) else plain.random(random)
            }
            Difficulty.CASUAL -> legalCards.maxBy { casualScore(it) }
            // Maestro e Campione non sono ancora distinti dall'Esperto: vedi AI_BENCHMARKS.
            else -> legalCards.maxBy { expertScore(it) }
        }
        return ScalaAction.Discard(seat, card.id)
    }

    /** Più alto = più da scartare: carte alte che non fanno coppia con nulla. */
    private fun casualScore(card: Card): Double {
        if (card.isJoker) return -1_000.0
        val partner = hand.any { it.id != card.id && related(card, it) }
        // Senza apertura le carte alte servono per arrivare a 40: si scartano le basse.
        val points = if (opened) Melds.handPoints(card) else 12 - Melds.handPoints(card)
        return points - if (partner) 12.0 else 0.0
    }

    /** Quante carte non viste completerebbero una combinazione con [card] e una compagna. */
    private fun potential(card: Card): Double {
        if (card.isJoker) return 100.0
        val unseen = observation.unseen()
        var best = 0
        for (other in hand) {
            if (other.id == card.id || !related(card, other)) continue
            val outs = unseen.count { third -> Melds.of(listOf(card, other, third).sortedBy { it.rank?.let(Melds::position) ?: 0 }) != null }
            best = maxOf(best, outs)
        }
        // Una combinazione già pronta conta molto di più.
        val ready = MeldFinder.candidates(hand).any { m -> m.cards.any { it.id == card.id } }
        return best * 1.0 + if (ready) 12.0 else 0.0
    }

    private fun expertScore(card: Card): Double {
        if (card.isJoker) return -1_000.0
        // Chi sta per chiudere rende urgente liberarsi delle carte pesanti.
        val urgent = observation.handSizes.filterIndexed { i, _ -> i != seat && observation.active[i] }.any { it <= 4 }
        val weight = when {
            urgent -> Melds.handPoints(card) * 1.5
            opened -> Melds.handPoints(card) * 0.6
            // Per aprire servono carte alte.
            else -> -Melds.handPoints(card) * 0.3
        }
        // Non regalare al prossimo carte vicine a quelle che ha preso dal pozzo.
        val next = (1 until observation.config.players).map { (seat + it) % observation.config.players }
            .first { observation.active[it] }
        val gift = if (observation.known[next].any { related(it, card) }) 8.0 else 0.0
        return weight - potential(card) * 1.4 - gift
    }
}
