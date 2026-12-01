package io.github.lwb89dev.circolo.engine

/** The saved log is not compatible with the current rules or is corrupted. */
class ReplayException(val index: Int, val violation: RuleViolation) :
    IllegalStateException("Action $index rejected during replay: ${violation.code}")

/**
 * A game as *event sourcing*: initial state plus action log. Saving a game means saving the log; restoring it means
 * applying it again, going through the same rules.
 *
 * Not thread safe: it must be used by one caller at a time.
 */
class Match<S : Any, A : Any, E : Any, O : Any>(
    val rules: GameRules<S, A, E, O>,
    private val initialState: S,
    actions: List<A> = emptyList(),
) {
    private val history = ArrayList<A>()

    var state: S = initialState
        private set

    val log: List<A> get() = history.toList()

    val actor: Actor get() = rules.actor(state)

    init {
        replay(actions)
    }

    fun submit(action: A): Outcome<S, E> {
        val outcome = rules.apply(state, action)
        if (outcome is Outcome.Accepted) {
            state = outcome.state
            history.add(action)
        }
        return outcome
    }

    /** If it is the dealer's turn, asks for the order of the deck and applies it. */
    fun dealWith(authority: DeckAuthority): Outcome<S, E>? {
        if (actor != Actor.Dealer) return null
        val order = authority.order(rules.shuffleCount(state), rules.deck(state))
        return submit(rules.dealAction(order))
    }

    /**
     * Takes the game back to [length] actions. Used by the tutorial ("go back"); in normal games the interface does
     * not offer it.
     */
    fun truncate(length: Int) {
        require(length in 0..history.size)
        val kept = history.take(length)
        history.clear()
        state = initialState
        replay(kept)
    }

    private fun replay(actions: List<A>) {
        actions.forEach { action ->
            val outcome = submit(action)
            if (outcome is Outcome.Rejected) throw ReplayException(history.size, outcome.violation)
        }
    }
}
