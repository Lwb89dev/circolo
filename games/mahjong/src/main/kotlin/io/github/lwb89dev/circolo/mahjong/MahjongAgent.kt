package io.github.lwb89dev.circolo.mahjong

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import kotlin.math.abs

internal fun mahjongAgent(difficulty: Difficulty): Agent<MahjongView, MahjongAction> = Agent { view, budget, random ->
    val legal = view.legal
    val clock = budget.clock()
    if (MahjongAction.Win in legal) return@Agent MahjongAction.Win

    val chinese = view.variant == MahjongVariant.CHINESE
    fun distance(hand: List<Int>) = NativeMahjong.distance(hand.toIntArray(), chinese)

    if (MahjongAction.Pass in legal) {
        if (difficulty == Difficulty.BEGINNER && random.nextInt(4) == 0) return@Agent MahjongAction.Pass
        val original = distance(view.hand)
        val tile = checkNotNull(view.claim)
        val ownWind = 27 + view.winds[view.me]
        return@Agent legal.firstOrNull { action ->
            val kept = when (action) {
                MahjongAction.Pung -> view.hand.removeTiles(listOf(tile, tile))
                is MahjongAction.Chow -> view.hand.removeTiles(Meld(MeldKind.CHOW, action.middle).tiles - tile)
                MahjongAction.ExposedKong -> view.hand.removeTiles(List(3) { tile })
                else -> return@firstOrNull false
            }
            if (clock.expired()) return@firstOrNull false
            val next = if (action == MahjongAction.ExposedKong) distance(kept) else {
                kept.distinct().minOf { distance(kept - it) }
            }
            next < original || (
                next == original && (action == MahjongAction.ExposedKong || tile >= 31 ||
                    (difficulty >= Difficulty.EXPERT && tile == ownWind))
            )
        } ?: MahjongAction.Pass
    }

    val discards = legal.filterIsInstance<MahjongAction.Discard>().shuffled(random)
    if (difficulty == Difficulty.BEGINNER && random.nextInt(5) == 0) return@Agent discards.first()

    val distanceByDiscard = discards.associateWith { distance(view.hand - it.tile) }
    val baseline = distanceByDiscard.values.min()
    legal.firstOrNull { action ->
        when (action) {
            is MahjongAction.ConcealedKong -> distance(view.hand.removeTiles(List(4) { action.tile })) <= baseline
            is MahjongAction.AddedKong -> distance(view.hand - action.tile) <= baseline
            else -> false
        }
    }?.let { return@Agent it }

    val remaining = IntArray(34) { 4 }
    for (seat in view.seats) {
        seat.discards.forEach { remaining[it]-- }
        seat.melds.forEach { meld -> meld.filterNotNull().forEach { remaining[it]-- } }
    }
    view.hand.forEach { remaining[it]-- }
    val candidates = discards.filter { distanceByDiscard.getValue(it) == baseline }
    var best = candidates.first()
    var bestScore = Int.MAX_VALUE
    for (action in candidates) {
        if (clock.expired()) break
        val tile = action.tile
        val kept = view.hand - tile
        val neighbors = if (tile >= 27) 0 else kept.count {
            it / 9 == tile / 9 && abs(it - tile) in 1..2
        }
        val shape = remaining[tile] * 2 + kept.count { it == tile } * 6 + neighbors * 4
        val score = if (difficulty >= Difficulty.EXPERT && candidates.size > 1) {
            NativeMahjong.discardCost(kept.toIntArray(), chinese, remaining) * 64 + shape
        } else {
            shape
        }
        if (score < bestScore) {
            best = action
            bestScore = score
        }
    }
    best
}
