package io.github.lwb89dev.circolo.tressette.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.design.SwitchRow
import io.github.lwb89dev.circolo.table.GameSetupScreen
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.tressette.TressetteConfig

val TRESSETTE_TARGETS = listOf(11, 21, 31, 41)

@Composable
fun TressetteSetupScreen(
    initial: TableSetup,
    deckName: String,
    compositionId: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    val saved = TressetteGame.decode(initial.config)
    var players by rememberSaveable { mutableIntStateOf(initial.players) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty) }
    var target by rememberSaveable { mutableIntStateOf(saved.targetScore) }
    var declarations by rememberSaveable { mutableStateOf(saved.declarations) }

    GameSetupScreen(
        title = stringResource(R.string.tressette_name),
        tagline = stringResource(R.string.tressette_tagline),
        difficulty = difficulty,
        onDifficulty = { difficulty = it },
        levelDetails = listOf(
            R.string.tressette_level_1, R.string.tressette_level_2, R.string.tressette_level_3,
            R.string.tressette_level_4, R.string.tressette_level_5,
        ).map { stringResource(it) },
        deckName = deckName,
        canResume = canResume,
        onBack = onBack,
        onResume = onResume,
        onRules = onRules,
        onStart = { openCards ->
            val config = TressetteConfig(
                players = players,
                targetScore = target,
                declarations = declarations,
                compositionId = compositionId,
            )
            onStart(
                initial.copy(
                    players = players,
                    difficulty = difficulty,
                    config = TressetteGame.encode(config),
                    openCards = openCards,
                ),
            )
        },
    ) {
        SectionTitle(stringResource(io.github.lwb89dev.circolo.table.R.string.table_setup_players))
        ChoiceGroup(
            listOf(4, 2),
            players,
            { stringResource(if (it == 4) R.string.tressette_players_4 else R.string.tressette_players_2) },
            { players = it },
            detail = { stringResource(if (it == 4) R.string.tressette_players_4_detail else R.string.tressette_players_2_detail) },
        )
        SectionTitle(stringResource(R.string.tressette_setup_target))
        ChoiceGroup(TRESSETTE_TARGETS, target, { it.toString() }, { target = it })
        SwitchRow(
            stringResource(R.string.tressette_setup_declarations),
            declarations,
            { declarations = it },
            stringResource(R.string.tressette_setup_declarations_detail),
        )
    }
}

@Composable
fun TressetteRulesText() {
    RulesSections(
        listOf(
            R.string.tressette_rules_goal_title to R.string.tressette_rules_goal,
            R.string.tressette_rules_values_title to R.string.tressette_rules_values,
            R.string.tressette_rules_trick_title to R.string.tressette_rules_trick,
            R.string.tressette_rules_declare_title to R.string.tressette_rules_declare,
            R.string.tressette_rules_signals_title to R.string.tressette_rules_signals,
            R.string.tressette_rules_two_title to R.string.tressette_rules_two,
        ),
    )
}
