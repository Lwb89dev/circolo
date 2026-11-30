package io.github.lwb89dev.circolo.briscola

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation

/**
 * Briscola classica, versione 1. Regolamento in `docs/rules/briscola.md`.
 * Cambiare il comportamento richiede una nuova versione in [rulesId].
 */
object BriscolaRules : GameRules<BriscolaState, BriscolaAction, BriscolaEvent, BriscolaObservation> {

    override val rulesId: String = "briscola-classica/1"

    fun newGame(config: BriscolaConfig): BriscolaState = BriscolaState(config)

    override fun actor(state: BriscolaState): Actor = when (state.phase) {
        BriscolaPhase.AWAITING_DEAL -> Actor.Dealer
        BriscolaPhase.PLAYING -> Actor.Player(state.turn)
        BriscolaPhase.MATCH_OVER -> Actor.Nobody
    }

    override fun deck(state: BriscolaState): List<Card> = deck(state.config)

    fun deck(config: BriscolaConfig): List<Card> = DeckCompositions.byId(config.compositionId).instantiate()

    override fun shuffleCount(state: BriscolaState): Int = state.shuffleCount

    override fun dealAction(order: List<CardId>): BriscolaAction = BriscolaAction.Deal(order)

    // Non c'è obbligo di rispondere al seme: ogni carta in mano è giocabile.
    override fun legalActions(state: BriscolaState): List<BriscolaAction> =
        if (state.phase != BriscolaPhase.PLAYING) {
            emptyList()
        } else {
            state.hands[state.turn].map { BriscolaAction.Play(state.turn, it.id) }
        }

    override fun apply(state: BriscolaState, action: BriscolaAction): Outcome<BriscolaState, BriscolaEvent> =
        when (action) {
            is BriscolaAction.Deal -> deal(state, action)
            is BriscolaAction.Play -> play(state, action)
        }

    override fun observe(state: BriscolaState, seat: Int): BriscolaObservation = BriscolaObservation.of(state, seat)

    override fun zones(state: BriscolaState): Map<String, List<Card>> = buildMap {
        put("stock", state.stock)
        state.hands.forEachIndexed { seat, hand -> put("hand$seat", hand) }
        put("current", state.current.map { it.card })
        put("tricks", state.tricks.flatMap { trick -> trick.plays.map { it.card } })
        // Prima della prima smazzata il mazzo è ancora intero nelle mani del mazziere.
        if (values.all { it.isEmpty() }) put("deck", deck(state))
    }

    private fun reject(code: String) = Outcome.Rejected(RuleViolation(code))

    private fun deal(state: BriscolaState, action: BriscolaAction.Deal): Outcome<BriscolaState, BriscolaEvent> {
        if (state.phase != BriscolaPhase.AWAITING_DEAL) return reject(BriscolaViolations.WRONG_PHASE)
        val byId = deck(state).associateBy { it.id }
        if (action.order.size != byId.size || action.order.toSet() != byId.keys) {
            return reject(BriscolaViolations.INVALID_DECK)
        }
        val cards = action.order.map { byId.getValue(it) }
        val config = state.config
        // Una carta alla volta, tre giri, cominciando da chi segue il mazziere.
        val hands = List(config.players) { ArrayList<Card>(BriscolaConfig.HAND_SIZE) }
        var index = 0
        repeat(BriscolaConfig.HAND_SIZE) {
            var seat = config.nextSeat(state.dealer)
            repeat(config.players) {
                hands[seat].add(cards[index++])
                seat = config.nextSeat(seat)
            }
        }
        // La carta successiva si scopre: dà il seme di briscola e si pesca per ultima.
        val trump = cards[index]
        val stock = cards.subList(index + 1, cards.size) + trump
        val next = state.copy(
            phase = BriscolaPhase.PLAYING,
            shuffleCount = state.shuffleCount + 1,
            turn = config.nextSeat(state.dealer),
            stock = stock,
            trump = trump,
            trumpDrawnBy = null,
            hands = hands,
            current = emptyList(),
            tricks = emptyList(),
            lastHand = null,
        )
        return Outcome.Accepted(next, listOf(BriscolaEvent.Dealt(state.dealer, trump)))
    }

    private fun play(state: BriscolaState, action: BriscolaAction.Play): Outcome<BriscolaState, BriscolaEvent> {
        if (state.phase != BriscolaPhase.PLAYING) return reject(BriscolaViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(BriscolaViolations.NOT_YOUR_TURN)
        val hand = state.hands[action.seat]
        val card = hand.firstOrNull { it.id == action.card } ?: return reject(BriscolaViolations.CARD_NOT_IN_HAND)

        val config = state.config
        val played = PlayedCard(action.seat, card)
        val current = state.current + played
        val hands = state.hands.mapIndexed { seat, cards -> if (seat == action.seat) cards - card else cards }
        val events = mutableListOf<BriscolaEvent>(BriscolaEvent.Played(played))
        if (current.size < config.players) {
            return Outcome.Accepted(
                state.copy(hands = hands, current = current, turn = config.nextSeat(action.seat)),
                events,
            )
        }

        val trumpSuit = state.trump!!.suit!!
        val winner = BriscolaValues.winning(current, trumpSuit).seat
        val trick = Trick(current, winner, current.sumOf { BriscolaValues.points(it.card) })
        events.add(BriscolaEvent.TrickTaken(trick))
        var next = state.copy(hands = hands, current = emptyList(), tricks = state.tricks + trick, turn = winner)
        if (next.stock.isNotEmpty()) {
            next = draw(next, winner, events)
        }
        if (next.hands.all { it.isEmpty() }) next = finishHand(next, events)
        return Outcome.Accepted(next, events)
    }

    private fun draw(state: BriscolaState, first: Int, events: MutableList<BriscolaEvent>): BriscolaState {
        val hands = state.hands.map { it.toMutableList() }
        val seats = ArrayList<Int>()
        var stock = state.stock
        var seat = first
        var trumpTakenBy: Int? = null
        repeat(state.config.players) {
            val card = stock.first()
            stock = stock.drop(1)
            hands[seat].add(card)
            seats.add(seat)
            if (card == state.trump) trumpTakenBy = seat
            seat = state.config.nextSeat(seat)
        }
        events.add(BriscolaEvent.Drawn(seats, trumpTakenBy))
        return state.copy(stock = stock, hands = hands, trumpDrawnBy = trumpTakenBy ?: state.trumpDrawnBy)
    }

    private fun finishHand(state: BriscolaState, events: MutableList<BriscolaEvent>): BriscolaState {
        val config = state.config
        val points = IntArray(BriscolaConfig.TEAMS)
        state.tricks.forEach { points[config.teamOf(it.winner)] += it.points }
        val handWinner = when {
            points[0] > points[1] -> 0
            points[1] > points[0] -> 1
            else -> null
        }
        val handsWon = state.handsWon.mapIndexed { team, won -> if (team == handWinner) won + 1 else won }
        val result = HandResult(points.toList(), handWinner)
        events.add(BriscolaEvent.HandScored(result, handsWon))

        val matchWinner = handsWon.indices.firstOrNull { handsWon[it] >= config.handsToWin }
        // La partita singola finisce anche in pareggio; al meglio di più mani si prosegue.
        val over = matchWinner != null || config.handsToWin == 1
        var next = state.copy(handsWon = handsWon, lastHand = result, handIndex = state.handIndex + 1)
        next = if (over) {
            events.add(BriscolaEvent.MatchEnded(matchWinner, handsWon))
            next.copy(phase = BriscolaPhase.MATCH_OVER, winner = matchWinner)
        } else {
            next.copy(phase = BriscolaPhase.AWAITING_DEAL, dealer = config.nextSeat(state.dealer))
        }
        return next
    }
}
