package io.github.lwb89dev.circolo.burraco

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation

/** Burraco according to the 2026 F.I.Bur. competition code, version 1. Rules and choices in `docs/rules/burraco.md`. */
object BurracoRules : GameRules<BurracoState, BurracoAction, BurracoEvent, BurracoObservation> {

    override val rulesId: String = "burraco-fibur/1"

    fun newGame(config: BurracoConfig): BurracoState = BurracoState(config)

    override fun actor(state: BurracoState): Actor = when (state.phase) {
        BurracoPhase.AWAITING_DEAL -> Actor.Dealer
        BurracoPhase.DRAW, BurracoPhase.PLAY -> Actor.Player(state.turn)
        BurracoPhase.MATCH_OVER -> Actor.Nobody
    }

    override fun deck(state: BurracoState): List<Card> = deck(state.config)

    fun deck(config: BurracoConfig): List<Card> = DeckCompositions.byId(config.compositionId).instantiate()

    override fun shuffleCount(state: BurracoState): Int = state.shuffleCount

    override fun dealAction(order: List<CardId>): BurracoAction = BurracoAction.Deal(order)

    override fun observe(state: BurracoState, seat: Int): BurracoObservation = BurracoObservation.of(state, seat)

    override fun zones(state: BurracoState): Map<String, List<Card>> = buildMap {
        put("stock", state.stock)
        put("discard", state.discard)
        state.hands.forEachIndexed { seat, hand -> put("hand$seat", hand) }
        state.pozzetti.forEachIndexed { index, cards -> put("pozzetto$index", cards) }
        put("melds", state.melds.flatMap { it.cards })
        if (values.all { it.isEmpty() }) put("deck", deck(state))
    }

    /** Does the pair have at least one burraco on the table? */
    fun hasBurraco(state: BurracoState, side: Int): Boolean = state.melds.any { it.side == side && it.burraco != null }

    override fun apply(state: BurracoState, action: BurracoAction): Outcome<BurracoState, BurracoEvent> =
        when (action) {
            is BurracoAction.Deal -> deal(state, action)
            is BurracoAction.DrawStock -> drawStock(state, action)
            is BurracoAction.TakeDiscard -> takeDiscard(state, action)
            is BurracoAction.Lay -> inPlay(state, action.seat) { lay(state, action) }
            is BurracoAction.Attach -> inPlay(state, action.seat) { attach(state, action) }
            is BurracoAction.Discard -> inPlay(state, action.seat) { discard(state, action) }
        }

    private fun reject(code: String) = Outcome.Rejected(RuleViolation(code))

    private inline fun inPlay(
        state: BurracoState,
        seat: Int,
        block: () -> Outcome<BurracoState, BurracoEvent>,
    ): Outcome<BurracoState, BurracoEvent> = when {
        state.phase != BurracoPhase.PLAY -> reject(BurracoViolations.WRONG_PHASE)
        seat != state.turn -> reject(BurracoViolations.NOT_YOUR_TURN)
        else -> block()
    }

    private fun deal(state: BurracoState, action: BurracoAction.Deal): Outcome<BurracoState, BurracoEvent> {
        if (state.phase != BurracoPhase.AWAITING_DEAL) return reject(BurracoViolations.WRONG_PHASE)
        val byId = deck(state).associateBy { it.id }
        if (action.order.size != byId.size || action.order.toSet() != byId.keys) {
            return reject(BurracoViolations.INVALID_DECK)
        }
        val cards = action.order.map { byId.getValue(it) }
        val players = state.config.players
        val first = (state.dealer + 1) % players
        val hands = List(players) { ArrayList<Card>() }
        var index = 0
        repeat(BurracoConfig.HAND_SIZE) {
            repeat(players) { step -> hands[(first + step) % players].add(cards[index++]) }
        }
        val pozzetti = List(BurracoConfig.SIDES) {
            cards.subList(index, index + BurracoConfig.POZZETTO_SIZE).also { index += BurracoConfig.POZZETTO_SIZE }
        }
        val faceUp = cards[index++]
        val next = state.copy(
            phase = BurracoPhase.DRAW,
            shuffleCount = state.shuffleCount + 1,
            turn = first,
            stock = cards.subList(index, cards.size),
            discard = listOf(faceUp),
            hands = hands,
            pozzetti = pozzetti,
            taken = List(BurracoConfig.SIDES) { false },
            melds = emptyList(),
            shown = List(players) { emptyList() },
            lockedDiscard = null,
            meldedThisTurn = false,
            idleSwaps = 0,
            lastTurn = false,
            lastHand = null,
        )
        return Outcome.Accepted(next, listOf(BurracoEvent.Dealt(state.dealer)))
    }

    private fun drawStock(state: BurracoState, action: BurracoAction.DrawStock): Outcome<BurracoState, BurracoEvent> {
        if (state.phase != BurracoPhase.DRAW) return reject(BurracoViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(BurracoViolations.NOT_YOUR_TURN)
        val card = state.stock.firstOrNull() ?: return reject(BurracoViolations.NOTHING_TO_DRAW)
        val rest = state.stock.drop(1)
        val last = rest.size <= BurracoConfig.DEAD_STOCK
        val next = state.copy(
            phase = BurracoPhase.PLAY,
            stock = rest,
            hands = state.hands.replaced(action.seat, state.hands[action.seat] + card),
            lastTurn = last,
        )
        return Outcome.Accepted(next, listOf(BurracoEvent.DrewStock(action.seat, last)))
    }

    private fun takeDiscard(
        state: BurracoState,
        action: BurracoAction.TakeDiscard,
    ): Outcome<BurracoState, BurracoEvent> {
        if (state.phase != BurracoPhase.DRAW) return reject(BurracoViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(BurracoViolations.NOT_YOUR_TURN)
        val pile = state.discard
        if (pile.isEmpty()) return reject(BurracoViolations.NOTHING_TO_DRAW)
        val next = state.copy(
            phase = BurracoPhase.PLAY,
            discard = emptyList(),
            hands = state.hands.replaced(action.seat, state.hands[action.seat] + pile),
            shown = state.shown.replaced(action.seat, state.shown[action.seat] + pile.map { it.id }),
            lockedDiscard = pile.singleOrNull()?.id,
        )
        return Outcome.Accepted(next, listOf(BurracoEvent.TookDiscard(action.seat, pile)))
    }

    private fun lay(state: BurracoState, action: BurracoAction.Lay): Outcome<BurracoState, BurracoEvent> {
        val seat = action.seat
        val hand = state.hands[seat].associateBy { it.id }
        if (action.cards.toSet().size != action.cards.size) return reject(BurracoViolations.INVALID_MELD)
        if (action.cards.any { it !in hand }) return reject(BurracoViolations.CARD_NOT_IN_HAND)
        val side = state.config.side(seat)
        val id = (state.melds.maxOfOrNull { it.id } ?: 0) + 1
        val meld = Melds.of(action.cards.map { hand.getValue(it) }, id, side)
            ?: return reject(BurracoViolations.INVALID_MELD)
        if (Melds.duplicates(meld, state.melds)) return reject(BurracoViolations.DUPLICATE_SET)
        val next = remove(state, seat, action.cards).copy(melds = state.melds + meld, meldedThisTurn = true)
        return afterMeld(next, seat, listOf(BurracoEvent.Laid(seat, meld)))
    }

    private fun attach(state: BurracoState, action: BurracoAction.Attach): Outcome<BurracoState, BurracoEvent> {
        val seat = action.seat
        val hand = state.hands[seat].associateBy { it.id }
        if (action.cards.toSet().size != action.cards.size) return reject(BurracoViolations.CANNOT_ATTACH)
        if (action.cards.any { it !in hand }) return reject(BurracoViolations.CARD_NOT_IN_HAND)
        val meld = state.melds.firstOrNull { it.id == action.meld && it.side == state.config.side(seat) }
            ?: return reject(BurracoViolations.CANNOT_ATTACH)
        val cards = action.cards.map { hand.getValue(it) }
        val extended = Melds.attachAll(meld, cards) ?: return reject(BurracoViolations.CANNOT_ATTACH)
        val next = remove(state, seat, action.cards).copy(
            melds = state.melds.map { if (it.id == meld.id) extended else it },
            meldedThisTurn = true,
        )
        return afterMeld(next, seat, listOf(BurracoEvent.Attached(seat, extended, cards)))
    }

    /**
     * After putting cards on the table: pozzetto "on the fly" if the hand is empty, otherwise there must remain a
     * legal discard.
     */
    private fun afterMeld(
        state: BurracoState,
        seat: Int,
        events: List<BurracoEvent>,
    ): Outcome<BurracoState, BurracoEvent> {
        val side = state.config.side(seat)
        val hand = state.hands[seat]
        if (hand.isEmpty()) {
            if (state.taken[side]) return reject(BurracoViolations.MUST_KEEP_CARD)
            return Outcome.Accepted(takePozzetto(state, seat), events + BurracoEvent.TookPozzetto(seat, true))
        }
        if (hand.size == 1) discardViolation(state, hand.single())?.let { return reject(it) }
        return Outcome.Accepted(state, events)
    }

    private fun takePozzetto(state: BurracoState, seat: Int): BurracoState {
        val side = state.config.side(seat)
        return state.copy(
            hands = state.hands.replaced(seat, state.hands[seat] + state.pozzetti.first()),
            pozzetti = state.pozzetti.drop(1),
            taken = state.taken.replaced(side, true),
        )
    }

    /** Why [card] cannot be discarded now, or `null`. */
    fun discardViolation(state: BurracoState, card: Card): String? {
        val seat = state.turn
        val side = state.config.side(seat)
        if (card.id == state.lockedDiscard) return BurracoViolations.DISCARD_TAKEN
        // The last card of someone who already has the pozzetto is a going out.
        if (state.hands[seat].size == 1 && state.taken[side]) {
            if (!hasBurraco(state, side)) return BurracoViolations.NO_BURRACO
            if (Melds.isWild(card)) return BurracoViolations.CLOSE_WITH_WILD
        }
        return null
    }

    private fun discard(state: BurracoState, action: BurracoAction.Discard): Outcome<BurracoState, BurracoEvent> {
        val seat = action.seat
        val card = state.hands[seat].firstOrNull { it.id == action.card }
            ?: return reject(BurracoViolations.CARD_NOT_IN_HAND)
        discardViolation(state, card)?.let { return reject(it) }
        val side = state.config.side(seat)
        val idle = if (state.lockedDiscard != null && !state.meldedThisTurn) state.idleSwaps + 1 else 0
        var next = remove(state, seat, listOf(card.id)).copy(
            discard = state.discard + card,
            lockedDiscard = null,
            meldedThisTurn = false,
            idleSwaps = idle,
        )
        val events = mutableListOf<BurracoEvent>(BurracoEvent.Discarded(seat, card))
        if (next.hands[seat].isEmpty()) {
            if (state.taken[side]) return Outcome.Accepted(finishHand(next, HandEnd.CLOSED, seat, events), events)
            next = takePozzetto(next, seat)
            events.add(BurracoEvent.TookPozzetto(seat, false))
        }
        next = when {
            next.lastTurn -> finishHand(next, HandEnd.STOCK, null, events)
            idle >= BurracoConfig.STALEMATE_TURNS -> finishHand(next, HandEnd.STALEMATE, null, events)
            else -> next.copy(turn = (seat + 1) % state.config.players, phase = BurracoPhase.DRAW)
        }
        return Outcome.Accepted(next, events)
    }

    private fun finishHand(
        state: BurracoState,
        end: HandEnd,
        closer: Int?,
        events: MutableList<BurracoEvent>,
    ): BurracoState {
        val config = state.config
        val sides = List(BurracoConfig.SIDES) { side ->
            val melds = state.melds.filter { it.side == side }
            SideScore(
                table = melds.sumOf { it.points },
                burraco = melds.sumOf { it.burraco?.points ?: 0 },
                closing = if (closer != null && config.side(closer) == side) BurracoConfig.CLOSING_BONUS else 0,
                hand = state.hands.indices.filter { config.side(it) == side }
                    .sumOf { seat -> state.hands[seat].sumOf(Melds::cardPoints) },
                // If nobody went to the pozzetto, the penalty is not counted.
                pozzetto = if (!state.taken[side] && state.taken.any { it }) BurracoConfig.MISSING_POZZETTO else 0,
            )
        }
        val scores = state.scores.mapIndexed { side, score -> score + sides[side].total }
        val result = BurracoHandResult(end, closer, sides)
        events.add(BurracoEvent.HandEnded(result, scores))
        val next = state.copy(scores = scores, lastHand = result, handIndex = state.handIndex + 1)
        val best = scores.max()
        val leader = scores.indices.singleOrNull { scores[it] == best }
        if (best >= config.targetScore && leader != null) {
            events.add(BurracoEvent.MatchEnded(leader, scores))
            return next.copy(phase = BurracoPhase.MATCH_OVER, winner = leader)
        }
        return next.copy(phase = BurracoPhase.AWAITING_DEAL, dealer = (state.dealer + 1) % config.players)
    }

    private fun remove(state: BurracoState, seat: Int, ids: List<CardId>): BurracoState = state.copy(
        hands = state.hands.replaced(seat, state.hands[seat].filterNot { it.id in ids }),
        shown = state.shown.replaced(seat, state.shown[seat] - ids.toSet()),
    )

    override fun legalActions(state: BurracoState): List<BurracoAction> {
        val seat = state.turn
        val candidates: List<BurracoAction> = when (state.phase) {
            BurracoPhase.DRAW -> listOf(BurracoAction.DrawStock(seat), BurracoAction.TakeDiscard(seat))
            BurracoPhase.PLAY -> playCandidates(state)
            else -> emptyList()
        }
        return candidates.filter { apply(state, it) is Outcome.Accepted }
    }

    private fun playCandidates(state: BurracoState): List<BurracoAction> {
        val seat = state.turn
        val hand = state.hands[seat]
        // Between two equal copies it is enough to offer one; first the one that can be discarded.
        val distinct = hand.sortedBy { it.id == state.lockedDiscard }.distinctBy { it.face }
        val actions = ArrayList<BurracoAction>()
        MeldFinder.candidates(hand).forEach { meld -> actions.add(BurracoAction.Lay(seat, meld.cards.map { it.id })) }
        for (meld in state.melds.filter { it.side == state.config.side(seat) }) {
            distinct.forEach { actions.add(BurracoAction.Attach(seat, meld.id, listOf(it.id))) }
        }
        distinct.forEach { actions.add(BurracoAction.Discard(seat, it.id)) }
        return actions
    }

    private fun <T> List<T>.replaced(index: Int, value: T): List<T> =
        mapIndexed { i, current -> if (i == index) value else current }
}
