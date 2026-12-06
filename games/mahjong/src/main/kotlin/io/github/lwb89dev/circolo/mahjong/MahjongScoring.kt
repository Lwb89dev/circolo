package io.github.lwb89dev.circolo.mahjong

import androidx.annotation.Keep
import kotlin.math.abs

@Keep
internal object NativeMahjong {
    init { System.loadLibrary("circolo_mahjong") }

    external fun fans(tiles: IntArray, melds: IntArray, win: Int, flowers: Int, flags: Int, round: Int, seat: Int): IntArray?
    external fun distance(tiles: IntArray, chinese: Boolean): Int
    external fun discardCost(tiles: IntArray, chinese: Boolean, remaining: IntArray): Int
}

internal fun winningValue(state: MahjongState, seat: Int, tile: Int, selfDraw: Boolean): MahjongValue? {
    val player = state.seats[seat]
    val wind = state.windOf(seat)
    val standing = if (selfDraw) player.hand - tile else player.hand
    if (state.config.variant == MahjongVariant.ROMAGNOLO) {
        return ravennateWinningValue(player, standing, tile, wind, selfDraw)
    }

    val robbing = state.window?.robbing == true
    val previouslyVisible = state.seats.sumOf { other ->
        other.discards.count { it == tile } + other.melds.filter { it.offer != 0 }.sumOf { meld ->
            meld.tiles.count { it == tile }
        }
    } - if (!selfDraw && !robbing) 1 else 0

    var flags = if (selfDraw) 1 else 0
    if (previouslyVisible == 3) flags = flags or 2
    if (robbing || (selfDraw && state.kongReplacement)) flags = flags or 4
    if (state.wall.isEmpty() && !robbing) flags = flags or 8
    val fans = NativeMahjong.fans(
        standing.toIntArray(), player.melds.flatMap { listOf(it.tile, it.kind.nativeType, it.offer) }.toIntArray(),
        tile, player.flowers.size, flags, (state.handsDealt - 1) / 4, wind,
    ) ?: return null
    if (fans[0] - player.flowers.size < 8) return null
    return MahjongValue(fans[0], (1 until fans.size).filter { fans[it] > 0 }.map { it to fans[it] })
}

internal fun chinesePayments(winner: Int, discarder: Int?, value: Int): List<Int> {
    val payments = MutableList(4) { 0 }
    for (seat in 0..3) if (seat != winner) {
        val amount = 8 + if (discarder == null || discarder == seat) value else 0
        payments[winner] += amount
        payments[seat] -= amount
    }
    return payments
}

private fun Int.isHead() = this >= 27 || this % 9 == 0 || this % 9 == 8

private fun ravennateWinningValue(
    player: MahjongSeat,
    standing: List<Int>,
    tile: Int,
    wind: Int,
    selfDraw: Boolean,
): MahjongValue? {
    val hand = standing + tile
    val counts = IntArray(34)
    hand.forEach { counts[it]++ }
    if (player.melds.isEmpty() && hand.size == 14) {
        val sevenPairs = counts.all { it % 2 == 0 }
        val thirteenOrphans = counts.indices.all { if (it.isHead()) counts[it] in 1..2 else counts[it] == 0 }
        if (sevenPairs || thirteenOrphans) return MahjongValue(200)
    }

    var best: Int? = null
    val concealed = mutableListOf<Meld>()
    fun score(pair: Int) {
        val groups = player.melds + concealed
        val sameSuit = (hand + player.melds.flatMap(Meld::tiles)).map { it / 9 }.distinct().singleOrNull() in 0..2
        val allPungs = groups.none { it.kind == MeldKind.CHOW }
        val value = if (sameSuit || (allPungs && pair.isHead())) {
            200
        } else {
            // The discard completes one of the possible sets or the pair. Choose the most valuable interpretation.
            val candidates = if (selfDraw || pair == tile || concealed.any { it.kind == MeldKind.CHOW && tile in it.tiles }) {
                listOf(groups)
            } else {
                concealed.withIndex().filter { it.value.tile == tile }.map { (index, meld) ->
                    groups.toMutableList().also { it[player.melds.size + index] = meld.copy(offer = 1) }
                }
            }
            candidates.maxOf { melds -> ravennateValue(melds, listOf(pair), player.flowers, wind, won = true) }
        }
        best = maxOf(best ?: 0, value)
    }

    fun complete(pair: Int) {
        val tileType = counts.indexOfFirst { it > 0 }
        if (tileType == -1) {
            if (player.melds.size + concealed.size == 4) score(pair)
            return
        }
        if (counts[tileType] >= 3) {
            counts[tileType] -= 3
            concealed += Meld(MeldKind.PUNG, tileType)
            complete(pair)
            concealed.removeAt(concealed.lastIndex)
            counts[tileType] += 3
        }
        if (tileType < 27 && tileType % 9 <= 6 && counts[tileType + 1] > 0 && counts[tileType + 2] > 0) {
            for (i in tileType..tileType + 2) counts[i]--
            concealed += Meld(MeldKind.CHOW, tileType + 1)
            complete(pair)
            concealed.removeAt(concealed.lastIndex)
            for (i in tileType..tileType + 2) counts[i]++
        }
    }

    for (pair in counts.indices) if (counts[pair] >= 2) {
        counts[pair] -= 2
        complete(pair)
        counts[pair] += 2
    }
    return best?.let(::MahjongValue)
}

internal fun ravennatePayments(state: MahjongState, winner: Int, value: Int): List<Int> {
    val rackValues = state.seats.mapIndexed { index, seat ->
        val concealed = seat.hand.groupingBy { it }.eachCount()
        val melds = concealed.mapNotNull { (tile, count) ->
            when (count) {
                3 -> Meld(MeldKind.PUNG, tile)
                4 -> Meld(MeldKind.KONG, tile)
                else -> null
            }
        }
        val pairs = concealed.filterValues { it == 2 }.keys.toList()
        ravennateValue(seat.melds + melds, pairs, seat.flowers, state.windOf(index), won = false)
    }
    val payments = MutableList(4) { 0 }
    for (a in 0..2) for (b in a + 1..3) {
        val difference = when (winner) {
            a -> value
            b -> -value
            else -> rackValues[a] - rackValues[b]
        }
        val scaled = difference * if (a == state.dealer || b == state.dealer) 2 else 1
        val rounded = (abs(scaled) + 5) / 10 * 10 * scaled.compareTo(0)
        payments[a] += rounded
        payments[b] -= rounded
    }
    return payments
}

private fun ravennateValue(melds: List<Meld>, pairs: List<Int>, flowers: List<Int>, wind: Int, won: Boolean): Int {
    val ownWind = 27 + wind
    val groups = melds.filter { it.kind != MeldKind.CHOW }
    val base = pairs.count { it == ownWind || it >= 31 } * 2 + flowers.size * 4 + groups.sumOf { meld ->
        val unit = if (meld.tile.isHead()) 4 else 2
        unit * (if (meld.offer == 0) 2 else 1) * (if (meld.kind == MeldKind.KONG) 4 else 1)
    }

    val types = (melds.flatMap(Meld::tiles) + pairs).distinct()
    val hasOneSuitWithHonors = types.filter { it < 27 }.map { it / 9 }.distinct().size == 1 &&
        types.any { it == ownWind || it >= 31 } && types.none { it in 27..30 && it != ownWind }
    val doubles = flowers.count { (it - 34) % 4 == wind } +
        groups.count { it.tile == ownWind || it.tile >= 31 } +
        (if (flowers.count { it in 34..37 } == 4) 2 else 0) +
        (if (flowers.count { it in 38..41 } == 4) 2 else 0) +
        (if (hasOneSuitWithHonors) 1 else 0) +
        (if (won && groups.size == 4) 1 else 0)

    val subtotal = if (!won) base else if (base == 0) 30 else base + 20
    return (subtotal shl doubles).coerceAtMost(200)
}
