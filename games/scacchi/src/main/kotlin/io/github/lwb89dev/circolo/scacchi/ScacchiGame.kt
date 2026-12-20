package io.github.lwb89dev.circolo.scacchi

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

const val SCACCHI_GAME_ID = "scacchi"

object ScacchiGame : TableGame<ScacchiState, ScacchiAction, ScacchiEvent, ScacchiView> {
    override val gameId = SCACCHI_GAME_ID
    override val rules = ScacchiRules
    override val actionSerializer = ScacchiAction.serializer()
    override val instant = true

    fun encode(config: ScacchiConfig): JsonElement = Json.encodeToJsonElement(ScacchiConfig.serializer(), config)
    fun decode(config: JsonElement): ScacchiConfig = Json.decodeFromJsonElement(ScacchiConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement =
        encode(decode(config).copy(seed = random))

    override fun prepareSharedConfig(config: JsonElement, random: Long): JsonElement =
        encode(decode(config).copy(humanWhite = (random and 1L) == 0L, seed = random))

    override fun initialState(config: JsonElement): ScacchiState = ScacchiState(decode(config))

    override fun agent(difficulty: Difficulty): Agent<ScacchiView, ScacchiAction> = scacchiAgent(difficulty)

    override fun opponent(level: Int): Agent<ScacchiView, ScacchiAction> = scacchiAgent(level)

    override fun adviser(): Agent<ScacchiView, ScacchiAction> = scacchiAgent(6)

    override fun pauses(events: List<ScacchiEvent>): Boolean = false

    override fun holdFactor(events: List<ScacchiEvent>): Float = when {
        ScacchiEvent.CHECK in events -> 0.45f
        ScacchiEvent.CAPTURED in events -> 0.36f
        else -> 0.25f
    }

    override fun hands(state: ScacchiState): List<List<Card>> = emptyList()

    override fun outcome(state: ScacchiState, log: List<ScacchiAction>): TableOutcome {
        val result = when (state.end?.winnerSeat) {
            HUMAN_SEAT -> "win"
            null -> "draw"
            else -> "loss"
        }
        val myScore = if (result == "win") 1 else 0
        val oppScore = if (result == "loss") 1 else 0
        return TableOutcome(result = result, score = myScore, opponentScore = oppScore)
    }
}

class ScacchiViewModel(
    store: GameStore,
    setup: TableSetup?,
    pace: () -> Long,
    shared: SharedTable<ScacchiAction, ScacchiEvent, ScacchiView>? = null,
) : TableViewModel<ScacchiState, ScacchiAction, ScacchiEvent, ScacchiView>(ScacchiGame, store, setup, pace, shared = shared) {
    init { start() }
}
