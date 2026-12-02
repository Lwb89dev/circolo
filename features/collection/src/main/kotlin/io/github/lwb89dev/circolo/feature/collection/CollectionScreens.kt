package io.github.lwb89dev.circolo.feature.collection

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Compatibility
import io.github.lwb89dev.circolo.cards.CompatibilityLevel
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.DeckManifest
import io.github.lwb89dev.circolo.cards.GameId
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.cards.SuitFamily
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.PageScaffold
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ProvideDeckStyle
import io.github.lwb89dev.circolo.design.deckStyle
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.design.WideWidth
import io.github.lwb89dev.circolo.design.TwoColumnsFrom
import io.github.lwb89dev.circolo.design.cardName
import io.github.lwb89dev.circolo.design.R as DesignR

@Composable
private fun familyName(family: SuitFamily): String = stringResource(
    when (family) {
        SuitFamily.ITALIAN -> R.string.family_italian
        SuitFamily.SPANISH -> R.string.family_spanish
        SuitFamily.FRENCH -> R.string.family_french
        SuitFamily.GERMAN -> R.string.family_german
    },
)

@Composable
private fun language(): String = LocalConfiguration.current.locales[0].language

@Composable
fun CollectionScreen(decks: List<DeckManifest>, favorite: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    PageScaffold(stringResource(R.string.collection_title), onBack, maxWidth = WideWidth) {
        // Two columns when there is room for them.
        BoxWithConstraints {
            val columns = if (maxWidth >= TwoColumnsFrom - 40.dp) 2 else 1

            @Composable
            fun rows(list: List<DeckManifest>) = list.chunked(columns).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    pair.forEach { deck ->
                        Box(Modifier.weight(1f)) { DeckRow(deck, deck.id == favorite) { onOpen(deck.id) } }
                    }
                    if (pair.size < columns) Spacer(Modifier.weight(1f))
                }
            }
            Column {
                Text(
                    stringResource(R.string.collection_intro, decks.count { it.assets != null }, decks.size),
                    style = MaterialTheme.typography.bodyMedium,
                )
                // First the decks you can play with, then the others grouped by suits.
                val (ready, waiting) = decks.partition { it.assets != null }
                if (ready.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.collection_ready))
                    rows(ready)
                }
                SuitFamily.entries.forEach { family ->
                    val inFamily = waiting.filter { it.family == family }
                    if (inFamily.isNotEmpty()) {
                        SectionTitle(familyName(family))
                        rows(inFamily)
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun DeckRow(deck: DeckManifest, favorite: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("deck-${deck.id}")) {
        Row(
            Modifier.heightIn(min = 76.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Only decks with real images have a preview: no fake drawings.
            Box(Modifier.width(44.dp).height(44.dp / deckStyle(deck.id).ratio), contentAlignment = Alignment.Center) {
                if (deck.assets != null) {
                    PlayingCard(deck.id, CardFace.Suited(Suit.COINS, Rank.ACE), thumbnail = true, describe = false)
                } else {
                    Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(deck.name, style = MaterialTheme.typography.titleLarge)
                val state = when {
                    favorite -> stringResource(R.string.deck_favorite)
                    deck.assets != null -> stringResource(R.string.deck_ready)
                    else -> stringResource(R.string.deck_missing)
                }
                Text(state, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.width(120.dp), style = MaterialTheme.typography.labelMedium)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun DeckScreen(deck: DeckManifest, favorite: Boolean, onBack: () -> Unit, onFavorite: () -> Unit) {
    ProvideDeckStyle(deck.id) { DeckContent(deck, favorite, onBack, onFavorite) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeckContent(deck: DeckManifest, favorite: Boolean, onBack: () -> Unit, onFavorite: () -> Unit) {
    var zoomed by remember { mutableStateOf<CardFace?>(null) }
    var zoomedBack by remember { mutableStateOf(false) }
    val language = language()

    PageScaffold(deck.name, onBack) {
        if (deck.alternativeNames.isNotEmpty()) {
            Text(deck.alternativeNames.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        }
        Fact(stringResource(R.string.deck_family), familyName(deck.family))
        if (deck.regions.isNotEmpty()) {
            Fact(stringResource(R.string.deck_regions), deck.regions.joinToString(", ") { it.forLanguage(language) })
        }
        Fact(stringResource(R.string.deck_cards), deck.cardCounts.joinToString(" / "))
        Fact(stringResource(R.string.deck_courts), deck.courtNames.joinToString(", ") { it.forLanguage(language) })
        deck.sizeMm?.let { Fact(stringResource(R.string.deck_size), stringResource(R.string.deck_size_value, it.width, it.height)) }

        deck.history?.let {
            SectionTitle(stringResource(R.string.deck_history))
            Text(it.forLanguage(language), style = MaterialTheme.typography.bodyMedium)
        }
        if (deck.curiosities.isNotEmpty()) {
            SectionTitle(stringResource(R.string.deck_curiosities))
            deck.curiosities.forEach {
                Text(it.forLanguage(language), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionTitle(stringResource(R.string.deck_games))
        listOf(
            GameId.SCOPA to R.string.game_scopa,
            GameId.BRISCOLA to R.string.game_briscola,
            GameId.BRISCOLA_CHIAMATA to R.string.game_chiamata,
            GameId.TRESSETTE to R.string.game_tressette,
            GameId.SETTE_E_MEZZO to R.string.game_setteemezzo,
            GameId.SCALA_QUARANTA to R.string.game_scala40,
            GameId.BURRACO to R.string.game_burraco,
            GameId.TEXAS to R.string.game_texas,
            GameId.POKER_ITALIANO to R.string.game_poker,
        ).forEach { (game, name) ->
            val level = Compatibility.of(game, deck).level
            Fact(
                stringResource(name),
                stringResource(
                    when (level) {
                        CompatibilityLevel.AUTHENTIC -> R.string.compat_authentic
                        CompatibilityLevel.ADAPTED -> R.string.compat_adapted
                        CompatibilityLevel.UNVERIFIED -> R.string.compat_unverified
                        CompatibilityLevel.INCOMPATIBLE -> R.string.compat_no
                    },
                ),
            )
        }

        val assets = deck.assets
        if (assets != null) {
            SectionTitle(stringResource(R.string.deck_all_cards))
            val faces = DeckCompositions.byId(requireNotNull(deck.composition)).faces
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                faces.forEach { face ->
                    val name = cardName(face)
                    PlayingCard(
                        deck.id,
                        face,
                        Modifier.width(60.dp).clickable(onClickLabel = name) { zoomed = face }.testTag("card-${face.key}"),
                        thumbnail = true,
                    )
                }
                if (assets.back != null) {
                    PlayingCard(deck.id, null, Modifier.width(60.dp).clickable { zoomedBack = true }, thumbnail = true)
                }
            }
            CircoloButton(
                stringResource(if (favorite) R.string.deck_is_favorite else R.string.deck_set_favorite),
                onFavorite,
                Modifier.fillMaxWidth().padding(top = 20.dp).testTag("favorite"),
                enabled = !favorite,
            )

            SectionTitle(stringResource(R.string.deck_provenance))
            Fact(stringResource(R.string.deck_author), assets.author.forLanguage(language))
            Fact(stringResource(R.string.deck_license), assets.license.forLanguage(language))
            Text(assets.licenseNote.forLanguage(language), style = MaterialTheme.typography.bodySmall)
            if (assets.review == "pending-review") {
                Text(stringResource(R.string.deck_pending_review), style = MaterialTheme.typography.bodySmall)
            }
        }

        if (deck.openQuestions.isNotEmpty()) {
            SectionTitle(stringResource(R.string.deck_open_questions))
            deck.openQuestions.forEach { Text("• ${it.forLanguage(language)}", style = MaterialTheme.typography.bodySmall) }
        }
        SectionTitle(stringResource(R.string.deck_sources))
        deck.sources.forEach { source ->
            Text(source.title, style = MaterialTheme.typography.bodyMedium)
            // The app does not use the network: the address is shown as text.
            Text(source.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            source.note?.let { Text(it.forLanguage(language), style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(32.dp))
    }

    val face = zoomed
    if (face != null || zoomedBack) {
        val close = {
            zoomed = null
            zoomedBack = false
        }
        Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxSize().clickable(onClickLabel = stringResource(DesignR.string.action_close), onClick = close)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.weight(1f, fill = false)) { PlayingCard(deck.id, face) }
                TextButton(close) {
                    Text(stringResource(DesignR.string.action_close), color = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
    }
}
