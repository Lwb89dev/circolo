package io.github.lwb89dev.circolo.app

import io.github.lwb89dev.circolo.scopa.ui.ScopaSetup
import kotlinx.serialization.Serializable

@Serializable data object OnboardingRoute

@Serializable data object HomeRoute

@Serializable data object ScopaSetupRoute

/** The list of the guided games. */
@Serializable data object LearnRoute

/** The guided game of Scopa, which has screens of its own. */
@Serializable data object TutorialRoute

/** The guided game of a shared-table game. */
@Serializable data class GameTutorialRoute(val gameId: String)

@Serializable data object RulesRoute

@Serializable data object CollectionRoute

@Serializable data class DeckRoute(val id: String)

@Serializable data object StatisticsRoute

@Serializable data object SettingsRoute

@Serializable data object AccountRoute

/** @param link an invite to show, from outside the app */
@Serializable data class OnlineRoute(val link: String = "")

/** The settings of a game, to open a table with. */
@Serializable data class OnlineSetupRoute(val gameId: String, val nearby: Boolean = false)

@Serializable data object NearbyRoute

@Serializable data object LobbyRoute

@Serializable data object OnlineTableRoute

/** The table: resumes the saved game or starts one with these settings. */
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

/** Setup, table and rules of the shared-table games. */
@Serializable data class GameSetupRoute(val gameId: String)

@Serializable data class GameRulesRoute(val gameId: String)

/** @param setup JSON settings of a new game; empty to resume the saved one */
@Serializable data class GameTableRoute(val gameId: String, val setup: String = "")
