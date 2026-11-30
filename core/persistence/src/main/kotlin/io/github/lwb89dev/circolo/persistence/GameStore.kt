package io.github.lwb89dev.circolo.persistence

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

data class SavedMatch(val match: MatchEntity, val actions: List<String>)

/** Salvataggio, ripristino e archivio dei risultati, indipendenti dal gioco. */
class GameStore(private val database: CircoloDatabase) {

    private val matches = database.matches()
    private val results = database.results()

    /** L'ultima partita lasciata a metà, di qualunque gioco. */
    val latestMatch: Flow<MatchEntity?> = matches.observeLatest()

    val allResults: Flow<List<ResultEntity>> = results.observeAll()

    /** Inizia una partita, sostituendo quella in sospeso dello stesso gioco. */
    suspend fun start(match: MatchEntity): Long = database.withTransaction {
        matches.deleteGame(match.gameId)
        matches.insert(match)
    }

    /** Aggiunge le azioni dalla posizione [fromSeq]: va chiamata dopo ogni azione confermata. */
    suspend fun append(matchId: Long, fromSeq: Int, actions: List<String>, updatedAt: Long, playedMillis: Long) {
        database.withTransaction {
            if (actions.isNotEmpty()) {
                matches.insertActions(actions.mapIndexed { i, json -> ActionEntity(matchId, fromSeq + i, json) })
            }
            matches.touch(matchId, updatedAt, playedMillis)
        }
    }

    suspend fun load(gameId: String): SavedMatch? = database.withTransaction {
        matches.latest(gameId)?.let { match -> SavedMatch(match, matches.actions(match.id).map { it.json }) }
    }

    suspend fun discard(matchId: Long) = matches.delete(matchId)

    /** Registra l'esito e toglie la partita da quelle in sospeso, in un'unica transazione. */
    suspend fun finish(matchId: Long, result: ResultEntity) {
        database.withTransaction {
            results.insert(result)
            matches.delete(matchId)
        }
    }

    suspend fun clearStatistics() = results.clear()

    suspend fun export(now: Long): String = database.withTransaction {
        val bundle = ExportBundle(
            exportedAt = now,
            results = results.all().map(ExportedResult::of),
            matches = matches.all().map { match -> ExportedMatch.of(match, matches.actions(match.id).map { it.json }) },
        )
        JSON.encodeToString(ExportBundle.serializer(), bundle)
    }

    /**
     * Importa un file prodotto da [export]. I risultati già presenti (stesso gioco
     * e stesso istante) non si duplicano; una partita in sospeso importata non
     * sovrascrive quella in corso.
     */
    suspend fun import(text: String): ImportReport {
        val bundle = try {
            JSON.decodeFromString(ExportBundle.serializer(), text)
        } catch (e: SerializationException) {
            throw ImportException("File non riconosciuto", e)
        } catch (e: IllegalArgumentException) {
            throw ImportException("File non riconosciuto", e)
        }
        if (bundle.format != FORMAT) throw ImportException("Non è un file di Circolo")
        if (bundle.version != VERSION) throw ImportException("Versione non supportata: ${bundle.version}")
        return database.withTransaction {
            var addedResults = 0
            var addedMatches = 0
            bundle.results.forEach { result ->
                if (results.count(result.gameId, result.finishedAt) == 0) {
                    results.insert(result.toEntity())
                    addedResults++
                }
            }
            bundle.matches.forEach { exported ->
                if (matches.latest(exported.gameId) == null) {
                    val id = matches.insert(exported.toEntity())
                    matches.insertActions(exported.actions.mapIndexed { i, json -> ActionEntity(id, i, json) })
                    addedMatches++
                }
            }
            ImportReport(addedResults, addedMatches)
        }
    }

    companion object {
        const val FORMAT = "circolo-export"
        const val VERSION = 1
        private val JSON = Json { encodeDefaults = true }
    }
}

class ImportException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class ImportReport(val results: Int, val matches: Int)

/** Formato di esportazione versionato. Non contiene identità né chiavi. */
@Serializable
data class ExportBundle(
    val format: String = GameStore.FORMAT,
    val version: Int = GameStore.VERSION,
    val exportedAt: Long,
    val results: List<ExportedResult>,
    val matches: List<ExportedMatch>,
)

@Serializable
data class ExportedResult(
    val gameId: String,
    val rulesId: String,
    val finishedAt: Long,
    val outcome: String,
    val mode: String,
    val difficulty: Int,
    val deckId: String,
    val players: Int,
    val score: Int,
    val opponentScore: Int,
    val durationMillis: Long,
    val details: String,
) {
    fun toEntity() = ResultEntity(
        gameId = gameId, rulesId = rulesId, finishedAt = finishedAt, outcome = outcome, mode = mode,
        difficulty = difficulty, deckId = deckId, players = players, score = score, opponentScore = opponentScore,
        durationMillis = durationMillis, detailsJson = details,
    )

    companion object {
        fun of(e: ResultEntity) = ExportedResult(
            e.gameId, e.rulesId, e.finishedAt, e.outcome, e.mode, e.difficulty, e.deckId, e.players,
            e.score, e.opponentScore, e.durationMillis, e.detailsJson,
        )
    }
}

@Serializable
data class ExportedMatch(
    val gameId: String,
    val rulesId: String,
    val config: String,
    val seed: Long,
    val deckId: String,
    val difficulty: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val playedMillis: Long,
    val actions: List<String>,
) {
    fun toEntity() = MatchEntity(
        gameId = gameId, rulesId = rulesId, configJson = config, seed = seed, deckId = deckId,
        difficulty = difficulty, createdAt = createdAt, updatedAt = updatedAt, playedMillis = playedMillis,
    )

    companion object {
        fun of(e: MatchEntity, actions: List<String>) = ExportedMatch(
            e.gameId, e.rulesId, e.configJson, e.seed, e.deckId, e.difficulty, e.createdAt, e.updatedAt,
            e.playedMillis, actions,
        )
    }
}
