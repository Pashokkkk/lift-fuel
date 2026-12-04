package com.example.liftfuel.domain.workout

import com.example.liftfuel.data.local.entity.isCardio
import com.example.liftfuel.data.local.model.SessionWithSets
import java.time.Duration
import kotlin.math.roundToInt

/**
 * About how many calories a workout burns, from MET values of the 2024 Adult Compendium of
 * Physical Activities:
 * - 3.5 MET: resistance training, multiple exercises, 8–15 reps (code 02054) — the usual beginner workout;
 * - 5.0 MET: heavy resistance training such as squats and deadlifts (code 02052) — used when most
 *   working sets have 6 reps or fewer;
 * - cardio: the activity's own value, see [CardioActivities] (running and walking by speed).
 *
 * kcal = MET × 3.5 × body weight (kg) ÷ 200 × minutes. Strength time is the recorded duration (minus the
 * cardio) when the workout was logged live; workouts typed in afterwards count about 2.5 minutes per working
 * set, rest included. Cardio uses the minutes the user logged. It's an estimate (±30 % is normal), and it's
 * already part of the daily calorie target through the activity level, so it is shown for information, not
 * added to what the user may eat.
 */
object WorkoutCalories {

    const val MET_GENERAL = 3.5
    const val MET_HEAVY = 5.0
    const val MINUTES_PER_SET = 2.5
    private const val HEAVY_REPS = 6
    private const val MIN_MINUTES = 10
    private const val MAX_MINUTES = 180

    /** One cardio exercise of a workout: [exerciseName] is the English catalog name. */
    data class CardioBout(val exerciseName: String, val minutes: Double, val distanceKm: Double? = null)

    data class Estimate(
        val kcal: Int,
        /** Strength and cardio minutes together. */
        val minutes: Int,
        /** MET of the strength part; null for a cardio-only workout. */
        val met: Double?,
        /** True when the strength minutes come from the number of sets, not from a recorded duration. */
        val minutesFromSets: Boolean,
        /** The cardio part of [kcal]. */
        val cardioKcal: Int = 0,
    )

    /**
     * [workingReps]: reps of each working strength set (warm-ups and cardio left out). [recordedMinutes]: start to
     * finish of a live workout, or null. [cardio]: the cardio bouts with their minutes. Null when the body weight
     * isn't known or there is nothing to count.
     */
    fun estimate(
        workingReps: List<Int>,
        recordedMinutes: Long?,
        bodyWeightKg: Double?,
        cardio: List<CardioBout> = emptyList(),
    ): Estimate? {
        if (bodyWeightKg == null || bodyWeightKg <= 0) return null
        val bouts = cardio.filter { it.minutes > 0.0 }
        if (workingReps.isEmpty() && bouts.isEmpty()) return null

        val cardioMinutes = bouts.sumOf { it.minutes }
        val cardioKcal = bouts.sumOf { kcal(CardioActivities.met(it.exerciseName, it.minutes, it.distanceKm), bodyWeightKg, it.minutes) }

        var strengthKcal = 0.0
        var strengthMinutes = 0
        var met: Double? = null
        var fromSets = false
        if (workingReps.isNotEmpty()) {
            val heavy = workingReps.count { it <= HEAVY_REPS } * 2 > workingReps.size
            met = if (heavy) MET_HEAVY else MET_GENERAL
            val recorded = recordedMinutes?.minus(cardioMinutes.roundToInt())?.takeIf { it in MIN_MINUTES..MAX_MINUTES }?.toInt()
            strengthMinutes = recorded ?: (workingReps.size * MINUTES_PER_SET).roundToInt().coerceIn(MIN_MINUTES, MAX_MINUTES)
            fromSets = recorded == null
            strengthKcal = kcal(met, bodyWeightKg, strengthMinutes.toDouble())
        }
        return Estimate(
            kcal = (strengthKcal + cardioKcal).roundToInt(),
            minutes = strengthMinutes + cardioMinutes.roundToInt(),
            met = met,
            minutesFromSets = fromSets,
            cardioKcal = cardioKcal.roundToInt(),
        )
    }

    fun kcal(met: Double, bodyWeightKg: Double, minutes: Double): Double = met * 3.5 * bodyWeightKg / 200.0 * minutes
}

/** The calories of one saved workout: strength sets and cardio bouts, warm-ups left out. */
fun SessionWithSets.caloriesBurned(bodyWeightKg: Double?): WorkoutCalories.Estimate? {
    val working = sets.filterNot { it.workoutSet.isWarmup }
    val (cardio, strength) = working.partition { it.exercise.isCardio }
    val recorded = session.finishedAt?.let { Duration.between(session.startedAt, it).toMinutes() }
    return WorkoutCalories.estimate(
        workingReps = strength.map { it.workoutSet.reps },
        recordedMinutes = recorded,
        bodyWeightKg = bodyWeightKg,
        cardio = cardio.mapNotNull { s ->
            s.workoutSet.durationMin?.let { WorkoutCalories.CardioBout(s.exercise.name, it, s.workoutSet.distanceKm) }
        },
    )
}
