package com.example.liftfuel.ui.stats

import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.data.local.entity.WeightEntry
import com.example.liftfuel.data.local.model.DailyNutrition
import com.example.liftfuel.data.local.model.Nutrition
import com.example.liftfuel.domain.TrendCalculator
import com.example.liftfuel.ui.common.DailyTargets
import com.example.liftfuel.ui.common.toDailyTargets
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

enum class StatsPeriod(val days: Int) { WEEK(7), TWO_WEEKS(14), MONTH(31) }

data class StatsUiState(
    val isLoading: Boolean = true,
    val period: StatsPeriod = StatsPeriod.WEEK,
    val days: List<LocalDate> = emptyList(),
    val kcal: List<Double> = emptyList(),
    val protein: List<Double> = emptyList(),
    val fat: List<Double> = emptyList(),
    val carbs: List<Double> = emptyList(),
    val fiber: List<Double> = emptyList(),
    /** Averages over the days that have at least one entry. */
    val average: Nutrition = Nutrition.ZERO,
    val loggedDays: Int = 0,
    /** Share of logged days within ±10 % of the calorie target. */
    val inTargetPercent: Int = 0,
    val targets: DailyTargets? = null,
    /** One value per day: that day's weigh-in, or null. */
    val weights: List<Double?> = emptyList(),
    /** 7-day moving average of [weights]. */
    val weightTrend: List<Double?> = emptyList(),
    /** Trend at the end of the period minus trend at the start. */
    val weightChangeKg: Double? = null,
)

fun buildStatsUiState(
    period: StatsPeriod,
    today: LocalDate,
    daily: List<DailyNutrition>,
    weightEntries: List<WeightEntry>,
    profile: UserProfile?,
): StatsUiState {
    val days = (period.days - 1 downTo 0).map { today.minusDays(it.toLong()) }
    val byDate = daily.associateBy { it.date }
    val logged = days.mapNotNull { byDate[it] }.filter { it.entryCount > 0 }
    val targets = profile?.toDailyTargets()

    val average = if (logged.isEmpty()) {
        Nutrition.ZERO
    } else {
        Nutrition(
            kcal = logged.map { it.kcal }.average(),
            proteinG = logged.map { it.proteinG }.average(),
            carbsG = logged.map { it.carbsG }.average(),
            fatG = logged.map { it.fatG }.average(),
            fiberG = logged.map { it.fiberG }.average(),
        )
    }
    val inTarget = if (targets == null || logged.isEmpty()) {
        0
    } else {
        (logged.count { abs(it.kcal - targets.kcal) <= targets.kcal * 0.10 } * 100.0 / logged.size).roundToInt()
    }

    val weightByDate = weightEntries.associateBy { it.date }
    val trend = TrendCalculator.movingAverage(weightEntries, days)
    val firstTrend = trend.firstOrNull { it != null }
    val lastTrend = trend.lastOrNull { it != null }

    return StatsUiState(
        isLoading = false,
        period = period,
        days = days,
        kcal = days.map { byDate[it]?.kcal ?: 0.0 },
        protein = days.map { byDate[it]?.proteinG ?: 0.0 },
        fat = days.map { byDate[it]?.fatG ?: 0.0 },
        carbs = days.map { byDate[it]?.carbsG ?: 0.0 },
        fiber = days.map { byDate[it]?.fiberG ?: 0.0 },
        average = average,
        loggedDays = logged.size,
        inTargetPercent = inTarget,
        targets = targets,
        weights = days.map { weightByDate[it]?.weightKg },
        weightTrend = trend,
        weightChangeKg = if (firstTrend != null && lastTrend != null) lastTrend - firstTrend else null,
    )
}
