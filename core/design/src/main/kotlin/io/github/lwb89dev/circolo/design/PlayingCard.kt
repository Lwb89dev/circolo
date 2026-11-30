package io.github.lwb89dev.circolo.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.cards.SuitFamily

/** Il fornitore delle immagini dei mazzi; assente nelle anteprime e in alcuni test. */
val LocalDeckLibrary = compositionLocalOf<DeckLibrary?> { null }

/** Proporzioni delle Napoletane di riferimento (51×82 mm). */
const val CARD_RATIO = 510f / 820f

/** Ciò che cambia da un mazzo all'altro: la forma delle carte e i nomi dei semi. */
data class DeckStyle(val ratio: Float = CARD_RATIO, val family: SuitFamily = SuitFamily.SPANISH)

/** Lo stile del mazzo in uso al tavolo o nella scheda aperta. */
val LocalDeckStyle = compositionLocalOf { DeckStyle() }

@Composable
fun deckStyle(deck: String): DeckStyle {
    val manifest = LocalDeckLibrary.current?.manifest(deck) ?: return DeckStyle()
    val assets = manifest.assets
    val ratio = if (assets == null) CARD_RATIO else assets.widthPx.toFloat() / assets.heightPx
    return DeckStyle(ratio, manifest.family)
}

/** Fornisce a [content] proporzioni e nomi dei semi del mazzo [deck]. */
@Composable
fun ProvideDeckStyle(deck: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDeckStyle provides deckStyle(deck), content = content)
}

enum class CardEmphasis {
    NONE,

    /** Scelta dal giocatore. */
    SELECTED,

    /** Può essere presa, o è suggerita. */
    HIGHLIGHTED,

    /** Non pertinente in questo momento (tutorial e suggerimenti). */
    DIMMED,
}

/**
 * Una carta. La larghezza o l'altezza vanno imposte dal chiamante: le
 * proporzioni sono fisse e l'immagine non viene mai deformata.
 *
 * @param face `null` per il dorso
 * @param lift solleva la carta selezionata (nella mano)
 * @param describe `false` quando un contenitore descrive già la carta a TalkBack
 */
@Composable
fun PlayingCard(
    deck: String,
    face: CardFace?,
    modifier: Modifier = Modifier,
    emphasis: CardEmphasis = CardEmphasis.NONE,
    lift: Boolean = false,
    thumbnail: Boolean = false,
    describe: Boolean = true,
) {
    val presentation = LocalPresentation.current
    val library = LocalDeckLibrary.current
    val key = face?.key ?: "back"
    // Il testo sostitutivo compare solo se l'immagine manca davvero, non mentre arriva.
    val cached = library?.cached(deck, key, thumbnail)
    // Cambiando carta si riparte da capo: mai l'immagine della carta di prima.
    val loaded by key(deck, key, thumbnail) {
        produceState(cached to (cached != null || library == null), library) {
            if (library != null) value = library.load(deck, key, thumbnail) to true
        }
    }
    val description = if (face == null) stringResource(R.string.card_back) else cardName(face)
    val shape = RoundedCornerShape(percent = 6)
    val elevation by animateDpAsState(
        if (lift && emphasis == CardEmphasis.SELECTED) (-14).dp else 0.dp,
        tween(presentation.millis(140)),
        label = "lift",
    )
    val outline = when (emphasis) {
        CardEmphasis.SELECTED -> if (presentation.highContrast) 5.dp to Color(0xFFFFD400) else 3.dp to Palette.BrassLight
        CardEmphasis.HIGHLIGHTED -> if (presentation.highContrast) 4.dp to Color(0xFFFFD400) else 2.dp to Palette.BordeauxLight
        else -> null
    }

    Box(
        modifier
            .offset(y = elevation)
            .aspectRatio(deckStyle(deck).ratio)
            .clearAndSetSemantics { if (describe) contentDescription = description }
            .shadow(if (emphasis == CardEmphasis.SELECTED) 8.dp else 2.dp, shape)
            .clip(shape)
            .background(if (face == null) Palette.Bordeaux else Palette.PaperLight),
    ) {
        val (bitmap, settled) = loaded
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else if (settled && face != null) {
            // Immagine mancante: si scrive che carta è, senza fingere un disegno.
            CardText(shortName(face), Modifier.align(Alignment.Center), Palette.Ink)
        }
        if (emphasis == CardEmphasis.DIMMED) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        // Etichetta compatta in un angolo, per coprire il meno possibile del disegno.
        if (presentation.cardLabels && face is CardFace.Suited && bitmap != null) {
            CardText(
                stringResource(R.string.card_label, rankShort(face.rank), suitShort(face.suit)),
                Modifier.align(Alignment.TopStart).padding(2.dp)
                    .background(Color(0xEBFFFFFF), RoundedCornerShape(3.dp)).padding(horizontal = 3.dp),
                Color.Black,
            )
        }
        // Il contorno è disegnato sopra l'immagine; la selezione non si affida solo al colore:
        // le carte scelte sono anche sollevate o più spesse.
        outline?.let { (width, color) -> Box(Modifier.fillMaxSize().border(width, color, shape)) }
    }
}

@Composable
private fun CardText(text: String, modifier: Modifier, color: Color) {
    val style = remember(color) {
        TextStyle(fontFamily = TextFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = color, textAlign = TextAlign.Center)
    }
    BasicText(text, modifier, style)
}

@Composable
fun rankName(rank: Rank): String = stringResource(
    when (rank) {
        Rank.ACE -> R.string.rank_ace
        Rank.TWO -> R.string.rank_2
        Rank.THREE -> R.string.rank_3
        Rank.FOUR -> R.string.rank_4
        Rank.FIVE -> R.string.rank_5
        Rank.SIX -> R.string.rank_6
        Rank.SEVEN -> R.string.rank_7
        Rank.EIGHT -> R.string.rank_8
        Rank.NINE -> R.string.rank_9
        Rank.TEN -> R.string.rank_10
        Rank.JACK -> R.string.rank_jack
        Rank.KNIGHT -> R.string.rank_knight
        Rank.QUEEN -> R.string.rank_queen
        Rank.KING -> R.string.rank_king
    },
)

@Composable
fun suitName(suit: Suit): String {
    val french = LocalDeckStyle.current.family == SuitFamily.FRENCH
    return stringResource(
        when (suit) {
            Suit.COINS -> if (french) R.string.suit_french_coins else R.string.suit_coins
            Suit.CUPS -> if (french) R.string.suit_french_cups else R.string.suit_cups
            Suit.SWORDS -> if (french) R.string.suit_french_swords else R.string.suit_swords
            Suit.CLUBS -> if (french) R.string.suit_french_clubs else R.string.suit_clubs
        },
    )
}

/** «Sette di denari»: usato anche come descrizione per TalkBack. */
@Composable
fun cardName(face: CardFace): String = when (face) {
    is CardFace.Suited -> stringResource(R.string.card_name, rankName(face.rank), suitName(face.suit))
    is CardFace.Joker -> stringResource(R.string.card_joker)
}

@Composable
private fun rankShort(rank: Rank): String = stringResource(
    when (rank) {
        Rank.ACE -> R.string.short_ace
        Rank.TWO -> R.string.short_2
        Rank.THREE -> R.string.short_3
        Rank.FOUR -> R.string.short_4
        Rank.FIVE -> R.string.short_5
        Rank.SIX -> R.string.short_6
        Rank.SEVEN -> R.string.short_7
        Rank.EIGHT -> R.string.short_8
        Rank.NINE -> R.string.short_9
        Rank.TEN -> R.string.short_10
        Rank.JACK -> R.string.short_jack
        Rank.KNIGHT -> R.string.short_knight
        Rank.QUEEN -> R.string.short_queen
        Rank.KING -> R.string.short_king
    },
)

@Composable
private fun suitShort(suit: Suit): String {
    val french = LocalDeckStyle.current.family == SuitFamily.FRENCH
    return stringResource(
        when (suit) {
            Suit.COINS -> if (french) R.string.short_french_coins else R.string.short_coins
            Suit.CUPS -> if (french) R.string.short_french_cups else R.string.short_cups
            Suit.SWORDS -> if (french) R.string.short_french_swords else R.string.short_swords
            Suit.CLUBS -> if (french) R.string.short_french_clubs else R.string.short_clubs
        },
    )
}

@Composable
private fun shortName(face: CardFace): String = when (face) {
    is CardFace.Suited -> "${rankName(face.rank)}\n${suitName(face.suit)}"
    is CardFace.Joker -> stringResource(R.string.card_joker)
}
