package io.github.lwb89dev.circolo.chiamata.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.lwb89dev.circolo.chiamata.ChiamataConfig
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.table.GameSetupScreen
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.TableSetup

/** The hands of a game: one, three, or five, so that every seat deals once. */
private val LENGTHS = listOf(1, 3, 5)

/** @param initial last choices: opponent and number of hands */
@Composable
fun ChiamataSetupScreen(
    initial: TableSetup,
    deckName: String,
    compositionId: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
    handSort: ChiamataHandSort = LocalChiamataHandSort.current.sort,
    onHandSort: (ChiamataHandSort) -> Unit = LocalChiamataHandSort.current.onChange,
) {
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty) }
    var hands by rememberSaveable { mutableIntStateOf(ChiamataGame.decode(initial.config).hands) }

    GameSetupScreen(
        title = stringResource(R.string.chiamata_name),
        tagline = stringResource(R.string.chiamata_tagline),
        difficulty = difficulty,
        onDifficulty = { difficulty = it },
        levelDetails = listOf(
            R.string.chiamata_level_1_detail, R.string.chiamata_level_2_detail, R.string.chiamata_level_3_detail,
            R.string.chiamata_level_4_detail, R.string.chiamata_level_5_detail,
        ).map { stringResource(it) },
        deckName = deckName,
        canResume = canResume,
        onBack = onBack,
        onResume = onResume,
        onRules = onRules,
        onStart = { openCards ->
            val config = ChiamataConfig(hands = hands, compositionId = compositionId)
            onStart(
                initial.copy(
                    players = ChiamataConfig.PLAYERS,
                    difficulty = difficulty,
                    config = ChiamataGame.encode(config),
                    openCards = openCards,
                ),
            )
        },
    ) {
        SectionTitle(stringResource(R.string.chiamata_setup_length))
        ChoiceGroup(
            LENGTHS,
            hands,
            { stringResource(listOf(R.string.chiamata_length_1, R.string.chiamata_length_3, R.string.chiamata_length_5)[LENGTHS.indexOf(it)]) },
            { hands = it },
        )
        SectionTitle(stringResource(R.string.chiamata_setup_sort))
        ChoiceGroup(
            ChiamataHandSort.entries,
            handSort,
            {
                stringResource(
                    when (it) {
                        ChiamataHandSort.BY_SUIT -> R.string.chiamata_sort_suit
                        ChiamataHandSort.BY_POINTS -> R.string.chiamata_sort_points_full
                        ChiamataHandSort.AS_DEALT -> R.string.chiamata_sort_dealt_full
                    },
                )
            },
            onHandSort,
        )
    }
}

/** The rules in short, used on the page and in the table menu. */
@Composable
fun ChiamataRulesText() {
    RulesSections(
        listOf(
            R.string.chiamata_rules_goal_title to R.string.chiamata_rules_goal,
            R.string.chiamata_rules_auction_title to R.string.chiamata_rules_auction,
            R.string.chiamata_rules_call_title to R.string.chiamata_rules_call,
            R.string.chiamata_rules_play_title to R.string.chiamata_rules_play,
            R.string.chiamata_rules_score_title to R.string.chiamata_rules_score,
        ),
    )
}
