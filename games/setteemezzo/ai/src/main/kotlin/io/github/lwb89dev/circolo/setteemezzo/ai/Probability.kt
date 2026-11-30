package io.github.lwb89dev.circolo.setteemezzo.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.setteemezzo.SetteValues

/** Le carte ignote contano solo per il valore: figure, da 1 a 7, e la matta. */
internal const val KINDS = 9
internal const val FIGURE = 0
internal const val MATTA = 8

internal fun kindOf(card: Card, matta: Boolean): Int = when {
    SetteValues.isMatta(card, matta) -> MATTA
    else -> SetteValues.halves(card).let { if (it == 1) FIGURE else it / 2 }
}

private fun halvesOf(kind: Int): Int = if (kind == FIGURE) 1 else kind * 2

/** Una mano ridotta a ciò che serve: somma fissa, presenza della matta, numero di carte. */
internal data class Total(val sum: Int = 0, val wild: Boolean = false, val cards: Int = 0) {
    fun plus(kind: Int): Total =
        if (kind == MATTA) copy(wild = true, cards = cards + 1) else copy(sum = sum + halvesOf(kind), cards = cards + 1)

    val value: Int
        get() {
            if (!wild) return sum
            for (v in 14 downTo 2 step 2) if (sum + v <= SetteValues.TARGET) return sum + v
            return sum + 1
        }

    val busted: Boolean get() = value > SetteValues.TARGET

    val reale: Boolean get() = cards == 2 && value == SetteValues.TARGET

    /** Il reale supera ogni altro sette e mezzo. */
    val strength: Int get() = if (reale) SetteValues.TARGET + 1 else value

    companion object {
        fun of(cards: List<Card>, matta: Boolean): Total = cards.fold(Total()) { total, card -> total.plus(kindOf(card, matta)) }
    }
}

/** Quante carte di ciascun tipo non si sono ancora viste. */
internal class Composition(private val counts: IntArray) {
    val size: Int = counts.sum()

    operator fun get(kind: Int): Int = counts[kind]

    fun without(kind: Int): Composition = Composition(counts.clone().also { it[kind]-- })

    fun key(): Long = counts.fold(0L) { key, count -> key * 13 + count }

    inline fun forEach(action: (kind: Int, probability: Double) -> Unit) {
        for (kind in 0 until KINDS) {
            val count = this[kind]
            if (count > 0) action(kind, count.toDouble() / size)
        }
    }

    companion object {
        fun of(cards: List<Card>, matta: Boolean): Composition {
            val counts = IntArray(KINDS)
            cards.forEach { counts[kindOf(it, matta)]++ }
            return Composition(counts)
        }
    }
}

/**
 * Il banco che pesca finché la sua forza non arriva a [standAt]: distribuzione
 * delle forze finali (indice 0 = sballato).
 */
internal class BankerModel(private val standAt: Int) {
    private val memo = HashMap<Pair<Total, Long>, DoubleArray>()

    fun outcomes(hand: Total, unseen: Composition): DoubleArray = memo.getOrPut(hand to unseen.key()) {
        val result = DoubleArray(SetteValues.TARGET + 2)
        when {
            hand.busted -> result[0] = 1.0
            hand.cards > 0 && (hand.strength >= standAt || unseen.size == 0) -> result[hand.strength] = 1.0
            else -> unseen.forEach { kind, p ->
                val next = outcomes(hand.plus(kind), unseen.without(kind))
                for (i in result.indices) result[i] += p * next[i]
            }
        }
        result
    }
}
