package io.github.lwb89dev.circolo.scala40.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.scala40.ScalaConfig
import io.github.lwb89dev.circolo.table.GameSetupScreen
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.TableSetup

@Composable
fun ScalaSetupScreen(
    initial: TableSetup,
    deckName: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    val saved = ScalaGame.decode(initial.config)
    var players by rememberSaveable { mutableIntStateOf(initial.players) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty.coerceIn(1, 3)) }
    var target by rememberSaveable { mutableIntStateOf(saved.targetScore) }

    GameSetupScreen(
        title = stringResource(R.string.scala_name),
        tagline = stringResource(R.string.scala_tagline),
        difficulty = difficulty,
        onDifficulty = { difficulty = it },
        // Tre livelli: i due superiori non sono ancora più forti dell'Esperto.
        levelDetails = listOf(R.string.scala_level_1, R.string.scala_level_2, R.string.scala_level_3)
            .map { stringResource(it) },
        deckName = deckName,
        canResume = canResume,
        onBack = onBack,
        onResume = onResume,
        onRules = onRules,
        onStart = { openCards ->
            val config = ScalaConfig(players = players, targetScore = target)
            onStart(
                initial.copy(
                    players = players,
                    difficulty = difficulty,
                    config = ScalaGame.encode(config),
                    openCards = openCards,
                ),
            )
        },
    ) {
        SectionTitle(stringResource(R.string.scala_setup_players))
        ChoiceGroup(listOf(2, 3, 4), players, { stringResource(R.string.scala_players_count, it) }, { players = it })
        SectionTitle(stringResource(R.string.scala_setup_target))
        ChoiceGroup(
            listOf(101, 201),
            target,
            { it.toString() },
            { target = it },
            detail = { stringResource(if (it == 101) R.string.scala_target_short else R.string.scala_target_long) },
        )
    }
}

@Composable
fun ScalaRulesText() {
    RulesSections(
        listOf(
            R.string.scala_rules_goal_title to R.string.scala_rules_goal,
            R.string.scala_rules_turn_title to R.string.scala_rules_turn,
            R.string.scala_rules_melds_title to R.string.scala_rules_melds,
            R.string.scala_rules_after_title to R.string.scala_rules_after,
            R.string.scala_rules_discard_title to R.string.scala_rules_discard,
            R.string.scala_rules_score_title to R.string.scala_rules_score,
        ),
    )
}
