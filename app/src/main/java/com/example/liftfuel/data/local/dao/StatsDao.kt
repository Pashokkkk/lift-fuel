package com.example.liftfuel.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.example.liftfuel.data.local.model.TableCounts
import kotlinx.coroutines.flow.Flow

@Dao
interface StatsDao {

    /** What is stored for one user (foods and exercises are the shared catalog). */
    @Query(
        """
        SELECT (SELECT COUNT(*) FROM foods) AS foods,
               (SELECT COUNT(*) FROM exercises) AS exercises,
               (SELECT COUNT(*) FROM workout_templates) AS templates,
               (SELECT COUNT(*) FROM weight_entries WHERE userId = :userId) AS weightEntries,
               (SELECT COUNT(*) FROM meal_entries WHERE userId = :userId) AS mealEntries,
               (SELECT COUNT(*) FROM favorite_meals WHERE userId = :userId) AS favoriteMeals,
               (SELECT COUNT(*) FROM photo_analyses WHERE userId = :userId) AS photoAnalyses,
               (SELECT COUNT(*) FROM workout_sessions WHERE userId = :userId) AS workoutSessions,
               (SELECT COUNT(*) FROM workout_sets ws INNER JOIN workout_sessions s ON s.id = ws.sessionId
                    WHERE s.userId = :userId) AS workoutSets,
               (SELECT COUNT(*) FROM recommendations WHERE userId = :userId) AS recommendations,
               (SELECT COUNT(*) FROM reminders WHERE userId = :userId) AS reminders
        """,
    )
    fun observeCounts(userId: Long): Flow<TableCounts>
}
