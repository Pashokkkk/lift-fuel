package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.EntrySource
import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealEntry
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.nutritionFor
import com.example.liftfuel.data.local.model.DailyNutrition
import com.example.liftfuel.data.local.model.Nutrition
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate
import kotlin.math.roundToInt

/** Food diary and food search. */
class DiaryRepository(
    private val db: LiftFuelDatabase,
    private val clock: Clock,
) {
    fun observeEntries(date: LocalDate): Flow<List<MealEntry>> = db.mealEntryDao().observeForDate(date)

    fun observeTotals(date: LocalDate): Flow<Nutrition> = db.mealEntryDao().observeTotalsForDate(date)

    fun observeDailyTotals(from: LocalDate, to: LocalDate): Flow<List<DailyNutrition>> =
        db.mealEntryDao().observeDailyTotals(from, to)

    fun searchFoods(query: String, limit: Int = 40): Flow<List<Food>> = db.foodDao().search(query.trim(), limit)

    fun observeRecentFoods(limit: Int = 20): Flow<List<Food>> = db.foodDao().observeRecent(limit)

    /** Logs [grams] of [food]; name and nutrition are copied so later edits never change history. */
    suspend fun addFood(
        food: Food,
        grams: Double,
        mealType: MealType,
        date: LocalDate,
        source: EntrySource = EntrySource.SEARCH,
    ): Long {
        val nutrition = food.nutritionFor(grams)
        val now = clock.instant()
        val id = db.mealEntryDao().insert(
            MealEntry(
                date = date,
                mealType = mealType,
                foodId = food.id,
                foodName = food.name,
                grams = grams,
                kcal = nutrition.kcal.round1(),
                proteinG = nutrition.proteinG.round1(),
                carbsG = nutrition.carbsG.round1(),
                fatG = nutrition.fatG.round1(),
                fiberG = nutrition.fiberG.round1(),
                source = source,
                loggedAt = now,
            ),
        )
        db.foodDao().markUsed(food.id, now)
        return id
    }

    suspend fun deleteEntry(id: Long) = db.mealEntryDao().deleteById(id)

    private fun Double.round1(): Double = (this * 10).roundToInt() / 10.0
}
