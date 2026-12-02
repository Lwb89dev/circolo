package io.github.lwb89dev.circolo.chiamata

import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.briscola.Trick
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation

/**
 * Briscola chiamata for five, version 1. Rules and choices in `docs/rules/briscola-chiamata.md`. Changing the
 * behaviour requires a new version in [rulesId].
 */
object ChiamataRules : GameRules<ChiamataState, ChiamataAction, ChiamataEvent, ChiamataObservation> {

    override val rulesId: String = "briscola-chiamata/1"

    fun newGame(config: ChiamataConfig): ChiamataState = ChiamataState(config)

    override fun actor(state: ChiamataState): Actor = when (state.phase) {
        ChiamataPhase.AWAITING_DEAL -> Actor.Dealer
        ChiamataPhase.BIDDING, ChiamataPhase.CALLING, ChiamataPhase.PLAYING -> Actor.Player(state.turn)
        ChiamataPhase.MATCH_OVER -> Actor.Nobody
    }

    override fun deck(state: ChiamataState): List<Card> = deck(state.config)

    fun deck(config: ChiamataConfig): List<Card> = DeckCompositions.byId(config.compositionId).instantiate()

    override fun shuffleCount(state: ChiamataState): Int = state.shuffleCount

    override fun dealAction(order: List<CardId>): ChiamataAction = ChiamataAction.Deal(order)

    override fun observe(state: ChiamataState, seat: Int): ChiamataObservation = ChiamataObservation.of(state, seat)

    override fun zones(state: ChiamataState): Map<String, List<Card>> = buildMap {
        state.hands.forEachIndexed { seat, hand -> put("hand$seat", hand) }
        put("current", state.current.map { it.card })
        put("tricks", state.tricks.flatMap { trick -> trick.plays.map { it.card } })
        if (values.all { it.isEmpty() }) put("deck", deck(state))
    }

    /** The lowest bid the player to move may make. */
    fun lowestBid(state: ChiamataState): Int = (state.highBid ?: (ChiamataConfig.MIN_BID - 1)) + 1

    /** The seats still in the auction. */
    fun bidders(state: ChiamataState): List<Int> = state.passed.indices.filter { !state.passed[it] }

    override fun legalActions(state: ChiamataState): List<ChiamataAction> = when (state.phase) {
        ChiamataPhase.BIDDING -> buildList {
            val seat = state.turn
            if (canPass(state)) add(ChiamataAction.Pass(seat))
            for (points in lowestBid(state)..ChiamataConfig.MAX_BID) add(ChiamataAction.Bid(seat, points))
        }
        ChiamataPhase.CALLING -> deck(state).map { ChiamataAction.Call(state.turn, it.id) }
        ChiamataPhase.PLAYING -> state.hands[state.turn].map { ChiamataAction.Play(state.turn, it.id) }
        else -> emptyList()
    }

    override fun apply(state: ChiamataState, action: ChiamataAction): Outcome<ChiamataState, ChiamataEvent> =
        when (action) {
            is ChiamataAction.Deal -> deal(state, action)
            is ChiamataAction.Bid -> bid(state, action)
            is ChiamataAction.Pass -> pass(state, action)
            is ChiamataAction.Call -> call(state, action)
            is ChiamataAction.Play -> play(state, action)
        }

    private fun reject(code: String) = Outcome.Rejected(RuleViolation(code))

    private fun deal(state: ChiamataState, action: ChiamataAction.Deal): Outcome<ChiamataState, ChiamataEvent> {
        if (state.phase != ChiamataPhase.AWAITING_DEAL) return reject(ChiamataViolations.WRONG_PHASE)
        val byId = deck(state).associateBy { it.id }
        if (action.order.size != byId.size || action.order.toSet() != byId.keys) {
            return reject(ChiamataViolations.INVALID_DECK)
        }
        val cards = action.order.map { byId.getValue(it) }
        val config = state.config
        // All forty cards, in batches of four, starting with the player after the dealer.
        val hands = List(config.players) { ArrayList<Card>(ChiamataConfig.HAND_SIZE) }
        var index = 0
        repeat(ChiamataConfig.HAND_SIZE / BATCH) {
            var seat = config.nextSeat(state.dealer)
            repeat(config.players) {
                repeat(BATCH) { hands[seat].add(cards[index++]) }
                seat = config.nextSeat(seat)
            }
        }
        val next = state.copy(
            phase = ChiamataPhase.BIDDING,
            shuffleCount = state.shuffleCount + 1,
            turn = config.nextSeat(state.dealer),
            hands = hands,
            passed = List(config.players) { false },
            highBid = null,
            highBidder = null,
            caller = null,
            called = null,
            partner = null,
            revealed = false,
            current = emptyList(),
            tricks = emptyList(),
            lastHand = null,
        )
        return Outcome.Accepted(next, listOf(ChiamataEvent.Dealt(state.dealer)))
    }

    /** Passing is not allowed to the last one in the auction when nobody has bid: someone has to call. */
    private fun canPass(state: ChiamataState): Boolean = state.highBid != null || bidders(state).size > 1

    private fun nextBidder(state: ChiamataState, seat: Int): Int {
        var next = state.config.nextSeat(seat)
        while (state.passed[next]) next = state.config.nextSeat(next)
        return next
    }

    private fun bidding(state: ChiamataState, seat: Int): Outcome.Rejected? = when {
        state.phase != ChiamataPhase.BIDDING -> Outcome.Rejected(RuleViolation(ChiamataViolations.WRONG_PHASE))
        seat != state.turn -> Outcome.Rejected(RuleViolation(ChiamataViolations.NOT_YOUR_TURN))
        else -> null
    }

    private fun bid(state: ChiamataState, action: ChiamataAction.Bid): Outcome<ChiamataState, ChiamataEvent> {
        bidding(state, action.seat)?.let { return it }
        if (action.points > ChiamataConfig.MAX_BID) return reject(ChiamataViolations.BID_TOO_HIGH)
        if (action.points < lowestBid(state)) return reject(ChiamataViolations.BID_TOO_LOW)
        val raised = state.copy(highBid = action.points, highBidder = action.seat)
        val events = mutableListOf<ChiamataEvent>(ChiamataEvent.Bade(action.seat, action.points))
        // Nobody can go above the maximum, and the last one left has won.
        val over = action.points == ChiamataConfig.MAX_BID || bidders(raised).size == 1
        val next = if (over) endAuction(raised, events) else raised.copy(turn = nextBidder(raised, action.seat))
        return Outcome.Accepted(next, events)
    }

    private fun pass(state: ChiamataState, action: ChiamataAction.Pass): Outcome<ChiamataState, ChiamataEvent> {
        bidding(state, action.seat)?.let { return it }
        if (!canPass(state)) return reject(ChiamataViolations.CANNOT_PASS)
        val out = state.copy(passed = state.passed.mapIndexed { seat, gone -> gone || seat == action.seat })
        val events = mutableListOf<ChiamataEvent>(ChiamataEvent.Passed(action.seat))
        // The one left has won only if someone bid; otherwise it is their turn, and they have to bid.
        val over = bidders(out).size == 1 && out.highBid != null
        val next = if (over) endAuction(out, events) else out.copy(turn = nextBidder(out, action.seat))
        return Outcome.Accepted(next, events)
    }

    private fun endAuction(state: ChiamataState, events: MutableList<ChiamataEvent>): ChiamataState {
        val caller = requireNotNull(state.highBidder)
        events.add(ChiamataEvent.AuctionWon(caller, requireNotNull(state.highBid)))
        return state.copy(phase = ChiamataPhase.CALLING, caller = caller, turn = caller)
    }

    private fun call(state: ChiamataState, action: ChiamataAction.Call): Outcome<ChiamataState, ChiamataEvent> {
        if (state.phase != ChiamataPhase.CALLING) return reject(ChiamataViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(ChiamataViolations.NOT_YOUR_TURN)
        val card = deck(state).firstOrNull { it.id == action.card } ?: return reject(ChiamataViolations.INVALID_CALL)
        val holder = state.hands.indexOfFirst { hand -> hand.any { it.id == card.id } }
        val next = state.copy(
            phase = ChiamataPhase.PLAYING,
            called = card,
            partner = holder,
            // The first lead is the same player's who spoke first.
            turn = state.config.nextSeat(state.dealer),
        )
        return Outcome.Accepted(next, listOf(ChiamataEvent.Called(action.seat, card)))
    }

    private fun play(state: ChiamataState, action: ChiamataAction.Play): Outcome<ChiamataState, ChiamataEvent> {
        if (state.phase != ChiamataPhase.PLAYING) return reject(ChiamataViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(ChiamataViolations.NOT_YOUR_TURN)
        val card = state.hands[action.seat].firstOrNull { it.id == action.card }
            ?: return reject(ChiamataViolations.CARD_NOT_IN_HAND)

        val played = PlayedCard(action.seat, card)
        val current = state.current + played
        val hands = state.hands.mapIndexed { seat, cards -> if (seat == action.seat) cards - card else cards }
        val events = mutableListOf<ChiamataEvent>(ChiamataEvent.Played(played))
        val shows = !state.revealed && card.id == state.called?.id
        if (shows) events.add(ChiamataEvent.PartnerRevealed(action.seat))
        val revealed = state.revealed || shows
        if (current.size < state.config.players) {
            val next = state.copy(
                hands = hands, current = current, revealed = revealed, turn = state.config.nextSeat(action.seat),
            )
            return Outcome.Accepted(next, events)
        }

        val trumpSuit = requireNotNull(state.called?.suit)
        val winner = BriscolaValues.winning(current, trumpSuit).seat
        val trick = Trick(current, winner, current.sumOf { BriscolaValues.points(it.card) })
        events.add(ChiamataEvent.TrickTaken(trick))
        var next = state.copy(
            hands = hands, current = emptyList(), revealed = revealed, tricks = state.tricks + trick, turn = winner,
        )
        if (next.hands.all { it.isEmpty() }) next = finishHand(next, events)
        return Outcome.Accepted(next, events)
    }

    /** 1 up to a bid of 70, then one more for each ten: 71-80 is 2, 81-90 is 3, 91-100 is 4, above it is 5. */
    fun multiplier(bid: Int): Int = when {
        bid <= 70 -> 1
        bid <= 80 -> 2
        bid <= 90 -> 3
        bid <= 100 -> 4
        else -> 5
    }

    private fun finishHand(state: ChiamataState, events: MutableList<ChiamataEvent>): ChiamataState {
        val config = state.config
        val caller = requireNotNull(state.caller)
        val partner = requireNotNull(state.partner)
        val bid = requireNotNull(state.highBid)
        val side = setOf(caller, partner)
        val points = state.tricks.filter { it.winner in side }.sumOf { it.points }
        val made = points >= bid
        val multiplier = multiplier(bid)
        val sweep = state.tricks.all { it.winner in side } || state.tricks.none { it.winner in side }
        val sign = if (made) 1 else -1
        val unit = multiplier * if (sweep) 2 else 1
        val deltas = List(config.players) { seat ->
            val gain = when {
                // Alone: four for the caller, one from each of the others.
                caller == partner -> if (seat == caller) 4 * unit else -unit
                seat == caller -> 2 * unit
                seat == partner -> unit
                else -> -unit
            }
            sign * gain
        }
        val result = ChiamataResult(
            caller, partner, bid, requireNotNull(state.called), points, made, multiplier, sweep, deltas,
        )
        val scores = state.scores.mapIndexed { seat, score -> score + deltas[seat] }
        events.add(ChiamataEvent.HandScored(result, scores))
        val next = state.copy(scores = scores, lastHand = result, handIndex = state.handIndex + 1)
        if (next.handIndex < config.hands) {
            return next.copy(phase = ChiamataPhase.AWAITING_DEAL, dealer = config.nextSeat(state.dealer))
        }
        val best = scores.max()
        val winner = scores.indices.singleOrNull { scores[it] == best }
        events.add(ChiamataEvent.MatchEnded(winner, scores))
        return next.copy(phase = ChiamataPhase.MATCH_OVER, winner = winner)
    }

    private const val BATCH = 4
}
