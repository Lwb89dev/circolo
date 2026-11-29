package io.github.lwb89dev.circolo.engine

/** Il registro salvato non è compatibile con le regole attuali o è corrotto. */
class ReplayException(val index: Int, val violation: RuleViolation) :
    IllegalStateException("Azione $index rifiutata durante il replay: ${violation.code}")

/**
 * Una partita come *event sourcing*: stato iniziale più registro delle azioni.
 * Salvare una partita significa salvare il registro; ripristinarla significa
 * riapplicarlo, passando di nuovo per le stesse regole.
 *
 * Non è thread-safe: va usata da un solo chiamante alla volta.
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

    /** Se tocca al mazziere, chiede l'ordine del mazzo e lo applica. */
    fun dealWith(authority: DeckAuthority): Outcome<S, E>? {
        if (actor != Actor.Dealer) return null
        val order = authority.order(rules.shuffleCount(state), rules.deck(state))
        return submit(rules.dealAction(order))
    }

    /**
     * Riporta la partita a [length] azioni. Serve al tutorial ("torna indietro");
     * nelle partite normali l'interfaccia non lo offre.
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
