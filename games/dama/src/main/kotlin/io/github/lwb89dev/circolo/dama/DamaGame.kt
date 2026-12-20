package io.github.lwb89dev.circolo.dama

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

const val DAMA_GAME_ID = "dama"

object DamaGame : TableGame<DamaState, DamaAction, DamaEvent, DamaView> {
    override val gameId = DAMA_GAME_ID
    override val rules = DamaRules
    override val actionSerializer = DamaAction.serializer()
    override val instant = true

    fun encode(config: DamaConfig): JsonElement = Json.encodeToJsonElement(DamaConfig.serializer(), config)
    fun decode(config: JsonElement): DamaConfig = Json.decodeFromJsonElement(DamaConfig.serializer(), config)

    override fun prepareConfig(config: JsonElement, random: Long): JsonElement =
        encode(decode(config).copy(seed = random))

    override fun prepareSharedConfig(config: JsonElement, random: Long): JsonElement =
        encode(decode(config).copy(humanWhite = (random and 1L) == 0L, seed = random))

    override fun initialState(config: JsonElement): DamaState = DamaState(decode(config))

    override fun agent(difficulty: Difficulty): Agent<DamaView, DamaAction> = damaAgent(difficulty)

    override fun opponent(level: Int): Agent<DamaView, DamaAction> = damaAgent(level)

    override fun adviser(): Agent<DamaView, DamaAction> = damaAgent(6)

    override fun pauses(events: List<DamaEvent>): Boolean = false

    override fun holdFactor(events: List<DamaEvent>): Float = when {
        DamaEvent.CAPTURED in events -> 0.42f
        else -> 0.28f
    }

    override fun hands(state: DamaState): List<List<Card>> = emptyList()

    override fun outcome(state: DamaState, log: List<DamaAction>): TableOutcome {
        val end = state.end
        val myPieces = state.board.count { if (state.config.humanWhite) it > 0 else it < 0 }
        val oppPieces = state.board.count { if (state.config.humanWhite) it < 0 else it > 0 }
        val result = when (end?.winnerSeat) {
            HUMAN_SEAT -> "win"
            null -> "draw"
            else -> "loss"
        }
        return TableOutcome(result = result, score = myPieces, opponentScore = oppPieces)
    }
}

class DamaViewModel(
    store: GameStore,
    setup: TableSetup?,
    pace: () -> Long,
    shared: SharedTable<DamaAction, DamaEvent, DamaView>? = null,
) : TableViewModel<DamaState, DamaAction, DamaEvent, DamaView>(DamaGame, store, setup, pace, shared = shared) {
    init { start() }
}
