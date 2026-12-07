package io.github.lwb89dev.circolo.feature.online

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.multiplayer.OnlineGame
import kotlinx.serialization.json.JsonElement

/** How one of the app's games is played with other people. */
class OnlineSpec<S : Any, A : Any, E : Any, O : Any>(
    val gameId: String,
    val game: OnlineGame<S, A, E, O>,
    /** Completes the configuration of a new game, for instance drawing who deals. */
    val prepare: (config: JsonElement, random: Long) -> JsonElement,
    val initialState: (config: JsonElement) -> S,
    /** The computer of a level, for the seats nobody takes. */
    val computer: (level: Int) -> Agent<O, A>,
    /** If the observation has no config field, builds the public setup from what the guest sees. */
    val publicConfig: ((O) -> JsonElement)? = null,
    val nearbyOnly: Boolean = false,
) {
    /** What the invite names. */
    val rulesId: String get() = game.rules.rulesId
}
