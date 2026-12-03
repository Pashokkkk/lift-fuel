package com.example.liftfuel.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.liftfuel.data.local.entity.MealEntry
import com.example.liftfuel.data.local.model.DailyNutrition
import com.example.liftfuel.data.local.model.Nutrition
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface MealEntryDao {

    @Query("SELECT * FROM meal_entries WHERE userId = :userId AND date = :date ORDER BY loggedAt ASC")
    fun observeForDate(userId: Long, date: LocalDate): Flow<List<MealEntry>>

    /** Calorie ring and macro bars on the Today screen. Returns zeros for an empty day. */
    @Query(
        """
        SELECT COALESCE(SUM(kcal), 0) AS kcal,
               COALESCE(SUM(proteinG), 0) AS proteinG,
               COALESCE(SUM(carbsG), 0) AS carbsG,
               COALESCE(SUM(fatG), 0) AS fatG,
               COALESCE(SUM(fiberG), 0) AS fiberG
        FROM meal_entries
        WHERE userId = :userId AND date = :date
        """,
    )
    fun observeTotalsForDate(userId: Long, date: LocalDate): Flow<Nutrition>

    /** One row per day that has entries; days with nothing logged are absent. */
    @Query(
        """
        SELECT date,
               SUM(kcal) AS kcal,
               SUM(proteinG) AS proteinG,
               SUM(carbsG) AS carbsG,
               SUM(fatG) AS fatG,
               SUM(fiberG) AS fiberG,
               COUNT(*) AS entryCount
        FROM meal_entries
        WHERE userId = :userId AND date BETWEEN :from AND :to
        GROUP BY date
        ORDER BY date ASC
        """,
    )
    fun observeDailyTotals(userId: Long, from: LocalDate, to: LocalDate): Flow<List<DailyNutrition>>

    @Query(
        """
        SELECT date,
               SUM(kcal) AS kcal,
               SUM(proteinG) AS proteinG,
               SUM(carbsG) AS carbsG,
               SUM(fatG) AS fatG,
               SUM(fiberG) AS fiberG,
               COUNT(*) AS entryCount
        FROM meal_entries
        WHERE userId = :userId AND date BETWEEN :from AND :to
        GROUP BY date
        ORDER BY date ASC
        """,
    )
    suspend fun getDailyTotals(userId: Long, from: LocalDate, to: LocalDate): List<DailyNutrition>

    @Query("SELECT * FROM meal_entries WHERE id = :id")
    suspend fun getById(id: Long): MealEntry?

    @Insert
    suspend fun insert(entry: MealEntry): Long

    @Insert
    suspend fun insertAll(entries: List<MealEntry>): List<Long>

    @Update
    suspend fun update(entry: MealEntry)

    /** The userId check makes sure nobody can delete another user's entry. */
    @Query("DELETE FROM meal_entries WHERE id = :id AND userId = :userId")
    suspend fun delete(userId: Long, id: Long)
}
