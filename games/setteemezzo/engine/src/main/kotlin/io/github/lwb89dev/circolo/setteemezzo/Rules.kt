package io.github.lwb89dev.circolo.setteemezzo

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation

/**
 * Sette e mezzo, versione 1, senza puntate: ogni mano assegna punti di partita.
 * Regolamento in `docs/rules/setteemezzo.md`.
 */
object SetteRules : GameRules<SetteState, SetteAction, SetteEvent, SetteObservation> {

    override val rulesId: String = "setteemezzo/1"

    fun newGame(config: SetteConfig): SetteState = SetteState(config)

    override fun actor(state: SetteState): Actor = when (state.phase) {
        SettePhase.AWAITING_DEAL -> Actor.Dealer
        SettePhase.PLAYING -> Actor.Player(state.turn)
        SettePhase.MATCH_OVER -> Actor.Nobody
    }

    override fun deck(state: SetteState): List<Card> = deck(state.config)

    fun deck(config: SetteConfig): List<Card> = DeckCompositions.byId(config.compositionId).instantiate()

    override fun shuffleCount(state: SetteState): Int = state.shuffleCount

    override fun dealAction(order: List<CardId>): SetteAction = SetteAction.Deal(order)

    override fun legalActions(state: SetteState): List<SetteAction> =
        if (state.phase != SettePhase.PLAYING) {
            emptyList()
        } else {
            listOf(SetteAction.Stand(state.turn), SetteAction.Hit(state.turn))
        }

    override fun apply(state: SetteState, action: SetteAction): Outcome<SetteState, SetteEvent> = when (action) {
        is SetteAction.Deal -> deal(state, action)
        is SetteAction.Hit -> hit(state, action.seat)
        is SetteAction.Stand -> stand(state, action.seat)
    }

    override fun observe(state: SetteState, seat: Int): SetteObservation = SetteObservation.of(state, seat)

    override fun zones(state: SetteState): Map<String, List<Card>> = buildMap {
        put("stock", state.stock)
        state.seats.forEachIndexed { seat, hand -> put("seat$seat", hand.cards) }
        if (values.all { it.isEmpty() }) put("deck", deck(state))
    }

    private fun reject(code: String) = Outcome.Rejected(RuleViolation(code))

    private fun deal(state: SetteState, action: SetteAction.Deal): Outcome<SetteState, SetteEvent> {
        if (state.phase != SettePhase.AWAITING_DEAL) return reject(SetteViolations.WRONG_PHASE)
        val byId = deck(state).associateBy { it.id }
        if (action.order.size != byId.size || action.order.toSet() != byId.keys) return reject(SetteViolations.INVALID_DECK)
        val cards = action.order.map { byId.getValue(it) }
        val config = state.config
        // Una carta coperta a testa: da chi segue il banco, il banco per ultimo.
        val seats = MutableList(config.players) { SetteHand() }
        var seat = config.nextSeat(state.banker)
        for (index in 0 until config.players) {
            seats[seat] = SetteHand(hidden = cards[index])
            seat = config.nextSeat(seat)
        }
        val next = state.copy(
            phase = SettePhase.PLAYING,
            shuffleCount = state.shuffleCount + 1,
            turn = config.nextSeat(state.banker),
            stock = cards.drop(config.players),
            seats = seats,
            lastHand = null,
        )
        return Outcome.Accepted(next, listOf(SetteEvent.Dealt(state.banker)))
    }

    private fun hit(state: SetteState, seat: Int): Outcome<SetteState, SetteEvent> {
        if (state.phase != SettePhase.PLAYING) return reject(SetteViolations.WRONG_PHASE)
        if (seat != state.turn) return reject(SetteViolations.NOT_YOUR_TURN)
        val config = state.config
        val card = state.stock.first()
        val hand = state.seats[seat]
        var updated = hand.copy(open = hand.open + card)
        val events = mutableListOf<SetteEvent>(SetteEvent.Drew(seat, card))
        val total = SetteValues.total(updated.cards, config.matta)
        var done = false
        if (total > SetteValues.TARGET) {
            updated = updated.copy(status = SeatStatus.BUSTED, revealed = true)
            events.add(SetteEvent.Busted(seat, hand.hidden!!))
            done = true
        } else if (total == SetteValues.TARGET) {
            updated = updated.copy(status = SeatStatus.STOOD, revealed = true)
            events.add(SetteEvent.SevenAndHalf(seat, SetteValues.reale(updated.cards, config.matta)))
            done = true
        }
        var next = state.copy(stock = state.stock.drop(1), seats = state.seats.replaced(seat, updated))
        if (done) next = advance(next, events)
        return Outcome.Accepted(next, events)
    }

    private fun stand(state: SetteState, seat: Int): Outcome<SetteState, SetteEvent> {
        if (state.phase != SettePhase.PLAYING) return reject(SetteViolations.WRONG_PHASE)
        if (seat != state.turn) return reject(SetteViolations.NOT_YOUR_TURN)
        val events = mutableListOf<SetteEvent>(SetteEvent.Stood(seat))
        val hand = state.seats[seat]
        val next = state.copy(seats = state.seats.replaced(seat, hand.copy(status = SeatStatus.STOOD)))
        return Outcome.Accepted(advance(next, events), events)
    }

    /** Passa la parola; dopo il banco si fanno i conti. */
    private fun advance(state: SetteState, events: MutableList<SetteEvent>): SetteState {
        val config = state.config
        if (state.turn == state.banker) return settle(state, events)
        val following = config.nextSeat(state.turn)
        if (following != state.banker) return state.copy(turn = following)
        // Tocca al banco: scopre la sua carta. Se sono tutti sballati, non serve giocare.
        val everyoneBusted = state.seats.indices.all { it == state.banker || state.seats[it].status == SeatStatus.BUSTED }
        val revealed = state.copy(
            turn = state.banker,
            seats = state.seats.replaced(state.banker, state.seats[state.banker].copy(revealed = true)),
        )
        return if (everyoneBusted) settle(revealed, events) else revealed
    }

    private fun settle(state: SetteState, events: MutableList<SetteEvent>): SetteState {
        val config = state.config
        val banker = state.banker
        val bankerHand = state.seats[banker]
        val bankerBusted = bankerHand.status == SeatStatus.BUSTED
        val bankerStrength = SetteValues.strength(bankerHand.cards, config.matta)
        val punters = ArrayList<PunterResult>()
        var seat = config.nextSeat(banker)
        while (seat != banker) {
            val hand = state.seats[seat]
            val reale = hand.status != SeatStatus.BUSTED && SetteValues.reale(hand.cards, config.matta)
            val wins = hand.status != SeatStatus.BUSTED &&
                (bankerBusted || SetteValues.strength(hand.cards, config.matta) > bankerStrength)
            // Il banco vince i pari; il reale che vince vale doppio.
            val points = if (wins) (if (reale) 2 else 1) else -1
            punters.add(PunterResult(seat, points, reale))
            seat = config.nextSeat(seat)
        }
        val bankerPoints = -punters.sumOf { it.points }
        val scores = state.scores.mapIndexed { index, score ->
            score + if (index == banker) bankerPoints else punters.first { it.seat == index }.points
        }
        val nextBanker = when (config.bankRule) {
            BankRule.ROTATING -> config.nextSeat(banker)
            // Il primo, in ordine di gioco, che ha fatto reale battendo il banco.
            BankRule.TRADITIONAL -> punters.firstOrNull { it.reale && it.points > 0 }?.seat ?: banker
        }
        val result = SetteHandResult(banker, bankerPoints, punters, nextBanker)
        events.add(SetteEvent.HandScored(result, scores))
        if (nextBanker != banker) events.add(SetteEvent.BankPassed(banker, nextBanker))
        val played = state.handIndex + 1
        val revealed = state.seats.map { it.copy(revealed = true) }
        val next = state.copy(seats = revealed, scores = scores, lastHand = result, handIndex = played)
        return if (played >= config.hands) {
            val best = scores.max()
            val winner = scores.indices.singleOrNull { scores[it] == best }
            events.add(SetteEvent.MatchEnded(winner, scores))
            next.copy(phase = SettePhase.MATCH_OVER, winner = winner)
        } else {
            next.copy(phase = SettePhase.AWAITING_DEAL, banker = nextBanker)
        }
    }

    private fun <T> List<T>.replaced(index: Int, value: T): List<T> =
        mapIndexed { i, current -> if (i == index) value else current }
}
