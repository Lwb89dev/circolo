package io.github.lwb89dev.circolo.setteemezzo.ui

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
import io.github.lwb89dev.circolo.setteemezzo.BankRule
import io.github.lwb89dev.circolo.setteemezzo.SetteConfig
import io.github.lwb89dev.circolo.table.GameSetupScreen
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.TableSetup

@Composable
fun SetteSetupScreen(
    initial: TableSetup,
    deckName: String,
    compositionId: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    val saved = SetteGame.decode(initial.config)
    var players by rememberSaveable { mutableIntStateOf(initial.players) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty) }
    var hands by rememberSaveable { mutableIntStateOf(saved.config.hands) }
    var rotating by rememberSaveable { mutableStateOf(saved.config.bankRule == BankRule.ROTATING) }
    var matta by rememberSaveable { mutableStateOf(saved.config.matta) }
    var startAsBanker by rememberSaveable { mutableStateOf(saved.startAsBanker) }

    GameSetupScreen(
        title = stringResource(R.string.sette_name),
        tagline = stringResource(R.string.sette_tagline),
        difficulty = difficulty,
        onDifficulty = { difficulty = it },
        levelDetails = listOf(
            R.string.sette_level_1, R.string.sette_level_2, R.string.sette_level_3,
            R.string.sette_level_4, R.string.sette_level_5,
        ).map { stringResource(it) },
        deckName = deckName,
        canResume = canResume,
        onBack = onBack,
        onResume = onResume,
        onRules = onRules,
        onStart = { openCards ->
            val config = SetteConfig(
                players = players,
                hands = hands,
                bankRule = if (rotating) BankRule.ROTATING else BankRule.TRADITIONAL,
                matta = matta,
                firstBanker = 0,
                compositionId = compositionId,
            )
            onStart(
                initial.copy(
                    players = players,
                    difficulty = difficulty,
                    config = SetteGame.encode(SetteTableConfig(config, startAsBanker)),
                    openCards = openCards,
                ),
            )
        },
    ) {
        SectionTitle(stringResource(R.string.sette_setup_players))
        ChoiceGroup(
            listOf(2, 3, 4, 5, 6),
            players,
            { stringResource(R.string.sette_players_count, it) },
            { players = it },
        )
        SectionTitle(stringResource(R.string.sette_setup_hands))
        ChoiceGroup(listOf(10, 20, 30), hands, { it.toString() }, { hands = it })
        SectionTitle(stringResource(R.string.sette_setup_bank))
        ChoiceGroup(
            listOf(false, true),
            rotating,
            { stringResource(if (it) R.string.sette_bank_rotating else R.string.sette_bank_traditional) },
            { rotating = it },
            detail = { stringResource(if (it) R.string.sette_bank_rotating_detail else R.string.sette_bank_traditional_detail) },
        )
        SwitchRow(stringResource(R.string.sette_setup_start_banker), startAsBanker, { startAsBanker = it })
        SwitchRow(
            stringResource(R.string.sette_setup_matta),
            matta,
            { matta = it },
            stringResource(R.string.sette_setup_matta_detail),
        )
    }
}

@Composable
fun SetteRulesText() {
    RulesSections(
        listOf(
            R.string.sette_rules_goal_title to R.string.sette_rules_goal,
            R.string.sette_rules_values_title to R.string.sette_rules_values,
            R.string.sette_rules_turn_title to R.string.sette_rules_turn,
            R.string.sette_rules_score_title to R.string.sette_rules_score,
            R.string.sette_rules_bank_title to R.string.sette_rules_bank,
        ),
    )
}
