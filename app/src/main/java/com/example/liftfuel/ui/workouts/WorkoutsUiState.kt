package com.example.liftfuel.ui.workouts

import com.example.liftfuel.data.local.entity.isCardio
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.data.local.model.SetHistoryPoint
import com.example.liftfuel.domain.workout.caloriesBurned
import java.time.Duration
import java.time.LocalDate

data class SetUi(
    /** Row id, for editing or deleting the set. */
    val id: Long,
    /** Position within the exercise (1, 2, 3…), so deleting a set leaves no gaps. */
    val number: Int,
    val weightKg: Double,
    val reps: Int,
    val isWarmup: Boolean,
    /** The heaviest working set, when it beats every earlier session. */
    val isRecord: Boolean,
    /** Cardio bout: minutes and maybe km instead of weight × reps. */
    val durationMin: Double? = null,
    val distanceKm: Double? = null,
    val isCardio: Boolean = false,
)

data class ExerciseBlockUi(
    val exerciseId: Long,
    val name: String,
    val sets: List<SetUi>,
    val hasRecord: Boolean,
)

data class SessionUi(
    val id: Long,
    val name: String,
    val durationMinutes: Long?,
    val exercises: List<ExerciseBlockUi>,
    val volumeKg: Double,
    /** About how many calories the workout burned; null without a weigh-in (see WorkoutCalories). */
    val kcalBurned: Int? = null,
    /** Minutes of cardio in this workout. */
    val cardioMinutes: Double = 0.0,
)

data class WeekDayUi(
    val date: LocalDate,
    val hasWorkout: Boolean,
    val isToday: Boolean,
)

data class WorkoutsUiState(
    val isLoading: Boolean = true,
    val weekStart: LocalDate,
    val today: LocalDate,
    val days: List<WeekDayUi> = emptyList(),
    val selectedDate: LocalDate? = null,
    val weekSessionCount: Int = 0,
    val weekVolumeKg: Double = 0.0,
    /** Estimated calories burned in this week's workouts; null without a weigh-in. */
    val weekKcalBurned: Int? = null,
    val weekCardioMinutes: Double = 0.0,
    val selectedSessions: List<SessionUi> = emptyList(),
) {
    val weekEnd: LocalDate get() = weekStart.plusDays(6)
}

fun buildWorkoutsUiState(
    weekStart: LocalDate,
    today: LocalDate,
    selectedDate: LocalDate?,
    sessions: List<SessionWithSets>,
    history: List<SetHistoryPoint>,
    bodyWeightKg: Double? = null,
): WorkoutsUiState {
    val sessionUis = sessions.map { it.toUi(history, bodyWeightKg) }
    return WorkoutsUiState(
        isLoading = false,
        weekStart = weekStart,
        today = today,
        days = (0L..6L).map { offset ->
            val date = weekStart.plusDays(offset)
            WeekDayUi(date, hasWorkout = sessions.any { it.session.date == date }, isToday = date == today)
        },
        selectedDate = selectedDate,
        weekSessionCount = sessions.size,
        weekVolumeKg = sessionUis.sumOf { it.volumeKg },
        weekKcalBurned = sessionUis.mapNotNull { it.kcalBurned }.takeIf { it.isNotEmpty() }?.sum(),
        weekCardioMinutes = sessionUis.sumOf { it.cardioMinutes },
        selectedSessions = sessions.zip(sessionUis)
            .filter { (session, _) -> session.session.date == selectedDate }
            .map { (_, ui) -> ui },
    )
}

/**
 * Groups sets by exercise (in the order they were done) and marks personal records:
 * an exercise has a record when its heaviest working set beats every earlier session
 * (the first time an exercise is logged also counts).
 */
fun SessionWithSets.toUi(history: List<SetHistoryPoint>, bodyWeightKg: Double? = null): SessionUi {
    val bestBefore: Map<Long, Double> = history
        .filter { it.startedAt < session.startedAt }
        .groupBy { it.exerciseId }
        .mapValues { (_, points) -> points.maxOf { it.weightKg } }

    val blocks = sets.sortedBy { it.workoutSet.completedAt }
        .groupBy { it.exercise }
        .map { (exercise, entries) ->
            val ordered = entries.map { it.workoutSet }.sortedBy { it.setNumber }
            val working = ordered.filterNot { it.isWarmup }
            val sessionMax = working.maxOfOrNull { it.weightKg } ?: 0.0
            val isRecord = sessionMax > 0.0 && sessionMax > (bestBefore[exercise.id] ?: 0.0)
            val recordSetId = if (isRecord) working.first { it.weightKg == sessionMax }.id else null
            ExerciseBlockUi(
                exerciseId = exercise.id,
                name = exercise.name,
                sets = ordered.mapIndexed { index, set ->
                    SetUi(
                        id = set.id,
                        number = index + 1,
                        weightKg = set.weightKg,
                        reps = set.reps,
                        isWarmup = set.isWarmup,
                        isRecord = set.id == recordSetId,
                        durationMin = set.durationMin,
                        distanceKm = set.distanceKm,
                        isCardio = exercise.isCardio,
                    )
                },
                hasRecord = isRecord,
            )
        }

    // Logged afterwards in one go → no real duration to show.
    val duration = session.finishedAt?.let { Duration.between(session.startedAt, it).toMinutes() }?.takeIf { it > 0 }
    val working = sets.filterNot { it.workoutSet.isWarmup }
    return SessionUi(
        id = session.id,
        name = session.name,
        durationMinutes = duration,
        exercises = blocks,
        volumeKg = working.sumOf { it.workoutSet.weightKg * it.workoutSet.reps },
        kcalBurned = caloriesBurned(bodyWeightKg)?.kcal,
        cardioMinutes = working.filter { it.exercise.isCardio }.sumOf { it.workoutSet.durationMin ?: 0.0 },
    )
}
