package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.data.local.model.SetHistoryPoint
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Workout sessions, sets and the history needed for personal records. */
class WorkoutRepository(private val db: LiftFuelDatabase) {

    fun observeSessionsBetween(from: LocalDate, to: LocalDate): Flow<List<SessionWithSets>> =
        db.workoutDao().observeSessionsWithSetsBetween(from, to)

    fun observeWorkingSetHistory(): Flow<List<SetHistoryPoint>> = db.workoutDao().observeWorkingSetHistory()

    suspend fun deleteSession(sessionId: Long) = db.workoutDao().deleteSessionById(sessionId)
}
