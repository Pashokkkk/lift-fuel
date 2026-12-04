package com.example.liftfuel.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.liftfuel.data.local.entity.WorkoutSession
import com.example.liftfuel.data.local.entity.WorkoutSet
import com.example.liftfuel.data.local.model.ExerciseProgressPoint
import com.example.liftfuel.data.local.model.PersonalRecord
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.data.local.model.SetHistoryPoint
import com.example.liftfuel.data.local.model.WorkoutSessionSummary
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** Workout sessions and their sets, plus the progress / personal-record queries. */
@Dao
abstract class WorkoutDao {

    // ---- Sessions ----

    @Insert
    abstract suspend fun insertSession(session: WorkoutSession): Long

    @Update
    abstract suspend fun updateSession(session: WorkoutSession)

    @Query("UPDATE workout_sessions SET finishedAt = :finishedAt WHERE id = :sessionId")
    abstract suspend fun finishSession(sessionId: Long, finishedAt: Instant)

    @Delete
    abstract suspend fun deleteSession(session: WorkoutSession)

    /** The unfinished workout, if any (lets the app resume after being killed). */
    @Query("SELECT * FROM workout_sessions WHERE userId = :userId AND finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    abstract fun observeActiveSession(userId: Long): Flow<WorkoutSession?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    abstract fun observeSessionWithSets(sessionId: Long): Flow<SessionWithSets?>

    /** Workouts tab: every session of the visible week with its sets and exercises. */
    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE userId = :userId AND date BETWEEN :from AND :to ORDER BY startedAt ASC")
    abstract fun observeSessionsWithSetsBetween(userId: Long, from: LocalDate, to: LocalDate): Flow<List<SessionWithSets>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE userId = :userId AND date BETWEEN :from AND :to ORDER BY startedAt ASC")
    abstract suspend fun getSessionsWithSetsBetween(userId: Long, from: LocalDate, to: LocalDate): List<SessionWithSets>

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId AND userId = :userId")
    abstract suspend fun deleteSessionById(userId: Long, sessionId: Long)

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId AND userId = :userId")
    abstract fun observeSession(userId: Long, sessionId: Long): Flow<WorkoutSession?>

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId AND userId = :userId")
    abstract suspend fun getSession(userId: Long, sessionId: Long): WorkoutSession?

    /** The last workout of a day; text logging adds new sets to it. */
    @Query("SELECT * FROM workout_sessions WHERE userId = :userId AND date = :date ORDER BY startedAt DESC LIMIT 1")
    abstract fun observeLatestSessionOn(userId: Long, date: LocalDate): Flow<WorkoutSession?>

    @Query("SELECT * FROM workout_sessions WHERE userId = :userId AND date = :date ORDER BY startedAt DESC LIMIT 1")
    abstract suspend fun getLatestSessionOn(userId: Long, date: LocalDate): WorkoutSession?

    /** The most recent workout before [date], for the "Last time: …" line of the workout reminder. */
    @Query("SELECT * FROM workout_sessions WHERE userId = :userId AND date < :date ORDER BY date DESC, startedAt DESC LIMIT 1")
    abstract suspend fun getLastSessionBefore(userId: Long, date: LocalDate): WorkoutSession?

    @Query("UPDATE workout_sessions SET finishedAt = :finishedAt WHERE id = :sessionId AND userId = :userId")
    abstract suspend fun setFinishedAt(userId: Long, sessionId: Long, finishedAt: Instant)

    /** Deletes the session only when its last set is gone. */
    @Query(
        """
        DELETE FROM workout_sessions
        WHERE id = :sessionId AND userId = :userId
          AND NOT EXISTS (SELECT 1 FROM workout_sets WHERE sessionId = :sessionId)
        """,
    )
    abstract suspend fun deleteSessionIfEmpty(userId: Long, sessionId: Long)

    /** All working sets with their session start time; used to mark personal records. */
    @Query(
        """
        SELECT ws.sessionId AS sessionId, ws.exerciseId AS exerciseId, ws.weightKg AS weightKg, s.startedAt AS startedAt
        FROM workout_sets ws
        INNER JOIN workout_sessions s ON s.id = ws.sessionId
        WHERE ws.isWarmup = 0 AND s.userId = :userId
        """,
    )
    abstract fun observeWorkingSetHistory(userId: Long): Flow<List<SetHistoryPoint>>

    @Query(
        """
        SELECT s.*,
               COUNT(ws.id) AS setCount,
               COUNT(DISTINCT ws.exerciseId) AS exerciseCount,
               COALESCE(SUM(ws.weightKg * ws.reps), 0) AS totalVolumeKg
        FROM workout_sessions s
        LEFT JOIN workout_sets ws ON ws.sessionId = s.id AND ws.isWarmup = 0
        WHERE s.userId = :userId AND s.finishedAt IS NOT NULL
        GROUP BY s.id
        ORDER BY s.startedAt DESC
        """,
    )
    abstract fun observeHistory(userId: Long): Flow<List<WorkoutSessionSummary>>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE userId = :userId AND finishedAt IS NOT NULL AND date BETWEEN :from AND :to")
    abstract suspend fun countFinishedBetween(userId: Long, from: LocalDate, to: LocalDate): Int

    // ---- Sets ----

    @Insert
    abstract suspend fun insertSet(set: WorkoutSet): Long

    @Insert
    abstract suspend fun insertSets(sets: List<WorkoutSet>)

    @Update
    abstract suspend fun updateSet(set: WorkoutSet)

    @Delete
    abstract suspend fun deleteSet(set: WorkoutSet)

    @Query("SELECT * FROM workout_sets WHERE sessionId = :sessionId ORDER BY completedAt ASC")
    abstract suspend fun getSetsOfSession(sessionId: Long): List<WorkoutSet>

    /** Edits a set; does nothing if the set belongs to another user. */
    @Query(
        """
        UPDATE workout_sets SET weightKg = :weightKg, reps = :reps
        WHERE id = :setId AND sessionId IN (SELECT id FROM workout_sessions WHERE userId = :userId)
        """,
    )
    abstract suspend fun updateSetValues(userId: Long, setId: Long, weightKg: Double, reps: Int)

    /** Edits a cardio bout; does nothing if the set belongs to another user. */
    @Query(
        """
        UPDATE workout_sets SET durationMin = :durationMin, distanceKm = :distanceKm
        WHERE id = :setId AND sessionId IN (SELECT id FROM workout_sessions WHERE userId = :userId)
        """,
    )
    abstract suspend fun updateCardioValues(userId: Long, setId: Long, durationMin: Double, distanceKm: Double?)

    @Query(
        """
        SELECT sessionId FROM workout_sets
        WHERE id = :setId AND sessionId IN (SELECT id FROM workout_sessions WHERE userId = :userId)
        """,
    )
    abstract suspend fun getSessionIdOfSet(userId: Long, setId: Long): Long?

    @Query(
        """
        DELETE FROM workout_sets
        WHERE id = :setId AND sessionId IN (SELECT id FROM workout_sessions WHERE userId = :userId)
        """,
    )
    abstract suspend fun deleteSetForUser(userId: Long, setId: Long)

    /** Deletes one set, and the whole workout if that was its last set. */
    @Transaction
    open suspend fun deleteSetAndEmptySession(userId: Long, setId: Long) {
        val sessionId = getSessionIdOfSet(userId, setId) ?: return
        deleteSetForUser(userId, setId)
        deleteSessionIfEmpty(userId, sessionId)
    }

    /**
     * Working sets of [exerciseId] from the most recent finished session that included it,
     * ignoring [excludeSessionId] (the workout in progress; pass -1 to ignore nothing).
     * Shown as "last time" on the Active workout screen and used by the "add weight" rule.
     */
    @Query(
        """
        SELECT * FROM workout_sets
        WHERE exerciseId = :exerciseId AND isWarmup = 0 AND sessionId = (
            SELECT s.id FROM workout_sessions s
            INNER JOIN workout_sets ws ON ws.sessionId = s.id
            WHERE ws.exerciseId = :exerciseId
              AND s.userId = :userId
              AND s.finishedAt IS NOT NULL
              AND s.id != :excludeSessionId
            ORDER BY s.startedAt DESC
            LIMIT 1
        )
        ORDER BY setNumber ASC
        """,
    )
    abstract suspend fun getLastSessionSets(userId: Long, exerciseId: Long, excludeSessionId: Long): List<WorkoutSet>

    @Transaction
    open suspend fun insertSessionWithSets(session: WorkoutSession, sets: List<WorkoutSet>): Long {
        val sessionId = insertSession(session)
        insertSets(sets.map { it.copy(sessionId = sessionId) })
        return sessionId
    }

    // ---- Progress ----

    /** Strength chart: one point per finished session (Epley e1RM = weight × (1 + reps / 30)). */
    @Query(
        """
        SELECT s.id AS sessionId,
               s.date AS date,
               MAX(ws.weightKg) AS topWeightKg,
               MAX(ws.weightKg * (1 + ws.reps / 30.0)) AS bestEstimated1RmKg,
               SUM(ws.weightKg * ws.reps) AS totalVolumeKg,
               SUM(ws.reps) AS totalReps
        FROM workout_sets ws
        INNER JOIN workout_sessions s ON s.id = ws.sessionId
        WHERE s.userId = :userId AND ws.exerciseId = :exerciseId AND ws.isWarmup = 0 AND s.finishedAt IS NOT NULL
        GROUP BY s.id
        ORDER BY s.startedAt ASC
        """,
    )
    abstract fun observeExerciseProgress(userId: Long, exerciseId: Long): Flow<List<ExerciseProgressPoint>>

    @Query(
        """
        SELECT e.id AS exerciseId,
               e.name AS exerciseName,
               MAX(ws.weightKg) AS maxWeightKg,
               MAX(ws.weightKg * (1 + ws.reps / 30.0)) AS bestEstimated1RmKg,
               COUNT(DISTINCT ws.sessionId) AS sessionCount
        FROM workout_sets ws
        INNER JOIN exercises e ON e.id = ws.exerciseId
        INNER JOIN workout_sessions s ON s.id = ws.sessionId
        WHERE s.userId = :userId AND ws.isWarmup = 0 AND s.finishedAt IS NOT NULL
        GROUP BY e.id
        ORDER BY e.name COLLATE NOCASE ASC
        """,
    )
    abstract fun observePersonalRecords(userId: Long): Flow<List<PersonalRecord>>
}
