package io.github.lwb89dev.circolo.persistence

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** A saved game: settings plus action log (separate table). */
@Entity(tableName = "matches")
data class MatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: String,
    /** Version of the rule set it was played with. */
    val rulesId: String,
    val configJson: String,
    val seed: Long,
    val deckId: String,
    val difficulty: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val playedMillis: Long = 0,
)

@Entity(
    tableName = "match_actions",
    primaryKeys = ["matchId", "seq"],
    foreignKeys = [ForeignKey(MatchEntity::class, ["id"], ["matchId"], onDelete = ForeignKey.CASCADE)],
)
data class ActionEntity(val matchId: Long, val seq: Int, val json: String)

/** Result of a finished game: feeds the statistics. */
@Entity(tableName = "results", indices = [Index("gameId")])
data class ResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: String,
    val rulesId: String,
    val finishedAt: Long,
    /** `win`, `loss` or `draw`. */
    val outcome: String,
    /** `offline` (against the computer) or, in the future, `multiplayer`. */
    val mode: String,
    val difficulty: Int,
    val deckId: String,
    val players: Int,
    val score: Int,
    val opponentScore: Int,
    val durationMillis: Long,
    /** Game-specific data, for example sweeps and primiera points. */
    val detailsJson: String,
)

@Dao
interface MatchDao {
    @Insert
    suspend fun insert(match: MatchEntity): Long

    @Query("SELECT * FROM matches WHERE gameId = :gameId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latest(gameId: String): MatchEntity?

    @Query("SELECT * FROM matches ORDER BY updatedAt DESC LIMIT 1")
    fun observeLatest(): Flow<MatchEntity?>

    @Query("SELECT * FROM matches WHERE id = :id")
    suspend fun byId(id: Long): MatchEntity?

    @Query("SELECT * FROM matches ORDER BY id")
    suspend fun all(): List<MatchEntity>

    @Query("SELECT * FROM match_actions WHERE matchId = :matchId ORDER BY seq")
    suspend fun actions(matchId: Long): List<ActionEntity>

    // A duplicate (matchId, seq) is a programming error: better to fail.
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertActions(actions: List<ActionEntity>)

    @Query("UPDATE matches SET updatedAt = :updatedAt, playedMillis = :playedMillis WHERE id = :id")
    suspend fun touch(id: Long, updatedAt: Long, playedMillis: Long)

    @Query("DELETE FROM matches WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM matches WHERE gameId = :gameId")
    suspend fun deleteGame(gameId: String)
}

@Dao
interface ResultDao {
    @Insert
    suspend fun insert(result: ResultEntity): Long

    @Query("SELECT * FROM results ORDER BY finishedAt DESC")
    fun observeAll(): Flow<List<ResultEntity>>

    @Query("SELECT * FROM results ORDER BY finishedAt")
    suspend fun all(): List<ResultEntity>

    @Query("SELECT COUNT(*) FROM results WHERE gameId = :gameId AND finishedAt = :finishedAt")
    suspend fun count(gameId: String, finishedAt: Long): Int

    @Query("DELETE FROM results")
    suspend fun clear()
}

@Database(entities = [MatchEntity::class, ActionEntity::class, ResultEntity::class], version = 1, exportSchema = true)
abstract class CircoloDatabase : RoomDatabase() {
    abstract fun matches(): MatchDao
    abstract fun results(): ResultDao

    companion object {
        // No destructive migration: every schema change will have its own migration.
        fun open(context: Context): CircoloDatabase =
            Room.databaseBuilder(context, CircoloDatabase::class.java, "circolo.db").build()

        fun inMemory(context: Context): CircoloDatabase =
            Room.inMemoryDatabaseBuilder(context, CircoloDatabase::class.java).build()
    }
}
