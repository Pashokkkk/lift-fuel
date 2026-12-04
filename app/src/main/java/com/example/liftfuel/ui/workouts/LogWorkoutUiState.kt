package com.example.liftfuel.ui.workouts

import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.data.local.entity.isBodyweight
import com.example.liftfuel.data.local.entity.isCardio
import com.example.liftfuel.data.local.model.SetHistoryPoint
import com.example.liftfuel.domain.workout.ParsedSet
import com.example.liftfuel.domain.workout.WorkoutKind
import com.example.liftfuel.domain.workout.workoutKindOf
import java.time.LocalDate

enum class LogStep { TYPE, REVIEW }

/** Who turned the text into cards: shown on the review step so the user knows how much to double-check. */
enum class RecognisedBy { AI, OFFLINE, OFFLINE_AI_FAILED }

/** One exercise card on the confirmation step; the user can still change everything. */
data class DraftEntry(
    /** Stable id for the list and for edits. */
    val key: Int,
    /** The words as typed, shown when no exercise matched. */
    val words: String,
    val exercise: Exercise?,
    val sets: List<ParsedSet>,
) {
    /** Cardio is one bout of minutes (and maybe km) instead of sets. */
    val isCardio: Boolean get() = exercise?.isCardio ?: sets.any { it.isCardio }
    /** A weighted exercise with a set at 0 kg: the weight wasn't said. */
    val needsWeight: Boolean get() = !isCardio && exercise?.isBodyweight != true && sets.any { it.weightKg <= 0.0 }
    /** Cardio without the time (e.g. only "5 км"): calories need the minutes. */
    val needsTime: Boolean get() = isCardio && sets.none { (it.durationMin ?: 0.0) > 0.0 }
    val isReady: Boolean get() = exercise != null && sets.isNotEmpty() && !needsWeight && !needsTime
}

data class DraftEntryUi(
    val entry: DraftEntry,
    /** Working sets from the last time, e.g. 75 × 5, 5, 5. */
    val lastTime: List<ParsedSet>,
    /** The heaviest set beats everything logged before (the first time counts too). */
    val isRecord: Boolean,
)

data class LogWorkoutUiState(
    val step: LogStep = LogStep.TYPE,
    val date: LocalDate,
    val isToday: Boolean = true,
    val text: String = "",
    /** "Nothing recognised" after pressing Recognise on text without any exercise or numbers. */
    val nothingRecognised: Boolean = false,
    val entries: List<DraftEntryUi> = emptyList(),
    /** Name of the workout the sets will be added to; null = a new workout. */
    val appendTo: String? = null,
    /** Used to name a new workout. */
    val kind: WorkoutKind = WorkoutKind.FULL_BODY,
    val exercises: List<Exercise> = emptyList(),
    val isSaving: Boolean = false,
    /** Waiting for the AI answer (a second or two). */
    val isRecognising: Boolean = false,
    val recognisedBy: RecognisedBy? = null,
    /** A Gemini key is set, so Recognise asks the AI first. */
    val aiAvailable: Boolean = false,
) {
    /** Strength sets only; cardio counts as [cardioCount] exercises. */
    val setCount: Int get() = entries.filterNot { it.entry.isCardio }.sumOf { it.entry.sets.size }
    val cardioCount: Int get() = entries.count { it.entry.isCardio }
    val canSave: Boolean get() = !isSaving && entries.isNotEmpty() && entries.all { it.entry.isReady }
}

fun buildLogWorkoutUiState(
    step: LogStep,
    date: LocalDate,
    today: LocalDate,
    text: String,
    nothingRecognised: Boolean,
    drafts: List<DraftEntry>,
    lastTimes: Map<Long, List<ParsedSet>>,
    history: List<SetHistoryPoint>,
    appendTo: String?,
    exercises: List<Exercise>,
    isSaving: Boolean,
    isRecognising: Boolean = false,
    recognisedBy: RecognisedBy? = null,
    aiAvailable: Boolean = false,
): LogWorkoutUiState {
    val bestBefore = history.groupBy { it.exerciseId }.mapValues { (_, points) -> points.maxOf { it.weightKg } }
    return LogWorkoutUiState(
        step = step,
        date = date,
        isToday = date == today,
        text = text,
        nothingRecognised = nothingRecognised,
        entries = drafts.map { draft ->
            val exercise = draft.exercise
            val top = draft.sets.maxOfOrNull { it.weightKg } ?: 0.0
            DraftEntryUi(
                entry = draft,
                lastTime = exercise?.let { lastTimes[it.id] }.orEmpty(),
                isRecord = exercise != null && top > 0.0 && top > (bestBefore[exercise.id] ?: 0.0),
            )
        },
        appendTo = appendTo,
        kind = workoutKindOf(drafts.mapNotNull { it.exercise?.primaryMuscle }),
        exercises = exercises,
        isSaving = isSaving,
        isRecognising = isRecognising,
        recognisedBy = recognisedBy,
        aiAvailable = aiAvailable,
    )
}
