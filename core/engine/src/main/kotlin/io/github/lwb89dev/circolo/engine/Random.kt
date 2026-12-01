package io.github.lwb89dev.circolo.engine

import kotlin.random.Random

/**
 * SplitMix64. It is implemented here instead of using the standard library's `Random(seed)` because the sequence must
 * stay identical across Kotlin versions: reproducible deals, tests and benchmarks depend on it.
 *
 * It is not a cryptographic generator: online games will have to receive the order of the deck from another
 * [DeckAuthority].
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

    /** Integer in `0 until bound`, without modulo bias. */
    fun below(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        while (true) {
            val bits = nextLong() ushr 1
            val value = bits % bound
            if (bits - value + (bound - 1) >= 0) return value.toInt()
        }
    }

    /** Fisher–Yates on a copy: the original list does not change. */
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
