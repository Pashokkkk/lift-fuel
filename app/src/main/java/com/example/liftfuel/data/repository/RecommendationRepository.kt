package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.Recommendation
import com.example.liftfuel.data.local.entity.RecommendationStatus
import com.example.liftfuel.data.local.entity.RecommendationType
import com.example.liftfuel.domain.recommendation.RecommendationEngine
import com.example.liftfuel.domain.recommendation.TipInputs
import com.example.liftfuel.domain.recommendation.TipTexts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import kotlin.math.roundToInt

/** Tips shown on the Today screen: created by [RecommendationEngine], accepted or hidden by the user. */
class RecommendationRepository(
    private val db: LiftFuelDatabase,
    private val profileRepository: ProfileRepository,
    private val texts: TipTexts,
    private val clock: Clock,
) {
    private val refreshLock = Mutex()

    fun observeActive(userId: Long): Flow<List<Recommendation>> = db.recommendationDao().observeActive(userId)

    /**
     * Runs the tip rules on the user's latest data: adds new tips and withdraws ones that no
     * longer apply. Called when the app opens and after a workout or weigh-in is saved.
     */
    suspend fun refresh(userId: Long) = refreshLock.withLock {
        val profile = db.userProfileDao().get(userId) ?: return@withLock
        val today = LocalDate.now(clock)
        val now = clock.instant()
        val inputs = TipInputs(
            today = today,
            now = now,
            profile = profile,
            weights = db.weightDao().getBetween(userId, today.minusDays(20), today),
            dailyNutrition = db.mealEntryDao().getDailyTotals(userId, today.minusDays(7), today.minusDays(1)),
            sessions = db.workoutDao().getSessionsWithSetsBetween(userId, today.minusDays(13), today),
            existingTips = db.recommendationDao().getActiveOrCreatedSince(userId, now.minus(Duration.ofDays(14))),
        )
        val result = RecommendationEngine.evaluate(inputs)
        result.expiredIds.forEach { db.recommendationDao().setStatus(it, RecommendationStatus.EXPIRED, now) }
        db.recommendationDao().insertAllIfNew(
            result.newTips.map { draft ->
                val text = texts.textFor(draft)
                Recommendation(
                    userId = userId,
                    type = draft.type,
                    title = text.title,
                    message = text.message,
                    reason = text.reason,
                    suggestedValue = draft.suggestedValue,
                    relatedExerciseId = draft.relatedExerciseId,
                    dedupeKey = draft.dedupeKey,
                    createdAt = now,
                )
            },
        )
    }

    /** "Apply": a calorie tip changes the daily target; other tips are just marked as done. */
    suspend fun apply(userId: Long, id: Long) {
        val tip = db.recommendationDao().getById(id)?.takeIf { it.userId == userId } ?: return
        if (tip.type == RecommendationType.CALORIE_ADJUSTMENT) {
            tip.suggestedValue?.let { profileRepository.adjustCalories(userId, it.roundToInt()) }
        }
        db.recommendationDao().setStatus(id, RecommendationStatus.APPLIED, clock.instant())
    }

    suspend fun dismiss(userId: Long, id: Long) {
        val tip = db.recommendationDao().getById(id)?.takeIf { it.userId == userId } ?: return
        db.recommendationDao().setStatus(tip.id, RecommendationStatus.DISMISSED, clock.instant())
    }
}
