package io.github.lwb89dev.circolo.design

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.lwb89dev.circolo.cards.DeckManifest
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Deck manifests and images, read from the app assets (works offline). */
class DeckLibrary(private val context: Context) {

    /** All the decks, in catalogue order. */
    val manifests: List<DeckManifest> by lazy {
        context.assets.list(ROOT).orEmpty()
            // Some implementations list "folder/file" for folders with a single file.
            .map { it.substringBefore('/') }
            .distinct()
            .map { id -> context.assets.open("$ROOT/$id/manifest.json").bufferedReader().use { it.readText() } }
            .map(DeckManifest::parse)
            .sortedBy { it.order }
    }

    fun manifest(id: String): DeckManifest? = manifests.firstOrNull { it.id == id }

    private val cache = object : LruCache<String, ImageBitmap>(cacheKilobytes()) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4 / 1024
    }

    /** Image already in memory, useful to keep cards from flickering. */
    fun cached(deck: String, key: String, thumbnail: Boolean): ImageBitmap? = cache.get(path(deck, key, thumbnail))

    suspend fun load(deck: String, key: String, thumbnail: Boolean): ImageBitmap? {
        val path = path(deck, key, thumbnail)
        cache.get(path)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                context.assets.open(path).use(BitmapFactory::decodeStream)?.asImageBitmap()?.also { cache.put(path, it) }
            } catch (_: IOException) {
                null
            }
        }
    }

    /** Preloads the chosen deck before sitting down at the table. */
    suspend fun preload(deck: String) {
        val assets = manifest(deck)?.assets ?: return
        (assets.faces + listOfNotNull(assets.back)).forEach { load(deck, it, thumbnail = false) }
    }

    private fun path(deck: String, key: String, thumbnail: Boolean) =
        "$ROOT/$deck/${if (thumbnail) "thumbs" else "cards"}/$key.webp"

    // A 40-card deck at full resolution takes about 65 MB: at most one eighth of the memory granted to the app is
    // kept, capped at 80 MB.
    private fun cacheKilobytes(): Int = (Runtime.getRuntime().maxMemory() / 8 / 1024).coerceIn(16_384, 81_920).toInt()

    private companion object {
        const val ROOT = "decks"
    }
}
