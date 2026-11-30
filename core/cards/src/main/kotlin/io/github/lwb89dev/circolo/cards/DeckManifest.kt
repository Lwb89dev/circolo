package io.github.lwb89dev.circolo.cards

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class SuitFamily {
    @SerialName("italian") ITALIAN,
    @SerialName("spanish") SPANISH,
    @SerialName("french") FRENCH,
    @SerialName("german") GERMAN,
}

/** Testo in più lingue; l'italiano è obbligatorio, l'inglese può mancare. */
@Serializable
data class LocalizedText(val it: String, val en: String? = null) {
    fun forLanguage(language: String): String = if (language == "it") it else en ?: it
}

@Serializable
data class SizeMm(val width: Int, val height: Int)

@Serializable
data class ManifestSource(val title: String, val url: String, val note: String? = null)

/** Presente solo quando esistono davvero dei file grafici per il mazzo. */
@Serializable
data class DeckAssets(
    val version: Int,
    /** Stato del controllo qualità: `pending-review` finché un umano non approva. */
    val review: String,
    val author: LocalizedText,
    val date: String,
    val license: String,
    val licenseNote: LocalizedText,
    val widthPx: Int,
    val heightPx: Int,
    /** Chiavi [CardFace.key] disponibili. */
    val faces: List<String>,
    val back: String? = null,
    /** L'esemplare riprodotto ha proporzioni diverse dalla taglia indicata in `sizeMm`. */
    val exemplarRatioDiffers: Boolean = false,
)

/**
 * Scheda di un mazzo. Il file canonico è `decks/<id>/manifest.json` nella radice
 * del repository: lo leggono l'app, il generatore Node e i test.
 *
 * Regola editoriale: un campo non documentato da una fonte resta vuoto.
 */
@Serializable
data class DeckManifest(
    val id: String,
    val name: String,
    val alternativeNames: List<String> = emptyList(),
    val family: SuitFamily,
    val order: Int,
    val regions: List<String> = emptyList(),
    /** Id di [DeckCompositions]; `null` quando la composizione non è verificata. */
    val composition: String? = null,
    /** Numero di carte del mazzo tradizionale (può avere più formati). */
    val cardCounts: List<Int> = emptyList(),
    val courtNames: List<String> = emptyList(),
    val sizeMm: SizeMm? = null,
    val history: LocalizedText? = null,
    val curiosities: List<LocalizedText> = emptyList(),
    /** Punti ancora da verificare, esposti nella documentazione. */
    val openQuestions: List<String> = emptyList(),
    val sources: List<ManifestSource> = emptyList(),
    val assets: DeckAssets? = null,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = false }

        fun parse(text: String): DeckManifest = json.decodeFromString(serializer(), text)
    }

    /** Problemi di coerenza interna; lista vuota se il manifest è valido. */
    fun validate(): List<String> = buildList {
        if (!id.matches(Regex("[a-z]+"))) add("id non valido: $id")
        if (name.isBlank()) add("nome mancante")
        if (sources.isEmpty()) add("nessuna fonte")
        sources.filterNot { it.url.startsWith("https://") }.forEach { add("fonte non https: ${it.url}") }
        composition?.let { compositionId ->
            if (DeckCompositions.all.none { it.id == compositionId }) add("composizione sconosciuta: $compositionId")
        }
        assets?.let { assets ->
            val expected = composition?.let { DeckCompositions.byId(it).faces.map(CardFace::key).toSet() }
            if (expected == null) {
                add("asset presenti ma composizione non dichiarata")
            } else {
                (expected - assets.faces.toSet()).forEach { add("faccia mancante negli asset: $it") }
                // Il mazzo francese può portare i due jolly, che servono a Scala Quaranta e Burraco.
                val optional = if (composition == DeckCompositions.FRENCH_52.id) setOf("joker_0", "joker_1") else emptySet()
                (assets.faces.toSet() - expected - optional).forEach { add("faccia non prevista negli asset: $it") }
            }
            if (assets.faces.size != assets.faces.toSet().size) add("facce duplicate negli asset")
        }
    }
}
