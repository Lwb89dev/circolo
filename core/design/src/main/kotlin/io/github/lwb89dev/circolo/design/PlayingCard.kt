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

/** The deck image provider; absent in previews and in some tests. */
val LocalDeckLibrary = compositionLocalOf<DeckLibrary?> { null }

/** Proportions of the reference Napoletane (51×82 mm). */
const val CARD_RATIO = 510f / 820f

/** What changes from one deck to another: the shape of the cards and the suit names. */
data class DeckStyle(val ratio: Float = CARD_RATIO, val family: SuitFamily = SuitFamily.SPANISH)

/** The style of the deck in use at the table or on the open record. */
val LocalDeckStyle = compositionLocalOf { DeckStyle() }

@Composable
fun deckStyle(deck: String): DeckStyle {
    val manifest = LocalDeckLibrary.current?.manifest(deck) ?: return DeckStyle()
    val assets = manifest.assets
    val ratio = if (assets == null) CARD_RATIO else assets.widthPx.toFloat() / assets.heightPx
    return DeckStyle(ratio, manifest.family)
}

/** Provides [content] with the proportions and suit names of the deck [deck]. */
@Composable
fun ProvideDeckStyle(deck: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDeckStyle provides deckStyle(deck), content = content)
}

enum class CardEmphasis {
    NONE,

    /** Chosen by the player. */
    SELECTED,

    /** Can be captured, or is suggested. */
    HIGHLIGHTED,

    /** Not relevant at this moment (tutorial and hints). */
    DIMMED,
}

/**
 * A card. The width or height must be set by the caller: proportions are fixed and the image is never distorted.
 *
 * @param face `null` for the back
 * @param lift raises the selected card (in the hand)
 * @param describe `false` when a container already describes the card to TalkBack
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
    // Poker has its own back, whatever the deck. At the table an Italian deck wears the regional one, drawn; on the
    // record of a deck, and for a French deck, the scanned back is shown, and failing that the regional one.
    val backStyle = LocalCardBackStyle.current
    val poker = face == null && backStyle == CardBackStyle.POKER
    val regional = face == null && backStyle == CardBackStyle.TABLE && deckStyle(deck).family != SuitFamily.FRENCH
    val drawn = poker || regional
    // The fallback text appears only if the image is really missing, not while it is loading.
    val cached = if (drawn) null else library?.cached(deck, key, thumbnail)
    // When the card changes we start afresh: never the image of the previous card.
    val loaded by key(deck, key, thumbnail, drawn) {
        produceState(cached to (cached != null || library == null || drawn), library) {
            if (library != null && !drawn) value = library.load(deck, key, thumbnail) to true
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
        } else if (face == null) {
            // No scanned back: a drawn one, from the start, so that nothing flashes while the image loads.
            PatternedBack(poker, Modifier.fillMaxSize())
        } else if (settled) {
            // Missing image: write which card it is, without faking a drawing.
            CardText(shortName(face), Modifier.align(Alignment.Center), Palette.Ink)
        }
        if (emphasis == CardEmphasis.DIMMED) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        // Compact label in a corner, to cover as little of the drawing as possible.
        if (presentation.cardLabels && face is CardFace.Suited && bitmap != null) {
            CardText(
                stringResource(R.string.card_label, rankShort(face.rank), suitShort(face.suit)),
                Modifier.align(Alignment.TopStart).padding(2.dp)
                    .background(Color(0xEBFFFFFF), RoundedCornerShape(3.dp)).padding(horizontal = 3.dp),
                Color.Black,
            )
        }
        // The outline is drawn over the image; selection does not rely on colour alone: chosen cards are also raised
        // or thicker.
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

/** The eighth card of Italian, Spanish and German packs has its own name: in Italian it is a "donna", not a "fante". */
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
        Rank.JACK -> if (frenchPack()) R.string.rank_jack else R.string.rank_jack_latin
        Rank.KNIGHT -> R.string.rank_knight
        Rank.QUEEN -> R.string.rank_queen
        Rank.KING -> R.string.rank_king
    },
)

@Composable
private fun frenchPack(): Boolean = LocalDeckStyle.current.family == SuitFamily.FRENCH

@Composable
fun suitName(suit: Suit): String {
    val french = frenchPack()
    return stringResource(
        when (suit) {
            Suit.COINS -> if (french) R.string.suit_french_coins else R.string.suit_coins
            Suit.CUPS -> if (french) R.string.suit_french_cups else R.string.suit_cups
            Suit.SWORDS -> if (french) R.string.suit_french_swords else R.string.suit_swords
            Suit.CLUBS -> if (french) R.string.suit_french_clubs else R.string.suit_clubs
        },
    )
}

/** "Seven of coins": also used as the TalkBack description. */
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
        Rank.JACK -> if (frenchPack()) R.string.short_jack else R.string.short_jack_latin
        Rank.KNIGHT -> R.string.short_knight
        Rank.QUEEN -> R.string.short_queen
        Rank.KING -> R.string.short_king
    },
)

@Composable
private fun suitShort(suit: Suit): String {
    val french = frenchPack()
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
