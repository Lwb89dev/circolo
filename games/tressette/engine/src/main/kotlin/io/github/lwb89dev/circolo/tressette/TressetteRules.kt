package io.github.lwb89dev.circolo.tressette

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation

/**
 * Tressette, versione 1: in quattro a coppie con segni e accuse, in due pescando
 * e mostrando (variante «a metà mazzo»). Regolamento in `docs/rules/tressette.md`.
 */
object TressetteRules : GameRules<TressetteState, TressetteAction, TressetteEvent, TressetteObservation> {

    override val rulesId: String = "tressette-classico/1"

    fun newGame(config: TressetteConfig): TressetteState = TressetteState(config)

    override fun actor(state: TressetteState): Actor = when (state.phase) {
        TressettePhase.AWAITING_DEAL -> Actor.Dealer
        TressettePhase.PLAYING -> Actor.Player(state.turn)
        TressettePhase.MATCH_OVER -> Actor.Nobody
    }

    override fun deck(state: TressetteState): List<Card> = deck(state.config)

    fun deck(config: TressetteConfig): List<Card> = DeckCompositions.byId(config.compositionId).instantiate()

    override fun shuffleCount(state: TressetteState): Int = state.shuffleCount

    override fun dealAction(order: List<CardId>): TressetteAction = TressetteAction.Deal(order)

    override fun legalActions(state: TressetteState): List<TressetteAction> {
        if (state.phase != TressettePhase.PLAYING) return emptyList()
        val hand = state.hands[state.turn]
        return playable(hand, state.current).flatMap { card ->
            val signals = if (state.current.isEmpty()) signals(state.config, state.tricks, hand, card) else emptyList()
            listOf(TressetteAction.Play(state.turn, card.id)) +
                signals.map { TressetteAction.Play(state.turn, card.id, it) }
        }
    }

    /** Le carte giocabili: si deve rispondere al seme se si può. */
    fun playable(hand: List<Card>, current: List<TrickPlay>): List<Card> {
        val led = current.firstOrNull()?.card?.suit ?: return hand
        return hand.filter { it.suit == led }.ifEmpty { hand }
    }

    /**
     * I segni che chi esce con [card] può dire senza mentire. Solo in quattro.
     *
     * @param tricks le prese già concluse, informazione nota a tutti
     */
    fun signals(config: TressetteConfig, tricks: List<Trick>, hand: List<Card>, card: Card): List<Signal> {
        if (config.players != 4) return emptyList()
        val rest = hand.filter { it.id != card.id && it.suit == card.suit }
        if (rest.isEmpty()) return listOf(Signal.VOLO)
        val played = tricks.flatMap { trick -> trick.plays.map { it.card } }.toHashSet()
        val outstanding = deck(config).filter { it.suit == card.suit && it !in played && it.id != card.id }
        val highest = outstanding.maxOf(TressetteValues::strength)
        return buildList {
            if (rest.any { TressetteValues.strength(it) == highest }) add(Signal.BUSSO)
            if (rest.any(TressetteValues::isLow)) add(Signal.STRISCIO)
        }
    }

    override fun apply(state: TressetteState, action: TressetteAction): Outcome<TressetteState, TressetteEvent> =
        when (action) {
            is TressetteAction.Deal -> deal(state, action)
            is TressetteAction.Play -> play(state, action)
        }

    override fun observe(state: TressetteState, seat: Int): TressetteObservation = TressetteObservation.of(state, seat)

    override fun zones(state: TressetteState): Map<String, List<Card>> = buildMap {
        put("stock", state.stock)
        state.hands.forEachIndexed { seat, hand -> put("hand$seat", hand) }
        put("current", state.current.map { it.card })
        put("tricks", state.tricks.flatMap { trick -> trick.plays.map { it.card } })
        if (values.all { it.isEmpty() }) put("deck", deck(state))
    }

    private fun reject(code: String) = Outcome.Rejected(RuleViolation(code))

    private fun deal(state: TressetteState, action: TressetteAction.Deal): Outcome<TressetteState, TressetteEvent> {
        if (state.phase != TressettePhase.AWAITING_DEAL) return reject(TressetteViolations.WRONG_PHASE)
        val byId = deck(state).associateBy { it.id }
        if (action.order.size != byId.size || action.order.toSet() != byId.keys) {
            return reject(TressetteViolations.INVALID_DECK)
        }
        val cards = action.order.map { byId.getValue(it) }
        val config = state.config
        // Cinque carte alla volta, due giri, cominciando da chi segue il mazziere.
        val hands = List(config.players) { ArrayList<Card>(TressetteConfig.HAND_SIZE) }
        var index = 0
        repeat(2) {
            var seat = config.nextSeat(state.dealer)
            repeat(config.players) {
                repeat(5) { hands[seat].add(cards[index++]) }
                seat = config.nextSeat(seat)
            }
        }
        val events = mutableListOf<TressetteEvent>(TressetteEvent.Dealt(state.dealer))
        var next = state.copy(
            phase = TressettePhase.PLAYING,
            shuffleCount = state.shuffleCount + 1,
            turn = config.nextSeat(state.dealer),
            stock = cards.subList(index, cards.size),
            hands = hands,
            current = emptyList(),
            tricks = emptyList(),
            declarations = emptyList(),
            draws = emptyList(),
            lastHand = null,
        )
        // In due si accusa subito ciò che si ha in mano.
        if (config.players == 2 && config.declarations) {
            val declared = (0 until config.players).flatMap { TressetteValues.declarations(hands[it], it) }
            next = declare(next, declared, events)
        }
        return Outcome.Accepted(next, events)
    }

    private fun declare(
        state: TressetteState,
        declared: List<Declaration>,
        events: MutableList<TressetteEvent>,
    ): TressetteState {
        if (declared.isEmpty()) return state
        events.add(TressetteEvent.Declared(declared))
        return state.copy(declarations = state.declarations + declared)
    }

    private fun play(state: TressetteState, action: TressetteAction.Play): Outcome<TressetteState, TressetteEvent> {
        if (state.phase != TressettePhase.PLAYING) return reject(TressetteViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(TressetteViolations.NOT_YOUR_TURN)
        val config = state.config
        val hand = state.hands[action.seat]
        val card = hand.firstOrNull { it.id == action.card } ?: return reject(TressetteViolations.CARD_NOT_IN_HAND)
        if (card !in playable(hand, state.current)) return reject(TressetteViolations.MUST_FOLLOW)
        val signal = action.signal
        if (signal != null && (state.current.isNotEmpty() || signal !in signals(config, state.tricks, hand, card))) {
            return reject(TressetteViolations.SIGNAL_NOT_ALLOWED)
        }

        val played = TrickPlay(action.seat, card, signal)
        val current = state.current + played
        val hands = state.hands.mapIndexed { seat, cards -> if (seat == action.seat) cards - card else cards }
        val events = mutableListOf<TressetteEvent>(TressetteEvent.Played(played))
        if (current.size < config.players) {
            return Outcome.Accepted(
                state.copy(hands = hands, current = current, turn = config.nextSeat(action.seat)),
                events,
            )
        }

        val winner = TressetteValues.winning(current).seat
        val trick = Trick(current, winner, current.sumOf { TressetteValues.thirds(it.card) })
        events.add(TressetteEvent.TrickTaken(trick))
        var next = state.copy(hands = hands, current = emptyList(), tricks = state.tricks + trick, turn = winner)

        // In quattro si accusa alla fine della prima presa, con la mano di partenza.
        if (config.players == 4 && config.declarations && next.tricks.size == 1) {
            val declared = (0 until config.players).flatMap { seat ->
                val original = next.hands[seat] + trick.plays.filter { it.seat == seat }.map { it.card }
                TressetteValues.declarations(original, seat)
            }
            next = declare(next, declared, events)
        }
        if (next.stock.isNotEmpty()) next = draw(next, winner, events)
        if (next.hands.all { it.isEmpty() }) next = finishHand(next, events)
        return Outcome.Accepted(next, events)
    }

    /** Prima chi ha preso; la carta pescata si mostra e può completare un'accusa. */
    private fun draw(state: TressetteState, first: Int, events: MutableList<TressetteEvent>): TressetteState {
        val config = state.config
        val hands = state.hands.map { it.toMutableList() }
        var stock = state.stock
        var seat = first
        val drawn = ArrayList<DrawnCard>()
        repeat(config.players) {
            val card = stock.first()
            stock = stock.drop(1)
            hands[seat].add(card)
            drawn.add(DrawnCard(seat, card))
            seat = config.nextSeat(seat)
        }
        events.add(TressetteEvent.Drawn(drawn))
        var next = state.copy(stock = stock, hands = hands, draws = state.draws + drawn)
        if (config.declarations) {
            // Solo le combinazioni che comprendono la carta appena pescata.
            val declared = drawn.flatMap { (owner, card) ->
                TressetteValues.declarations(hands[owner], owner).filter { card in it.cards }
            }
            next = declare(next, declared, events)
        }
        return next
    }

    private fun finishHand(state: TressetteState, events: MutableList<TressetteEvent>): TressetteState {
        val config = state.config
        val thirds = IntArray(TressetteConfig.TEAMS)
        state.tricks.forEach { thirds[config.teamOf(it.winner)] += it.thirds }
        val lastTeam = config.teamOf(state.tricks.last().winner)
        thirds[lastTeam] += TressetteValues.LAST_TRICK_THIRDS
        val declared = IntArray(TressetteConfig.TEAMS)
        state.declarations.forEach { declared[config.teamOf(it.seat)] += it.points }
        // Le frazioni di punto si scartano: le prese di una mano valgono sempre 11.
        val points = List(TressetteConfig.TEAMS) { thirds[it] / TressetteValues.THIRDS_PER_POINT + declared[it] }
        val result = HandResult(thirds.toList(), declared.toList(), points, lastTeam)
        val totals = state.totals.mapIndexed { team, total -> total + points[team] }
        events.add(TressetteEvent.HandScored(result, totals))

        // Vince chi raggiunge l'obiettivo con il totale più alto; a parità si prosegue.
        val best = totals.max()
        val winner = totals.indices.singleOrNull { totals[it] == best && best >= config.targetScore }
        val next = state.copy(totals = totals, lastHand = result, handIndex = state.handIndex + 1)
        return if (winner != null) {
            events.add(TressetteEvent.MatchEnded(winner, totals))
            next.copy(phase = TressettePhase.MATCH_OVER, winner = winner)
        } else {
            next.copy(phase = TressettePhase.AWAITING_DEAL, dealer = config.nextSeat(state.dealer))
        }
    }
}
