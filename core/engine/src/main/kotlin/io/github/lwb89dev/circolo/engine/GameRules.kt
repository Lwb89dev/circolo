package io.github.lwb89dev.circolo.engine

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId

/** Chi deve agire adesso. */
sealed interface Actor {
    data class Player(val seat: Int) : Actor

    /** Il caso: serve un mazzo mescolato, fornito da una [DeckAuthority]. */
    data object Dealer : Actor

    /** Partita terminata. */
    data object Nobody : Actor
}

/**
 * Motivo del rifiuto di un'azione. Il motore espone solo un codice stabile:
 * il testo mostrato all'utente è compito della UI.
 */
data class RuleViolation(val code: String)

sealed interface Outcome<out S, out E> {
    data class Accepted<S, E>(val state: S, val events: List<E>) : Outcome<S, E>
    data class Rejected(val violation: RuleViolation) : Outcome<Nothing, Nothing>
}

/**
 * Regole di un gioco come macchina a stati deterministica.
 *
 * [apply] è l'unico modo di far avanzare una partita, sia per le azioni locali
 * sia (in futuro) per quelle ricevute dalla rete. È una funzione pura: stesso
 * stato e stessa azione danno sempre lo stesso risultato. La casualità entra
 * solo come azione di distribuzione ([dealAction]).
 *
 * @param S stato completo (contiene informazioni segrete)
 * @param A azione
 * @param E evento prodotto da un'azione, utile per animazioni e statistiche
 * @param O ciò che un singolo posto può sapere: è tutto quello che riceve l'IA
 */
interface GameRules<S : Any, A : Any, E : Any, O : Any> {
    /** Identifica regolamento e versione, per esempio `scopa-classica/1`. */
    val rulesId: String

    fun actor(state: S): Actor

    fun apply(state: S, action: A): Outcome<S, E>

    /** Azioni legali del giocatore di turno; vuota se tocca al mazziere o a nessuno. */
    fun legalActions(state: S): List<A>

    /** Le carte fisiche della partita, in ordine di fabbrica. */
    fun deck(state: S): List<Card>

    /** Quante distribuzioni sono già avvenute (misdeal compresi). */
    fun shuffleCount(state: S): Int

    fun dealAction(order: List<CardId>): A

    fun observe(state: S, seat: Int): O

    /** Dove si trova ogni carta: serve a verificare che nessuna si duplichi o sparisca. */
    fun zones(state: S): Map<String, List<Card>>
}
