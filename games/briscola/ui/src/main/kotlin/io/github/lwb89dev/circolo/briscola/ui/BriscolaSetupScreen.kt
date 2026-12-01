package io.github.lwb89dev.circolo.briscola.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.lwb89dev.circolo.briscola.BriscolaConfig
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.table.LocalTableSeats
import io.github.lwb89dev.circolo.table.GameSetupScreen
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.R as TableR

/** @param initial last choices: players, opponent and hands to win */
@Composable
fun BriscolaSetupScreen(
    initial: TableSetup,
    deckName: String,
    compositionId: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    var players by rememberSaveable { mutableIntStateOf(initial.players) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty) }
    var hands by rememberSaveable { mutableIntStateOf(BriscolaGame.decode(initial.config).handsToWin) }

    val shared = LocalTableSeats.current.role != null

    GameSetupScreen(
        title = stringResource(R.string.briscola_name),
        tagline = stringResource(R.string.briscola_tagline),
        difficulty = difficulty,
        onDifficulty = { difficulty = it },
        levelDetails = listOf(
            R.string.briscola_level_1_detail, R.string.briscola_level_2_detail, R.string.briscola_level_3_detail,
            R.string.briscola_level_4_detail, R.string.briscola_level_5_detail,
        ).map { stringResource(it) },
        deckName = deckName,
        canResume = canResume,
        onBack = onBack,
        onResume = onResume,
        onRules = onRules,
        onStart = { openCards ->
            val config = BriscolaConfig(players = players, handsToWin = hands, compositionId = compositionId)
            onStart(
                initial.copy(
                    players = players,
                    difficulty = difficulty,
                    config = BriscolaGame.encode(config),
                    openCards = openCards,
                ),
            )
        },
    ) {
        SectionTitle(stringResource(TableR.string.table_setup_players))
        ChoiceGroup(
            listOf(2, 4),
            players,
            { stringResource(if (it == 2) TableR.string.table_setup_players_2 else TableR.string.table_setup_players_4) },
            { players = it },
            detail = { if (it == 4 && !shared) stringResource(TableR.string.table_setup_players_4_detail) else null },
        )
        SectionTitle(stringResource(R.string.briscola_setup_length))
        ChoiceGroup(
            listOf(1, 2, 3),
            hands,
            { stringResource(listOf(R.string.briscola_length_single, R.string.briscola_length_three, R.string.briscola_length_five)[it - 1]) },
            { hands = it },
        )
    }
}

/** The rules in short, used on the page and in the table menu. */
@Composable
fun BriscolaRulesText() {
    RulesSections(
        listOf(
            R.string.briscola_rules_goal_title to R.string.briscola_rules_goal,
            R.string.briscola_rules_values_title to R.string.briscola_rules_values,
            R.string.briscola_rules_deal_title to R.string.briscola_rules_deal,
            R.string.briscola_rules_trick_title to R.string.briscola_rules_trick,
            R.string.briscola_rules_match_title to R.string.briscola_rules_match,
        ),
    )
}
