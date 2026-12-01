package io.github.lwb89dev.circolo.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.LocalPresentation
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ReadingWidth
import io.github.lwb89dev.circolo.feature.home.CardFan
import kotlinx.coroutines.launch

private data class Page(val title: Int, val body: Int)

private val pages = listOf(
    Page(R.string.onboarding_welcome_title, R.string.onboarding_welcome_body),
    Page(R.string.onboarding_traditions_title, R.string.onboarding_traditions_body),
    Page(R.string.onboarding_table_title, R.string.onboarding_table_body),
    Page(R.string.onboarding_together_title, R.string.onboarding_together_body),
    Page(R.string.onboarding_first_title, R.string.onboarding_first_body),
)

/**
 * Five pages, always skippable. It asks for no permissions and no sign-in.
 *
 * @param onDone go to the home screen
 * @param onStartScopa go straight to the first game
 */
@Composable
fun OnboardingScreen(deck: String, onDone: () -> Unit, onStartScopa: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val instant = LocalPresentation.current.reducedMotion
    val last = pager.currentPage == pages.lastIndex

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onDone, Modifier.testTag("onboarding-skip")) { Text(stringResource(R.string.onboarding_skip)) }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { index ->
                val page = pages[index]
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Illustration(index, deck)
                    Text(
                        stringResource(page.title),
                        Modifier.padding(top = 24.dp).semantics { heading() },
                        style = MaterialTheme.typography.displaySmall,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        stringResource(page.body),
                        Modifier.widthIn(max = ReadingWidth).padding(top = 12.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            val position = stringResource(R.string.onboarding_position, pager.currentPage + 1, pages.size)
            Row(
                Modifier.padding(vertical = 16.dp).semantics { contentDescription = position },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(pages.size) { index ->
                    val current = index == pager.currentPage
                    Box(
                        Modifier.size(if (current) 12.dp else 8.dp).background(
                            if (current) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape,
                        ),
                    )
                }
            }
            CircoloButton(
                stringResource(if (last) R.string.onboarding_play else R.string.onboarding_next),
                {
                    if (last) {
                        onStartScopa()
                    } else {
                        scope.launch {
                            val next = pager.currentPage + 1
                            if (instant) pager.scrollToPage(next) else pager.animateScrollToPage(next)
                        }
                    }
                },
                // The limit comes first: after fillMaxWidth it would be ignored.
                Modifier.widthIn(max = 480.dp).fillMaxWidth().testTag("onboarding-next"),
            )
            // The space stays occupied so that the main button does not jump.
            Box(Modifier.height(48.dp)) {
                if (last) TextButton(onDone) { Text(stringResource(R.string.onboarding_look_around)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Illustration(index: Int, deck: String) {
    when (index) {
        1 -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                CardFace.Suited(Suit.COINS, Rank.ACE),
                CardFace.Suited(Suit.CLUBS, Rank.THREE),
                CardFace.Suited(Suit.SWORDS, Rank.KNIGHT),
                CardFace.Suited(Suit.CUPS, Rank.KING),
            ).forEach { PlayingCard(deck, it, Modifier.height(130.dp)) }
        }
        else -> CardFan(deck)
    }
}
