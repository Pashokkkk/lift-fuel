package com.example.liftfuel.ui.photo

import com.example.liftfuel.data.local.entity.Confidence
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.PhotoAnalysis
import com.example.liftfuel.data.local.entity.PhotoStatus
import com.example.liftfuel.data.local.model.Nutrition
import com.example.liftfuel.data.local.model.PhotoAnalysisWithItems
import com.example.liftfuel.domain.photo.FakeMealPhotoAnalyzer
import java.time.LocalDate

data class PhotoItemUi(
    val id: Long,
    val name: String,
    val grams: Double,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val confidence: Confidence,
)

/** The meal photo sheet: choose a photo, then check what the AI found. */
data class PhotoMealUiState(
    val analysisId: Long? = null,
    /** Copying and shrinking the picked image. */
    val isImporting: Boolean = false,
    /** The picked image couldn't be read, or there is no camera app. */
    val importFailed: Boolean = false,
    val photoPath: String? = null,
    val status: PhotoStatus? = null,
    val items: List<PhotoItemUi> = emptyList(),
    val totals: Nutrition = Nutrition(0.0, 0.0, 0.0, 0.0, 0.0),
    val overallConfidence: Confidence? = null,
    val notes: String? = null,
    val errorMessage: String? = null,
    /** The result came from the offline demo analyzer, not Gemini. */
    val isDemoResult: Boolean = false,
    /** No Gemini key configured: new photos get the demo analysis. */
    val demoAnalyzer: Boolean = false,
    val date: LocalDate,
    val mealType: MealType,
    val isSaving: Boolean = false,
) {
    /** Nothing picked yet: show the camera / gallery choice. */
    val choosing: Boolean get() = analysisId == null && !isImporting
    val canSave: Boolean get() = status == PhotoStatus.READY && items.isNotEmpty() && !isSaving
    val canRetry: Boolean get() = status == PhotoStatus.PENDING || status == PhotoStatus.FAILED
    /** Gemini was reached but was overloaded, too slow or out of quota (the internet itself works). */
    val serverBusy: Boolean get() = errorMessage?.startsWith("Gemini ") == true
}

/** A photo on the Today screen that still needs the user (waiting, failed or ready to check). */
data class WaitingPhotoUi(val id: Long, val status: PhotoStatus, val mealType: MealType, val date: LocalDate)

fun buildPhotoMealUiState(
    base: PhotoMealUiState,
    photo: PhotoAnalysisWithItems?,
): PhotoMealUiState {
    if (photo == null) return base.copy(photoPath = null, status = null, items = emptyList(), totals = Nutrition(0.0, 0.0, 0.0, 0.0, 0.0))
    val items = photo.items.sortedBy { it.position }.map {
        PhotoItemUi(it.id, it.detectedName, it.estimatedGrams, it.kcal, it.proteinG, it.carbsG, it.fatG, it.confidence)
    }
    val analysis = photo.analysis
    return base.copy(
        photoPath = analysis.photoUri,
        status = analysis.status,
        items = items,
        totals = Nutrition(
            kcal = items.sumOf { it.kcal },
            proteinG = items.sumOf { it.proteinG },
            carbsG = items.sumOf { it.carbsG },
            fatG = items.sumOf { it.fatG },
            fiberG = 0.0,
        ),
        overallConfidence = analysis.overallConfidence,
        notes = analysis.notes,
        errorMessage = analysis.errorMessage,
        isDemoResult = analysis.modelName == FakeMealPhotoAnalyzer.MODEL_NAME,
    )
}

fun List<PhotoAnalysis>.toWaitingUi(): List<WaitingPhotoUi> = map { WaitingPhotoUi(it.id, it.status, it.mealType, it.date) }
