package io.github.lwb89dev.circolo.burraco.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.lwb89dev.circolo.burraco.BurracoConfig
import io.github.lwb89dev.circolo.burraco.ai.BurracoAgents
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.table.GameSetupScreen
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.TableSetup

@Composable
fun BurracoSetupScreen(
    initial: TableSetup,
    deckName: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    val saved = BurracoGame.decode(initial.config)
    var players by rememberSaveable { mutableIntStateOf(initial.players) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty.coerceIn(1, BurracoAgents.LEVELS)) }
    var target by rememberSaveable { mutableIntStateOf(saved.targetScore) }

    GameSetupScreen(
        title = stringResource(R.string.burraco_name),
        tagline = stringResource(R.string.burraco_tagline),
        difficulty = difficulty,
        onDifficulty = { difficulty = it },
        // Quattro livelli: il Campione non è ancora più forte del Maestro.
        levelDetails = listOf(
            R.string.burraco_level_1, R.string.burraco_level_2, R.string.burraco_level_3, R.string.burraco_level_4,
        ).map { stringResource(it) },
        deckName = deckName,
        canResume = canResume,
        onBack = onBack,
        onResume = onResume,
        onRules = onRules,
        onStart = { openCards ->
            val config = BurracoConfig(players = players, targetScore = target)
            onStart(
                initial.copy(
                    players = players,
                    difficulty = difficulty,
                    config = BurracoGame.encode(config),
                    openCards = openCards,
                ),
            )
        },
    ) {
        SectionTitle(stringResource(R.string.burraco_setup_players))
        ChoiceGroup(
            listOf(4, 2),
            players,
            { stringResource(if (it == 4) R.string.burraco_pairs else R.string.burraco_head_to_head) },
            { players = it },
        )
        SectionTitle(stringResource(R.string.burraco_setup_target))
        ChoiceGroup(
            listOf(2005, 1005),
            target,
            { it.toString() },
            { target = it },
            detail = { stringResource(if (it == 2005) R.string.burraco_target_full else R.string.burraco_target_short) },
        )
    }
}

@Composable
fun BurracoRulesText() {
    RulesSections(
        listOf(
            R.string.burraco_rules_goal_title to R.string.burraco_rules_goal,
            R.string.burraco_rules_turn_title to R.string.burraco_rules_turn,
            R.string.burraco_rules_melds_title to R.string.burraco_rules_melds,
            R.string.burraco_rules_burraco_title to R.string.burraco_rules_burraco,
            R.string.burraco_rules_pozzetto_title to R.string.burraco_rules_pozzetto,
            R.string.burraco_rules_close_title to R.string.burraco_rules_close,
            R.string.burraco_rules_score_title to R.string.burraco_rules_score,
        ),
    )
}
