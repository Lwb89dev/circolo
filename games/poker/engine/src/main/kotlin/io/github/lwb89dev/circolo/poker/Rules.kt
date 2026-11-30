package io.github.lwb89dev.circolo.poker

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckComposition
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation

object TexasRules : PokerRules(PokerVariant.TEXAS) {
    override val rulesId: String = "texas-nolimit/1"
}

object ItalianPokerRules : PokerRules(PokerVariant.ITALIAN) {
    override val rulesId: String = "poker-italiano/1"
}

/** Il necessario comune ai due giochi: puntate, piatti, fiches. Vedi `docs/rules/`. */
sealed class PokerRules(val variant: PokerVariant) :
    GameRules<PokerState, PokerAction, PokerEvent, PokerObservation> {

    fun newGame(config: PokerConfig): PokerState {
        require(config.variant == variant)
        return PokerState(config)
    }

    override fun actor(state: PokerState): Actor = when (state.phase) {
        PokerPhase.AWAITING_DEAL, PokerPhase.AWAITING_RESHUFFLE -> Actor.Dealer
        PokerPhase.BETTING, PokerPhase.DRAWING -> Actor.Player(state.turn)
        PokerPhase.MATCH_OVER -> Actor.Nobody
    }

    override fun deck(state: PokerState): List<Card> = deck(state.config)

    fun deck(config: PokerConfig): List<Card> {
        if (config.variant == PokerVariant.TEXAS) return DeckCompositions.FRENCH_52.instantiate()
        val faces = DeckCompositions.FRENCH_52.faces.filter { face ->
            pokerValue((face as CardFace.Suited).rank) >= config.lowestValue
        }
        return DeckComposition("french-poker-${config.lowestValue}", faces).instantiate()
    }

    override fun shuffleCount(state: PokerState): Int = state.shuffleCount

    override fun dealAction(order: List<CardId>): PokerAction = PokerAction.Deal(order)

    override fun observe(state: PokerState, seat: Int): PokerObservation = PokerObservation.of(state, seat)

    override fun zones(state: PokerState): Map<String, List<Card>> = buildMap {
        put("stock", state.stock)
        put("board", state.board)
        put("muck", state.muck)
        state.hands.forEachIndexed { seat, hand -> put("hand$seat", hand) }
        if (values.all { it.isEmpty() }) put("deck", deck(state))
    }

    // ------------------------------------------------------------- domande

    fun pot(state: PokerState): Int = state.committed.sum() + state.carried

    /** Il minimo per aprire: fanti, poi donne, poi re, secondo quante volte si è passato. */
    fun openingRequirement(passedOut: Int): Int = 11 + passedOut % 3

    /**
     * Si può aprire con queste carte (solo poker all'italiana)? Serve la coppia
     * richiesta o qualunque punto superiore a una coppia, oppure il progetto di
     * scala reale aperto.
     */
    fun canOpen(hand: List<Card>, passedOut: Int, lowest: Int): Boolean {
        val byValue = hand.groupingBy { pokerValue(it.rank!!) }.eachCount()
        val requirement = openingRequirement(passedOut)
        if (byValue.any { (value, count) -> count >= 2 && value >= requirement }) return true
        // «O meglio»: doppia coppia e tutto ciò che vale di più.
        val category = ItalianEvaluator(lowest).evaluate(hand.map(::encode).toIntArray()).category
        if (category >= HandCategory.TWO_PAIR) return true
        // Oppure quattro carte di fila dello stesso seme, senza asso, aperte alle due estremità.
        return hand.groupBy { it.suit }.values.any { suited ->
            val values = suited.map { pokerValue(it.rank!!) }.filter { it != 14 }.sorted()
            values.windowed(4).any { it.last() - it.first() == 3 }
        }
    }

    private fun bettingSeats(state: PokerState): List<Int> =
        state.hands.indices.filter { !state.folded[it] && !state.out[it] && state.stacks[it] > 0 }

    private fun alive(state: PokerState): List<Int> = state.hands.indices.filter { !state.folded[it] && !state.out[it] }

    private fun isOpening(state: PokerState): Boolean =
        variant == PokerVariant.ITALIAN && state.street == Street.FIRST && state.currentBet == 0

    /** I totali raggiungibili con una puntata o un rilancio, o `null`. */
    fun raiseRange(state: PokerState): IntRange? {
        if (state.phase != PokerPhase.BETTING) return null
        val seat = state.turn
        val stack = state.stacks[seat]
        if (stack <= 0) return null
        // Chi ha già parlato può rilanciare solo davanti a un rilancio pieno.
        if (state.acted[seat] && state.currentBet - state.bets[seat] < state.minRaise) return null
        // Rilanciare senza nessuno che possa rispondere non ha senso.
        if (bettingSeats(state).none { it != seat }) return null
        if (isOpening(state) && !canOpen(state.hands[seat], state.passedOut, state.config.lowestValue)) return null
        var most = state.bets[seat] + stack
        if (variant == PokerVariant.ITALIAN) {
            // Il piatto: quanto c'è dopo aver visto.
            val toCall = state.currentBet - state.bets[seat]
            most = minOf(most, state.currentBet + pot(state) + toCall)
        }
        if (most <= state.currentBet) return null
        val least = if (state.currentBet == 0) state.minRaise else state.currentBet + state.minRaise
        return minOf(least, most)..most
    }

    fun toCall(state: PokerState, seat: Int = state.turn): Int =
        minOf(state.stacks[seat], state.currentBet - state.bets[seat])

    /** Le mosse legali; per le puntate un piccolo campione di importi. */
    override fun legalActions(state: PokerState): List<PokerAction> {
        val seat = state.turn
        return when (state.phase) {
            PokerPhase.BETTING -> buildList {
                if (state.bets[seat] >= state.currentBet) {
                    add(PokerAction.Check(seat))
                } else {
                    add(PokerAction.Fold(seat))
                    add(PokerAction.Call(seat))
                }
                raiseRange(state)?.let { range ->
                    val toCall = state.currentBet - state.bets[seat]
                    val full = pot(state) + toCall
                    listOf(range.first, state.currentBet + full / 2, state.currentBet + full, range.last)
                        .map { it.coerceIn(range.first, range.last) }
                        .distinct()
                        .forEach { add(PokerAction.Raise(seat, it)) }
                }
            }
            PokerPhase.DRAWING -> {
                val ids = state.hands[seat].map { it.id }
                (0 until (1 shl ids.size)).filter { Integer.bitCount(it) <= MAX_DRAW }.map { mask ->
                    PokerAction.Draw(seat, ids.filterIndexed { index, _ -> mask and (1 shl index) != 0 })
                }
            }
            else -> emptyList()
        }
    }

    // ------------------------------------------------------------- mosse

    override fun apply(state: PokerState, action: PokerAction): Outcome<PokerState, PokerEvent> = when (action) {
        is PokerAction.Deal -> deal(state, action)
        is PokerAction.Fold -> betting(state, action.seat) { fold(state, action.seat) }
        is PokerAction.Check -> betting(state, action.seat) { check(state, action.seat) }
        is PokerAction.Call -> betting(state, action.seat) { call(state, action.seat) }
        is PokerAction.Raise -> betting(state, action.seat) { raise(state, action.seat, action.to) }
        is PokerAction.Draw -> draw(state, action)
    }

    private fun reject(code: String) = Outcome.Rejected(RuleViolation(code))

    private inline fun betting(
        state: PokerState,
        seat: Int,
        block: () -> Outcome<PokerState, PokerEvent>,
    ): Outcome<PokerState, PokerEvent> = when {
        state.phase != PokerPhase.BETTING -> reject(PokerViolations.WRONG_PHASE)
        seat != state.turn -> reject(PokerViolations.NOT_YOUR_TURN)
        else -> block()
    }

    private fun nextSeat(state: PokerState, seat: Int, accept: (Int) -> Boolean): Int? {
        val players = state.config.players
        return (1..players).map { (seat + it) % players }.firstOrNull(accept)
    }

    private fun inGame(state: PokerState, seat: Int) = !state.out[seat]

    private fun deal(state: PokerState, action: PokerAction.Deal): Outcome<PokerState, PokerEvent> {
        if (state.phase != PokerPhase.AWAITING_DEAL && state.phase != PokerPhase.AWAITING_RESHUFFLE) {
            return reject(PokerViolations.WRONG_PHASE)
        }
        val byId = deck(state).associateBy { it.id }
        if (action.order.size != byId.size || action.order.toSet() != byId.keys) return reject(PokerViolations.INVALID_DECK)
        if (state.phase == PokerPhase.AWAITING_RESHUFFLE) return reshuffle(state, action.order)
        return dealHand(state, action.order.map { byId.getValue(it) })
    }

    private fun dealHand(state: PokerState, cards: List<Card>): Outcome<PokerState, PokerEvent> {
        val config = state.config
        val players = config.players
        val seats = (1..players).map { (state.button + it) % players }.filter { inGame(state, it) }
        val hands = List(players) { ArrayList<Card>() }
        var index = 0
        repeat(config.cardsEach) { seats.forEach { hands[it].add(cards[index++]) } }
        val stake = config.stakeAt(state.handIndex)
        var next = state.copy(
            phase = PokerPhase.BETTING,
            shuffleCount = state.shuffleCount + 1,
            street = Street.FIRST,
            hands = hands,
            board = emptyList(),
            stock = cards.subList(index, cards.size),
            muck = emptyList(),
            bets = List(players) { 0 },
            committed = List(players) { 0 },
            folded = state.out,
            acted = List(players) { false },
            currentBet = 0,
            minRaise = stake,
            lastAggressor = null,
            stake = stake,
            opener = null,
            drawn = List(players) { null },
            pendingDraw = emptyList(),
            discards = List(players) { emptyList() },
            history = emptyList(),
            lastHand = null,
            stats = state.stats.mapIndexed { seat, stats ->
                if (inGame(state, seat)) stats.copy(hands = stats.hands + 1) else stats
            },
        )
        val events = mutableListOf<PokerEvent>(PokerEvent.Dealt(state.button, stake))
        val first: Int
        if (variant == PokerVariant.TEXAS) {
            // In due il mazziere mette il piccolo buio.
            val small = if (seats.size == 2) state.button else seats[0]
            val big = nextSeat(state, small) { inGame(state, it) }!!
            next = post(next, small, stake / 2, big = false, events)
            next = post(next, big, stake, big = true, events)
            next = next.copy(currentBet = stake)
            first = big
        } else {
            for (seat in seats) next = ante(next, seat, stake, events)
            first = state.button
        }
        return Outcome.Accepted(advance(next.copy(turn = first), events), events)
    }

    private fun post(
        state: PokerState,
        seat: Int,
        amount: Int,
        big: Boolean,
        events: MutableList<PokerEvent>,
    ): PokerState {
        val paid = minOf(amount, state.stacks[seat])
        events.add(PokerEvent.Posted(seat, paid, big))
        return state.copy(
            stacks = state.stacks.replaced(seat, state.stacks[seat] - paid),
            bets = state.bets.replaced(seat, paid),
            committed = state.committed.replaced(seat, state.committed[seat] + paid),
            history = state.history + PokerMove(seat, Street.FIRST, MoveKind.BLIND, paid, pot(state)),
        )
    }

    private fun ante(state: PokerState, seat: Int, amount: Int, events: MutableList<PokerEvent>): PokerState {
        val paid = minOf(amount, state.stacks[seat])
        events.add(PokerEvent.Posted(seat, paid, big = null))
        return state.copy(
            stacks = state.stacks.replaced(seat, state.stacks[seat] - paid),
            committed = state.committed.replaced(seat, state.committed[seat] + paid),
        )
    }

    /** Aggiorna le abitudini del posto con la mossa che sta per fare. */
    private fun observed(state: PokerState, seat: Int, kind: MoveKind): List<SeatStats> {
        val stats = state.stats[seat]
        val facing = state.currentBet > state.bets[seat]
        val first = state.street == Street.FIRST
        val before = state.history.filter { it.seat == seat && it.street == Street.FIRST }
        val voluntary = first && (kind == MoveKind.CALL || kind == MoveKind.RAISE || kind == MoveKind.BET) &&
            before.none { it.kind == MoveKind.CALL || it.kind == MoveKind.RAISE || it.kind == MoveKind.BET }
        val raised = first && (kind == MoveKind.RAISE || kind == MoveKind.BET) &&
            before.none { it.kind == MoveKind.RAISE || it.kind == MoveKind.BET }
        val later = !first && facing
        return state.stats.replaced(
            seat,
            stats.copy(
                voluntary = stats.voluntary + if (voluntary) 1 else 0,
                raisedFirst = stats.raisedFirst + if (raised) 1 else 0,
                aggressive = stats.aggressive + if (kind == MoveKind.RAISE || kind == MoveKind.BET) 1 else 0,
                calls = stats.calls + if (kind == MoveKind.CALL) 1 else 0,
                facedLater = stats.facedLater + if (later) 1 else 0,
                foldsLater = stats.foldsLater + if (later && kind == MoveKind.FOLD) 1 else 0,
            ),
        )
    }

    private fun record(state: PokerState, seat: Int, kind: MoveKind, to: Int): PokerState = state.copy(
        stats = observed(state, seat, kind),
        history = state.history + PokerMove(seat, state.street, kind, to, pot(state)),
        acted = state.acted.replaced(seat, true),
    )

    private fun fold(state: PokerState, seat: Int): Outcome<PokerState, PokerEvent> {
        if (state.bets[seat] >= state.currentBet) return reject(PokerViolations.NOTHING_TO_CALL)
        val next = record(state, seat, MoveKind.FOLD, state.bets[seat]).copy(
            folded = state.folded.replaced(seat, true),
            muck = state.muck + state.hands[seat],
            hands = state.hands.replaced(seat, emptyList()),
        )
        val events = mutableListOf<PokerEvent>(PokerEvent.Folded(seat))
        return Outcome.Accepted(advance(next, events), events)
    }

    private fun check(state: PokerState, seat: Int): Outcome<PokerState, PokerEvent> {
        if (state.bets[seat] < state.currentBet) return reject(PokerViolations.CANNOT_CHECK)
        val events = mutableListOf<PokerEvent>(PokerEvent.Checked(seat))
        return Outcome.Accepted(advance(record(state, seat, MoveKind.CHECK, state.bets[seat]), events), events)
    }

    private fun call(state: PokerState, seat: Int): Outcome<PokerState, PokerEvent> {
        if (state.bets[seat] >= state.currentBet) return reject(PokerViolations.NOTHING_TO_CALL)
        val amount = toCall(state, seat)
        val to = state.bets[seat] + amount
        val next = record(state, seat, MoveKind.CALL, to).copy(
            stacks = state.stacks.replaced(seat, state.stacks[seat] - amount),
            bets = state.bets.replaced(seat, to),
            committed = state.committed.replaced(seat, state.committed[seat] + amount),
        )
        val events = mutableListOf<PokerEvent>(PokerEvent.Called(seat, amount, next.stacks[seat] == 0))
        return Outcome.Accepted(advance(next, events), events)
    }

    private fun raise(state: PokerState, seat: Int, to: Int): Outcome<PokerState, PokerEvent> {
        if (isOpening(state) && !canOpen(state.hands[seat], state.passedOut, state.config.lowestValue)) {
            return reject(PokerViolations.CANNOT_OPEN)
        }
        val range = raiseRange(state) ?: return reject(PokerViolations.CANNOT_RAISE)
        if (to < range.first) return reject(PokerViolations.BET_TOO_SMALL)
        if (to > range.last) return reject(PokerViolations.BET_TOO_BIG)
        val amount = to - state.bets[seat]
        val bet = state.currentBet == 0
        // Un all-in sotto il minimo non è un rilancio pieno e non riapre il giro.
        val full = to - state.currentBet >= state.minRaise
        val recorded = record(state, seat, if (bet) MoveKind.BET else MoveKind.RAISE, to)
        val next = recorded.copy(
            stacks = state.stacks.replaced(seat, state.stacks[seat] - amount),
            bets = state.bets.replaced(seat, to),
            committed = state.committed.replaced(seat, state.committed[seat] + amount),
            currentBet = to,
            minRaise = if (full) to - state.currentBet else state.minRaise,
            acted = if (full) List(state.config.players) { it == seat } else recorded.acted,
            lastAggressor = seat,
            opener = state.opener ?: seat.takeIf { variant == PokerVariant.ITALIAN && state.street == Street.FIRST },
        )
        val events = mutableListOf<PokerEvent>(PokerEvent.Raised(seat, to, bet, next.stacks[seat] == 0))
        return Outcome.Accepted(advance(next, events), events)
    }

    /** Passa la parola, o chiude il giro e va avanti con la mano. */
    private fun advance(state: PokerState, events: MutableList<PokerEvent>): PokerState {
        val alive = alive(state)
        if (alive.size == 1) return finishUncontested(state, alive.single(), events)
        val betting = bettingSeats(state)
        val next = nextSeat(state, state.turn) { seat ->
            seat in betting && (!state.acted[seat] || state.bets[seat] < state.currentBet) &&
                // L'unico con fiches, già in pari, non ha niente da decidere.
                (betting.size > 1 || state.bets[seat] < state.currentBet)
        }
        if (next != null) return state.copy(turn = next)
        return closeRound(state, events)
    }

    private fun closeRound(state: PokerState, events: MutableList<PokerEvent>): PokerState {
        if (variant == PokerVariant.ITALIAN) {
            if (state.street == Street.FIRST) {
                // Nessuno ha aperto: carte via, piatto che resta, requisito che sale.
                if (state.currentBet == 0 && alive(state).all { state.stacks[it] > 0 }) return passOut(state, events)
                val first = nextSeat(state, state.button) { it in alive(state) }!!
                return state.copy(
                    phase = PokerPhase.DRAWING,
                    street = Street.DRAW,
                    turn = first,
                    bets = List(state.config.players) { 0 },
                    currentBet = 0,
                )
            }
            return showdown(state, events)
        }
        val street = when (state.street) {
            Street.FIRST -> Street.FLOP
            Street.FLOP -> Street.TURN
            Street.TURN -> Street.RIVER
            else -> return showdown(state, events)
        }
        val count = if (street == Street.FLOP) 3 else 1
        val cards = state.stock.take(count)
        events.add(PokerEvent.Board(street, cards))
        val next = state.copy(
            street = street,
            board = state.board + cards,
            stock = state.stock.drop(count),
            bets = List(state.config.players) { 0 },
            acted = List(state.config.players) { false },
            currentBet = 0,
            minRaise = state.stake,
            lastAggressor = null,
        )
        // Se resta al più uno con fiches, le carte si girano senza puntare.
        if (bettingSeats(next).size <= 1) return closeRound(next, events)
        return next.copy(turn = nextSeat(next, next.button) { it in bettingSeats(next) }!!)
    }

    private fun passOut(state: PokerState, events: MutableList<PokerEvent>): PokerState {
        val carried = pot(state)
        val passed = state.passedOut + 1
        events.add(PokerEvent.PassedOut(carried, openingRequirement(passed)))
        return state.copy(
            phase = PokerPhase.AWAITING_DEAL,
            carried = carried,
            passedOut = passed,
            committed = List(state.config.players) { 0 },
            button = nextSeat(state, state.button) { inGame(state, it) }!!,
        )
    }

    private fun draw(state: PokerState, action: PokerAction.Draw): Outcome<PokerState, PokerEvent> {
        if (state.phase != PokerPhase.DRAWING) return reject(PokerViolations.WRONG_PHASE)
        val seat = action.seat
        if (seat != state.turn) return reject(PokerViolations.NOT_YOUR_TURN)
        val hand = state.hands[seat]
        val ids = action.discards.toSet()
        if (ids.size != action.discards.size || ids.size > MAX_DRAW || ids.any { id -> hand.none { it.id == id } }) {
            return reject(PokerViolations.INVALID_DRAW)
        }
        val next = state.copy(
            hands = state.hands.replaced(seat, hand.filterNot { it.id in ids }),
            muck = state.muck + hand.filter { it.id in ids },
            discards = state.discards.replaced(seat, hand.filter { it.id in ids }),
            pendingDraw = action.discards,
            history = state.history + PokerMove(seat, Street.DRAW, MoveKind.DRAW, cards = ids.size, pot = pot(state)),
        )
        val events = mutableListOf<PokerEvent>(PokerEvent.Drew(seat, ids.size))
        if (next.stock.size < ids.size) return Outcome.Accepted(next.copy(phase = PokerPhase.AWAITING_RESHUFFLE), events)
        return Outcome.Accepted(replace(next, events), events)
    }

    private fun reshuffle(state: PokerState, order: List<CardId>): Outcome<PokerState, PokerEvent> {
        // Gli scarti di chi sta cambiando non tornano a lui.
        val pending = state.pendingDraw.toSet()
        val available = state.muck.filterNot { it.id in pending }.associateBy { it.id }
        val next = state.copy(
            phase = PokerPhase.DRAWING,
            shuffleCount = state.shuffleCount + 1,
            stock = state.stock + order.mapNotNull { available[it] },
            muck = state.muck.filter { it.id in pending },
        )
        val events = mutableListOf<PokerEvent>(PokerEvent.Reshuffled)
        return Outcome.Accepted(replace(next, events), events)
    }

    /** Dà le carte nuove a chi ha scartato e passa al prossimo, o al secondo giro. */
    private fun replace(state: PokerState, events: MutableList<PokerEvent>): PokerState {
        val seat = state.turn
        val count = state.pendingDraw.size
        val next = state.copy(
            hands = state.hands.replaced(seat, state.hands[seat] + state.stock.take(count)),
            stock = state.stock.drop(count),
            drawn = state.drawn.replaced(seat, count),
            pendingDraw = emptyList(),
        )
        val following = nextSeat(next, seat) { it in alive(next) && next.drawn[it] == null }
        if (following != null) return next.copy(turn = following)
        // Secondo giro: parte da chi ha rilanciato per ultimo, o da chi ha aperto.
        val second = next.copy(
            phase = PokerPhase.BETTING,
            street = Street.SECOND,
            acted = List(next.config.players) { false },
            minRaise = next.stake,
        )
        if (bettingSeats(second).size <= 1) return showdown(second, events)
        val lead = second.lastAggressor ?: second.opener ?: second.button
        val starter = if (lead in bettingSeats(second)) lead else nextSeat(second, lead) { it in bettingSeats(second) }!!
        return second.copy(turn = starter, lastAggressor = null)
    }

    // ------------------------------------------------------------- piatti

    private class Pot(var amount: Int, val eligible: List<Int>)

    /** I piatti: uno per ogni livello di all-in, con chi può vincerlo. */
    private fun pots(state: PokerState): List<Pot> {
        val contenders = alive(state)
        val committed = state.committed
        val result = ArrayList<Pot>()
        var previous = 0
        for (level in contenders.map { committed[it] }.filter { it > 0 }.distinct().sorted()) {
            val amount = committed.sumOf { minOf(it, level) - minOf(it, previous) }
            result.add(Pot(amount, contenders.filter { committed[it] >= level }))
            previous = level
        }
        val extra = committed.sumOf { maxOf(0, it - previous) }
        if (result.isEmpty()) result.add(Pot(0, contenders))
        result.last().amount += extra
        // Il piatto lasciato dalle mani non aperte è di tutti.
        result.first().amount += state.carried
        return result
    }

    private fun finishUncontested(state: PokerState, winner: Int, events: MutableList<PokerEvent>): PokerState {
        val total = pot(state)
        val pot = PotResult(total, listOf(winner), listOf(winner))
        val delta = state.committed.mapIndexed { seat, paid -> (if (seat == winner) total else 0) - paid }
        return finishHand(state, listOf(pot), emptyMap(), emptyMap(), delta, events)
    }

    private fun showdown(state: PokerState, events: MutableList<PokerEvent>): PokerState {
        val contenders = alive(state)
        val shown = contenders.associateWith { state.hands[it] }
        val categories = HashMap<Int, HandCategory>()
        val winnersOf: (List<Int>) -> List<Int>
        if (variant == PokerVariant.TEXAS) {
            val board = state.board
            val strength = contenders.associateWith { seat ->
                val codes = (state.hands[seat] + board).map(::encode).toIntArray()
                TexasEvaluator.evaluate(codes)
            }
            strength.forEach { (seat, value) -> categories[seat] = TexasEvaluator.category(value) }
            winnersOf = { eligible ->
                val best = eligible.maxOf { strength.getValue(it) }
                eligible.filter { strength.getValue(it) == best }
            }
        } else {
            val evaluator = ItalianEvaluator(state.config.lowestValue)
            val hands = contenders.associateWith { evaluator.evaluate(state.hands[it].map(::encode).toIntArray()) }
            hands.forEach { (seat, hand) -> categories[seat] = hand.category }
            winnersOf = { eligible -> evaluator.winners(eligible.associateWith { hands.getValue(it) }) }
        }
        val players = state.config.players
        val won = IntArray(players)
        val results = pots(state).map { pot ->
            val winners = winnersOf(pot.eligible)
                // Le fiches che avanzano vanno ai primi a sinistra del mazziere.
                .sortedBy { (it - state.button - 1 + players) % players }
            val share = pot.amount / winners.size
            winners.forEachIndexed { index, seat -> won[seat] += share + if (index < pot.amount % winners.size) 1 else 0 }
            PotResult(pot.amount, winners, pot.eligible)
        }
        val delta = state.committed.mapIndexed { seat, paid -> won[seat] - paid }
        val observed = state.copy(
            stats = state.stats.mapIndexed { seat, stats ->
                if (seat in contenders) stats.copy(showdowns = stats.showdowns + 1) else stats
            },
        )
        return finishHand(observed, results, shown, categories, delta, events)
    }

    private fun finishHand(
        state: PokerState,
        pots: List<PotResult>,
        shown: Map<Int, List<Card>>,
        categories: Map<Int, HandCategory>,
        delta: List<Int>,
        events: MutableList<PokerEvent>,
    ): PokerState {
        val config = state.config
        val settled = state.stacks.mapIndexed { seat, stack -> stack + state.committed[seat] + delta[seat] }
        val result = PokerHandResult(pots, shown, delta, categories, state.button)
        events.add(PokerEvent.HandEnded(result, settled))
        // Con la ricarica il risultato resta nella mano; le fiches ripartono.
        val stacks = if (config.refill) List(config.players) { config.startingStack } else settled
        val out = state.out.mapIndexed { seat, was -> was || stacks[seat] == 0 }
        out.indices.filter { out[it] && !state.out[it] }.forEach { events.add(PokerEvent.PlayerOut(it)) }
        val next = state.copy(
            stacks = stacks,
            out = out,
            carried = 0,
            passedOut = 0,
            committed = List(config.players) { 0 },
            bets = List(config.players) { 0 },
            currentBet = 0,
            lastHand = result,
            handIndex = state.handIndex + 1,
        )
        val remaining = out.indices.filter { !out[it] }
        val stop = config.stopWhenOut
        val over = remaining.size <= 1 || (stop != null && out[stop]) ||
            (config.handLimit > 0 && next.handIndex >= config.handLimit)
        if (over) {
            val best = stacks.max()
            val winner = stacks.indices.singleOrNull { stacks[it] == best }
            events.add(PokerEvent.MatchEnded(winner, stacks))
            return next.copy(phase = PokerPhase.MATCH_OVER, winner = winner)
        }
        return next.copy(
            phase = PokerPhase.AWAITING_DEAL,
            button = nextSeat(next, state.button) { !out[it] }!!,
        )
    }

    private fun <T> List<T>.replaced(index: Int, value: T): List<T> =
        mapIndexed { i, current -> if (i == index) value else current }

    companion object {
        const val MAX_DRAW = 4
    }
}
