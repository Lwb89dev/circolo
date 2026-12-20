package io.github.lwb89dev.circolo.backgammon

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.table.HUMAN_SEAT
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.TableGame
import io.github.lwb89dev.circolo.table.TableOutcome
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableViewModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

const val BACKGAMMON_GAME_ID = "backgammon"

object BackgammonGame : TableGame<BackgammonState, BackgammonAction, BackgammonEvent, BackgammonView> {
    override val gameId = BACKGAMMON_GAME_ID
    override val rules = BackgammonRules
    override val actionSerializer = BackgammonAction.serializer()
    override val instant = true

    fun encode(config: BackgammonConfig): JsonElement = Json.encodeToJsonElement(BackgammonConfig.serializer(), config)
    fun decode(config: JsonElement): BackgammonConfig = Json.decodeFromJsonElement(BackgammonConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement =
        encode(decode(config).copy(seed = random))

    override fun initialState(config: JsonElement): BackgammonState = initialBackgammonState(decode(config))

    override fun agent(difficulty: Difficulty): Agent<BackgammonView, BackgammonAction> = backgammonAgent(difficulty)

    override fun opponent(level: Int): Agent<BackgammonView, BackgammonAction> = backgammonAgent(level)

    override fun adviser(): Agent<BackgammonView, BackgammonAction> = backgammonAgent(6)

    override fun pauses(events: List<BackgammonEvent>): Boolean = false

    override fun holdFactor(events: List<BackgammonEvent>): Float = when {
        BackgammonEvent.HIT in events -> 0.45f
        BackgammonEvent.PASSED in events -> 0.35f
        else -> 0.24f
    }

    override fun hands(state: BackgammonState): List<List<Card>> = emptyList()

    override fun outcome(state: BackgammonState, log: List<BackgammonAction>): TableOutcome {
        val mine = state.scores[HUMAN_SEAT]
        val opp = state.scores[1 - HUMAN_SEAT]
        val result = when {
            mine > opp -> "win"
            mine == opp -> "draw"
            else -> "loss"
        }
        return TableOutcome(result = result, score = mine, opponentScore = opp)
    }
}

class BackgammonViewModel(
    store: GameStore,
    setup: TableSetup?,
    pace: () -> Long,
    shared: SharedTable<BackgammonAction, BackgammonEvent, BackgammonView>? = null,
) : TableViewModel<BackgammonState, BackgammonAction, BackgammonEvent, BackgammonView>(BackgammonGame, store, setup, pace, shared = shared) {
    init { start() }
}
