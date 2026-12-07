package io.github.lwb89dev.circolo.mercante

import io.github.lwb89dev.circolo.ai.Agent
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
import kotlin.math.roundToInt

const val MERCANTE_GAME_ID = "mercante-in-fiera"

object MercanteGame : TableGame<MercanteState, MercanteAction, MercanteEvent, MercanteView> {
    override val gameId = MERCANTE_GAME_ID
    override val rules = MercanteRules
    override val actionSerializer = MercanteAction.serializer()
    override val instant = true

    fun encode(config: MercanteConfig): JsonElement = Json.encodeToJsonElement(MercanteConfig.serializer(), config)
    fun decode(config: JsonElement): MercanteConfig = Json.decodeFromJsonElement(MercanteConfig.serializer(), config)
    override fun prepareConfig(config: JsonElement, random: Long) = encode(decode(config).copy(seed = random))
    override fun initialState(config: JsonElement) = MercanteState(decode(config))

    override fun agent(difficulty: Difficulty) = mercanteAgent(difficulty)

    override fun pauses(events: List<MercanteEvent>) = false
    override fun holdFactor(events: List<MercanteEvent>) = when {
        MercanteEvent.SOLD in events -> 0.45f
        MercanteEvent.PASS in events -> 0.08f
        else -> 0.20f
    }

    override fun hands(state: MercanteState): List<List<Card>> = emptyList()

    override fun outcome(state: MercanteState, log: List<MercanteAction>): TableOutcome {
        val mine = state.chips[0]
        val bestOther = state.chips.drop(1).max()
        val result = when {
            mine > bestOther -> "win"
            mine == bestOther -> "draw"
            else -> "loss"
        }
        return TableOutcome(result, mine, bestOther)
    }
}

internal fun mercanteAgent(difficulty: Difficulty): Agent<MercanteView, MercanteAction> = Agent { view, _, random ->
    val lot = checkNotNull(view.lot)
    val wallet = view.chips[view.me]
    val cards = lot.count ?: 2
    val lotsLeft = lot.total - lot.number
    val budget = when (difficulty) {
        Difficulty.BEGINNER -> random.nextDouble(0.0, 11.0)
        Difficulty.CASUAL -> (view.pot + lotsLeft * 4) / 40.0 * ((cards + 2) / 2.0) * random.nextDouble(0.55, 1.35)
        else -> {
            val ante = view.chips.size * MERCANTE_ANTE
            val averageSale = (view.pot - ante + 8.0) / (lot.number + 1)
            val expectedPool = view.pot + lotsLeft * averageSale
            val totalCards = (view.hands.sumOf { it.size } + cards + lotsLeft * 2).coerceAtMost(40)
            val shares = view.hands[view.me].size.toDouble() / totalCards
            // Part of any winning bid returns in expectation through the cards already owned.
            val value = expectedPool / totalCards * cards / (1.0 - shares)
            val pressure = if (view.chips.size <= 4) 1.05 else 0.95
            value * pressure * if (lot.count == null) 0.84 else 1.0
        }
    }
    val ceiling = budget.roundToInt().coerceAtMost(wallet)
    if (view.minimumBid > ceiling) MercanteAction.Pass else MercanteAction.Bid(view.minimumBid)
}

class MercanteViewModel(
    store: GameStore,
    setup: TableSetup?,
    pace: () -> Long,
    shared: SharedTable<MercanteAction, MercanteEvent, MercanteView>? = null,
) : TableViewModel<MercanteState, MercanteAction, MercanteEvent, MercanteView>(MercanteGame, store, setup, pace, shared = shared) {
    init { start() }
}
