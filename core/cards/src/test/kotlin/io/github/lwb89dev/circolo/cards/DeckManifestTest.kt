package io.github.lwb89dev.circolo.cards

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val decksDir = File(requireNotNull(System.getProperty("circolo.repoRoot")), "decks")

private val manifests: List<DeckManifest> = decksDir.listFiles()!!
    .filter { it.isDirectory }
    .map { DeckManifest.parse(File(it, "manifest.json").readText()) }
    .sortedBy { it.order }

private val translatedLanguages = listOf(
    "bg", "cs", "da", "de", "el", "es", "et", "fi", "fr", "hr", "hu", "ja",
    "lt", "lv", "nl", "pl", "pt", "ro", "ru", "sk", "sl", "sv", "zh",
)

private fun DeckManifest.texts(): List<LocalizedText> = buildList {
    addAll(regions)
    addAll(courtNames)
    history?.let(::add)
    addAll(curiosities)
    addAll(openQuestions)
    sources.mapNotNullTo(this) { it.note }
    assets?.let { addAll(listOf(it.author, it.date, it.license, it.licenseNote)) }
}

class DeckManifestTest {

    @Test
    fun `the sixteen regional decks and the French deck are all there`() {
        assertEquals(
            listOf(
                "piemontesi", "milanesi", "genovesi", "toscane", "salisburghesi", "bergamasche", "bresciane",
                "trentine", "trevisane", "triestine", "bolognesi", "piacentine", "romagnole", "napoletane",
                "siciliane", "sarde", "francesi",
            ),
            manifests.map { it.id },
        )
    }

    @Test
    fun `every manifest is consistent`() {
        manifests.forEach { assertEquals(it.id, emptyList<String>(), it.validate()) }
    }

    @Test
    fun `the declared files exist`() {
        manifests.forEach { manifest ->
            val assets = manifest.assets ?: return@forEach
            (assets.faces + listOfNotNull(assets.back)).forEach { name ->
                listOf("cards", "thumbs").forEach { folder ->
                    val file = File(decksDir, "${manifest.id}/$folder/$name.webp")
                    assertTrue("manca $file", file.isFile && file.length() > 0)
                }
            }
        }
    }

    @Test
    fun `compatibility matrix`() {
        val byId = manifests.associateBy { it.id }
        fun level(game: GameId, deck: String) = Compatibility.of(game, byId.getValue(deck)).level
        assertEquals(CompatibilityLevel.AUTHENTIC, level(GameId.SCOPA, "napoletane"))
        assertEquals(CompatibilityLevel.AUTHENTIC, level(GameId.BRISCOLA, "piemontesi"))
        assertEquals(CompatibilityLevel.ADAPTED, level(GameId.SCOPA, "bresciane"))
        assertEquals(CompatibilityLevel.ADAPTED, level(GameId.SCOPA, "francesi"))
        assertEquals(CompatibilityLevel.UNVERIFIED, level(GameId.SCOPA, "salisburghesi"))
        assertEquals(CompatibilityLevel.INCOMPATIBLE, level(GameId.BURRACO, "napoletane"))
        assertEquals(CompatibilityLevel.AUTHENTIC, level(GameId.SCALA_QUARANTA, "francesi"))
    }

    @Test
    fun `compositions have distinct cards where expected`() {
        DeckCompositions.all.forEach { composition ->
            val cards = composition.instantiate()
            assertEquals(cards.size, cards.map { it.id }.toSet().size)
        }
        assertEquals(40, DeckCompositions.LATIN_40.faces.toSet().size)
        assertEquals(108, DeckCompositions.FRENCH_DOUBLE_108.size)
        assertEquals(4, DeckCompositions.FRENCH_DOUBLE_108.faces.count { it is CardFace.Joker })
    }

    @Test
    fun `every deck text is translated in every language`() {
        val english = manifests.flatMap { it.texts() }.map { it.en }.toSet()
        translatedLanguages.forEach { language ->
            val translations = DeckTranslations.of(language)
            assertEquals(language, emptyList<String>(), english.filter { translations[it].isNullOrBlank() })
        }
    }

    @Test
    fun `a text falls back to English and Italian is kept`() {
        val text = LocalizedText(en = "river", it = "fiume")
        assertEquals("fiume", text.forLanguage("it"))
        assertEquals("river", text.forLanguage("en"))
        assertEquals("river", text.forLanguage("xx"))
        assertEquals("river", text.forLanguage("../x"))
        val history = manifests.first { it.history != null }.history!!
        assertEquals(DeckTranslations.of("de").getValue(history.en), history.forLanguage("de"))
    }
}
