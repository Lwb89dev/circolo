package io.github.lwb89dev.circolo.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.LocalPresentation
import io.github.lwb89dev.circolo.design.Palette
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ReadingWidth
import io.github.lwb89dev.circolo.design.WideWidth
import io.github.lwb89dev.circolo.design.screenScale
import io.github.lwb89dev.circolo.design.TwoColumnsFrom
import io.github.lwb89dev.circolo.design.SectionTitle
import kotlinx.coroutines.delay

/** Game left halfway, already described in words. */
data class ResumeInfo(val title: String, val detail: String)

/** A game offered on the home screen, already described in words. */
data class HomeGame(
    val id: String,
    val title: String,
    val players: String,
    val description: String,
    /** Deck it would be played with, and three cards to show. */
    val deck: String,
    val fan: List<CardFace>,
    val customFan: (@Composable () -> Unit)? = null,
)

data class HomeActions(
    val onResume: () -> Unit,
    val onPlay: (String) -> Unit,
    val onRules: (String) -> Unit,
    val onLearn: () -> Unit,
    val onCollection: () -> Unit,
    val onStatistics: () -> Unit,
    val onSettings: () -> Unit,
    val onOnline: () -> Unit,
    val onNearby: (() -> Unit)? = null,
)

@Composable
fun HomeScreen(
    appName: String,
    games: List<HomeGame>,
    resume: ResumeInfo?,
    actions: HomeActions,
) {
    val scroll = rememberScrollState()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // On a wide screen the games sit two by two.
            val columns = if (maxWidth >= TwoColumnsFrom) 2 else 1
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).testTag("home"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Hero(appName, scroll)
                val width = if (columns > 1) WideWidth else ReadingWidth
                Column(Modifier.widthIn(max = width).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)) {
                    if (resume != null) {
                        SectionTitle(stringResource(R.string.home_resume))
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text(resume.title, style = MaterialTheme.typography.titleLarge)
                                Text(resume.detail, style = MaterialTheme.typography.bodyMedium)
                                CircoloButton(
                                    stringResource(R.string.home_resume_button),
                                    actions.onResume,
                                    Modifier.fillMaxWidth().padding(top = 12.dp).testTag("home-resume"),
                                )
                            }
                        }
                    }
                    SectionTitle(stringResource(R.string.home_with_friends))
                    CircoloButton(
                        stringResource(R.string.home_online),
                        actions.onOnline,
                        Modifier.fillMaxWidth().testTag("home-online"),
                    )
                    actions.onNearby?.let { open ->
                        CircoloOutlinedButton(
                            stringResource(R.string.home_nearby),
                            open,
                            Modifier.fillMaxWidth().padding(top = 8.dp).testTag("home-nearby"),
                        )
                    }
                    SectionTitle(stringResource(R.string.home_play))
                    // On entry the games arrive one after the other and open their fan.
                    games.chunked(columns).forEachIndexed { row, cards ->
                        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            cards.forEachIndexed { column, game ->
                                val index = row * columns + column
                                GameCard(game, actions, if (index < 3) index * 110 else 0, Modifier.weight(1f).fillMaxHeight())
                            }
                            if (cards.size < columns) Spacer(Modifier.weight(1f))
                        }
                    }
                    SectionTitle(stringResource(R.string.home_club))
                    val places = listOf(
                        Triple(R.string.home_learn, actions.onLearn, "home-learn"),
                        Triple(R.string.home_collection, actions.onCollection, "home-collection"),
                        Triple(R.string.home_statistics, actions.onStatistics, "home-statistics"),
                        Triple(R.string.home_settings, actions.onSettings, "home-settings"),
                    )
                    places.chunked(columns).forEach { buttons ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            buttons.forEach { (label, open, tag) ->
                                CircoloOutlinedButton(stringResource(label), open, Modifier.weight(1f).padding(bottom = 8.dp).testTag(tag))
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        // When scrolling, the header goes away: green appears behind the status bar, so the light icons stay
        // readable.
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                    .graphicsLayer { alpha = (scroll.value / 240f).coerceIn(0f, 1f) }
                    .background(Palette.DeepGreen),
            )
        }
    }
}

/** The entrance of the club: the table, the coffee, the afternoon light. */
@Composable
private fun Hero(appName: String, scroll: ScrollState) {
    val reduced = LocalPresentation.current.reducedMotion
    // The photograph settles on entry and then scrolls more slowly than the page.
    val zoom = remember { Animatable(if (reduced) 1f else 1.14f) }
    LaunchedEffect(Unit) { zoom.animateTo(1f, tween(1_200, easing = FastOutSlowInEasing)) }
    // In landscape the header is lowered, to keep the game in progress in view. The height counts as laid out, that
    // is after the enlargement of tablets.
    val screen = LocalConfiguration.current
    val short = screen.screenHeightDp / screenScale(screen.smallestScreenWidthDp) < 620
    Box(Modifier.fillMaxWidth().height(if (short) 140.dp else 240.dp).clipToBounds()) {
        Image(
            painterResource(R.drawable.home_tavolo),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom.value
                scaleY = zoom.value
                translationY = if (reduced) 0f else scroll.value * 0.4f
            },
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Palette.DeepGreen.copy(alpha = 0.92f))),
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).statusBarsPadding().padding(20.dp)) {
            Text(
                appName,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.displayMedium,
                color = Palette.Paper,
            )
            Text(
                stringResource(R.string.home_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.BrassLight,
            )
        }
    }
}

/** `true` once [content] has come at least halfway into the screen. */
private fun Modifier.onSeen(seen: () -> Unit): Modifier = onGloballyPositioned { coordinates ->
    if (coordinates.boundsInWindow().height > coordinates.size.height * 0.4f) seen()
}

/** An opening that starts when you get to see it: from 0 to 1 with a small bounce. */
@Composable
private fun entrance(delayMillis: Int): Pair<Animatable<Float, AnimationVector1D>, Modifier> {
    val reduced = LocalPresentation.current.reducedMotion
    var seen by remember { mutableStateOf(false) }
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(seen) {
        if (!seen || reduced) return@LaunchedEffect
        delay(delayMillis.toLong())
        progress.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow))
    }
    return progress to Modifier.onSeen { seen = true }
}

@Composable
private fun GameCard(game: HomeGame, actions: HomeActions, delayMillis: Int, modifier: Modifier = Modifier) {
    // The first game keeps the historical tags used in the tests.
    val suffix = if (game.id == "scopa") "" else "-${game.id}"
    val (rise, watch) = entrance(delayMillis)
    OutlinedCard(
        modifier.padding(bottom = 12.dp).then(watch).graphicsLayer {
            alpha = rise.value.coerceIn(0f, 1f)
            translationY = (1f - rise.value) * 36.dp.toPx()
        },
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val customFan = game.customFan
            if (customFan != null) customFan() else CardFan(game.deck, game.fan, delayMillis = delayMillis + 180)
            Column(Modifier.weight(1f)) {
                Text(game.title, style = MaterialTheme.typography.headlineMedium)
                Text(game.players, style = MaterialTheme.typography.labelMedium)
                Text(game.description, style = MaterialTheme.typography.bodyMedium)
            }
        }
        // Side by side, the buttons of two cards line up.
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton({ actions.onRules(game.id) }, Modifier.testTag("home-rules$suffix")) {
                Text(stringResource(R.string.home_rules))
            }
            CircoloButton(stringResource(R.string.home_start), { actions.onPlay(game.id) }, Modifier.testTag("home-play$suffix"))
        }
    }
}

private val DEFAULT_FAN = listOf(
    CardFace.Suited(Suit.CUPS, Rank.KNIGHT),
    CardFace.Suited(Suit.SWORDS, Rank.ACE),
    CardFace.Suited(Suit.COINS, Rank.SEVEN),
)

/** Fan of three real cards from the deck, used as an illustration. When you get to see it, the stacked cards open. */
@Composable
fun CardFan(deck: String, faces: List<CardFace> = DEFAULT_FAN, modifier: Modifier = Modifier, delayMillis: Int = 0) {
    val (spread, watch) = entrance(delayMillis)
    Box(modifier.width(110.dp).height(130.dp).then(watch)) {
        val middle = (faces.size - 1) / 2f
        faces.forEachIndexed { index, face ->
            val side = index - middle
            val rest = if (side == 0f) 6.dp else 14.dp
            PlayingCard(
                deck,
                face,
                Modifier
                    .width(66.dp)
                    .offset {
                        val open = spread.value
                        IntOffset(
                            (22.dp * middle + 22.dp * side * open).roundToPx(),
                            (14.dp + (rest - 14.dp) * open).roundToPx(),
                        )
                    }
                    .graphicsLayer { rotationZ = side * 12f * spread.value },
                thumbnail = true,
                describe = false,
            )
        }
    }
}
