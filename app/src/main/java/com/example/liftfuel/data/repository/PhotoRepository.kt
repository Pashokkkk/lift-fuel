package com.example.liftfuel.data.repository

import androidx.room.withTransaction
import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.EntrySource
import com.example.liftfuel.data.local.entity.FoodSource
import com.example.liftfuel.data.local.entity.MealEntry
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.PhotoAnalysis
import com.example.liftfuel.data.local.entity.PhotoAnalysisItem
import com.example.liftfuel.data.local.entity.PhotoStatus
import com.example.liftfuel.data.local.model.PhotoAnalysisWithItems
import com.example.liftfuel.data.photo.PhotoStore
import com.example.liftfuel.domain.photo.AnalyzerUnavailableException
import com.example.liftfuel.domain.photo.DetectedFood
import com.example.liftfuel.domain.photo.FakeMealPhotoAnalyzer
import com.example.liftfuel.domain.photo.MealPhotoAnalyzer
import com.example.liftfuel.domain.photo.withGrams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate

/**
 * Meal photos: import → AI analysis → the user checks the foods → saved to the diary.
 * A photo taken without a connection stays PENDING and is sent again later (the table is the queue).
 */
class PhotoRepository(
    private val db: LiftFuelDatabase,
    private val analyzer: MealPhotoAnalyzer,
    private val store: PhotoStore,
    /** "uk" or "en", for the food names the AI returns. */
    private val language: () -> String,
    private val clock: Clock,
    /** Writes analysis problems to Logcat (tag LiftFuel); a no-op in unit tests. */
    private val log: (message: String, error: Throwable) -> Unit = { _, _ -> },
) {
    private val dao get() = db.photoAnalysisDao()

    /** True when no Gemini key is configured and the offline demo analyzer answers. */
    val usesDemoAnalyzer: Boolean get() = analyzer is FakeMealPhotoAnalyzer

    fun observeUnsaved(userId: Long): Flow<List<PhotoAnalysis>> = dao.observeUnsaved(userId)

    fun observe(userId: Long, id: Long): Flow<PhotoAnalysisWithItems?> =
        dao.observeWithItems(id).map { it?.takeIf { found -> found.analysis.userId == userId } }

    /** Saves the photo and creates its record (status ANALYZING); call [analyze] next. */
    suspend fun importPhoto(userId: Long, uri: String, date: LocalDate, mealType: MealType): Long? {
        val path = store.importImage(uri) ?: return null
        return dao.insert(
            PhotoAnalysis(
                userId = userId,
                photoUri = path,
                date = date,
                mealType = mealType,
                status = PhotoStatus.ANALYZING,
                createdAt = clock.instant(),
            ),
        )
    }

    /** Sends the photo to the analyzer: READY with items, PENDING without a connection, FAILED otherwise. */
    suspend fun analyze(userId: Long, id: Long) {
        val photo = dao.getById(id)?.takeIf { it.userId == userId && it.status != PhotoStatus.SAVED } ?: return
        dao.update(photo.copy(status = PhotoStatus.ANALYZING, errorMessage = null))
        val bytes = store.read(photo.photoUri)
        if (bytes == null) {
            dao.update(photo.copy(status = PhotoStatus.FAILED, attempts = photo.attempts + 1, errorMessage = "photo file is missing"))
            return
        }
        try {
            val result = analyzer.analyze(bytes, language())
            db.withTransaction {
                dao.replaceItems(id, result.items.map { it.toItem(id) })
                dao.update(
                    photo.copy(
                        status = PhotoStatus.READY,
                        attempts = photo.attempts + 1,
                        overallConfidence = result.overallConfidence,
                        notes = result.notes,
                        modelName = result.modelName,
                        errorMessage = null,
                        analyzedAt = clock.instant(),
                    ),
                )
            }
        } catch (e: CancellationException) {
            // Interrupted (e.g. the app closed): leave it for the next retry.
            withContext(NonCancellable) { dao.update(photo.copy(status = PhotoStatus.PENDING)) }
            throw e
        } catch (e: AnalyzerUnavailableException) {
            log("Meal photo $id: analysis postponed (${e.message})", e)
            dao.update(photo.copy(status = PhotoStatus.PENDING, attempts = photo.attempts + 1, errorMessage = e.message))
        } catch (e: Exception) {
            log("Meal photo $id: analysis failed", e)
            dao.update(photo.copy(status = PhotoStatus.FAILED, attempts = photo.attempts + 1, errorMessage = e.message ?: e.javaClass.simpleName))
        }
    }

    /** Sends every waiting photo again (called when the app opens). */
    suspend fun retryWaiting(userId: Long) {
        dao.getWaiting(userId).forEach { analyze(userId, it.id) }
    }

    /** New name or portion; calories and macros follow the portion. */
    suspend fun updateItem(userId: Long, itemId: Long, name: String, grams: Double) {
        val item = ownedItem(userId, itemId) ?: return
        val scaled = item.toDetected().withGrams(grams)
        dao.updateItem(
            item.copy(
                detectedName = name.trim().ifEmpty { item.detectedName },
                estimatedGrams = scaled.grams,
                kcal = scaled.kcal,
                proteinG = scaled.proteinG,
                carbsG = scaled.carbsG,
                fatG = scaled.fatG,
            ),
        )
    }

    suspend fun deleteItem(userId: Long, itemId: Long) {
        ownedItem(userId, itemId) ?: return
        dao.deleteItemById(itemId)
    }

    /** Writes every food as a diary entry (marked as an estimate) and closes the photo. Returns how many. */
    suspend fun saveToDiary(userId: Long, id: Long, date: LocalDate, mealType: MealType): Int = db.withTransaction {
        val photo = dao.getWithItems(id)?.takeIf { it.analysis.userId == userId && it.analysis.status == PhotoStatus.READY }
            ?: return@withTransaction 0
        val now = clock.instant()
        val entries = photo.items.sortedBy { it.position }.map { item ->
            MealEntry(
                userId = userId,
                date = date,
                mealType = mealType,
                foodId = item.matchedFoodId,
                foodName = item.detectedName,
                grams = item.estimatedGrams,
                kcal = item.kcal,
                proteinG = item.proteinG,
                carbsG = item.carbsG,
                fatG = item.fatG,
                source = EntrySource.PHOTO,
                photoAnalysisId = id,
                isEstimate = true,
                confidence = item.confidence,
                loggedAt = now,
            )
        }
        if (entries.isEmpty()) return@withTransaction 0
        db.mealEntryDao().insertAll(entries)
        dao.update(photo.analysis.copy(status = PhotoStatus.SAVED, date = date, mealType = mealType))
        entries.size
    }

    /** Deletes the photo file and its record. */
    suspend fun discard(userId: Long, id: Long) {
        val photo = dao.getById(id)?.takeIf { it.userId == userId } ?: return
        dao.delete(userId, id)
        store.delete(photo.photoUri)
    }

    private suspend fun ownedItem(userId: Long, itemId: Long): PhotoAnalysisItem? {
        val item = dao.getItem(itemId) ?: return null
        val photo = dao.getById(item.analysisId) ?: return null
        return item.takeIf { photo.userId == userId && photo.status != PhotoStatus.SAVED }
    }

    private fun DetectedFood.toItem(analysisId: Long) = PhotoAnalysisItem(
        analysisId = analysisId,
        detectedName = name,
        estimatedGrams = grams,
        matchedFoodId = null,
        nutritionSource = FoodSource.AI_ESTIMATE,
        kcal = kcal,
        proteinG = proteinG,
        carbsG = carbsG,
        fatG = fatG,
        confidence = confidence,
        position = 0,
    )

    private fun PhotoAnalysisItem.toDetected() =
        DetectedFood(detectedName, estimatedGrams, kcal, proteinG, carbsG, fatG, confidence)
}
