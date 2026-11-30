package com.example.liftfuel.ui.common

import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.data.local.entity.dailyCalorieTarget
import com.example.liftfuel.domain.NutritionCalculator
import java.time.LocalTime

/** Everything the UI compares the day's food against. */
data class DailyTargets(
    val kcal: Int,
    val proteinG: Int,
    val fatG: Int,
    val carbsG: Int,
    val fiberG: Int,
)

fun UserProfile.toDailyTargets(): DailyTargets = DailyTargets(
    kcal = dailyCalorieTarget,
    proteinG = proteinTargetG,
    fatG = fatTargetG,
    carbsG = carbsTargetG,
    fiberG = NutritionCalculator.fiberTargetG(dailyCalorieTarget),
)

/** Meal type that fits the time of day; the default on the Add food sheet. */
fun mealTypeFor(time: LocalTime): MealType = when (time.hour) {
    in 0..10 -> MealType.BREAKFAST
    in 11..14 -> MealType.LUNCH
    in 15..17 -> MealType.SNACK
    in 18..21 -> MealType.DINNER
    else -> MealType.SNACK
}
