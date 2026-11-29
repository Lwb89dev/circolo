package io.github.lwb89dev.circolo.ai

import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/** Il gioco visto dalla ricerca: stati *ipotetici* generati a partire da un'osservazione. */
interface SearchModel<S : Any, A : Any> {
    /** Posto che deve muovere, oppure `-1` se la simulazione è terminata. */
    fun player(state: S): Int

    fun actions(state: S): List<A>

    fun next(state: S, action: A): S

    /** Valore in `[0, 1]` di uno stato terminale dal punto di vista di [seat]. */
    fun reward(state: S, seat: Int): Double

    /** Politica delle simulazioni: veloce e non del tutto casuale. */
    fun rollout(state: S, actions: List<A>, random: Random): A
}

/**
 * Single-Observer Information Set Monte Carlo Tree Search
 * (Cowling, Powley, Whitehouse, 2012). Un solo albero per insieme informativo:
 * a ogni iterazione si estrae un mondo compatibile con l'osservazione e si
 * scende considerando solo le mosse legali in quel mondo.
 */
class InformationSetMcts<S : Any, A : Any>(
    private val model: SearchModel<S, A>,
    private val exploration: Double = 0.7,
) {
    private class Node<A>(val mover: Int) {
        val children = LinkedHashMap<A, Node<A>>()
        var visits = 0
        var available = 0
        var total = 0.0
    }

    data class Choice<A>(val action: A, val visits: Int, val meanReward: Double)

    /** @return le mosse della radice, ordinate dalla più visitata. */
    fun search(
        rootActions: List<A>,
        iterations: Int,
        clock: BudgetClock,
        random: Random,
        determinize: (Random) -> S,
    ): List<Choice<A>> {
        require(rootActions.isNotEmpty())
        val root = Node<A>(mover = -1)
        var done = 0
        while (done < iterations && !(done > 0 && done % 32 == 0 && clock.expired())) {
            iterate(root, determinize(random), random)
            done++
        }
        return rootActions
            .map { action ->
                val child = root.children[action]
                Choice(action, child?.visits ?: 0, child?.let { it.total / it.visits } ?: 0.0)
            }
            .sortedWith(compareByDescending<Choice<A>> { it.visits }.thenByDescending { it.meanReward })
    }

    private fun iterate(root: Node<A>, world: S, random: Random) {
        var state = world
        var node = root
        val path = ArrayList<Node<A>>()

        // Selezione ed espansione.
        while (model.player(state) >= 0) {
            val mover = model.player(state)
            val actions = model.actions(state)
            val untried = actions.filter { it !in node.children }
            actions.forEach { node.children[it]?.let { child -> child.available++ } }
            val action: A
            val expanded = untried.isNotEmpty()
            if (expanded) {
                action = untried[random.nextInt(untried.size)]
                node.children[action] = Node<A>(mover).also { it.available = 1 }
            } else {
                action = actions.maxBy { ucb(node.children.getValue(it)) }
            }
            node = node.children.getValue(action)
            path.add(node)
            state = model.next(state, action)
            if (expanded) break
        }

        // Simulazione.
        while (model.player(state) >= 0) {
            val actions = model.actions(state)
            state = model.next(state, if (actions.size == 1) actions[0] else model.rollout(state, actions, random))
        }

        // Retropropagazione.
        val rewards = HashMap<Int, Double>()
        path.forEach { visited ->
            visited.visits++
            visited.total += rewards.getOrPut(visited.mover) { model.reward(state, visited.mover) }
        }
    }

    private fun ucb(node: Node<A>): Double =
        node.total / node.visits + exploration * sqrt(ln(node.available.toDouble()) / node.visits)
}
