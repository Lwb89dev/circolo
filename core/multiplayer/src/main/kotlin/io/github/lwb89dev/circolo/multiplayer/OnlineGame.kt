package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.DeckAuthority
import io.github.lwb89dev.circolo.engine.GameRules
import java.security.SecureRandom
import java.util.Collections
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** A game as a table needs it: its rules, and how its actions and observations travel. */
class OnlineGame<S : Any, A : Any, E : Any, O : Any>(
    val rules: GameRules<S, A, E, O>,
    val actionSerializer: KSerializer<A>,
    val observationSerializer: KSerializer<O>,
)

/** Shuffles with a cryptographically secure generator: a seed that could be guessed would give away every hand. */
class SecureDeckAuthority(private val random: SecureRandom = SecureRandom()) : DeckAuthority {
    override fun order(shuffleIndex: Int, deck: List<Card>): List<CardId> =
        deck.map(Card::id).toMutableList().also { Collections.shuffle(it, random) }
}

/** Every action of a player names its seat; the deal does not, so it can never pass for a player's. */
internal fun seatOf(action: JsonElement): Int? = ((action as? JsonObject)?.get("seat") as? JsonPrimitive)?.intOrNull
