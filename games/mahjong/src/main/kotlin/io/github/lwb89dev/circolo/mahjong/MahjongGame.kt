package io.github.lwb89dev.circolo.mahjong

import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.persistence.GameStore
import io.github.lwb89dev.circolo.table.SharedTable
import io.github.lwb89dev.circolo.table.TableGame
import io.github.lwb89dev.circolo.table.TableOutcome
import io.github.lwb89dev.circolo.table.TableSetup
import io.github.lwb89dev.circolo.table.TableViewModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

const val MAHJONG_GAME_ID = "mahjong"

object MahjongGame : TableGame<MahjongState, MahjongAction, MahjongEvent, MahjongView> {
    override val gameId = MAHJONG_GAME_ID
    override val rules = MahjongRules
    override val actionSerializer = MahjongAction.serializer()
    override val instant = true

    fun encode(config: MahjongConfig): JsonElement = Json.encodeToJsonElement(MahjongConfig.serializer(), config)
    fun decode(config: JsonElement): MahjongConfig = Json.decodeFromJsonElement(MahjongConfig.serializer(), config)
    override fun prepareConfig(config: JsonElement, random: Long) = encode(decode(config).copy(seed = random))
    override fun initialState(config: JsonElement) = MahjongState(decode(config))

    override fun agent(difficulty: Difficulty) = mahjongAgent(difficulty)

    override fun pauses(events: List<MahjongEvent>) = MahjongEvent.ENDED in events
    override fun holdFactor(events: List<MahjongEvent>) =
        if (MahjongEvent.CLAIM_REPLY in events) 0f else 0.20f

    override fun hands(state: MahjongState): List<List<Card>> = emptyList()

    override fun outcome(state: MahjongState, log: List<MahjongAction>): TableOutcome {
        val mine = state.scores[0]
        val bestOther = state.scores.drop(1).max()
        val result = when {
            mine > bestOther -> "win"
            mine == bestOther -> "draw"
            else -> "loss"
        }
        return TableOutcome(result, mine, bestOther)
    }
}

class MahjongViewModel(
    store: GameStore,
    setup: TableSetup?,
    pace: () -> Long,
    shared: SharedTable<MahjongAction, MahjongEvent, MahjongView>? = null,
) : TableViewModel<MahjongState, MahjongAction, MahjongEvent, MahjongView>(MahjongGame, store, setup, pace, shared = shared) {
    init { start() }
}
