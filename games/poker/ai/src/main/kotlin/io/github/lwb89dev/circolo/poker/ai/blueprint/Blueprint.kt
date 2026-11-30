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
 * La strategia media imparata dal CFR: per ogni nodo di decisione e gruppo di
 * mani, le probabilità delle mosse in un byte ciascuna.
 */
class Blueprint(val game: AbstractGame, private val strategy: Array<ByteArray?>) {

    /** Le probabilità delle mosse di [node] per il gruppo [bucket]; `null` se mai visitato. */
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

        /** Le profondità addestrate, in grandi bui o inviti. */
        val STACKS = intArrayOf(25, 100)

        fun resource(variant: PokerVariant, stack: Int): String =
            "poker/${if (variant == PokerVariant.TEXAS) "texas" else "italiano"}-$stack.bin"

        fun read(input: InputStream): Blueprint {
            DataInputStream(GZIPInputStream(input)).use { data ->
                require(data.readInt() == MAGIC) { "non è una strategia" }
                require(data.readInt() == VERSION) { "versione sconosciuta" }
                val variant = PokerVariant.entries[data.readInt()]
                val game = AbstractGame(variant, data.readInt())
                require(data.readInt() == game.nodes.size) { "albero diverso da quello addestrato" }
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

        /** La strategia inclusa nell'app, o `null` se manca. */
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
