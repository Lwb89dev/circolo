// The other player of a table, run from the computer: to try the app on one phone or emulator against the app's own
// protocol code, over real relays.
//
//   join <circolo40://join?…> [minutes]      sits down at a table the app opened, and plays
//   host <briscola|texas> <seats> [minutes]  opens a table, prints its link, and plays
package io.github.lwb89dev.circolo.relayprobe

import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.multiplayer.GuestPhase
import io.github.lwb89dev.circolo.multiplayer.GuestTable
import io.github.lwb89dev.circolo.multiplayer.HostTable
import io.github.lwb89dev.circolo.multiplayer.TableInvite
import io.github.lwb89dev.circolo.nostr.DEFAULT_RELAYS
import io.github.lwb89dev.circolo.nostr.LocalKeySigner
import io.github.lwb89dev.circolo.nostr.RelayConnector
import io.github.lwb89dev.circolo.nostr.newSecretKey
import io.github.lwb89dev.circolo.poker.TexasRules
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay

/** A person's pace, so that the app's side can be watched and driven. */
private const val THINK_MILLIS = 2_000L

private fun say(text: String) {
    println("${LocalTime.now().truncatedTo(ChronoUnit.SECONDS)} $text")
    System.out.flush()
}

suspend fun counterpartJoin(network: RelayConnector, link: String, minutes: Long) {
    val invite = requireNotNull(TableInvite.parse(TableInvite.find(link))) { "not an invite" }
    when (invite.rules) {
        BriscolaRules.rulesId -> join(network, invite, briscola(2), minutes)
        TexasRules.rulesId -> join(network, invite, texasForSeven(), minutes)
        else -> say("no counterpart for ${invite.rules}")
    }
}

suspend fun counterpartHost(network: RelayConnector, game: String, seats: Int, minutes: Long) {
    if (game == "texas") host(network, texasForSeven(), 7, minutes) else host(network, briscola(seats), seats, minutes)
}

private suspend fun <S : Any, A : Any, E : Any, O : Any> join(
    network: RelayConnector,
    invite: TableInvite,
    played: Played<S, A, E, O>,
    minutes: Long,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val table = GuestTable(played.game, invite, LocalKeySigner(newSecretKey()), network, scope, name = "PC")
    table.join()
    val end = System.currentTimeMillis() + minutes * 60_000
    var last = ""
    while (System.currentTimeMillis() < end) {
        val status = table.status.value
        val view = status.observation
        val turn = view?.let(played.turn)
        val line = "${status.phase} seat=${status.seat} seq=${status.seq} turn=$turn over=${status.over} " +
            "silent=${status.silent}" + (status.refusal?.let { " refused=$it" } ?: "")
        if (line != last) say(line)
        last = line
        if (status.phase == GuestPhase.CLOSED || status.phase == GuestPhase.REFUSED || status.over) break
        if (status.phase == GuestPhase.PLAYING && view != null && turn == status.seat && !status.pending) {
            delay(THINK_MILLIS)
            val now = table.status.value
            val seen = now.observation
            if (seen != null && played.turn(seen) == now.seat && !now.pending) {
                val sent = System.currentTimeMillis()
                table.play(played.move(seen))
                while (table.status.value.pending && System.currentTimeMillis() - sent < 60_000) delay(50)
                say("my move: answered in ${System.currentTimeMillis() - sent} ms, seq=${table.status.value.seq}")
            }
        }
        delay(250)
    }
    say("leaving")
    table.leave()
    delay(1_000)
    scope.cancel()
}

private suspend fun <S : Any, A : Any, E : Any, O : Any> host(
    network: RelayConnector,
    played: Played<S, A, E, O>,
    seats: Int,
    minutes: Long,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val table = HostTable(played.game, played.initial, seats, DEFAULT_RELAYS, LocalKeySigner(newSecretKey()), network, scope, name = "PC")
    val invite = table.open() ?: return say("the table did not open")
    say("LINK ${invite.toLink()}")
    val end = System.currentTimeMillis() + minutes * 60_000
    var last = ""
    var started = false
    while (System.currentTimeMillis() < end) {
        val status = table.status.value
        val view = status.observation
        val turn = view?.let(played.turn)
        val line = "players=${status.players.count { it != null }}/$seats names=${status.names} started=${status.started} " +
            "seq=${status.seq} turn=$turn over=${status.over}"
        if (line != last) say(line)
        last = line
        if (!started && status.players.all { it != null }) started = table.start()
        if (status.over) break
        if (started && view != null && turn == 0) {
            delay(THINK_MILLIS)
            table.status.value.observation?.takeIf { played.turn(it) == 0 }?.let { table.play(played.move(it)) }
        }
        delay(250)
    }
    delay(3_000)
    say("closing")
    table.close()
    delay(1_000)
    scope.cancel()
}
