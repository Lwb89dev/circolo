package io.github.lwb89dev.circolo.mercante

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation
import io.github.lwb89dev.circolo.engine.SplitMix64
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val MERCANTE_INITIAL_CHIPS = 60
const val MERCANTE_ANTE = 10

@Serializable
data class MercanteConfig(
    val players: Int = 4,
    val seed: Long = 0,
    val allowBotTrades: Boolean = true,
) {
    init { require(players in 3..8) }
}

@Serializable
sealed interface MercanteAction {
    @Serializable data object Deal : MercanteAction
    @Serializable data class Bid(val amount: Int) : MercanteAction
    @Serializable data object Pass : MercanteAction
    @Serializable data object Reveal : MercanteAction

    /** A proposal from the player to a bot. Cards given and received can be empty for a cash sale. */
    @Serializable
    data class Trade(val other: Int, val give: Int?, val receive: Int?, val payment: Int = 0) : MercanteAction
}

enum class LotVisibility { OPEN, FACE_DOWN, SECRET }
data class MercanteLot(val cards: List<Int>, val visibility: LotVisibility)
@Serializable
data class MercantePrize(val card: Int, val amount: Int, val seat: Int)
@Serializable
data class AuctionResult(val seat: Int?, val price: Int, val cards: List<Int>)
data class Auction(
    val lot: Int = 0,
    val actor: Int = 0,
    val bid: Int = 0,
    val leader: Int? = null,
    val withdrawn: Set<Int> = emptySet(),
)

data class MercanteState(
    val config: MercanteConfig,
    val hands: List<List<Int>> = List(config.players) { emptyList() },
    val chips: List<Int> = List(config.players) { MERCANTE_INITIAL_CHIPS },
    val pot: Int = 0,
    val lots: List<MercanteLot> = emptyList(),
    val drawPile: List<Int> = emptyList(),
    val prizeCards: List<Int> = emptyList(),
    val auction: Auction? = null,
    val lastAuction: AuctionResult? = null,
    val eliminated: List<Int> = emptyList(),
    val prizes: List<MercantePrize> = emptyList(),
    val started: Boolean = false,
) {
    val prizeCount: Int get() = 3 + (config.players - 3) / 2 + if (config.players == 8) 1 else 0
    val amounts: List<Int> get() {
        val sum = (1..prizeCount).sum()
        val small = (1 until prizeCount).map { pot * it / sum }
        return small + (pot - small.sum())
    }
}

@Serializable
data class PublicLot(val number: Int, val total: Int, val count: Int?, val shown: List<Int>)
@Serializable
data class MercanteView(
    @SerialName("seat") val me: Int,
    val hands: List<List<Int>>,
    val chips: List<Int>,
    val pot: Int,
    val lot: PublicLot?,
    val minimumBid: Int,
    val leader: Int?,
    val lastAuction: AuctionResult?,
    val prizes: List<MercantePrize>,
    val amounts: List<Int>,
    val eliminated: List<Int>,
    val toEliminate: Int,
    val turn: Int,
    val allowBotTrades: Boolean = true,
)

@Serializable
enum class MercanteEvent { DEALT, BID, PASS, SOLD, REVEALED, PRIZE, TRADED, DECLINED }

object MercanteRules : GameRules<MercanteState, MercanteAction, MercanteEvent, MercanteView> {
    override val rulesId = "mercante-in-fiera/1"
    override fun actor(state: MercanteState) = when {
        !state.started -> Actor.Dealer
        state.auction != null -> Actor.Player(state.auction.actor)
        state.prizes.size == state.prizeCount -> Actor.Nobody
        else -> Actor.Player(0) // The banditore lets the player turn the next card.
    }

    override fun deck(state: MercanteState): List<Card> = emptyList()
    override fun zones(state: MercanteState): Map<String, List<Card>> = emptyMap()
    override fun shuffleCount(state: MercanteState): Int = if (state.started) 1 else 0
    override fun dealAction(order: List<CardId>): MercanteAction = MercanteAction.Deal

    override fun legalActions(state: MercanteState): List<MercanteAction> {
        val actor = actor(state) as? Actor.Player ?: return emptyList()
        val auction = state.auction
        return if (auction != null) {
            (auction.bid + 1..state.chips[actor.seat]).map(MercanteAction::Bid) + MercanteAction.Pass
        } else {
            listOf(MercanteAction.Reveal) + if (state.config.allowBotTrades) tradeActions(state) else emptyList()
        }
    }

    private fun tradeActions(state: MercanteState): List<MercanteAction.Trade> = buildList {
        val hands = liveHands(state)
        for (other in 1 until hands.size) {
            for (card in hands[other]) {
                for (price in 1..state.chips[0]) add(MercanteAction.Trade(other, null, card, price))
                for (give in hands[0]) add(MercanteAction.Trade(other, give, card))
            }
            for (card in hands[0]) for (price in 1..state.chips[other]) add(MercanteAction.Trade(other, card, null, -price))
        }
    }

    override fun apply(state: MercanteState, action: MercanteAction): Outcome<MercanteState, MercanteEvent> {
        if (action is MercanteAction.Trade) {
            if (!state.config.allowBotTrades || actor(state) != Actor.Player(0) || state.auction != null || !validTrade(state, action)) {
                return Outcome.Rejected(RuleViolation("illegal-mercante-action"))
            }
            return trade(state, action)
        }
        val active = actor(state)
        val auction = state.auction
        val legal = when (action) {
            MercanteAction.Deal -> active == Actor.Dealer
            MercanteAction.Pass -> auction != null
            is MercanteAction.Bid -> auction != null && action.amount in auction.bid + 1..state.chips[auction.actor]
            MercanteAction.Reveal -> active == Actor.Player(0) && auction == null
            is MercanteAction.Trade -> false
        }
        if (!legal) return Outcome.Rejected(RuleViolation("illegal-mercante-action"))

        val (next, event) = when (action) {
            MercanteAction.Deal -> deal(state) to MercanteEvent.DEALT
            MercanteAction.Pass -> updateAuction(state, null)
            is MercanteAction.Bid -> updateAuction(state, action.amount)
            MercanteAction.Reveal -> reveal(state)
            is MercanteAction.Trade -> error("already handled")
        }
        return Outcome.Accepted(next, listOf(event))
    }

    override fun observe(state: MercanteState, seat: Int): MercanteView {
        val current = state.auction
        val lot = current?.let {
            val lot = state.lots[it.lot]
            PublicLot(
                it.lot + 1, state.lots.size, lot.cards.size.takeIf { lot.visibility != LotVisibility.SECRET },
                lot.cards.takeIf { lot.visibility == LotVisibility.OPEN }.orEmpty(),
            )
        }
        return MercanteView(
            seat, liveHands(state), state.chips, state.pot, lot, (current?.bid ?: 0) + 1, current?.leader,
            state.lastAuction, state.prizes, state.amounts, state.eliminated, state.drawPile.size,
            (actor(state) as? Actor.Player)?.seat ?: -1, state.config.allowBotTrades,
        )
    }

    private fun deal(state: MercanteState): MercanteState {
        val random = SplitMix64(state.config.seed)
        val blue = (0..39).shuffled(random)
        val hands = List(state.config.players) { seat -> (0..2).map { blue[it * state.config.players + seat] } }
        val lots = buildList {
            var place = 3 * state.config.players
            while (place < blue.size) {
                val size = random.nextInt(1, 4).coerceAtMost(blue.size - place)
                val visibility = when (random.nextInt(5)) {
                    0 -> LotVisibility.SECRET
                    1 -> LotVisibility.FACE_DOWN
                    else -> LotVisibility.OPEN
                }
                add(MercanteLot(blue.subList(place, place + size), visibility))
                place += size
            }
        }
        val cash = MERCANTE_INITIAL_CHIPS - MERCANTE_ANTE
        return state.copy(
            hands = hands, chips = List(hands.size) { cash }, pot = hands.size * MERCANTE_ANTE,
            lots = lots, auction = Auction(actor = random.nextInt(hands.size)), started = true,
        )
    }

    private fun updateAuction(state: MercanteState, amount: Int?): Pair<MercanteState, MercanteEvent> {
        val previous = checkNotNull(state.auction)
        val auction = if (amount == null) previous.copy(withdrawn = previous.withdrawn + previous.actor) else {
            previous.copy(bid = amount, leader = previous.actor)
        }
        val anyone = (1..state.config.players).asSequence()
            .map { (previous.actor + it) % state.config.players }
            .firstOrNull { it != auction.leader && it !in auction.withdrawn && state.chips[it] > auction.bid }
        if (anyone != null) return state.copy(auction = auction.copy(actor = anyone)) to
            if (amount == null) MercanteEvent.PASS else MercanteEvent.BID

        val lot = state.lots[auction.lot]
        val leader = auction.leader
        val hands = state.hands.mapIndexed { seat, hand -> if (seat == leader) (hand + lot.cards).sorted() else hand }
        val chips = state.chips.mapIndexed { seat, cash -> if (seat == leader) cash - auction.bid else cash }
        val next = (auction.lot + 1).takeIf { it < state.lots.size }?.let { index ->
            Auction(lot = index, actor = (previous.actor + 1) % state.config.players)
        }
        val sold = state.copy(
            hands = hands, chips = chips, pot = state.pot + auction.bid, auction = next,
            lastAuction = AuctionResult(leader, auction.bid, lot.cards),
        )
        if (next != null) return sold to MercanteEvent.SOLD

        val red = (0..39).shuffled(SplitMix64(state.config.seed xor 0x712aa465L))
        val owned = hands.flatten().toSet()
        val prizes = red.filter { it in owned }.takeLast(state.prizeCount)
        return sold.copy(drawPile = red.filterNot { it in prizes }, prizeCards = prizes) to MercanteEvent.SOLD
    }

    private fun reveal(state: MercanteState): Pair<MercanteState, MercanteEvent> {
        val card = state.drawPile.firstOrNull()
        if (card != null) return state.copy(drawPile = state.drawPile.drop(1), eliminated = state.eliminated + card) to MercanteEvent.REVEALED
        val index = state.prizes.size
        val prizeCard = state.prizeCards[index]
        val winner = state.hands.indexOfFirst { prizeCard in it }
        val amount = state.amounts[index]
        return state.copy(
            chips = state.chips.mapIndexed { seat, cash -> cash + if (seat == winner) amount else 0 },
            prizes = state.prizes + MercantePrize(prizeCard, amount, winner),
        ) to MercanteEvent.PRIZE
    }

    private fun liveHands(state: MercanteState): List<List<Int>> {
        val dead = (state.eliminated + state.prizes.map { it.card }).toSet()
        return state.hands.map { it.filterNot(dead::contains) }
    }

    private fun validTrade(state: MercanteState, action: MercanteAction.Trade): Boolean {
        if (action.other !in 1 until state.config.players) return false
        if (action.payment !in -state.chips[action.other]..state.chips[0]) return false
        val hands = liveHands(state)
        if (action.give != null && action.give !in hands[0]) return false
        if (action.receive != null && action.receive !in hands[action.other]) return false
        return when {
            action.give == null -> action.receive != null && action.payment > 0
            action.receive == null -> action.payment < 0
            else -> action.payment == 0
        }
    }

    private fun trade(state: MercanteState, action: MercanteAction.Trade): Outcome<MercanteState, MercanteEvent> {
        val live = liveHands(state)
        val remainingPrizeValue = state.amounts.drop(state.prizes.size).sum()
        val fair = (remainingPrizeValue.toDouble() / live.sumOf { it.size }).coerceAtLeast(1.0)
        val accepts = when {
            action.give == null -> action.payment >= fair
            action.receive == null -> -action.payment <= fair
            else -> true
        }
        if (!accepts) return Outcome.Accepted(state, listOf(MercanteEvent.DECLINED))
        val hands = state.hands.toMutableList()
        hands[0] = exchanged(hands[0], action.give, action.receive)
        hands[action.other] = exchanged(hands[action.other], action.receive, action.give)
        val chips = state.chips.toMutableList()
        chips[0] -= action.payment
        chips[action.other] += action.payment
        return Outcome.Accepted(state.copy(hands = hands, chips = chips), listOf(MercanteEvent.TRADED))
    }

    private fun exchanged(cards: List<Int>, remove: Int?, add: Int?): List<Int> =
        (cards.filterNot { it == remove } + listOfNotNull(add)).sorted()
}
