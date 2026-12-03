package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.EntrySource
import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealEntry
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.nutritionFor
import com.example.liftfuel.data.local.model.DailyNutrition
import com.example.liftfuel.data.local.model.Nutrition
import com.example.liftfuel.data.remote.Barcodes
import com.example.liftfuel.data.remote.OpenFoodFactsParser
import com.example.liftfuel.data.remote.ProductSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate
import kotlin.math.roundToInt

sealed interface BarcodeResult {
    data class Found(val food: Food) : BarcodeResult
    data object NotFound : BarcodeResult
    /** No internet, or Open Food Facts didn't answer. */
    data object Unavailable : BarcodeResult
}

/** One user's food diary, plus search and barcode lookup in the shared food table. */
class DiaryRepository(
    private val db: LiftFuelDatabase,
    private val products: ProductSource,
    /** Prefer Ukrainian product names when the app runs in Ukrainian. */
    private val preferUkrainian: () -> Boolean,
    private val clock: Clock,
) {
    fun observeEntries(userId: Long, date: LocalDate): Flow<List<MealEntry>> =
        db.mealEntryDao().observeForDate(userId, date)

    fun observeTotals(userId: Long, date: LocalDate): Flow<Nutrition> =
        db.mealEntryDao().observeTotalsForDate(userId, date)

    fun observeDailyTotals(userId: Long, from: LocalDate, to: LocalDate): Flow<List<DailyNutrition>> =
        db.mealEntryDao().observeDailyTotals(userId, from, to)

    fun searchFoods(query: String, limit: Int = 40): Flow<List<Food>> = db.foodDao().search(query.trim(), limit)

    fun observeRecentFoods(userId: Long, limit: Int = 20): Flow<List<Food>> =
        db.foodDao().observeRecentForUser(userId, limit)

    /**
     * Barcode → food. The local table first (built-in foods and everything found before, so a
     * product scanned once works offline), then Open Food Facts; a found product is saved locally.
     */
    suspend fun findByBarcode(raw: String): BarcodeResult {
        val code = Barcodes.normalize(raw) ?: return BarcodeResult.NotFound
        db.foodDao().findByBarcode(code)?.let { return BarcodeResult.Found(it) }
        for (candidate in Barcodes.lookupCandidates(code)) {
            val json = try {
                products.fetchProduct(candidate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return BarcodeResult.Unavailable
            } ?: continue
            val food = runCatching { OpenFoodFactsParser.parse(json, code, preferUkrainian(), clock.instant()) }.getOrNull() ?: continue
            val id = runCatching { db.foodDao().insert(food) }.getOrNull()
            val saved = if (id != null) food.copy(id = id) else db.foodDao().findByBarcode(code)
            return if (saved != null) BarcodeResult.Found(saved) else BarcodeResult.NotFound
        }
        return BarcodeResult.NotFound
    }

    /** Logs [grams] of [food]; name and nutrition are copied so later edits never change history. */
    suspend fun addFood(
        userId: Long,
        food: Food,
        grams: Double,
        mealType: MealType,
        date: LocalDate,
        source: EntrySource = EntrySource.SEARCH,
    ): Long {
        val nutrition = food.nutritionFor(grams)
        return db.mealEntryDao().insert(
            MealEntry(
                userId = userId,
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
                loggedAt = clock.instant(),
            ),
        )
    }

    suspend fun deleteEntry(userId: Long, id: Long) = db.mealEntryDao().delete(userId, id)

    private fun Double.round1(): Double = (this * 10).roundToInt() / 10.0
}
