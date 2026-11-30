package io.github.lwb89dev.circolo.feature.home

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import io.github.lwb89dev.circolo.design.CircoloButton
import io.github.lwb89dev.circolo.design.CircoloOutlinedButton
import io.github.lwb89dev.circolo.design.Palette
import io.github.lwb89dev.circolo.design.PlayingCard
import io.github.lwb89dev.circolo.design.ReadingWidth
import io.github.lwb89dev.circolo.design.SectionTitle

/** Partita lasciata a metà, già descritta in parole. */
data class ResumeInfo(val title: String, val detail: String)

data class HomeActions(
    val onResume: () -> Unit,
    val onPlayScopa: () -> Unit,
    val onScopaRules: () -> Unit,
    val onLearn: () -> Unit,
    val onCollection: () -> Unit,
    val onStatistics: () -> Unit,
    val onSettings: () -> Unit,
)

@Composable
fun HomeScreen(appName: String, deck: String, resume: ResumeInfo?, actions: HomeActions) {
    LightStatusBarIcons()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("home"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Hero(appName)
            Column(Modifier.widthIn(max = ReadingWidth).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)) {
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
                SectionTitle(stringResource(R.string.home_play))
                ScopaCard(deck, actions)
                Text(
                    stringResource(R.string.home_coming),
                    Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SectionTitle(stringResource(R.string.home_club))
                val full = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                CircoloOutlinedButton(stringResource(R.string.home_learn), actions.onLearn, full.testTag("home-learn"))
                CircoloOutlinedButton(
                    stringResource(R.string.home_collection), actions.onCollection, full.testTag("home-collection"),
                )
                CircoloOutlinedButton(
                    stringResource(R.string.home_statistics), actions.onStatistics, full.testTag("home-statistics"),
                )
                CircoloOutlinedButton(
                    stringResource(R.string.home_settings), actions.onSettings, full.testTag("home-settings"),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** La testata è scura: finché si è in home le icone di sistema devono essere chiare. */
@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (previous != null) controller.isAppearanceLightStatusBars = previous }
    }
}

/** L'ingresso del circolo: il tavolo, il caffè, la luce del pomeriggio. */
@Composable
private fun Hero(appName: String) {
    // In orizzontale la testata si abbassa, per lasciare in vista la partita in sospeso.
    val short = LocalConfiguration.current.screenHeightDp < 500
    Box(Modifier.fillMaxWidth().height(if (short) 140.dp else 240.dp)) {
        Image(
            painterResource(R.drawable.home_tavolo),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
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

@Composable
private fun ScopaCard(deck: String, actions: HomeActions) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CardFan(deck)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_scopa), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.home_scopa_players), style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.home_scopa_description), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(actions.onScopaRules, Modifier.testTag("home-rules")) { Text(stringResource(R.string.home_rules)) }
            CircoloButton(stringResource(R.string.home_start), actions.onPlayScopa, Modifier.testTag("home-play"))
        }
    }
}

/** Ventaglio di tre carte vere del mazzo, usato come illustrazione. */
@Composable
fun CardFan(deck: String, modifier: Modifier = Modifier) {
    val faces = listOf(
        CardFace.Suited(Suit.CUPS, Rank.KNIGHT) to -12f,
        CardFace.Suited(Suit.SWORDS, Rank.ACE) to 0f,
        CardFace.Suited(Suit.COINS, Rank.SEVEN) to 12f,
    )
    Box(modifier.width(110.dp).height(130.dp)) {
        faces.forEachIndexed { index, (face, angle) ->
            PlayingCard(
                deck,
                face,
                Modifier.width(66.dp).offset(x = (22 * index).dp, y = if (index == 1) 6.dp else 14.dp).rotate(angle),
                thumbnail = true,
                describe = false,
            )
        }
    }
}
