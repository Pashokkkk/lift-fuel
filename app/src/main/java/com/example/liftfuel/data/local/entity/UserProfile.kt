package com.example.liftfuel.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.Period

/**
 * Body data and goals of one user (created on the onboarding screen right after registration).
 * Current body weight is not stored here: it is the latest [WeightEntry].
 */
@Entity(
    tableName = "user_profile",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class UserProfile(
    @PrimaryKey val userId: Long,
    val name: String,
    val sex: Sex,
    val birthDate: LocalDate,
    val heightCm: Double,
    val activityLevel: ActivityLevel,
    val goal: Goal,
    val targetWeightKg: Double?,
    /** Mifflin-St Jeor TDEE plus the goal offset, before any accepted calorie tips. */
    val baseCalorieTarget: Int,
    /** Sum of calorie-adjustment tips the user accepted, e.g. -150. */
    val calorieAdjustment: Int = 0,
    val proteinTargetG: Int,
    val carbsTargetG: Int,
    val fatTargetG: Int,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** The calorie target shown on the Today screen. */
val UserProfile.dailyCalorieTarget: Int
    get() = baseCalorieTarget + calorieAdjustment

fun UserProfile.ageOn(date: LocalDate): Int = Period.between(birthDate, date).years
