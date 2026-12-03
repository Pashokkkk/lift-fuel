package com.example.liftfuel.ui.workouts

import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.data.local.model.SetHistoryPoint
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
): WorkoutsUiState {
    val sessionUis = sessions.map { it.toUi(history) }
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
fun SessionWithSets.toUi(history: List<SetHistoryPoint>): SessionUi {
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
                    SetUi(set.id, index + 1, set.weightKg, set.reps, set.isWarmup, isRecord = set.id == recordSetId)
                },
                hasRecord = isRecord,
            )
        }

    return SessionUi(
        id = session.id,
        name = session.name,
        // Logged afterwards in one go → no real duration to show.
        durationMinutes = session.finishedAt?.let { Duration.between(session.startedAt, it).toMinutes() }?.takeIf { it > 0 },
        exercises = blocks,
        volumeKg = sets.map { it.workoutSet }.filterNot { it.isWarmup }.sumOf { it.weightKg * it.reps },
    )
}
