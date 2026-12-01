package io.github.lwb89dev.circolo.cards

import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Serializable
enum class SuitFamily {
    @SerialName("italian") ITALIAN,
    @SerialName("spanish") SPANISH,
    @SerialName("french") FRENCH,
    @SerialName("german") GERMAN,
}

/**
 * Text in several languages; English is required, Italian may be missing. The other languages come from
 * `i18n/<language>.json` (see [DeckTranslations]).
 */
@Serializable
data class LocalizedText(val en: String, val it: String? = null) {
    fun forLanguage(language: String): String = when (language) {
        "en" -> en
        "it" -> it ?: en
        else -> DeckTranslations.of(language)[en] ?: en
    }
}

/**
 * Translations of the deck texts, keyed by the English text. They are machine translations that no native speaker
 * has read yet; a text without a translation stays in English.
 */
internal object DeckTranslations {
    private val cache = ConcurrentHashMap<String, Map<String, String>>()

    fun of(language: String): Map<String, String> = cache.getOrPut(language) { load(language) }

    private fun load(language: String): Map<String, String> {
        // Only a language code can name a file: nothing else is looked up.
        if (language.isEmpty() || !language.all { it in 'a'..'z' }) return emptyMap()
        val stream = DeckTranslations::class.java.classLoader?.getResourceAsStream("i18n/$language.json")
            ?: return emptyMap()
        return stream.bufferedReader().use {
            Json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), it.readText())
        }
    }
}

@Serializable
data class SizeMm(val width: Int, val height: Int)

@Serializable
data class ManifestSource(val title: String, val url: String, val note: LocalizedText? = null)

/** Present only when artwork files really exist for the deck. */
@Serializable
data class DeckAssets(
    val version: Int,
    /** Quality control status: `pending-review` until a human approves. */
    val review: String,
    val author: LocalizedText,
    val date: LocalizedText,
    val license: LocalizedText,
    val licenseNote: LocalizedText,
    val widthPx: Int,
    val heightPx: Int,
    /** Available [CardFace.key] keys. */
    val faces: List<String>,
    val back: String? = null,
    /** The reproduced copy has proportions that differ from the size given in `sizeMm`. */
    val exemplarRatioDiffers: Boolean = false,
)

/**
 * A deck's record. The canonical file is `decks/<id>/manifest.json` at the repository root: the app, the Node
 * generator and the tests read it.
 *
 * Editorial rule: a field not documented by a source stays empty.
 */
@Serializable
data class DeckManifest(
    val id: String,
    val name: String,
    val alternativeNames: List<String> = emptyList(),
    val family: SuitFamily,
    val order: Int,
    val regions: List<LocalizedText> = emptyList(),
    /** Id of [DeckCompositions]; `null` when the composition is not verified. */
    val composition: String? = null,
    /** Number of cards of the traditional deck (it may come in several formats). */
    val cardCounts: List<Int> = emptyList(),
    val courtNames: List<LocalizedText> = emptyList(),
    val sizeMm: SizeMm? = null,
    val history: LocalizedText? = null,
    val curiosities: List<LocalizedText> = emptyList(),
    /** Points still to be verified, shown in the documentation. */
    val openQuestions: List<LocalizedText> = emptyList(),
    val sources: List<ManifestSource> = emptyList(),
    val assets: DeckAssets? = null,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = false }

        fun parse(text: String): DeckManifest = json.decodeFromString(serializer(), text)
    }

    /** Internal consistency problems; empty list if the manifest is valid. */
    fun validate(): List<String> = buildList {
        if (!id.matches(Regex("[a-z]+"))) add("invalid id: $id")
        if (name.isBlank()) add("missing name")
        if (sources.isEmpty()) add("no source")
        sources.filterNot { it.url.startsWith("https://") }.forEach { add("source is not https: ${it.url}") }
        composition?.let { compositionId ->
            if (DeckCompositions.all.none { it.id == compositionId }) add("unknown composition: $compositionId")
        }
        assets?.let { assets ->
            val expected = composition?.let { DeckCompositions.byId(it).faces.map(CardFace::key).toSet() }
            if (expected == null) {
                add("assets present but composition not declared")
            } else {
                (expected - assets.faces.toSet()).forEach { add("face missing from assets: $it") }
                // The French deck may carry the two jokers, needed by Scala Quaranta and Burraco.
                val optional = if (composition == DeckCompositions.FRENCH_52.id) setOf("joker_0", "joker_1") else emptySet()
                (assets.faces.toSet() - expected - optional).forEach { add("face not expected in assets: $it") }
            }
            if (assets.faces.size != assets.faces.toSet().size) add("duplicate faces in assets")
        }
    }
}
