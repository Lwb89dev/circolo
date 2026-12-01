package io.github.lwb89dev.circolo.poker.ai.blueprint

import io.github.lwb89dev.circolo.poker.PokerVariant
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * The average strategy learned by CFR: for each decision node and hand group, the move probabilities in one byte
 * each.
 */
class Blueprint(val game: AbstractGame, private val strategy: Array<ByteArray?>) {

    /** The move probabilities of [node] for group [bucket]; `null` if never visited. */
    fun probabilities(node: Int, bucket: Int): FloatArray? {
        val moves = game.nodes[node].moves.size
        val bytes = strategy[node] ?: return null
        val result = FloatArray(moves) { (bytes[bucket * moves + it].toInt() and 0xFF) / 255f }
        return if (result.sum() > 0.01f) result else null
    }

    fun write(output: OutputStream) {
        DataOutputStream(GZIPOutputStream(output)).use { data ->
            data.writeInt(MAGIC)
            data.writeInt(VERSION)
            data.writeInt(game.variant.ordinal)
            data.writeInt(game.stack)
            data.writeInt(game.nodes.size)
            for (bytes in strategy) if (bytes != null) data.write(bytes)
        }
    }

    companion object {
        private const val MAGIC = 0x43343042
        private const val VERSION = 1

        /** The trained depths, in big blinds or antes. */
        val STACKS = intArrayOf(25, 100)

        fun resource(variant: PokerVariant, stack: Int): String =
            "poker/${if (variant == PokerVariant.TEXAS) "texas" else "italiano"}-$stack.bin"

        fun read(input: InputStream): Blueprint {
            DataInputStream(GZIPInputStream(input)).use { data ->
                require(data.readInt() == MAGIC) { "not a strategy file" }
                require(data.readInt() == VERSION) { "unknown version" }
                val variant = PokerVariant.entries[data.readInt()]
                val game = AbstractGame(variant, data.readInt())
                require(data.readInt() == game.nodes.size) { "tree differs from the trained one" }
                val strategy = arrayOfNulls<ByteArray>(game.nodes.size)
                game.nodes.forEachIndexed { index, node ->
                    if (node.player >= 0) {
                        val bytes = ByteArray(node.moves.size * Buckets.count(variant, node.street))
                        data.readFully(bytes)
                        strategy[index] = bytes
                    }
                }
                return Blueprint(game, strategy)
            }
        }

        private val loaded = ConcurrentHashMap<String, Result<Blueprint>>()

        /** The strategy bundled with the app, or `null` if missing. */
        fun bundled(variant: PokerVariant, stack: Int): Blueprint? {
            val name = resource(variant, stack)
            return loaded.getOrPut(name) {
                runCatching {
                    val stream = requireNotNull(Blueprint::class.java.classLoader?.getResourceAsStream(name)) { name }
                    stream.use(::read)
                }
            }.getOrNull()
        }
    }
}
