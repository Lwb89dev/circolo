package io.github.lwb89dev.circolo.mahjong

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.Actor
import io.github.lwb89dev.circolo.engine.GameRules
import io.github.lwb89dev.circolo.engine.Outcome
import io.github.lwb89dev.circolo.engine.RuleViolation
import io.github.lwb89dev.circolo.engine.SplitMix64
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class MahjongVariant(val rotations: Int) {
    CHINESE(16),
    ROMAGNOLO(8),
}

@Serializable
data class MahjongConfig(val variant: MahjongVariant = MahjongVariant.CHINESE, val seed: Long = 0)

enum class MeldKind(val nativeType: Int) { CHOW(1), PUNG(2), KONG(3) }

data class Meld(val kind: MeldKind, val tile: Int, val offer: Int = 0) {
    // A chow is represented by its middle tile. Nonzero offer means that the set was called.
    val tiles: List<Int>
        get() = when (kind) {
            MeldKind.CHOW -> listOf(tile - 1, tile, tile + 1)
            MeldKind.PUNG -> List(3) { tile }
            MeldKind.KONG -> List(4) { tile }
        }
}

@Serializable
sealed interface MahjongAction {
    @Serializable data object Deal : MahjongAction
    @Serializable data class Discard(val tile: Int) : MahjongAction
    @Serializable data class Chow(val middle: Int) : MahjongAction
    @Serializable data object Pung : MahjongAction
    @Serializable data object ExposedKong : MahjongAction
    @Serializable data class ConcealedKong(val tile: Int) : MahjongAction
    @Serializable data class AddedKong(val tile: Int) : MahjongAction
    @Serializable data object Win : MahjongAction
    @Serializable data object Pass : MahjongAction
}

@Serializable
data class MahjongValue(val total: Int, val patterns: List<Pair<Int, Int>> = emptyList())
@Serializable
data class MahjongEnd(val winner: Int?, val value: MahjongValue?, val changes: List<Int>, val doubleWin: Boolean)
data class MahjongSeat(
    val hand: List<Int> = emptyList(),
    val melds: List<Meld> = emptyList(),
    val flowers: List<Int> = emptyList(),
    val discards: List<Int> = emptyList(),
)

data class ClaimWindow(
    val from: Int,
    val tile: Int,
    val robbing: Boolean,
    val offers: List<Pair<Int, List<MahjongAction>>>,
    val claims: List<Pair<Int, MahjongAction>> = emptyList(),
)

data class MahjongState(
    val config: MahjongConfig,
    val seats: List<MahjongSeat> = List(4) { MahjongSeat() },
    val scores: List<Int> = List(4) { if (config.variant == MahjongVariant.ROMAGNOLO) 2000 else 0 },
    val wall: List<Int> = emptyList(),
    val reserve: List<Int> = emptyList(),
    val handsDealt: Int = 0,
    val rotations: Int = 0,
    val dealer: Int = 0,
    val seatOrder: List<Int> = listOf(0, 1, 2, 3),
    val drawRepeated: Boolean = false,
    val turn: Int = 0,
    val drawn: Int? = null,
    val lastDiscard: Int? = null,
    val kongReplacement: Boolean = false,
    val window: ClaimWindow? = null,
    val end: MahjongEnd? = null,
) {
    fun windOf(seat: Int): Int = (seatOrder.indexOf(seat) - seatOrder.indexOf(dealer) + 4) % 4
    fun nextSeats(from: Int): List<Int> {
        val start = seatOrder.indexOf(from)
        return (1..3).map { seatOrder[(start + it) % 4] }
    }
}

@Serializable
data class MahjongSeatView(
    val tileCount: Int,
    val melds: List<List<Int?>>,
    val discards: List<Int>,
    val flowers: List<Int>,
    val hand: List<Int>? = null,
)

@Serializable
data class MahjongView(
    val variant: MahjongVariant,
    @SerialName("seat") val me: Int,
    val hand: List<Int>,
    val drawn: Int?,
    val seats: List<MahjongSeatView>,
    val scores: List<Int>,
    val wallLeft: Int,
    val handNumber: Int,
    val prevalentWind: Int,
    val winds: List<Int>,
    val turn: Int,
    val lastDiscard: Int?,
    val claim: Int?,
    val legal: List<MahjongAction>,
    val end: MahjongEnd?,
)

@Serializable
enum class MahjongEvent { DEALT, MOVE, CLAIM_REPLY, ENDED }

object MahjongRules : GameRules<MahjongState, MahjongAction, MahjongEvent, MahjongView> {
    override val rulesId = "mahjong/1"

    override fun actor(state: MahjongState): Actor = when {
        state.rotations >= state.config.variant.rotations -> Actor.Nobody
        state.end != null || state.handsDealt == 0 -> Actor.Dealer
        else -> Actor.Player(state.window?.offers?.first()?.first ?: state.turn)
    }

    // The two indexed tile walls are shuffled from the persisted configuration seed.
    override fun deck(state: MahjongState): List<Card> = emptyList()
    override fun zones(state: MahjongState): Map<String, List<Card>> = emptyMap()
    override fun shuffleCount(state: MahjongState): Int = state.handsDealt
    override fun dealAction(order: List<CardId>): MahjongAction = MahjongAction.Deal

    override fun legalActions(state: MahjongState): List<MahjongAction> {
        if (actor(state) !is Actor.Player) return emptyList()
        state.window?.let { return it.offers.first().second + MahjongAction.Pass }
        val player = state.seats[state.turn]
        return buildList {
            player.hand.distinct().forEach { add(MahjongAction.Discard(it)) }
            val drawn = state.drawn ?: return@buildList
            if (winningValue(state, state.turn, drawn, selfDraw = true) != null) add(MahjongAction.Win)
            if (replacementAvailable(state)) {
                player.hand.groupingBy { it }.eachCount().filterValues { it == 4 }.keys.forEach {
                    add(MahjongAction.ConcealedKong(it))
                }
                player.melds.filter { it.kind == MeldKind.PUNG && it.tile in player.hand }.forEach {
                    add(MahjongAction.AddedKong(it.tile))
                }
            }
        }
    }

    override fun apply(state: MahjongState, action: MahjongAction): Outcome<MahjongState, MahjongEvent> {
        if (action == MahjongAction.Deal) {
            if (actor(state) != Actor.Dealer) return illegal()
            return Outcome.Accepted(deal(state), listOf(MahjongEvent.DEALT))
        }
        if (action !in legalActions(state)) return illegal()
        val next = when (action) {
            is MahjongAction.Discard -> discard(state, action.tile)
            is MahjongAction.ConcealedKong -> declareKong(state, state.turn, action.tile, 0)
            is MahjongAction.AddedKong -> if (state.config.variant == MahjongVariant.CHINESE) {
                openClaims(state, action.tile, robbing = true)
            } else promoteKong(state, action.tile)
            MahjongAction.Win -> if (state.window == null) {
                finish(state, state.turn, requireNotNull(state.drawn))
            } else respond(state, action)
            else -> respond(state, action)
        }
        val event = when {
            next.end != null -> MahjongEvent.ENDED
            action == MahjongAction.Pass -> MahjongEvent.CLAIM_REPLY
            else -> MahjongEvent.MOVE
        }
        return Outcome.Accepted(next, listOf(event))
    }

    override fun observe(state: MahjongState, seat: Int): MahjongView {
        val end = state.end
        val player = state.seats[seat]
        val actor = actor(state) as? Actor.Player
        val window = state.window
        return MahjongView(
            state.config.variant, seat, player.hand.sorted(), state.drawn.takeIf { state.turn == seat && window == null },
            state.seats.mapIndexed { index, other ->
                MahjongSeatView(
                    other.hand.size,
                    other.melds.map { meld ->
                        if (meld.offer == 0 && seat != index && end == null) List(meld.tiles.size) { null } else meld.tiles
                    },
                    other.discards, other.flowers,
                    other.hand.sorted().takeIf {
                        end?.winner == index || (end?.winner != null && state.config.variant == MahjongVariant.ROMAGNOLO)
                    },
                )
            },
            state.scores, state.wall.size, state.handsDealt.coerceAtLeast(1),
            if (state.config.variant == MahjongVariant.CHINESE) ((state.handsDealt - 1).coerceAtLeast(0) / 4) else 0,
            (0..3).map(state::windOf), actor?.seat ?: -1, state.lastDiscard, window?.tile,
            if (actor?.seat == seat) legalActions(state) else emptyList(),
            end,
        )
    }

    private fun deal(state: MahjongState): MahjongState {
        val wall = ((0..33).flatMap { List(4) { _ -> it } } + (34..41))
            .shuffled(SplitMix64(state.config.seed + state.handsDealt))
        val firstEast = (state.config.seed ushr 62).toInt()
        val romagnolo = state.config.variant == MahjongVariant.ROMAGNOLO
        val seating = if (romagnolo) listOf(0, 1, 2, 3) else when (state.rotations / 4) {
            0 -> listOf(0, 1, 2, 3)
            1 -> listOf(1, 0, 3, 2)
            2 -> listOf(2, 3, 1, 0)
            else -> listOf(3, 2, 0, 1)
        }
        val seatOrder = seating.map { (it + firstEast) % 4 }
        val order = (0..3).map { seatOrder[(state.rotations + it) % 4] }
        val dealer = order.first()
        val hands = List(4) { mutableListOf<Int>() }
        var cursor = 0
        repeat(3) {
            for (seat in order) repeat(4) { hands[seat] += wall[cursor++] }
        }
        for (seat in order) hands[seat] += wall[cursor++]
        val reserve = if (romagnolo) wall.takeLast(20) else emptyList()
        var dealt = state.copy(
            seats = hands.map { MahjongSeat(hand = it) },
            wall = wall.subList(cursor, wall.size - reserve.size), reserve = reserve,
            dealer = dealer, seatOrder = seatOrder, turn = dealer, handsDealt = state.handsDealt + 1,
            drawn = null, lastDiscard = null, window = null, end = null, kongReplacement = false,
        )
        // The dealer's fourteenth tile belongs to the initial deal, before flower replacements.
        val eastTile = dealt.wall.first()
        dealt = dealt.copy(wall = dealt.wall.drop(1)).updateSeat(dealer) { it.copy(hand = it.hand + eastTile) }
        var drawn = eastTile
        for (seat in order) {
            while (true) {
                val flower = dealt.seats[seat].hand.firstOrNull { it >= 34 } ?: break
                dealt = dealt.updateSeat(seat) { it.copy(hand = it.hand - flower, flowers = it.flowers + flower) }
                val (rest, tile) = takeReplacement(dealt) ?: error("initial reserve exhausted")
                dealt = rest.updateSeat(seat) { it.copy(hand = it.hand + tile) }
                if (seat == dealer && flower == drawn) drawn = tile
            }
        }
        return dealt.copy(drawn = drawn)
    }

    private fun discard(state: MahjongState, tile: Int): MahjongState {
        val discarded = state.updateSeat(state.turn) { it.copy(hand = it.hand - tile, discards = it.discards + tile) }
        return openClaims(discarded.copy(drawn = null, lastDiscard = tile, kongReplacement = false), tile, robbing = false)
    }

    private fun openClaims(state: MahjongState, tile: Int, robbing: Boolean): MahjongState {
        val from = state.turn
        val provisional = state.copy(window = ClaimWindow(from, tile, robbing, emptyList()))
        val offers = state.nextSeats(from).mapIndexedNotNull { distance, seat ->
            val hand = state.seats[seat].hand
            val same = hand.count { it == tile }
            val actions = buildList {
                if (winningValue(provisional, seat, tile, selfDraw = false) != null) add(MahjongAction.Win)
                if (!robbing && state.wall.isNotEmpty()) {
                    if (same >= 2) add(MahjongAction.Pung)
                    if (same == 3 && replacementAvailable(state)) add(MahjongAction.ExposedKong)
                    if (distance == 0 && state.config.variant == MahjongVariant.CHINESE && tile < 27) {
                        for (middle in tile - 1..tile + 1) {
                            if (middle in 0..26 && middle % 9 in 1..7 && middle / 9 == tile / 9 &&
                                (Meld(MeldKind.CHOW, middle).tiles - tile).all { it in hand }
                            ) add(MahjongAction.Chow(middle))
                        }
                    }
                }
            }
            (seat to actions).takeIf { actions.isNotEmpty() }
        }
        return if (offers.isEmpty()) resolve(provisional) else provisional.copy(window = provisional.window!!.copy(offers = offers))
    }

    private fun respond(state: MahjongState, action: MahjongAction): MahjongState {
        val window = checkNotNull(state.window)
        val claims = if (action == MahjongAction.Pass) window.claims else window.claims + (window.offers.first().first to action)
        val remaining = window.offers.drop(1)
        val next = state.copy(window = window.copy(offers = remaining, claims = claims))
        return if (remaining.isEmpty()) resolve(next) else next
    }

    private fun resolve(state: MahjongState): MahjongState {
        val claim = checkNotNull(state.window)
        val wins = claim.claims.filter { it.second == MahjongAction.Win }
        if (wins.size > 1 && state.config.variant == MahjongVariant.ROMAGNOLO) return finish(state, doubleWin = true)
        if (wins.isNotEmpty()) return finish(state, wins.first().first, claim.tile)

        val clean = state.copy(window = null)
        if (claim.robbing) return promoteKong(clean, claim.tile)
        val selected = claim.claims.firstOrNull { it.second == MahjongAction.Pung || it.second == MahjongAction.ExposedKong }
            ?: claim.claims.firstOrNull()
            ?: return draw(clean.copy(turn = state.nextSeats(claim.from).first()))
        val (seat, action) = selected
        val tile = claim.tile
        val offer = state.nextSeats(claim.from).indexOf(seat) + 1
        val taken = clean.copy(turn = seat, lastDiscard = null)
            .updateSeat(claim.from) { it.copy(discards = it.discards.dropLast(1)) }
        return when (action) {
            MahjongAction.ExposedKong -> declareKong(taken, seat, tile, offer)
            MahjongAction.Pung -> taken.updateSeat(seat) {
                it.copy(hand = it.hand.removeTiles(listOf(tile, tile)), melds = it.melds + Meld(MeldKind.PUNG, tile, offer))
            }
            is MahjongAction.Chow -> {
                val meld = Meld(MeldKind.CHOW, action.middle, tile - action.middle + 2)
                taken.updateSeat(seat) { it.copy(hand = it.hand.removeTiles(meld.tiles - tile), melds = it.melds + meld) }
            }
            else -> error("unexpected claim")
        }
    }

    private fun declareKong(state: MahjongState, seat: Int, tile: Int, offer: Int): MahjongState =
        draw(state.updateSeat(seat) {
            val count = if (offer == 0) 4 else 3
            it.copy(hand = it.hand.removeTiles(List(count) { tile }), melds = it.melds + Meld(MeldKind.KONG, tile, offer))
        }, replacement = true)

    private fun promoteKong(state: MahjongState, tile: Int): MahjongState = draw(
        state.updateSeat(state.turn) { player ->
            player.copy(
                hand = player.hand - tile,
                melds = player.melds.map { if (it.kind == MeldKind.PUNG && it.tile == tile) it.copy(kind = MeldKind.KONG) else it },
            )
        }, replacement = true,
    )

    private fun draw(state: MahjongState, replacement: Boolean = false): MahjongState {
        val (rest, tile) = if (replacement) {
            takeReplacement(state)
        } else {
            state.wall.firstOrNull()?.let { state.copy(wall = state.wall.drop(1)) to it }
        } ?: return finish(state)
        if (tile >= 34) {
            return draw(rest.updateSeat(state.turn) { it.copy(flowers = it.flowers + tile) }, replacement = true)
                .copy(kongReplacement = false)
        }
        return rest.updateSeat(state.turn) { it.copy(hand = it.hand + tile) }
            .copy(drawn = tile, kongReplacement = replacement)
    }

    private fun takeReplacement(state: MahjongState): Pair<MahjongState, Int>? =
        if (state.config.variant == MahjongVariant.ROMAGNOLO) {
            state.reserve.lastOrNull()?.let { state.copy(reserve = state.reserve.dropLast(1)) to it }
        } else {
            state.wall.lastOrNull()?.let { state.copy(wall = state.wall.dropLast(1)) to it }
        }

    private fun replacementAvailable(state: MahjongState): Boolean =
        state.wall.isNotEmpty() && (state.config.variant == MahjongVariant.CHINESE || state.reserve.isNotEmpty())

    private fun finish(state: MahjongState, winner: Int? = null, tile: Int? = null, doubleWin: Boolean = false): MahjongState {
        val claim = state.window
        val romagnolo = state.config.variant == MahjongVariant.ROMAGNOLO
        val value = if (winner != null && tile != null) {
            requireNotNull(winningValue(state, winner, tile, selfDraw = claim == null))
        } else null
        val changes = when {
            winner == null || value == null -> List(4) { 0 }
            romagnolo -> ravennatePayments(state, winner, value.total)
            else -> chinesePayments(winner, claim?.from, value.total)
        }
        var final = state
        if (winner != null && tile != null && claim != null) {
            final = final.updateSeat(winner) { it.copy(hand = it.hand + tile) }.updateSeat(claim.from) {
                if (claim.robbing) it.copy(hand = it.hand - tile) else it.copy(discards = it.discards.dropLast(1))
            }
        }
        val repeat = winner == null && romagnolo && !state.drawRepeated
        return final.copy(
            rotations = state.rotations + if (repeat) 0 else 1,
            drawRepeated = repeat, window = null, drawn = null,
            scores = state.scores.zip(changes, Int::plus),
            end = MahjongEnd(winner, value, changes, doubleWin),
        )
    }

    private fun illegal() = Outcome.Rejected(RuleViolation("illegal-mahjong-action"))
}

private fun MahjongState.updateSeat(seat: Int, change: (MahjongSeat) -> MahjongSeat): MahjongState =
    copy(seats = seats.toMutableList().also { it[seat] = change(it[seat]) })

internal fun List<Int>.removeTiles(tiles: List<Int>): List<Int> = toMutableList().apply { tiles.forEach { remove(it) } }
