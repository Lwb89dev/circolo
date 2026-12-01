package io.github.lwb89dev.circolo.poker.ai.table

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.exp

/**
 * A small dense network: rectified hidden layers, a linear output. It is what level 7 plays with at tables of more
 * than two; the trainer (`tools/poker-trainer`) fills the weights.
 *
 * @param sizes inputs, hidden layers, outputs
 * @param weights for each layer, `outputs × inputs` values by output
 */
class Net(val sizes: IntArray, val weights: Array<FloatArray>, val biases: Array<FloatArray>) {

    init {
        require(sizes.size >= 2 && weights.size == sizes.size - 1 && biases.size == weights.size) { "malformed network" }
        for (layer in weights.indices) {
            require(weights[layer].size == sizes[layer] * sizes[layer + 1] && biases[layer].size == sizes[layer + 1]) {
                "malformed layer $layer"
            }
        }
    }

    val inputs: Int get() = sizes.first()
    val outputs: Int get() = sizes.last()

    fun forward(input: FloatArray): FloatArray {
        require(input.size == inputs) { "the network takes $inputs values" }
        var current = input
        for (layer in weights.indices) {
            val from = sizes[layer]
            val w = weights[layer]
            val next = FloatArray(sizes[layer + 1])
            for (o in next.indices) {
                var sum = biases[layer][o]
                val offset = o * from
                for (i in 0 until from) sum += w[offset + i] * current[i]
                next[o] = if (layer < weights.lastIndex && sum < 0f) 0f else sum
            }
            current = next
        }
        return current
    }

    fun write(output: OutputStream) {
        DataOutputStream(GZIPOutputStream(output)).use { data ->
            data.writeInt(MAGIC)
            data.writeInt(sizes.size)
            sizes.forEach(data::writeInt)
            for (layer in weights.indices) {
                weights[layer].forEach(data::writeFloat)
                biases[layer].forEach(data::writeFloat)
            }
        }
    }

    companion object {
        private const val MAGIC = 0x4334304e
        private const val MAX_LAYERS = 8
        private const val MAX_WIDTH = 1_024

        fun read(input: InputStream): Net = DataInputStream(GZIPInputStream(input)).use { data ->
            require(data.readInt() == MAGIC) { "not a network file" }
            val count = data.readInt()
            require(count in 2..MAX_LAYERS) { "unexpected number of layers" }
            val sizes = IntArray(count) { data.readInt().also { size -> require(size in 1..MAX_WIDTH) } }
            val weights = ArrayList<FloatArray>()
            val biases = ArrayList<FloatArray>()
            for (layer in 0 until count - 1) {
                weights += FloatArray(sizes[layer] * sizes[layer + 1]) { data.readFloat() }
                biases += FloatArray(sizes[layer + 1]) { data.readFloat() }
            }
            Net(sizes, weights.toTypedArray(), biases.toTypedArray())
        }

        /** Probabilities over the [legal] moves; the others get zero. */
        fun softmax(logits: FloatArray, legal: BooleanArray): FloatArray {
            var most = Float.NEGATIVE_INFINITY
            for (i in logits.indices) if (legal[i] && logits[i] > most) most = logits[i]
            val result = FloatArray(logits.size)
            var total = 0f
            for (i in logits.indices) {
                if (!legal[i]) continue
                result[i] = exp(logits[i] - most)
                total += result[i]
            }
            for (i in result.indices) result[i] /= total
            return result
        }
    }
}
