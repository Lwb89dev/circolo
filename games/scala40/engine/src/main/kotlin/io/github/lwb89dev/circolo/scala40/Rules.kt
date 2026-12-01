package io.github.lwb89dev.circolo.scala40

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation

/** Scala Quaranta according to the FISCA rules, version 1. Rules and choices in `docs/rules/scala40.md`. */
object ScalaRules : GameRules<ScalaState, ScalaAction, ScalaEvent, ScalaObservation> {

    override val rulesId: String = "scala40-fisca/1"

    fun newGame(config: ScalaConfig): ScalaState = ScalaState(config)

    override fun actor(state: ScalaState): Actor = when (state.phase) {
        ScalaPhase.AWAITING_DEAL, ScalaPhase.AWAITING_RESHUFFLE -> Actor.Dealer
        ScalaPhase.DRAW, ScalaPhase.PLAY -> Actor.Player(state.turn)
        ScalaPhase.MATCH_OVER -> Actor.Nobody
    }

    override fun deck(state: ScalaState): List<Card> = deck(state.config)

    fun deck(config: ScalaConfig): List<Card> = DeckCompositions.byId(config.compositionId).instantiate()

    override fun shuffleCount(state: ScalaState): Int = state.shuffleCount

    override fun dealAction(order: List<CardId>): ScalaAction = ScalaAction.Deal(order)

    override fun observe(state: ScalaState, seat: Int): ScalaObservation = ScalaObservation.of(state, seat)

    override fun zones(state: ScalaState): Map<String, List<Card>> = buildMap {
        put("stock", state.stock)
        put("discard", state.discard)
        state.hands.forEachIndexed { seat, hand -> put("hand$seat", hand) }
        put("melds", state.melds.flatMap { it.cards })
        if (values.all { it.isEmpty() }) put("deck", deck(state))
    }

    /** The number of cards the player laying down must keep: nobody can go out in the first round. */
    fun keepAtLeast(state: ScalaState): Int = if (canClose(state)) 1 else 2

    fun canClose(state: ScalaState): Boolean = state.turnsCompleted >= state.active.count { it }

    override fun apply(state: ScalaState, action: ScalaAction): Outcome<ScalaState, ScalaEvent> = when (action) {
        is ScalaAction.Deal -> deal(state, action)
        is ScalaAction.DrawStock -> drawStock(state, action)
        is ScalaAction.DrawDiscard -> drawDiscard(state, action)
        is ScalaAction.Lay -> inPlay(state, action.seat) { lay(state, action) }
        is ScalaAction.Attach -> inPlay(state, action.seat) { attach(state, action) }
        is ScalaAction.Swap -> inPlay(state, action.seat) { swap(state, action) }
        is ScalaAction.Discard -> inPlay(state, action.seat) { discard(state, action) }
    }

    private fun reject(code: String) = Outcome.Rejected(RuleViolation(code))

    private inline fun inPlay(
        state: ScalaState,
        seat: Int,
        block: () -> Outcome<ScalaState, ScalaEvent>,
    ): Outcome<ScalaState, ScalaEvent> = when {
        state.phase != ScalaPhase.PLAY -> reject(ScalaViolations.WRONG_PHASE)
        seat != state.turn -> reject(ScalaViolations.NOT_YOUR_TURN)
        else -> block()
    }

    private fun nextActive(state: ScalaState, seat: Int): Int {
        var next = (seat + 1) % state.config.players
        while (!state.active[next]) next = (next + 1) % state.config.players
        return next
    }

    private fun deal(state: ScalaState, action: ScalaAction.Deal): Outcome<ScalaState, ScalaEvent> {
        if (state.phase != ScalaPhase.AWAITING_DEAL && state.phase != ScalaPhase.AWAITING_RESHUFFLE) {
            return reject(ScalaViolations.WRONG_PHASE)
        }
        val byId = deck(state).associateBy { it.id }
        if (action.order.size != byId.size || action.order.toSet() != byId.keys) return reject(ScalaViolations.INVALID_DECK)
        return if (state.phase == ScalaPhase.AWAITING_RESHUFFLE) {
            reshuffle(state, action)
        } else {
            dealHand(state, action.order.map { byId.getValue(it) })
        }
    }

    private fun dealHand(state: ScalaState, cards: List<Card>): Outcome<ScalaState, ScalaEvent> {
        val config = state.config
        val seats = ArrayList<Int>()
        var seat = nextActive(state, state.dealer)
        repeat(state.active.count { it }) {
            seats.add(seat)
            seat = nextActive(state, seat)
        }
        // One card at a time, thirteen rounds.
        val hands = List(config.players) { ArrayList<Card>() }
        var index = 0
        repeat(ScalaConfig.HAND_SIZE) { seats.forEach { hands[it].add(cards[index++]) } }
        val first = cards[index++]
        val next = state.copy(
            phase = ScalaPhase.DRAW,
            shuffleCount = state.shuffleCount + 1,
            turn = seats.first(),
            stock = cards.subList(index, cards.size),
            discard = listOf(first),
            hands = hands,
            melds = emptyList(),
            opened = List(config.players) { false },
            obligations = emptyList(),
            shown = List(config.players) { emptyList() },
            turnsCompleted = 0,
            reshuffles = 0,
            lastHand = null,
        )
        return Outcome.Accepted(next, listOf(ScalaEvent.Dealt(state.dealer)))
    }

    /** The discards, except the top one, are reshuffled into the new stock. */
    private fun reshuffle(state: ScalaState, action: ScalaAction.Deal): Outcome<ScalaState, ScalaEvent> {
        val rest = state.discard.dropLast(1).associateBy { it.id }
        val stock = action.order.mapNotNull { rest[it] }
        val next = state.copy(
            phase = ScalaPhase.DRAW,
            shuffleCount = state.shuffleCount + 1,
            stock = stock,
            discard = listOfNotNull(state.discard.lastOrNull()),
            reshuffles = state.reshuffles + 1,
        )
        return Outcome.Accepted(next, listOf(ScalaEvent.Reshuffled))
    }

    private fun drawStock(state: ScalaState, action: ScalaAction.DrawStock): Outcome<ScalaState, ScalaEvent> {
        if (state.phase != ScalaPhase.DRAW) return reject(ScalaViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(ScalaViolations.NOT_YOUR_TURN)
        val card = state.stock.firstOrNull() ?: return reject(ScalaViolations.NOTHING_TO_DRAW)
        val next = state.copy(
            phase = ScalaPhase.PLAY,
            stock = state.stock.drop(1),
            hands = state.hands.replaced(action.seat, state.hands[action.seat] + card),
        )
        return Outcome.Accepted(next, listOf(ScalaEvent.DrewStock(action.seat)))
    }

    private fun drawDiscard(state: ScalaState, action: ScalaAction.DrawDiscard): Outcome<ScalaState, ScalaEvent> {
        if (state.phase != ScalaPhase.DRAW) return reject(ScalaViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(ScalaViolations.NOT_YOUR_TURN)
        if (!state.opened[action.seat]) return reject(ScalaViolations.NOT_OPENED)
        val card = state.discard.lastOrNull() ?: return reject(ScalaViolations.NOTHING_TO_DRAW)
        val next = state.copy(
            phase = ScalaPhase.PLAY,
            discard = state.discard.dropLast(1),
            hands = state.hands.replaced(action.seat, state.hands[action.seat] + card),
            shown = state.shown.replaced(action.seat, state.shown[action.seat] + card.id),
            obligations = listOf(card.id),
        )
        // The card taken from the pile must be used at once: if it cannot be, it is not taken.
        if (!canClear(next)) return reject(ScalaViolations.UNUSABLE)
        return Outcome.Accepted(next, listOf(ScalaEvent.DrewDiscard(action.seat, card)))
    }

    /**
     * Is there a sequence of moves in this turn that melds all the cards still to be used? It is the invariant that
     * prevents getting stuck.
     */
    fun canClear(state: ScalaState, depth: Int = MAX_OBLIGATION_CHAIN): Boolean {
        if (state.obligations.isEmpty()) return true
        if (depth == 0) return false
        val card = state.hands[state.turn].firstOrNull { it.id == state.obligations.first() } ?: return false
        return placements(state, card).any { canClear(it, depth - 1) }
    }

    /** The states reachable with one move that uses [card] itself. */
    private fun placements(state: ScalaState, card: Card): Sequence<ScalaState> = sequence {
        val seat = state.turn
        val hand = state.hands[seat]
        val keep = keepAtLeast(state)
        if (state.opened[seat] && hand.size - 1 >= keep) {
            for (meld in state.melds) {
                for (high in listOf(true, false)) {
                    Melds.attach(meld, card, high)?.let { yield(attached(state, seat, meld, it, card)) }
                }
            }
        }
        if (state.opened[seat]) {
            for (meld in state.melds) {
                Melds.swap(meld, card)?.let { (changed, joker) -> yield(swapped(state, seat, changed, card, joker)) }
            }
        }
        for (meld in MeldFinder.candidates(listOf(card) + (hand - card))) {
            if (meld.cards.any { it.id == card.id } && hand.size - meld.cards.size >= keep) {
                yield(laid(state, seat, listOf(meld.copy(id = nextMeldId(state), owner = seat))))
            }
        }
    }

    private fun nextMeldId(state: ScalaState): Int = (state.melds.maxOfOrNull { it.id } ?: 0) + 1

    private fun laid(state: ScalaState, seat: Int, melds: List<Meld>): ScalaState =
        remove(state, seat, melds.flatMap { meld -> meld.cards.map { it.id } }).copy(
            melds = state.melds + melds,
            opened = state.opened.replaced(seat, true),
        )

    private fun attached(state: ScalaState, seat: Int, meld: Meld, extended: Meld, card: Card): ScalaState =
        remove(state, seat, listOf(card.id)).copy(melds = state.melds.map { if (it.id == meld.id) extended else it })

    private fun swapped(state: ScalaState, seat: Int, changed: Meld, card: Card, joker: Card): ScalaState {
        val removed = remove(state, seat, listOf(card.id))
        // The recovered joker must be put back into play in the same turn (FISCA rule).
        return removed.copy(
            hands = removed.hands.replaced(seat, removed.hands[seat] + joker),
            melds = state.melds.map { if (it.id == changed.id) changed else it },
            obligations = removed.obligations + joker.id,
        )
    }

    private fun lay(state: ScalaState, action: ScalaAction.Lay): Outcome<ScalaState, ScalaEvent> {
        val seat = action.seat
        val hand = state.hands[seat].associateBy { it.id }
        val ids = action.melds.flatMap { it.cards }
        if (action.melds.isEmpty() || ids.toSet().size != ids.size) return reject(ScalaViolations.INVALID_MELD)
        if (ids.any { it !in hand }) return reject(ScalaViolations.CARD_NOT_IN_HAND)
        var nextId = nextMeldId(state)
        val laid = action.melds.map { spec ->
            Melds.of(spec.cards.map { hand.getValue(it) }, spec.jokerSuit, nextId++, seat)
                ?: return reject(ScalaViolations.INVALID_MELD)
        }
        val opening = !state.opened[seat]
        if (opening && laid.sumOf { it.points } < ScalaConfig.OPENING) return reject(ScalaViolations.OPENING_TOO_LOW)
        if (hand.size - ids.size < keepAtLeast(state)) return reject(ScalaViolations.MUST_KEEP_CARD)
        return checked(laid(state, seat, laid), listOf(ScalaEvent.Laid(seat, laid, opening)))
    }

    private fun attach(state: ScalaState, action: ScalaAction.Attach): Outcome<ScalaState, ScalaEvent> {
        val seat = action.seat
        if (!state.opened[seat]) return reject(ScalaViolations.NOT_OPENED)
        val card = state.hands[seat].firstOrNull { it.id == action.card } ?: return reject(ScalaViolations.CARD_NOT_IN_HAND)
        val meld = state.melds.firstOrNull { it.id == action.meld } ?: return reject(ScalaViolations.CANNOT_ATTACH)
        val extended = Melds.attach(meld, card, action.high) ?: return reject(ScalaViolations.CANNOT_ATTACH)
        if (state.hands[seat].size - 1 < keepAtLeast(state)) return reject(ScalaViolations.MUST_KEEP_CARD)
        return checked(attached(state, seat, meld, extended, card), listOf(ScalaEvent.Attached(seat, meld.id, card)))
    }

    private fun swap(state: ScalaState, action: ScalaAction.Swap): Outcome<ScalaState, ScalaEvent> {
        val seat = action.seat
        if (!state.opened[seat]) return reject(ScalaViolations.NOT_OPENED)
        val card = state.hands[seat].firstOrNull { it.id == action.card } ?: return reject(ScalaViolations.CARD_NOT_IN_HAND)
        val meld = state.melds.firstOrNull { it.id == action.meld } ?: return reject(ScalaViolations.CANNOT_SWAP)
        val (changed, joker) = Melds.swap(meld, card) ?: return reject(ScalaViolations.CANNOT_SWAP)
        return checked(swapped(state, seat, changed, card, joker), listOf(ScalaEvent.Swapped(seat, meld.id, card, joker)))
    }

    private fun remove(state: ScalaState, seat: Int, ids: List<CardId>): ScalaState = state.copy(
        hands = state.hands.replaced(seat, state.hands[seat].filterNot { it.id in ids }),
        shown = state.shown.replaced(seat, state.shown[seat] - ids.toSet()),
        obligations = state.obligations - ids.toSet(),
    )

    private fun checked(state: ScalaState, events: List<ScalaEvent>): Outcome<ScalaState, ScalaEvent> =
        if (canClear(state)) Outcome.Accepted(state, events) else reject(ScalaViolations.UNUSABLE)

    /** Can [card] be discarded without breaking the discard rules? */
    fun discardViolation(state: ScalaState, card: Card): String? {
        val seat = state.turn
        val hand = state.hands[seat]
        if (hand.size == 1) return if (canClose(state)) null else ScalaViolations.NO_CLOSING_FIRST_ROUND
        val code = rawDiscardViolation(state, card) ?: return null
        // If no card can be discarded, the turn must still end.
        return if (hand.any { rawDiscardViolation(state, it) == null }) code else null
    }

    private fun rawDiscardViolation(state: ScalaState, card: Card): String? {
        val seat = state.turn
        val opened = state.opened[seat]
        if (card.isJoker && !opened) return ScalaViolations.CANNOT_DISCARD_JOKER
        // FISCA: with three or more players a card that can be laid off is never discarded; with two, only after
        // opening.
        val bound = state.active.count { it } > 2 || !opened
        return if (bound && Melds.fits(card, state.melds)) ScalaViolations.CARD_FITS_TABLE else null
    }

    private fun discard(state: ScalaState, action: ScalaAction.Discard): Outcome<ScalaState, ScalaEvent> {
        val seat = action.seat
        val card = state.hands[seat].firstOrNull { it.id == action.card } ?: return reject(ScalaViolations.CARD_NOT_IN_HAND)
        if (state.obligations.isNotEmpty()) return reject(ScalaViolations.MUST_USE_TAKEN)
        discardViolation(state, card)?.let { return reject(it) }
        var next = remove(state, seat, listOf(card.id)).copy(
            discard = state.discard + card,
            turnsCompleted = state.turnsCompleted + 1,
        )
        val events = mutableListOf<ScalaEvent>(ScalaEvent.Discarded(seat, card))
        if (next.hands[seat].isEmpty()) return Outcome.Accepted(finishHand(next, seat, events), events)
        next = next.copy(turn = nextActive(next, seat), phase = ScalaPhase.DRAW)
        if (next.stock.isEmpty()) {
            next = if (next.discard.size > 1 && next.reshuffles < ScalaConfig.MAX_RESHUFFLES) {
                next.copy(phase = ScalaPhase.AWAITING_RESHUFFLE)
            } else {
                // Nothing to reshuffle, or too many rounds without anyone going out: hand void.
                finishHand(next, null, events)
            }
        }
        return Outcome.Accepted(next, events)
    }

    private fun finishHand(state: ScalaState, closer: Int?, events: MutableList<ScalaEvent>): ScalaState {
        val config = state.config
        val points = List(config.players) { seat ->
            if (closer == null || seat == closer || !state.active[seat]) 0 else state.hands[seat].sumOf(Melds::handPoints)
        }
        val scores = state.scores.mapIndexed { seat, score -> score + points[seat] }
        val eliminated = (0 until config.players).filter { state.active[it] && scores[it] >= config.targetScore }
        val active = state.active.mapIndexed { seat, wasActive -> wasActive && seat !in eliminated }
        val result = ScalaHandResult(closer, points, eliminated)
        events.add(ScalaEvent.HandEnded(result, scores))
        val next = state.copy(scores = scores, active = active, lastHand = result, handIndex = state.handIndex + 1)

        val remaining = active.indices.filter { active[it] }
        val out = config.stopWhenOut
        if (remaining.size > 1 && (out == null || active[out])) {
            return next.copy(phase = ScalaPhase.AWAITING_DEAL, dealer = nextActive(next, state.dealer))
        }
        // The last one standing wins; if all go out together, the lowest score (if there is only one).
        val pool = remaining.ifEmpty { scores.indices.filter { state.active[it] } }
        val best = pool.minOf { scores[it] }
        val winner = pool.singleOrNull { scores[it] == best }
        events.add(ScalaEvent.MatchEnded(winner, scores))
        return next.copy(phase = ScalaPhase.MATCH_OVER, winner = winner)
    }

    /**
     * The legal moves of the player to move. For melds it offers the single ones (or the best opening), not every
     * possible grouping.
     */
    override fun legalActions(state: ScalaState): List<ScalaAction> {
        val seat = state.turn
        return when (state.phase) {
            ScalaPhase.DRAW -> listOf(ScalaAction.DrawStock(seat), ScalaAction.DrawDiscard(seat)).filter(accepted(state))
            ScalaPhase.PLAY -> playActions(state).filter(accepted(state))
            else -> emptyList()
        }
    }

    private fun accepted(state: ScalaState): (ScalaAction) -> Boolean = { apply(state, it) is Outcome.Accepted }

    private fun playActions(state: ScalaState): List<ScalaAction> {
        val seat = state.turn
        // The cards that must be used come first: between two equal copies that very one is offered.
        val hand = state.hands[seat].sortedByDescending { it.id in state.obligations }
        val actions = ArrayList<ScalaAction>()
        if (state.opened[seat]) {
            MeldFinder.candidates(hand).forEach { actions.add(ScalaAction.Lay(seat, listOf(MeldFinder.spec(it)))) }
            for (meld in state.melds) {
                for (card in hand) {
                    actions.add(ScalaAction.Attach(seat, meld.id, card.id, true))
                    if (card.isJoker) actions.add(ScalaAction.Attach(seat, meld.id, card.id, false))
                    if (meld.hasJoker) actions.add(ScalaAction.Swap(seat, meld.id, card.id))
                }
            }
        } else {
            val opening = MeldFinder.best(hand, keepAtLeast(state))
            if (opening.sumOf { it.points } >= ScalaConfig.OPENING) {
                actions.add(ScalaAction.Lay(seat, opening.map(MeldFinder::spec)))
            }
        }
        hand.forEach { actions.add(ScalaAction.Discard(seat, it.id)) }
        return actions
    }

    private fun <T> List<T>.replaced(index: Int, value: T): List<T> =
        mapIndexed { i, current -> if (i == index) value else current }

    private const val MAX_OBLIGATION_CHAIN = 3
}
