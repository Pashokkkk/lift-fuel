package com.example.liftfuel.domain.recommendation

import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.data.local.entity.Goal
import com.example.liftfuel.data.local.entity.Recommendation
import com.example.liftfuel.data.local.entity.RecommendationStatus
import com.example.liftfuel.data.local.entity.RecommendationType
import com.example.liftfuel.data.local.entity.Sex
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.data.local.entity.WeightEntry
import com.example.liftfuel.data.local.entity.WorkoutSession
import com.example.liftfuel.data.local.entity.WorkoutSet
import com.example.liftfuel.data.local.entity.dailyCalorieTarget
import com.example.liftfuel.data.local.entity.isBodyweight
import com.example.liftfuel.data.local.entity.isCardio
import com.example.liftfuel.data.local.model.DailyNutrition
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.domain.workout.ParsedSet
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

enum class CalorieReason { LOSE_STALLED, LOSE_TOO_FAST, GAIN_STALLED, GAIN_TOO_FAST, MAINTAIN_DRIFT }

/** A tip the engine wants to show, before it gets text in the app's language. */
sealed interface TipDraft {
    val type: RecommendationType
    val dedupeKey: String
    val suggestedValue: Double?
    val relatedExerciseId: Long?

    data class Calorie(
        val reason: CalorieReason,
        val deltaKcal: Int,
        val currentTargetKcal: Int,
        /** 7-day average weight two weeks ago and now. */
        val earlierAvgKg: Double,
        val recentAvgKg: Double,
        override val dedupeKey: String,
    ) : TipDraft {
        override val type get() = RecommendationType.CALORIE_ADJUSTMENT
        override val suggestedValue: Double get() = deltaKcal.toDouble()
        override val relatedExerciseId: Long? get() = null
        val newTargetKcal: Int get() = currentTargetKcal + deltaKcal
        val weeklyChangeKg: Double get() = (recentAvgKg - earlierAvgKg) / 2
    }

    data class IncreaseWeight(
        val exercise: Exercise,
        val sessionDate: LocalDate,
        /** The working sets of that session. */
        val sets: List<ParsedSet>,
        /** True when every set reached its planned reps; false for "same weight and reps in every set". */
        val planned: Boolean,
        override val dedupeKey: String,
    ) : TipDraft {
        override val type get() = RecommendationType.INCREASE_WEIGHT
        val isBodyweight: Boolean get() = exercise.isBodyweight
        val weightKg: Double get() = sets.first().weightKg
        val nextWeightKg: Double get() = weightKg + exercise.weightIncrementKg
        /** For bodyweight exercises: one more rep per set. */
        val nextReps: Int get() = sets.minOf { it.reps } + 1
        override val suggestedValue: Double get() = if (isBodyweight) nextReps.toDouble() else nextWeightKg
        override val relatedExerciseId: Long get() = exercise.id
    }

    data class Protein(
        val averageG: Int,
        val targetG: Int,
        override val dedupeKey: String,
    ) : TipDraft {
        override val type get() = RecommendationType.PROTEIN_REMINDER
        override val suggestedValue: Double get() = targetG.toDouble()
        override val relatedExerciseId: Long? get() = null
        val percent: Int get() = (averageG * 100.0 / targetG).roundToInt()
    }
}

/** Everything the rules look at, for one user. */
data class TipInputs(
    val today: LocalDate,
    val now: Instant,
    val profile: UserProfile,
    /** Weigh-ins of at least the last 21 days. */
    val weights: List<WeightEntry>,
    /** Daily totals of at least the last 7 full days (today excluded). */
    val dailyNutrition: List<DailyNutrition>,
    /** Workouts of at least the last 14 days. */
    val sessions: List<SessionWithSets>,
    /** Tips that are still active or were created in the last 14 days (any status). */
    val existingTips: List<Recommendation>,
)

data class TipResult(
    val newTips: List<TipDraft>,
    /** Active tips that no longer apply. */
    val expiredIds: List<Long>,
)

/**
 * The three tip rules from the project plan. Pure Kotlin, so every rule is unit-tested;
 * RecommendationRepository feeds it data and saves the result.
 *
 * 1. Calories — compares the 7-day average weight now with the one two weeks ago
 *    (needs ≥ 8 weigh-ins in 21 days) against the goal's expected pace. At most every 14 days.
 * 2. Add weight — the latest workout of an exercise (last 14 days) where every working set hit its
 *    planned reps, or (text-logged) ≥ 3 sets with the same weight and reps (≥ 5). At most 2 at a time.
 * 3. Protein — under 90 % of the target on average over the last 7 full days with ≥ 4 logged days.
 *    At most once a week; withdrawn when protein is back on track.
 */
object RecommendationEngine {

    const val CALORIE_STEP = 150
    const val MAINTAIN_STEP = 100
    const val MAX_WEIGHT_TIPS = 2
    private const val MIN_WEIGH_INS = 8
    private const val MIN_REPS_FOR_PROGRESS = 5
    private const val MIN_LOGGED_DAYS = 4
    private const val PROTEIN_OK_PERCENT = 90

    fun evaluate(inputs: TipInputs): TipResult {
        val newTips = mutableListOf<TipDraft>()
        val expired = mutableListOf<Long>()

        calorieTip(inputs)?.let { newTips += it }
        expired += expiredCalorieTips(inputs)

        val latest = latestWorkingSets(inputs)
        val staleWeightTips = expiredWeightTips(inputs, latest)
        expired += staleWeightTips
        val stillActiveWeightTips = inputs.existingTips.count {
            it.type == RecommendationType.INCREASE_WEIGHT && it.status == RecommendationStatus.ACTIVE && it.id !in staleWeightTips
        }
        newTips += weightTips(inputs, latest).take((MAX_WEIGHT_TIPS - stillActiveWeightTips).coerceAtLeast(0))

        val protein = proteinAverage(inputs)
        if (protein != null) {
            val (average, _) = protein
            val low = average * 100.0 / inputs.profile.proteinTargetG < PROTEIN_OK_PERCENT
            val activeProtein = inputs.existingTips.filter {
                it.type == RecommendationType.PROTEIN_REMINDER && it.status == RecommendationStatus.ACTIVE
            }
            if (!low) expired += activeProtein.map { it.id }
            if (low && activeProtein.isEmpty() && !createdWithin(inputs, RecommendationType.PROTEIN_REMINDER, days = 7)) {
                newTips += TipDraft.Protein(
                    averageG = average.roundToInt(),
                    targetG = inputs.profile.proteinTargetG,
                    dedupeKey = "${RecommendationType.PROTEIN_REMINDER}:${inputs.today}",
                )
            }
        }
        return TipResult(newTips.filterNot { tip -> inputs.existingTips.any { it.dedupeKey == tip.dedupeKey } }, expired.distinct())
    }

    // ---- 1. Calories

    private fun calorieTip(inputs: TipInputs): TipDraft.Calorie? {
        if (createdWithin(inputs, RecommendationType.CALORIE_ADJUSTMENT, days = 14)) return null
        val today = inputs.today
        val window = inputs.weights.filter { it.date in today.minusDays(20)..today }
        if (window.size < MIN_WEIGH_INS) return null
        val recent = window.filter { it.date > today.minusDays(7) }
        val earlier = window.filter { it.date <= today.minusDays(14) }
        if (recent.size < 3 || earlier.size < 3) return null

        val recentAvg = recent.map { it.weightKg }.average()
        val earlierAvg = earlier.map { it.weightKg }.average()
        val change = recentAvg - earlierAvg
        val weekly = change / 2

        val (reason, delta) = when (inputs.profile.goal) {
            Goal.LOSE_WEIGHT -> when {
                weekly > -0.25 -> CalorieReason.LOSE_STALLED to -CALORIE_STEP
                weekly < -1.0 -> CalorieReason.LOSE_TOO_FAST to CALORIE_STEP
                else -> return null
            }
            Goal.GAIN_MUSCLE -> when {
                weekly < 0.1 -> CalorieReason.GAIN_STALLED to CALORIE_STEP
                weekly > 0.5 -> CalorieReason.GAIN_TOO_FAST to -CALORIE_STEP
                else -> return null
            }
            Goal.MAINTAIN -> when {
                change > 0.5 -> CalorieReason.MAINTAIN_DRIFT to -MAINTAIN_STEP
                change < -0.5 -> CalorieReason.MAINTAIN_DRIFT to MAINTAIN_STEP
                else -> return null
            }
        }
        val current = inputs.profile.dailyCalorieTarget
        val floor = if (inputs.profile.sex == Sex.MALE) 1500 else 1200
        if (current + delta < floor) return null
        return TipDraft.Calorie(
            reason = reason,
            deltaKcal = delta,
            currentTargetKcal = current,
            earlierAvgKg = earlierAvg,
            recentAvgKg = recentAvg,
            dedupeKey = "${RecommendationType.CALORIE_ADJUSTMENT}:$today",
        )
    }

    /** A calorie tip nobody acted on for two weeks makes room for a fresh one. */
    private fun expiredCalorieTips(inputs: TipInputs): List<Long> = inputs.existingTips
        .filter { it.type == RecommendationType.CALORIE_ADJUSTMENT && it.status == RecommendationStatus.ACTIVE }
        .filter { Duration.between(it.createdAt, inputs.now) > Duration.ofDays(14) }
        .map { it.id }

    // ---- 2. Add weight

    private class LatestSets(val exercise: Exercise, val session: WorkoutSession, val sets: List<WorkoutSet>)

    /** For each exercise: its working sets from the most recent finished workout in the last 14 days. */
    private fun latestWorkingSets(inputs: TipInputs): Map<Long, LatestSets> {
        val latest = mutableMapOf<Long, LatestSets>()
        inputs.sessions
            .filter { it.session.finishedAt != null && it.session.date in inputs.today.minusDays(13)..inputs.today }
            .sortedBy { it.session.startedAt }
            .forEach { session ->
                session.sets.filterNot { it.workoutSet.isWarmup }
                    .groupBy { it.exercise.id }
                    .forEach { (exerciseId, sets) ->
                        latest[exerciseId] = LatestSets(
                            exercise = sets.first().exercise,
                            session = session.session,
                            sets = sets.map { it.workoutSet }.sortedBy { it.setNumber },
                        )
                    }
            }
        return latest
    }

    private fun weightTips(inputs: TipInputs, latest: Map<Long, LatestSets>): List<TipDraft.IncreaseWeight> =
        latest.values.mapNotNull { entry ->
            val sets = entry.sets
            if (entry.exercise.isCardio || sets.size < 2) return@mapNotNull null
            val weight = sets.first().weightKg
            if (sets.any { it.weightKg != weight }) return@mapNotNull null
            if (weight <= 0.0 && !entry.exercise.isBodyweight) return@mapNotNull null
            val planned = sets.all { it.targetReps != null }
            val ready = if (planned) {
                sets.all { it.reps >= it.targetReps!! }
            } else {
                sets.size >= 3 && sets.all { it.reps == sets.first().reps } && sets.first().reps >= MIN_REPS_FOR_PROGRESS
            }
            if (!ready) return@mapNotNull null
            TipDraft.IncreaseWeight(
                exercise = entry.exercise,
                sessionDate = entry.session.date,
                sets = sets.map { ParsedSet(it.weightKg, it.reps) },
                planned = planned,
                dedupeKey = "${RecommendationType.INCREASE_WEIGHT}:${entry.exercise.id}:${entry.session.date}",
            )
        }
            .filterNot { tip -> inputs.existingTips.any { it.dedupeKey == tip.dedupeKey } }
            .sortedWith(compareByDescending<TipDraft.IncreaseWeight> { it.sessionDate }.thenByDescending { it.exercise.isCompound })

    /** "Add weight" tips about an older workout than the latest one for that exercise, or older than 14 days. */
    private fun expiredWeightTips(inputs: TipInputs, latest: Map<Long, LatestSets>): List<Long> = inputs.existingTips
        .filter { it.type == RecommendationType.INCREASE_WEIGHT && it.status == RecommendationStatus.ACTIVE }
        .filter { tip ->
            val tipDate = tip.dedupeKey.substringAfterLast(':').let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val latestDate = tip.relatedExerciseId?.let { latest[it]?.session?.date }
            val tooOld = Duration.between(tip.createdAt, inputs.now) > Duration.ofDays(14)
            tooOld || (tipDate != null && latestDate != null && latestDate.isAfter(tipDate))
        }
        .map { it.id }

    // ---- 3. Protein

    /** Average protein per logged day over the last 7 full days, or null with fewer than 4 logged days. */
    private fun proteinAverage(inputs: TipInputs): Pair<Double, Int>? {
        val week = inputs.today.minusDays(7)..inputs.today.minusDays(1)
        val days = inputs.dailyNutrition.filter { it.date in week && it.entryCount > 0 }
        if (days.size < MIN_LOGGED_DAYS || inputs.profile.proteinTargetG <= 0) return null
        return days.map { it.proteinG }.average() to days.size
    }

    // ---- Helpers

    private fun createdWithin(inputs: TipInputs, type: RecommendationType, days: Long): Boolean =
        inputs.existingTips.any { it.type == type && Duration.between(it.createdAt, inputs.now) < Duration.ofDays(days) }
}
