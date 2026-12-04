package com.example.liftfuel.data.repository

import androidx.room.withTransaction
import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.data.local.entity.WorkoutSession
import com.example.liftfuel.data.local.entity.WorkoutSet
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.data.local.model.SetHistoryPoint
import com.example.liftfuel.domain.workout.ParsedSet
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** The sets of one exercise to save (for cardio: one bout with minutes and maybe km). */
data class LoggedExercise(val exerciseId: Long, val sets: List<ParsedSet>)

/** A user's workout sessions, sets and the history needed for personal records. */
class WorkoutRepository(
    private val db: LiftFuelDatabase,
    private val clock: Clock,
) {
    private val dao get() = db.workoutDao()

    fun observeExercises(): Flow<List<Exercise>> = db.exerciseDao().observeAll()

    fun observeSessionsBetween(userId: Long, from: LocalDate, to: LocalDate): Flow<List<SessionWithSets>> =
        dao.observeSessionsWithSetsBetween(userId, from, to)

    fun observeWorkingSetHistory(userId: Long): Flow<List<SetHistoryPoint>> = dao.observeWorkingSetHistory(userId)

    fun observeSession(userId: Long, sessionId: Long): Flow<WorkoutSession?> = dao.observeSession(userId, sessionId)

    fun observeLatestSessionOn(userId: Long, date: LocalDate): Flow<WorkoutSession?> =
        dao.observeLatestSessionOn(userId, date)

    /** Working sets from the last time this exercise was done ("Last time: 80 × 5, 5, 4"). */
    suspend fun lastSets(userId: Long, exerciseId: Long): List<WorkoutSet> =
        dao.getLastSessionSets(userId, exerciseId, excludeSessionId = -1)

    /**
     * Saves logged exercises. They go into [targetSessionId] when given, otherwise into the last
     * workout of [date]; a new session called [newSessionName] is created only if there is none.
     * Returns the session id.
     */
    suspend fun logWorkout(
        userId: Long,
        date: LocalDate,
        exercises: List<LoggedExercise>,
        newSessionName: String,
        targetSessionId: Long? = null,
    ): Long = db.withTransaction {
        val existing = targetSessionId?.let { dao.getSession(userId, it) } ?: dao.getLatestSessionOn(userId, date)
        val earlierSets = existing?.let { dao.getSetsOfSession(it.id) }.orEmpty()

        val now = clock.instant()
        val loggedAt = if (date == LocalDate.now(clock)) now else date.atTime(LocalTime.now(clock)).atZone(clock.zone).toInstant()
        // New sets always come after the ones already in the workout.
        val lastBefore = earlierSets.maxOfOrNull { it.completedAt }
        val start = if (lastBefore != null && !lastBefore.isBefore(loggedAt)) lastBefore.plusSeconds(1) else loggedAt

        val sessionId = existing?.id ?: dao.insertSession(
            WorkoutSession(
                userId = userId,
                templateId = null,
                name = newSessionName,
                date = date,
                startedAt = start,
                finishedAt = start,
            ),
        )

        val nextNumber = earlierSets.groupBy { it.exerciseId }
            .mapValues { (_, sets) -> sets.maxOf { it.setNumber } }
            .toMutableMap()
        var index = 0L
        val rows = exercises.flatMap { logged ->
            logged.sets.map { set ->
                val number = (nextNumber[logged.exerciseId] ?: 0) + 1
                nextNumber[logged.exerciseId] = number
                WorkoutSet(
                    sessionId = sessionId,
                    exerciseId = logged.exerciseId,
                    setNumber = number,
                    weightKg = set.weightKg,
                    reps = set.reps,
                    completedAt = start.plusMillis(index++),
                    durationMin = set.durationMin,
                    distanceKm = set.distanceKm,
                )
            }
        }
        dao.insertSets(rows)
        if (existing != null) {
            val lastNew: Instant = rows.lastOrNull()?.completedAt ?: start
            val finished = existing.finishedAt?.takeIf { it.isAfter(lastNew) } ?: lastNew
            dao.setFinishedAt(userId, sessionId, finished)
        }
        sessionId
    }

    suspend fun updateSet(userId: Long, setId: Long, weightKg: Double, reps: Int) =
        dao.updateSetValues(userId, setId, weightKg, reps)

    suspend fun updateCardio(userId: Long, setId: Long, durationMin: Double, distanceKm: Double?) =
        dao.updateCardioValues(userId, setId, durationMin, distanceKm)

    /** Deletes a set; the workout goes too when it was its last set. */
    suspend fun deleteSet(userId: Long, setId: Long) = dao.deleteSetAndEmptySession(userId, setId)

    suspend fun deleteSession(userId: Long, sessionId: Long) = dao.deleteSessionById(userId, sessionId)
}
