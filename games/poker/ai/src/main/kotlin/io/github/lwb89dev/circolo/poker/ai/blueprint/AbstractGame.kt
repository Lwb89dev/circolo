package io.github.lwb89dev.circolo.poker.ai.blueprint

import io.github.lwb89dev.circolo.poker.PokerVariant

/** The moves of the abstract game. */
object Move {
    const val FOLD = 0

    /** Check or call. */
    const val CALL = 1

    /** Bet half the pot. */
    const val HALF = 2

    /** Bet the pot. */
    const val POT = 3
    const val ALL_IN = 4

    /** Change `DRAW + n` cards. */
    const val DRAW = 10
}

/** How a branch ends. */
object End {
    const val NONE = 0
    const val FOLD = 1
    const val SHOWDOWN = 2

    /** Nobody opened: the pot stays for the next hand. */
    const val PASSED = 3
}

class Node(
    /** Who decides (0 = dealer), -1 if terminal. */
    val player: Int,
    /** Texas: 0..3 from preflop to river. Italian: 0 first round, 1 draw, 2 second round. */
    val street: Int,
    val moves: IntArray,
    val children: IntArray,
    val end: Int,
    /** Who folded, if [end] is [End.FOLD]. */
    val folder: Int,
    /** How much each has put in, in big blinds or antes. */
    val paid0: Float,
    val paid1: Float,
)

/**
 * The two-player game reduced to essentials: few bet sizes and a cap on raises per round (two in Texas, three
 * preflop, plus the all-in; four in the Italian game). Cards are in the buckets; here there is only the tree of
 * moves, always built the same way.
 *
 * @param stack starting chips in big blinds (Texas) or antes (Italian)
 */
class AbstractGame(val variant: PokerVariant, val stack: Int) {

    val nodes = ArrayList<Node>()

    val root: Int

    private data class Spot(
        val street: Int,
        val toAct: Int,
        val paid: List<Double>,
        /** Put in during this round. */
        val bets: List<Double>,
        val raises: Int,
        /** How many have acted since the last raise. */
        val acted: Int,
        val lastRaise: Double,
        /** Italian: who will act first in the second round. */
        val leader: Int,
    )

    init {
        root = if (variant == PokerVariant.TEXAS) {
            // The dealer posts the small blind and acts first.
            betting(Spot(0, 0, listOf(0.5, 1.0), listOf(0.5, 1.0), 0, 0, 1.0, 1))
        } else {
            betting(Spot(0, 1, listOf(1.0, 1.0), listOf(0.0, 0.0), 0, 0, 1.0, -1))
        }
    }

    private fun add(node: Node): Int {
        nodes.add(node)
        return nodes.lastIndex
    }

    private fun terminal(end: Int, folder: Int, paid: List<Double>, street: Int): Int = add(
        Node(-1, street, IntArray(0), IntArray(0), end, folder, paid[0].toFloat(), paid[1].toFloat()),
    )

    private fun betting(spot: Spot): Int {
        val me = spot.toAct
        val other = 1 - me
        val current = maxOf(spot.bets[0], spot.bets[1])
        val toCall = current - spot.bets[me]
        val left = stack - spot.paid[me]
        val moves = ArrayList<Int>()
        val children = ArrayList<Int>()
        // The node's slot must be taken before its children: the root stays first.
        val index = add(Node(-1, spot.street, IntArray(0), IntArray(0), End.NONE, -1, 0f, 0f))
        if (toCall > 1e-9) {
            moves.add(Move.FOLD)
            children.add(terminal(End.FOLD, me, spot.paid, spot.street))
        }
        moves.add(Move.CALL)
        children.add(afterCall(spot, toCall))
        // Raises: only if there is still something to put in and the other can answer.
        val otherLeft = stack - spot.paid[other]
        // Preflop a fourth raise is common; in the Italian game, with the pot limit, hands left outside the tree were
        // costly.
        val raises = when {
            variant == PokerVariant.ITALIAN -> MAX_RAISES + 2
            spot.street == 0 -> MAX_RAISES + 1
            else -> MAX_RAISES
        }
        if (left > toCall + 1e-9 && otherLeft > 1e-9 && spot.raises <= raises) {
            val pot = spot.paid[0] + spot.paid[1] + toCall
            val targets = LinkedHashMap<Double, Int>()
            val most = spot.bets[me] + left
            fun offer(move: Int, to: Double) {
                val minimum = current + maxOf(spot.lastRaise, 1.0)
                val amount = maxOf(to, minimum).coerceAtMost(most)
                if (amount > current + 1e-9) targets.putIfAbsent(amount, if (amount >= most - 1e-9) Move.ALL_IN else move)
            }
            if (spot.raises < raises) {
                offer(Move.HALF, current + pot * 0.5)
                offer(Move.POT, current + pot)
            }
            // Pot limit: the all-in only if it fits in the pot.
            if (variant == PokerVariant.TEXAS || most <= current + pot + 1e-9) offer(Move.ALL_IN, most)
            for ((to, move) in targets) {
                moves.add(move)
                children.add(raised(spot, to, current))
            }
        }
        nodes[index] = Node(
            me, spot.street, moves.toIntArray(), children.toIntArray(), End.NONE, -1,
            spot.paid[0].toFloat(), spot.paid[1].toFloat(),
        )
        return index
    }

    private fun raised(spot: Spot, to: Double, current: Double): Int {
        val me = spot.toAct
        val added = to - spot.bets[me]
        val paid = spot.paid.toMutableList().also { it[me] += added }
        val bets = spot.bets.toMutableList().also { it[me] = to }
        return betting(
            spot.copy(
                toAct = 1 - me, paid = paid, bets = bets, raises = spot.raises + 1, acted = 1,
                lastRaise = to - current, leader = if (spot.street == 0) me else spot.leader,
            ),
        )
    }

    private fun afterCall(spot: Spot, toCall: Double): Int {
        val me = spot.toAct
        val amount = minOf(toCall, stack - spot.paid[me])
        val paid = spot.paid.toMutableList().also { it[me] += amount }
        val bets = spot.bets.toMutableList().also { it[me] += amount }
        val acted = spot.acted + 1
        val next = spot.copy(paid = paid, bets = bets, acted = acted, toAct = 1 - me)
        // The round closes when both have acted and are even.
        if (acted < 2) return betting(next)
        return endRound(next)
    }

    private fun endRound(spot: Spot): Int {
        val allIn = spot.paid.any { stack - it < 1e-9 }
        if (variant == PokerVariant.ITALIAN) {
            if (spot.street == 0) {
                if (spot.leader < 0) return terminal(End.PASSED, -1, spot.paid, 0)
                return drawing(spot, first = true)
            }
            return terminal(End.SHOWDOWN, -1, spot.paid, spot.street)
        }
        if (spot.street == 3) return terminal(End.SHOWDOWN, -1, spot.paid, 3)
        // After the flop the big blind acts first; with an all-in the hand goes to showdown.
        if (allIn) return terminal(End.SHOWDOWN, -1, spot.paid, spot.street)
        return betting(spot.copy(street = spot.street + 1, toAct = 1, bets = listOf(0.0, 0.0), raises = 0, acted = 0, lastRaise = 1.0))
    }

    /** The draw: first the non-dealer, then the dealer. */
    private fun drawing(spot: Spot, first: Boolean): Int {
        val player = if (first) 1 else 0
        val index = add(Node(-1, 1, IntArray(0), IntArray(0), End.NONE, -1, 0f, 0f))
        val moves = IntArray(5) { Move.DRAW + it }
        val children = IntArray(5) {
            if (first) {
                drawing(spot, first = false)
            } else if (spot.paid.any { paid -> stack - paid < 1e-9 }) {
                terminal(End.SHOWDOWN, -1, spot.paid, 2)
            } else {
                betting(
                    spot.copy(
                        street = 2, toAct = spot.leader, bets = listOf(0.0, 0.0), raises = 0, acted = 0, lastRaise = 1.0,
                    ),
                )
            }
        }
        nodes[index] = Node(player, 1, moves, children, End.NONE, -1, spot.paid[0].toFloat(), spot.paid[1].toFloat())
        return index
    }

    companion object {
        const val MAX_RAISES = 2
    }
}
