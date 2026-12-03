package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.ActivityLevel
import com.example.liftfuel.data.local.entity.Goal
import com.example.liftfuel.data.local.entity.Sex
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.data.local.entity.WeightEntry
import com.example.liftfuel.data.local.entity.ageOn
import com.example.liftfuel.domain.NutritionCalculator
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate

/** A user's profile, goals and body weight. */
class ProfileRepository(
    private val db: LiftFuelDatabase,
    private val clock: Clock,
) {
    fun observeProfile(userId: Long): Flow<UserProfile?> = db.userProfileDao().observe(userId)

    fun observeLatestWeight(userId: Long): Flow<WeightEntry?> = db.weightDao().observeLatest(userId)

    fun observeWeightsBetween(userId: Long, from: LocalDate, to: LocalDate): Flow<List<WeightEntry>> =
        db.weightDao().observeBetween(userId, from, to)

    /** Onboarding: saves the profile with calculated targets and the first weigh-in. */
    suspend fun createProfile(
        userId: Long,
        name: String,
        sex: Sex,
        birthDate: LocalDate,
        heightCm: Double,
        weightKg: Double,
        activityLevel: ActivityLevel,
        goal: Goal,
        targetWeightKg: Double?,
    ) {
        val today = LocalDate.now(clock)
        val now = clock.instant()
        val targets = NutritionCalculator.targets(sex, weightKg, heightCm, birthDate.until(today).years, activityLevel, goal)
        db.userProfileDao().upsert(
            UserProfile(
                userId = userId,
                name = name.trim(),
                sex = sex,
                birthDate = birthDate,
                heightCm = heightCm,
                activityLevel = activityLevel,
                goal = goal,
                targetWeightKg = targetWeightKg,
                baseCalorieTarget = targets.calories,
                proteinTargetG = targets.proteinG,
                carbsTargetG = targets.carbsG,
                fatTargetG = targets.fatG,
                createdAt = now,
                updatedAt = now,
            ),
        )
        logWeight(userId, weightKg, today)
    }

    /** One weigh-in per day: logging again today replaces the earlier value. */
    suspend fun logWeight(userId: Long, weightKg: Double, date: LocalDate = LocalDate.now(clock)) {
        db.weightDao().insertOrReplace(
            WeightEntry(userId = userId, date = date, weightKg = weightKg, createdAt = clock.instant()),
        )
    }

    /**
     * Recomputes calorie and macro targets from the latest weight and current age
     * (e.g. after losing a few kilos). Accepted calorie tips are kept.
     */
    suspend fun recalculateTargets(userId: Long) {
        val profile = db.userProfileDao().get(userId) ?: return
        val weightKg = db.weightDao().getLatest(userId)?.weightKg ?: return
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
    suspend fun adjustCalories(userId: Long, deltaKcal: Int) {
        val profile = db.userProfileDao().get(userId) ?: return
        db.userProfileDao().setCalorieAdjustment(userId, profile.calorieAdjustment + deltaKcal, clock.instant())
    }
}
