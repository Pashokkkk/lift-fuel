package com.example.liftfuel.ui.stats

import com.example.liftfuel.data.local.entity.isCardio
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.domain.workout.caloriesBurned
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
    /** Workouts in the period (each workout counts once, even on the same day). */
    val workoutCount: Int = 0,
    /** Strength sets; cardio is in [cardioMinutes] and [cardioKm]. */
    val workoutSets: Int = 0,
    val workoutVolumeKg: Double = 0.0,
    val cardioMinutes: Double = 0.0,
    val cardioKm: Double = 0.0,
    /** One value per day: estimated calories burned in that day's workouts (see WorkoutCalories). */
    val burnedKcal: List<Double> = emptyList(),
    val burnedTotalKcal: Int = 0,
    /** Workouts with sets but no weigh-in to estimate from. */
    val workoutsWithoutEstimate: Int = 0,
) {
    val burnedPerWorkoutKcal: Int? get() = (workoutCount - workoutsWithoutEstimate).takeIf { it > 0 }?.let { burnedTotalKcal / it }
}

fun buildStatsUiState(
    period: StatsPeriod,
    today: LocalDate,
    daily: List<DailyNutrition>,
    weightEntries: List<WeightEntry>,
    profile: UserProfile?,
    sessions: List<SessionWithSets> = emptyList(),
    /** Fallback body weight for workouts before the first weigh-in in [weightEntries]. */
    latestWeightKg: Double? = null,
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

    // Workouts: each one's calories with the weigh-in closest before it (or the latest one).
    val inPeriod = sessions.filter { it.session.date in days.first()..days.last() }
        .map { s -> s to s.sets.filterNot { it.workoutSet.isWarmup } }
        .filter { (_, working) -> working.isNotEmpty() }
    val sortedWeights = weightEntries.sortedBy { it.date }
    val estimates = inPeriod.map { (s, _) ->
        val weight = sortedWeights.lastOrNull { !it.date.isAfter(s.session.date) }?.weightKg ?: latestWeightKg
        s.session.date to s.caloriesBurned(weight)
    }
    val (cardioSets, strengthSets) = inPeriod.flatMap { it.second }.partition { it.exercise.isCardio }
    val burnedByDay = estimates.groupBy({ it.first }, { it.second?.kcal ?: 0 })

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
        workoutCount = inPeriod.size,
        workoutSets = strengthSets.size,
        workoutVolumeKg = strengthSets.sumOf { it.workoutSet.weightKg * it.workoutSet.reps },
        cardioMinutes = cardioSets.sumOf { it.workoutSet.durationMin ?: 0.0 },
        cardioKm = cardioSets.sumOf { it.workoutSet.distanceKm ?: 0.0 },
        burnedKcal = days.map { (burnedByDay[it]?.sum() ?: 0).toDouble() },
        burnedTotalKcal = estimates.sumOf { it.second?.kcal ?: 0 },
        workoutsWithoutEstimate = estimates.count { it.second == null },
    )
}
