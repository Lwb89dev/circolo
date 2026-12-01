package io.github.lwb89dev.circolo.trainer

import io.github.lwb89dev.circolo.poker.ai.table.Net
import kotlin.math.sqrt
import kotlin.random.Random

/** The trainable form of [Net]: all the weights in one array, with gradients and Adam. */
class Mlp private constructor(val sizes: IntArray, val params: FloatArray) {

    /** Where the weights of each layer start; its biases follow them. */
    private val offsets = IntArray(sizes.size - 1).also { offsets ->
        var at = 0
        for (layer in offsets.indices) {
            offsets[layer] = at
            at += sizes[layer] * sizes[layer + 1] + sizes[layer + 1]
        }
    }

    /** Buffers for one forward and backward pass; each thread has its own. */
    class Scratch(sizes: IntArray) {
        val activations = Array(sizes.size) { FloatArray(sizes[it]) }
        val deltas = Array(sizes.size) { FloatArray(sizes[it]) }
    }

    fun scratch() = Scratch(sizes)

    fun copy() = Mlp(sizes, params.copyOf())

    /** The output is the last of the scratch's activations. */
    fun forward(input: FloatArray, scratch: Scratch): FloatArray {
        input.copyInto(scratch.activations[0])
        for (layer in offsets.indices) {
            val from = sizes[layer]
            val to = sizes[layer + 1]
            val x = scratch.activations[layer]
            val y = scratch.activations[layer + 1]
            val base = offsets[layer]
            val biases = base + from * to
            val hidden = layer < offsets.lastIndex
            for (o in 0 until to) {
                var sum = params[biases + o]
                var w = base + o * from
                var i = 0
                var a = 0f
                var b = 0f
                var c = 0f
                var d = 0f
                // Four sums side by side: the processor can run them together.
                while (i + 4 <= from) {
                    a += params[w] * x[i]
                    b += params[w + 1] * x[i + 1]
                    c += params[w + 2] * x[i + 2]
                    d += params[w + 3] * x[i + 3]
                    w += 4
                    i += 4
                }
                while (i < from) {
                    sum += params[w++] * x[i++]
                }
                sum += a + b + c + d
                y[o] = if (hidden && sum < 0f) 0f else sum
            }
        }
        return scratch.activations.last()
    }

    /** Adds to [gradient] the slope for the last [forward], given the slope [output] at the outputs. */
    fun backward(scratch: Scratch, output: FloatArray, gradient: FloatArray) {
        output.copyInto(scratch.deltas.last())
        for (layer in offsets.indices.reversed()) {
            val from = sizes[layer]
            val to = sizes[layer + 1]
            val x = scratch.activations[layer]
            val delta = scratch.deltas[layer + 1]
            val below = scratch.deltas[layer]
            below.fill(0f)
            val base = offsets[layer]
            val biases = base + from * to
            for (o in 0 until to) {
                val d = delta[o]
                if (d == 0f) continue
                val row = base + o * from
                for (i in 0 until from) gradient[row + i] += d * x[i]
                for (i in 0 until from) below[i] += d * params[row + i]
                gradient[biases + o] += d
            }
            // A rectified unit that was off passes nothing down.
            if (layer > 0) for (i in 0 until from) if (x[i] <= 0f) below[i] = 0f
        }
    }

    fun net(): Net = Net(
        sizes,
        Array(offsets.size) { params.copyOfRange(offsets[it], offsets[it] + sizes[it] * sizes[it + 1]) },
        Array(offsets.size) {
            val start = offsets[it] + sizes[it] * sizes[it + 1]
            params.copyOfRange(start, start + sizes[it + 1])
        },
    )

    companion object {
        fun random(sizes: IntArray, seed: Int, outputScale: Float): Mlp {
            val random = java.util.Random(seed.toLong())
            val values = ArrayList<Float>()
            for (layer in 0 until sizes.size - 1) {
                val scale = sqrt(2f / sizes[layer]) * if (layer == sizes.size - 2) outputScale else 1f
                repeat(sizes[layer] * sizes[layer + 1]) { values += random.nextGaussian().toFloat() * scale }
                repeat(sizes[layer + 1]) { values += 0f }
            }
            return Mlp(sizes, values.toFloatArray())
        }

        fun of(net: Net): Mlp {
            val values = ArrayList<Float>()
            for (layer in net.weights.indices) {
                net.weights[layer].forEach { values += it }
                net.biases[layer].forEach { values += it }
            }
            return Mlp(net.sizes, values.toFloatArray())
        }
    }
}

class Adam(size: Int) {
    private val mean = FloatArray(size)
    private val variance = FloatArray(size)
    private var steps = 0

    fun step(params: FloatArray, gradient: FloatArray, rate: Float) {
        // A very steep slope is shortened: one wild pot must not throw the network off.
        var norm = 0.0
        for (g in gradient) norm += g.toDouble() * g
        val shrink = minOf(1.0, 1.0 / (sqrt(norm) + 1e-9)).toFloat()
        steps++
        val first = 1f - Math.pow(0.9, steps.toDouble()).toFloat()
        val second = 1f - Math.pow(0.999, steps.toDouble()).toFloat()
        for (i in params.indices) {
            val g = gradient[i] * shrink
            mean[i] = 0.9f * mean[i] + 0.1f * g
            variance[i] = 0.999f * variance[i] + 0.001f * g * g
            params[i] -= rate * (mean[i] / first) / (sqrt(variance[i] / second) + 1e-8f)
        }
    }
}

internal fun shuffledIndices(size: Int, random: Random): IntArray {
    val result = IntArray(size) { it }
    for (i in size - 1 downTo 1) {
        val j = random.nextInt(i + 1)
        val t = result[i]
        result[i] = result[j]
        result[j] = t
    }
    return result
}
