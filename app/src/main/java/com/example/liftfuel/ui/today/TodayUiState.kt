package com.example.liftfuel.ui.today

import com.example.liftfuel.data.local.entity.MealEntry
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.Recommendation
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.data.local.entity.nutrition
import com.example.liftfuel.data.local.model.Nutrition
import com.example.liftfuel.ui.common.DailyTargets
import com.example.liftfuel.ui.common.toDailyTargets
import java.time.LocalDate

data class MealGroupUi(
    val mealType: MealType,
    val kcal: Double,
    val entries: List<MealEntry>,
)

data class TodayUiState(
    val isLoading: Boolean = true,
    val date: LocalDate,
    val isToday: Boolean,
    val eaten: Nutrition = Nutrition.ZERO,
    /** Null until the user has a profile (onboarding not done yet). */
    val targets: DailyTargets? = null,
    val meals: List<MealGroupUi> = emptyList(),
    val tips: List<Recommendation> = emptyList(),
) {
    val entryCount: Int get() = meals.sumOf { it.entries.size }

    /** Positive = kcal left today, negative = over the target. */
    val remainingKcal: Int? get() = targets?.let { it.kcal - eaten.kcal.toInt() }
}

/** Pure function, so it can be unit-tested without Android. */
fun buildTodayUiState(
    date: LocalDate,
    today: LocalDate,
    profile: UserProfile?,
    entries: List<MealEntry>,
    tips: List<Recommendation>,
): TodayUiState {
    val meals = MealType.entries.mapNotNull { type ->
        val ofType = entries.filter { it.mealType == type }
        if (ofType.isEmpty()) null else MealGroupUi(type, ofType.sumOf { it.kcal }, ofType)
    }
    return TodayUiState(
        isLoading = false,
        date = date,
        isToday = date == today,
        eaten = entries.fold(Nutrition.ZERO) { total, entry -> total + entry.nutrition },
        targets = profile?.toDailyTargets(),
        meals = meals,
        tips = tips,
    )
}
