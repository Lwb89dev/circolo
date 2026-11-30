package io.github.lwb89dev.circolo.persistence

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class GameStoreTest {

    private val database = CircoloDatabase.inMemory(ApplicationProvider.getApplicationContext())
    private val store = GameStore(database)

    @After
    fun close() = database.close()

    private fun match(game: String = "scopa", at: Long = 1) = MatchEntity(
        gameId = game, rulesId = "$game/1", configJson = "{}", seed = 7, deckId = "napoletane",
        difficulty = 3, createdAt = at, updatedAt = at,
    )

    private fun result(at: Long) = ResultEntity(
        gameId = "scopa", rulesId = "scopa/1", finishedAt = at, outcome = "win", mode = "offline", difficulty = 2,
        deckId = "napoletane", players = 2, score = 11, opponentScore = 6, durationMillis = 60_000, detailsJson = "{}",
    )

    @Test
    fun `le azioni si ripristinano nell ordine in cui sono state salvate`() = runTest {
        val id = store.start(match())
        store.append(id, 0, listOf("a"), updatedAt = 2, playedMillis = 10)
        store.append(id, 1, listOf("b", "c"), updatedAt = 3, playedMillis = 20)
        val saved = store.load("scopa")!!
        assertEquals(listOf("a", "b", "c"), saved.actions)
        assertEquals(20L, saved.match.playedMillis)
    }

    @Test
    fun `una nuova partita sostituisce quella in sospeso con le sue azioni`() = runTest {
        val first = store.start(match())
        store.append(first, 0, listOf("a"), 2, 0)
        store.start(match(at = 5))
        assertEquals(emptyList<String>(), store.load("scopa")!!.actions)
        assertEquals(emptyList<ActionEntity>(), database.matches().actions(first))
    }

    @Test
    fun `una partita finita lascia solo il risultato`() = runTest {
        val id = store.start(match())
        store.finish(id, result(100))
        assertNull(store.load("scopa"))
        assertEquals(1, store.allResults.first().size)
        assertNull(store.latestMatch.first())
    }

    @Test
    fun `esportazione e importazione non duplicano`() = runTest {
        val id = store.start(match())
        store.append(id, 0, listOf("a", "b"), 2, 0)
        database.results().insert(result(100))
        val text = store.export(now = 200)

        assertEquals(ImportReport(0, 0), store.import(text))

        val other = CircoloDatabase.inMemory(ApplicationProvider.getApplicationContext())
        val target = GameStore(other)
        assertEquals(ImportReport(1, 1), target.import(text))
        assertEquals(listOf("a", "b"), target.load("scopa")!!.actions)
        assertEquals(ImportReport(0, 0), target.import(text))
        other.close()
    }

    @Test
    fun `un file estraneo e rifiutato senza toccare i dati`() = runTest {
        database.results().insert(result(100))
        assertThrows(ImportException::class.java) { kotlinx.coroutines.runBlocking { store.import("non è json") } }
        assertThrows(ImportException::class.java) {
            kotlinx.coroutines.runBlocking {
                store.import("""{"format":"altro","version":1,"exportedAt":0,"results":[],"matches":[]}""")
            }
        }
        assertEquals(1, store.allResults.first().size)
    }
}
