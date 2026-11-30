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

/** Manifest e immagini dei mazzi, letti dagli asset dell'app (funziona senza rete). */
class DeckLibrary(private val context: Context) {

    /** Tutti i mazzi, nell'ordine di catalogo. */
    val manifests: List<DeckManifest> by lazy {
        context.assets.list(ROOT).orEmpty()
            // Alcune implementazioni elencano "cartella/file" per le cartelle con un solo file.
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

    /** Immagine già in memoria, utile per non far lampeggiare le carte. */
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

    /** Carica in anticipo il mazzo scelto, prima di sedersi al tavolo. */
    suspend fun preload(deck: String) {
        val assets = manifest(deck)?.assets ?: return
        (assets.faces + listOfNotNull(assets.back)).forEach { load(deck, it, thumbnail = false) }
    }

    private fun path(deck: String, key: String, thumbnail: Boolean) =
        "$ROOT/$deck/${if (thumbnail) "thumbs" else "cards"}/$key.webp"

    // Un mazzo da 40 carte a piena risoluzione occupa circa 65 MB: si tiene al
    // massimo un ottavo della memoria concessa all'app, con un tetto di 80 MB.
    private fun cacheKilobytes(): Int = (Runtime.getRuntime().maxMemory() / 8 / 1024).coerceIn(16_384, 81_920).toInt()

    private companion object {
        const val ROOT = "decks"
    }
}
