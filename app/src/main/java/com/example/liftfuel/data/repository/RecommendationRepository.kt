package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.Recommendation
import com.example.liftfuel.data.local.entity.RecommendationStatus
import com.example.liftfuel.data.local.entity.RecommendationType
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import kotlin.math.roundToInt

/** Tips shown on the Today screen and what happens when the user accepts or hides one. */
class RecommendationRepository(
    private val db: LiftFuelDatabase,
    private val profileRepository: ProfileRepository,
    private val clock: Clock,
) {
    fun observeActive(): Flow<List<Recommendation>> = db.recommendationDao().observeActive()

    /** "Apply": a calorie tip changes the daily target; other tips are just marked as done. */
    suspend fun apply(id: Long) {
        val tip = db.recommendationDao().getById(id) ?: return
        if (tip.type == RecommendationType.CALORIE_ADJUSTMENT) {
            tip.suggestedValue?.let { profileRepository.adjustCalories(it.roundToInt()) }
        }
        db.recommendationDao().setStatus(id, RecommendationStatus.APPLIED, clock.instant())
    }

    suspend fun dismiss(id: Long) {
        db.recommendationDao().setStatus(id, RecommendationStatus.DISMISSED, clock.instant())
    }
}
