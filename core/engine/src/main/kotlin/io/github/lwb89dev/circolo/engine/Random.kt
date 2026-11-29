package io.github.lwb89dev.circolo.engine

import kotlin.random.Random

/**
 * SplitMix64. È implementato qui, invece di usare `Random(seed)` della libreria
 * standard, perché la sequenza deve restare identica tra versioni di Kotlin:
 * da essa dipendono smazzate riproducibili, test e benchmark.
 *
 * Non è un generatore crittografico: le partite online dovranno ricevere
 * l'ordine del mazzo da un'altra [DeckAuthority].
 */
class SplitMix64(seed: Long) : Random() {
    private var state = seed

    override fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    override fun nextBits(bitCount: Int): Int =
        if (bitCount == 0) 0 else (nextLong() ushr (64 - bitCount)).toInt()

    /** Intero in `0 until bound`, senza distorsione del modulo. */
    fun below(bound: Int): Int {
        require(bound > 0) { "bound deve essere positivo" }
        while (true) {
            val bits = nextLong() ushr 1
            val value = bits % bound
            if (bits - value + (bound - 1) >= 0) return value.toInt()
        }
    }

    /** Fisher–Yates su una copia: la lista originale non cambia. */
    fun <T> shuffled(items: List<T>): List<T> {
        val result = items.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val j = below(i + 1)
            val swap = result[i]
            result[i] = result[j]
            result[j] = swap
        }
        return result
    }
}
