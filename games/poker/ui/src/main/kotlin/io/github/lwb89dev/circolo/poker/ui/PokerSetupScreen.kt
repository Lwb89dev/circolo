package io.github.lwb89dev.circolo.poker.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.lwb89dev.circolo.design.ChoiceGroup
import io.github.lwb89dev.circolo.design.SectionTitle
import io.github.lwb89dev.circolo.poker.PokerConfig
import io.github.lwb89dev.circolo.poker.PokerVariant
import io.github.lwb89dev.circolo.poker.ai.PokerAgents
import io.github.lwb89dev.circolo.table.GameSetupScreen
import io.github.lwb89dev.circolo.table.RulesSections
import io.github.lwb89dev.circolo.table.TableSetup

@Composable
fun PokerSetupScreen(
    game: PokerTableGame,
    initial: TableSetup,
    deckName: String,
    canResume: Boolean,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onRules: () -> Unit,
    onStart: (TableSetup) -> Unit,
) {
    val italian = game == ItalianGame
    val saved = game.decode(initial.config)
    var players by rememberSaveable { mutableIntStateOf(initial.players.coerceIn(2, PokerConfig.MAX_PLAYERS)) }
    var difficulty by rememberSaveable { mutableIntStateOf(initial.difficulty.coerceIn(1, PokerAgents.LEVELS)) }
    var length by rememberSaveable { mutableIntStateOf(saved.handLimit) }
    var rising by rememberSaveable { mutableStateOf(saved.rising) }

    GameSetupScreen(
        title = stringResource(if (italian) R.string.poker_italian_name else R.string.poker_texas_name),
        tagline = stringResource(if (italian) R.string.poker_italian_tagline else R.string.poker_texas_tagline),
        difficulty = difficulty,
        onDifficulty = { difficulty = it },
        levelDetails = listOf(
            R.string.poker_level_1, R.string.poker_level_2, R.string.poker_level_3, R.string.poker_level_4,
            R.string.poker_level_5, R.string.poker_level_6, R.string.poker_level_7,
        ).map { stringResource(it) },
        deckName = deckName,
        canResume = canResume,
        onBack = onBack,
        onResume = onResume,
        onRules = onRules,
        onStart = { openCards ->
            val config = PokerConfig(
                variant = if (italian) PokerVariant.ITALIAN else PokerVariant.TEXAS,
                players = players,
                rising = rising,
                handLimit = length,
            )
            onStart(
                initial.copy(
                    players = players,
                    difficulty = difficulty,
                    config = game.encode(config),
                    openCards = openCards,
                ),
            )
        },
    ) {
        Text(stringResource(R.string.poker_play_money), style = MaterialTheme.typography.bodyMedium)
        SectionTitle(stringResource(R.string.poker_setup_players))
        ChoiceGroup(
            (2..PokerConfig.MAX_PLAYERS).toList(),
            players,
            { stringResource(R.string.poker_setup_players_value, it) },
            { players = it },
        )
        SectionTitle(stringResource(R.string.poker_setup_length))
        ChoiceGroup(
            listOf(20, 40, 0),
            length,
            {
                stringResource(
                    when (it) {
                        20 -> R.string.poker_length_short
                        40 -> R.string.poker_length_long
                        else -> R.string.poker_length_all
                    },
                )
            },
            { length = it },
            detail = {
                stringResource(if (it == 0) R.string.poker_length_all_detail else R.string.poker_length_limit_detail)
            },
        )
        SectionTitle(stringResource(R.string.poker_setup_stakes))
        ChoiceGroup(
            listOf(false, true),
            rising,
            { stringResource(if (it) R.string.poker_stakes_rising else R.string.poker_stakes_fixed) },
            { rising = it },
        )
        if (players > 2) {
            Text(stringResource(R.string.poker_seven_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun TexasRulesText() {
    RulesSections(
        listOf(
            R.string.poker_rules_goal_title to R.string.poker_texas_rules_goal,
            R.string.poker_rules_hand_title to R.string.poker_texas_rules_hand,
            R.string.poker_rules_betting_title to R.string.poker_texas_rules_betting,
            R.string.poker_rules_ranks_title to R.string.poker_texas_rules_ranks,
            R.string.poker_rules_end_title to R.string.poker_rules_end,
        ),
    )
}

@Composable
fun ItalianPokerRulesText() {
    RulesSections(
        listOf(
            R.string.poker_rules_goal_title to R.string.poker_italian_rules_goal,
            R.string.poker_rules_open_title to R.string.poker_italian_rules_open,
            R.string.poker_rules_betting_title to R.string.poker_italian_rules_betting,
            R.string.poker_rules_ranks_title to R.string.poker_italian_rules_ranks,
            R.string.poker_rules_end_title to R.string.poker_rules_end,
        ),
    )
}
