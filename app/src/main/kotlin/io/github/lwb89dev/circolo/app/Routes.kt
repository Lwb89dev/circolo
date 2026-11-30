package io.github.lwb89dev.circolo.app

import io.github.lwb89dev.circolo.scopa.ui.ScopaSetup
import kotlinx.serialization.Serializable

@Serializable data object OnboardingRoute

@Serializable data object HomeRoute

@Serializable data object ScopaSetupRoute

@Serializable data object TutorialRoute

@Serializable data object RulesRoute

@Serializable data object CollectionRoute

@Serializable data class DeckRoute(val id: String)

@Serializable data object StatisticsRoute

@Serializable data object SettingsRoute

/** Il tavolo: riprende la partita salvata oppure ne inizia una con queste impostazioni. */
@Serializable
data class TableRoute(
    val resume: Boolean = false,
    val players: Int = 2,
    val difficulty: Int = 1,
    val target: Int = 11,
    val deckId: String = "napoletane",
    val compositionId: String = "latin-40",
    val openCards: Boolean = false,
) {
    fun setup() = ScopaSetup(players, difficulty, target, deckId, compositionId, openCards)

    companion object {
        fun of(setup: ScopaSetup) = TableRoute(
            resume = false,
            players = setup.players,
            difficulty = setup.difficulty,
            target = setup.target,
            deckId = setup.deckId,
            compositionId = setup.compositionId,
            openCards = setup.openCards,
        )
    }
}

/** Impostazioni, tavolo e regole dei giochi del tavolo comune. */
@Serializable data class GameSetupRoute(val gameId: String)

@Serializable data class GameRulesRoute(val gameId: String)

/**
 * @param setup impostazioni in JSON di una partita nuova; vuoto per riprendere
 *              quella salvata
 */
@Serializable data class GameTableRoute(val gameId: String, val setup: String = "")
