package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation

/**
 * Scopa classica, versione 1. Regolamento in `docs/rules/scopa.md`.
 * Cambiare il comportamento richiede una nuova versione in [rulesId].
 */
object ScopaRules : GameRules<ScopaState, ScopaAction, ScopaEvent, ScopaObservation> {

    override val rulesId: String = "scopa-classica/1"

    fun newGame(config: ScopaConfig): ScopaState = ScopaState(config)

    override fun actor(state: ScopaState): Actor = when (state.phase) {
        ScopaPhase.AWAITING_DEAL -> Actor.Dealer
        ScopaPhase.PLAYING -> Actor.Player(state.turn)
        ScopaPhase.MATCH_OVER -> Actor.Nobody
    }

    override fun deck(state: ScopaState): List<Card> = deck(state.config)

    fun deck(config: ScopaConfig): List<Card> = DeckCompositions.byId(config.compositionId).instantiate()

    override fun shuffleCount(state: ScopaState): Int = state.shuffleCount

    override fun dealAction(order: List<CardId>): ScopaAction = ScopaAction.Deal(order)

    override fun legalActions(state: ScopaState): List<ScopaAction> =
        if (state.phase != ScopaPhase.PLAYING) {
            emptyList()
        } else {
            legalPlays(state.turn, state.hands[state.turn], state.table)
        }

    /** Tutte le giocate legali con [hand] davanti a [table]. */
    fun legalPlays(seat: Int, hand: List<Card>, table: List<Card>): List<ScopaAction.Play> = hand.flatMap { card ->
        val options = Captures.options(table, ScopaValues.capture(card))
        if (options.isEmpty()) {
            listOf(ScopaAction.Play.of(seat, card))
        } else {
            options.map { ScopaAction.Play.of(seat, card, it) }
        }
    }

    override fun apply(state: ScopaState, action: ScopaAction): Outcome<ScopaState, ScopaEvent> = when (action) {
        is ScopaAction.Deal -> deal(state, action)
        is ScopaAction.Play -> play(state, action)
    }

    override fun observe(state: ScopaState, seat: Int): ScopaObservation = ScopaObservation.of(state, seat)

    override fun zones(state: ScopaState): Map<String, List<Card>> = buildMap {
        put("stock", state.stock)
        put("table", state.table)
        state.hands.forEachIndexed { seat, hand -> put("hand$seat", hand) }
        state.captured.forEachIndexed { team, pile -> put("captured$team", pile) }
        // Prima della prima smazzata il mazzo è ancora intero nelle mani del mazziere.
        if (values.all { it.isEmpty() }) put("deck", deck(state))
    }

    private fun reject(code: String) = Outcome.Rejected(RuleViolation(code))

    private fun deal(state: ScopaState, action: ScopaAction.Deal): Outcome<ScopaState, ScopaEvent> {
        if (state.phase != ScopaPhase.AWAITING_DEAL) return reject(ScopaViolations.WRONG_PHASE)
        val byId = deck(state).associateBy { it.id }
        if (action.order.size != byId.size || action.order.toSet() != byId.keys) {
            return reject(ScopaViolations.INVALID_DECK)
        }
        val cards = action.order.map { byId.getValue(it) }
        val config = state.config
        val (hands, afterHands) = dealHands(cards, config, state.dealer)
        val table = afterHands.take(ScopaConfig.TABLE_SIZE)

        // Con tre o quattro re in tavola non si potrebbe fare scopa: si rifà.
        if (table.count { it.rank == Rank.KING } >= 3) {
            return Outcome.Accepted(
                state.copy(shuffleCount = state.shuffleCount + 1),
                listOf(ScopaEvent.Misdeal(table)),
            )
        }

        val next = state.copy(
            phase = ScopaPhase.PLAYING,
            shuffleCount = state.shuffleCount + 1,
            turn = config.nextSeat(state.dealer),
            deal = 0,
            stock = afterHands.drop(ScopaConfig.TABLE_SIZE),
            hands = hands,
            table = table,
            captured = List(ScopaConfig.TEAMS) { emptyList() },
            sweeps = List(ScopaConfig.TEAMS) { 0 },
            lastCapturingTeam = null,
            moves = emptyList(),
            openingTable = table,
        )
        return Outcome.Accepted(next, listOf(ScopaEvent.Dealt(state.dealer, table)))
    }

    /** Una carta alla volta, tre giri, cominciando da chi segue il mazziere. */
    private fun dealHands(cards: List<Card>, config: ScopaConfig, dealer: Int): Pair<List<List<Card>>, List<Card>> {
        val hands = List(config.players) { ArrayList<Card>(ScopaConfig.HAND_SIZE) }
        var index = 0
        repeat(ScopaConfig.HAND_SIZE) {
            var seat = config.nextSeat(dealer)
            repeat(config.players) {
                hands[seat].add(cards[index++])
                seat = config.nextSeat(seat)
            }
        }
        return hands to cards.subList(index, cards.size)
    }

    private fun play(state: ScopaState, action: ScopaAction.Play): Outcome<ScopaState, ScopaEvent> {
        if (state.phase != ScopaPhase.PLAYING) return reject(ScopaViolations.WRONG_PHASE)
        if (action.seat != state.turn) return reject(ScopaViolations.NOT_YOUR_TURN)
        val hand = state.hands[action.seat]
        val card = hand.firstOrNull { it.id == action.card } ?: return reject(ScopaViolations.CARD_NOT_IN_HAND)
        val take = action.take.map { id ->
            state.table.firstOrNull { it.id == id } ?: return reject(ScopaViolations.CARD_NOT_ON_TABLE)
        }
        if (take.toSet().size != take.size) return reject(ScopaViolations.CARD_NOT_ON_TABLE)
        Captures.violation(state.table, card, take)?.let { return reject(it) }

        val config = state.config
        val team = config.teamOf(action.seat)
        val hands = state.hands.replaced(action.seat, hand - card)
        val capturing = take.isNotEmpty()
        val table = if (capturing) state.table.filterNot { it in take } else state.table + card
        val captured = if (capturing) {
            state.captured.replaced(team, state.captured[team] + take + card)
        } else {
            state.captured
        }
        val handsEmpty = hands.all { it.isEmpty() }
        val lastPlayOfRound = handsEmpty && state.stock.isEmpty()
        // Svuotare il tavolo con l'ultimissima giocata della smazzata non è scopa.
        val sweep = capturing && table.isEmpty() && !lastPlayOfRound
        val move = PlayedMove(action.seat, card, take, sweep, state.deal)

        var next = state.copy(
            turn = config.nextSeat(action.seat),
            hands = hands,
            table = table,
            captured = captured,
            sweeps = if (sweep) state.sweeps.replaced(team, state.sweeps[team] + 1) else state.sweeps,
            lastCapturingTeam = if (capturing) team else state.lastCapturingTeam,
            moves = state.moves + move,
        )
        val events = mutableListOf<ScopaEvent>(ScopaEvent.Played(move))
        if (lastPlayOfRound) {
            next = finishRound(next, events)
        } else if (handsEmpty) {
            val (refilled, rest) = dealHands(next.stock, config, next.dealer)
            next = next.copy(hands = refilled, stock = rest, deal = next.deal + 1)
            events.add(ScopaEvent.HandsRefilled(next.deal))
        }
        return Outcome.Accepted(next, events)
    }

    private fun finishRound(state: ScopaState, events: MutableList<ScopaEvent>): ScopaState {
        val heir = state.lastCapturingTeam
        var next = state
        if (heir != null && state.table.isNotEmpty()) {
            next = next.copy(
                table = emptyList(),
                captured = next.captured.replaced(heir, next.captured[heir] + state.table),
            )
            events.add(ScopaEvent.TableAwarded(heir, state.table))
        }
        val score = ScopaScoring.score(next.captured, next.sweeps)
        val totals = next.totals.mapIndexed { team, total -> total + score.teams[team].points }
        events.add(ScopaEvent.RoundScored(score, totals))

        // Si vince raggiungendo l'obiettivo con il punteggio più alto; a parità si prosegue.
        val best = totals.max()
        val winner = totals.indices.singleOrNull { totals[it] == best && best >= next.config.targetScore }
        next = next.copy(totals = totals, lastRound = score, roundIndex = next.roundIndex + 1)
        return if (winner != null) {
            events.add(ScopaEvent.MatchEnded(winner, totals))
            next.copy(phase = ScopaPhase.MATCH_OVER, winner = winner)
        } else {
            next.copy(phase = ScopaPhase.AWAITING_DEAL, dealer = next.config.nextSeat(next.dealer))
        }
    }

    private fun <T> List<T>.replaced(index: Int, value: T): List<T> =
        mapIndexed { i, current -> if (i == index) value else current }
}
