package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.data.local.entity.WeightEntry
import com.example.liftfuel.data.local.entity.ageOn
import com.example.liftfuel.domain.NutritionCalculator
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate

/** The user's profile, goals and body weight. */
class ProfileRepository(
    private val db: LiftFuelDatabase,
    private val clock: Clock,
) {
    fun observeProfile(): Flow<UserProfile?> = db.userProfileDao().observe()

    fun observeLatestWeight(): Flow<WeightEntry?> = db.weightDao().observeLatest()

    fun observeWeightsBetween(from: LocalDate, to: LocalDate): Flow<List<WeightEntry>> =
        db.weightDao().observeBetween(from, to)

    /**
     * Recomputes calorie and macro targets from the latest weight and current age
     * (e.g. after losing a few kilos). Accepted calorie tips are kept.
     */
    suspend fun recalculateTargets() {
        val profile = db.userProfileDao().get() ?: return
        val weightKg = db.weightDao().getLatest()?.weightKg ?: return
        val targets = NutritionCalculator.targets(
            sex = profile.sex,
            weightKg = weightKg,
            heightCm = profile.heightCm,
            ageYears = profile.ageOn(LocalDate.now(clock)),
            activityLevel = profile.activityLevel,
            goal = profile.goal,
        )
        db.userProfileDao().upsert(
            profile.copy(
                baseCalorieTarget = targets.calories,
                proteinTargetG = targets.proteinG,
                carbsTargetG = targets.carbsG,
                fatTargetG = targets.fatG,
                updatedAt = clock.instant(),
            ),
        )
    }

    /** Adds [deltaKcal] (e.g. -150 from a calorie tip) to the daily target. */
    suspend fun adjustCalories(deltaKcal: Int) {
        val profile = db.userProfileDao().get() ?: return
        db.userProfileDao().setCalorieAdjustment(profile.calorieAdjustment + deltaKcal, clock.instant())
    }
}
