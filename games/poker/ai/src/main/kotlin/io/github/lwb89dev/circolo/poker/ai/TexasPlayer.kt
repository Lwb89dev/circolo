package io.github.lwb89dev.circolo.poker.ai

import io.github.lwb89dev.circolo.poker.HandCategory
import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.Street
import io.github.lwb89dev.circolo.poker.TexasEvaluator
import io.github.lwb89dev.circolo.poker.encode
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random

/** I pesi del gioco dopo il flop; le varianti si provano nel benchmark. */
internal data class TexasStyle(
    /** Quanta equità in più chiedere per ogni puntata grande quanto il piatto. */
    val respect: Double,
    /** Quanto spesso bluffare. */
    val bluff: Double,
    /** Equità (contro uno) per puntare di valore. */
    val value: Double,
    /** Ogni tanto una mano fortissima solo vista. */
    val slowplay: Double,
    /** Ogni tanto un progetto rilanciato. */
    val semiBluff: Double,
) {
    companion object {
        fun of(level: Int): TexasStyle = when (level) {
            3 -> TexasStyle(respect = 0.07, bluff = 0.0, value = 0.64, slowplay = 0.0, semiBluff = 0.0)
            4 -> TexasStyle(respect = 0.2, bluff = 0.05, value = 0.66, slowplay = 0.0, semiBluff = 0.0)
            5 -> TexasStyle(respect = 0.0, bluff = 0.14, value = 0.64, slowplay = 0.2, semiBluff = 0.08)
            else -> TexasStyle(respect = 0.1, bluff = 0.35, value = 0.55, slowplay = 0.2, semiBluff = 0.08)
        }
    }
}

/**
 * I livelli dal primo al sesto del Texas Hold'em.
 *
 * 1 e 2 guardano quasi solo le proprie carte; 3 aggiunge posizione e quote; 4
 * simula le mani; 5 ricostruisce il range degli avversari dalle loro puntate; 6
 * ne studia anche le abitudini e le sfrutta.
 *
 * @param samples quante simulazioni per stimare le probabilità (dal livello 3)
 */
internal class TexasPlayer(
    observation: PokerObservation,
    private val level: Int,
    private val random: Random,
    private val samples: Int,
    private val style: TexasStyle = TexasStyle.of(level),
) {
    private val table = Table(observation)
    private val view = observation
    private val hole = view.hand.map(::encode).toIntArray()
    private val board = view.board.map(::encode).toIntArray()
    private val opponents = table.opponents
    private val preflopStrength: Double by lazy {
        val a = hole[0]
        val b = hole[1]
        var index = -1
        for (combo in 0 until Combos.size) {
            if ((Combos.first[combo] == a && Combos.second[combo] == b) ||
                (Combos.first[combo] == b && Combos.second[combo] == a)
            ) {
                index = combo
                break
            }
        }
        Preflop.percentile[index].toDouble()
    }

    private fun chance(probability: Double): Boolean = random.nextDouble() < probability

    fun decide(): PokerAction = when (level) {
        1 -> beginner()
        2 -> casual()
        else -> if (view.street == Street.FIRST) preflop() else postflop()
    }

    // --- 1 e 2 ---------------------------------------------------------------

    private fun beginner(): PokerAction {
        if (table.toCall == 0) return if (chance(0.18)) table.raise(0.3 + random.nextDouble()) else table.call()
        val expensive = table.toCall > table.pot && preflopStrength < 0.5
        return when {
            expensive && chance(0.55) -> table.fold()
            chance(0.1) -> table.raise(0.5)
            chance(0.15) -> table.fold()
            else -> table.call()
        }
    }

    /** La categoria che conta: la propria, se migliore di quella del solo tavolo. */
    private fun ownCategory(): Pair<HandCategory, Boolean> {
        val mine = TexasEvaluator.category(TexasEvaluator.evaluate(hole + board))
        val onBoard = if (board.size >= 5) TexasEvaluator.category(TexasEvaluator.evaluate(board)) else null
        return mine to (onBoard != mine)
    }

    private fun casual(): PokerAction {
        if (view.street == Street.FIRST) {
            return when {
                preflopStrength > 0.92 -> table.raiseTo(view.currentBet * 3)
                preflopStrength > 0.5 || table.toCall <= table.blind / 2 -> table.call()
                table.toCall == 0 -> table.call()
                else -> table.fold()
            }
        }
        val (category, own) = ownCategory()
        return when {
            own && category >= HandCategory.TWO_PAIR -> table.raise(0.5)
            own && category == HandCategory.PAIR ->
                if (table.toCall <= table.pot / 2) table.call() else table.fold()
            table.toCall <= table.blind -> table.call()
            else -> table.fold()
        }
    }

    // --- dal 3 in su ----------------------------------------------------------

    private fun profile(seat: Int): Profile = if (level >= 6) Profile.of(view.stats[seat]) else Profile.AVERAGE

    /** Probabilità di vincere contro chi è rimasto. */
    private fun equity(): Double {
        val count = opponents.size.coerceAtLeast(1)
        if (level < 5) return Equity.texas(hole, board, List(count) { null }, samples, random)
        val known = maskOf(hole) or maskOf(board)
        val percentiles = HashMap<Street, FloatArray>()
        val ranges = opponents.map { seat ->
            RangeModel.weights(
                view.history.filter { it.seat == seat },
                boards = ::boardAt,
                percentiles = { street -> percentiles.getOrPut(street) { boardPercentiles(boardAt(street)) } },
                known = known,
                profile = profile(seat),
            )
        }
        return Equity.texas(hole, board, ranges, samples, random)
    }

    private fun boardAt(street: Street): IntArray = board.copyOf(
        when (street) {
            Street.FLOP -> 3
            Street.TURN -> 4
            Street.RIVER -> 5
            else -> 0
        }.coerceAtMost(board.size),
    )

    /** La stessa probabilità ricondotta a un solo avversario, per le soglie. */
    private fun headsUp(equity: Double): Double = equity.pow(1.0 / opponents.size.coerceAtLeast(1))

    private fun effectiveBlinds(): Double {
        val others = opponents.maxOfOrNull { view.stacks[it] + view.bets[it] } ?: table.stack
        return minOf(table.stack + view.bets[table.seat], others).toDouble() / table.blind
    }

    private fun preflop(): PokerAction {
        val strength = preflopStrength
        val position = table.position
        val headsUp = view.out.count { !it } == 2
        val aggressor = view.lastAggressor?.takeIf { it != table.seat }
        val looseness = aggressor?.let { profile(it).raising - 0.2 } ?: 0.0
        // Fiches corte: o tutto o niente.
        if (effectiveBlinds() <= 12 && level >= 4) {
            val bar = (if (view.currentBet > table.blind) 0.72 else 0.52) - 0.12 * position - if (headsUp) 0.1 else 0.0
            return when {
                strength > bar - looseness -> table.allIn()
                table.toCall == 0 -> table.call()
                else -> table.fold()
            }
        }
        val raised = view.currentBet > table.blind
        if (!raised) {
            val open = 0.78 - 0.3 * position - if (headsUp) 0.3 else 0.0
            return when {
                strength > open -> table.raiseTo((table.blind * 2.5).toInt() + view.bets.count { it == table.blind } * 0)
                table.toCall == 0 -> table.call()
                strength > open - 0.18 && table.toCall <= table.blind -> table.call()
                level >= 5 && table.toCall <= table.blind / 2 && strength > 0.2 -> table.call()
                else -> table.fold()
            }
        }
        // Davanti a un rilancio: più è grosso, più serve.
        val size = view.currentBet.toDouble() / table.blind
        val pressure = ln(size / 2.5).coerceAtLeast(0.0)
        if (level >= 4 && table.toCall > table.stack / 3) {
            // Senza range (livello 4) si va dentro solo con il meglio.
            if (level == 4) return if (strength > 0.9) table.call() else table.fold()
            val e = headsUp(equity())
            return if (e > table.potOdds + 0.08) table.allIn() else table.fold()
        }
        val reraise = 0.93 + 0.02 * table.raisesThisStreet - looseness * 0.4
        val call = 0.6 + 0.12 * pressure - 0.1 * position - looseness - if (headsUp) 0.2 else 0.0
        return when {
            strength > reraise -> table.raise(1.0)
            strength > call -> table.call()
            // Ogni tanto un contro-rilancio a sorpresa con carte che bloccano.
            level >= 6 && aggressor != null && strength in 0.45..0.6 && chance(0.06 + looseness.coerceAtLeast(0.0)) ->
                table.raise(1.0)
            else -> table.fold()
        }
    }

    private fun postflop(): PokerAction {
        val equity = equity()
        val strength = headsUp(equity)
        val folding = opponents.map { profile(it).folding }.average().takeUnless { it.isNaN() } ?: 0.4
        val aggression = opponents.map { profile(it).aggression }.average().takeUnless { it.isNaN() } ?: 1.0
        val river = view.street == Street.RIVER
        val deception = if (level >= 4) random.nextDouble() else 0.5
        // Contro chi vede troppo si punta di valore più sottile e si bluffa meno.
        val valueBar = if (level >= 6) style.value + (folding - 0.4) * 0.25 else style.value
        val bluffRate = if (level >= 6) (style.bluff + (folding - 0.3) * 0.55).coerceIn(0.02, 0.4) else style.bluff
        if (table.toCall == 0) {
            return when {
                strength > 0.92 && deception < style.slowplay && !river -> table.call()
                strength > valueBar -> table.raise(if (strength > 0.85) 0.85 else 0.55)
                // Progetti: si punta anche per far lasciare.
                !river && strength in 0.3..0.5 && deception < bluffRate * 2 && level >= 5 -> table.raise(0.55)
                strength < 0.3 && opponents.size == 1 && deception < bluffRate -> table.raise(if (river) 0.75 else 0.5)
                else -> table.call()
            }
        }
        // Chi punta tanto bluffa più spesso: contro di lui si vede più leggero.
        val margin = if (level >= 6) (0.05 - (aggression - 1.0) * 0.05).coerceIn(-0.04, 0.1) else 0.03
        val bet = table.toCall.toDouble() / (table.pot - table.toCall).coerceAtLeast(table.blind)
        val respect = style.respect * bet.coerceAtMost(1.5)
        return when {
            strength > 0.88 - if (level >= 6) (aggression - 1.0) * 0.03 else 0.0 -> table.raise(0.9)
            !river && strength in 0.35..0.5 && deception < style.semiBluff -> table.raise(0.8)
            equity > table.potOdds + margin + respect -> table.call()
            level >= 6 && folding > 0.55 && deception < 0.05 -> table.raise(1.0)
            else -> table.fold()
        }
    }
}
