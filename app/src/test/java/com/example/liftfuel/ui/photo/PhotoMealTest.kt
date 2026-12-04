package com.example.liftfuel.ui.photo

import com.example.liftfuel.data.local.entity.Confidence
import com.example.liftfuel.data.local.entity.FoodSource
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.PhotoAnalysis
import com.example.liftfuel.data.local.entity.PhotoAnalysisItem
import com.example.liftfuel.data.local.entity.PhotoStatus
import com.example.liftfuel.data.local.model.PhotoAnalysisWithItems
import com.example.liftfuel.domain.photo.DetectedFood
import com.example.liftfuel.domain.photo.FakeMealPhotoAnalyzer
import com.example.liftfuel.domain.photo.withGrams
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class PhotoMealTest {

    private val day = LocalDate.of(2026, 12, 3)

    @Test
    fun portionChangeScalesNutrition() {
        val rice = DetectedFood("Rice", 180.0, 234.0, 4.9, 50.4, 0.5, Confidence.MEDIUM)
        val half = rice.withGrams(90.0)
        assertEquals(117.0, half.kcal, 0.0)
        assertEquals(25.2, half.carbsG, 0.0)
        assertEquals(2.5, half.proteinG, 0.05)
        assertEquals(90.0, half.grams, 0.0)
    }

    @Test
    fun demoAnalyzerIsStableAndSpeaksTheAppLanguage() = runBlocking<Unit> {
        val analyzer = FakeMealPhotoAnalyzer(delayMs = 0)
        val photo = ByteArray(64) { it.toByte() }
        val english = analyzer.analyze(photo, "en")
        val again = analyzer.analyze(photo, "en")
        assertEquals(english, again)
        assertEquals(FakeMealPhotoAnalyzer.MODEL_NAME, english.modelName)
        val ukrainian = analyzer.analyze(photo, "uk")
        assertEquals(english.items.map { it.kcal }, ukrainian.items.map { it.kcal })
        assertNotEquals(english.items.map { it.name }, ukrainian.items.map { it.name })
        assertTrue(english.items.all { it.grams > 0 && it.kcal > 0 })
    }

    @Test
    fun reviewStateTotalsAndSaving() {
        val base = PhotoMealUiState(analysisId = 1, date = day, mealType = MealType.LUNCH)
        val analysis = PhotoAnalysis(
            id = 1, userId = 1, photoUri = "/photos/a.jpg", date = day, mealType = MealType.LUNCH,
            status = PhotoStatus.READY, modelName = FakeMealPhotoAnalyzer.MODEL_NAME, createdAt = Instant.EPOCH,
        )
        fun item(id: Long, kcal: Double, position: Int) = PhotoAnalysisItem(
            id = id, analysisId = 1, detectedName = "f$id", estimatedGrams = 100.0, nutritionSource = FoodSource.AI_ESTIMATE,
            kcal = kcal, proteinG = 10.0, carbsG = 20.0, fatG = 5.0, confidence = Confidence.HIGH, position = position,
        )
        val state = buildPhotoMealUiState(base, PhotoAnalysisWithItems(analysis, listOf(item(2, 300.0, 1), item(1, 200.0, 0))))
        assertEquals(listOf(1L, 2L), state.items.map { it.id })
        assertEquals(500.0, state.totals.kcal, 0.0)
        assertEquals(20.0, state.totals.proteinG, 0.0)
        assertTrue(state.isDemoResult)
        assertTrue(state.canSave)
        assertFalse(state.canRetry)

        val waiting = buildPhotoMealUiState(base, PhotoAnalysisWithItems(analysis.copy(status = PhotoStatus.PENDING), emptyList()))
        assertFalse(waiting.canSave)
        assertTrue(waiting.canRetry)
        assertTrue(PhotoMealUiState(date = day, mealType = MealType.LUNCH).choosing)
    }
}
