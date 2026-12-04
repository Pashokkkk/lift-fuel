package com.example.liftfuel.ui.workouts

import com.example.liftfuel.data.local.entity.MuscleGroup
import com.example.liftfuel.data.local.model.SetHistoryPoint
import com.example.liftfuel.data.seed.TestCatalog
import com.example.liftfuel.domain.workout.ParsedSet
import com.example.liftfuel.domain.workout.WorkoutKind
import com.example.liftfuel.domain.workout.workoutKindOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LogWorkoutStateTest {

    private val today = TestCatalog.today
    private val squat = TestCatalog.exercises.first { it.name == "Back squat" }
    private val pullUp = TestCatalog.exercises.first { it.name == "Pull-up" }

    private fun state(drafts: List<DraftEntry>, history: List<SetHistoryPoint> = emptyList()) = buildLogWorkoutUiState(
        step = LogStep.REVIEW,
        date = today,
        today = today,
        text = "",
        nothingRecognised = false,
        drafts = drafts,
        lastTimes = mapOf(squat.id to listOf(ParsedSet(75.0, 5))),
        history = history,
        appendTo = null,
        exercises = TestCatalog.exercises,
        isSaving = false,
    )

    @Test
    fun recordOnlyWhenHeavierThanEverBefore() {
        val draft = DraftEntry(1, "присід", squat, listOf(ParsedSet(80.0, 5)))
        val before = SetHistoryPoint(sessionId = 1, exerciseId = squat.id, weightKg = 77.5, startedAt = Instant.EPOCH)
        assertTrue(state(listOf(draft), listOf(before)).entries.single().isRecord)
        assertFalse(state(listOf(draft), listOf(before.copy(weightKg = 80.0))).entries.single().isRecord)
        assertEquals(listOf(ParsedSet(75.0, 5)), state(listOf(draft)).entries.single().lastTime)
    }

    @Test
    fun canSaveOnlyWhenEveryCardIsComplete() {
        val ready = DraftEntry(1, "присід", squat, listOf(ParsedSet(80.0, 5)))
        assertTrue(state(listOf(ready)).canSave)
        // Unknown exercise, no sets, or a weighted set without weight block saving.
        assertFalse(state(listOf(ready, DraftEntry(2, "йога", null, listOf(ParsedSet(0.0, 5))))).canSave)
        assertFalse(state(listOf(ready.copy(sets = emptyList()))).canSave)
        val noWeight = ready.copy(sets = listOf(ParsedSet(0.0, 5)))
        assertTrue(noWeight.needsWeight)
        assertFalse(state(listOf(noWeight)).canSave)
        // Bodyweight at 0 kg is fine.
        assertTrue(state(listOf(DraftEntry(3, "підтягування", pullUp, listOf(ParsedSet(0.0, 10))))).canSave)
        assertEquals(2, state(listOf(ready, ready.copy(key = 4))).setCount)
    }

    @Test
    fun newWorkoutIsNamedByMuscles() {
        assertEquals(WorkoutKind.LEGS, workoutKindOf(listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.CORE)))
        assertEquals(WorkoutKind.PUSH, workoutKindOf(listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS)))
        assertEquals(WorkoutKind.PULL, workoutKindOf(listOf(MuscleGroup.BACK, MuscleGroup.BICEPS)))
        assertEquals(WorkoutKind.UPPER, workoutKindOf(listOf(MuscleGroup.CHEST, MuscleGroup.BACK)))
        assertEquals(WorkoutKind.FULL_BODY, workoutKindOf(listOf(MuscleGroup.QUADS, MuscleGroup.CHEST)))
        assertEquals(WorkoutKind.FULL_BODY, workoutKindOf(emptyList()))
        // Cardio alone is "Cardio"; after lifting it doesn't change the kind.
        assertEquals(WorkoutKind.CARDIO, workoutKindOf(listOf(MuscleGroup.CARDIO)))
        assertEquals(WorkoutKind.LEGS, workoutKindOf(listOf(MuscleGroup.QUADS, MuscleGroup.CARDIO)))
        assertEquals(WorkoutKind.PULL, state(listOf(DraftEntry(1, "", pullUp, emptyList()))).kind)
    }

    private val running = TestCatalog.exercises.first { it.name == "Running" }

    @Test
    fun cardioNeedsTheTimeAndIsNotCountedAsSets() {
        val run = DraftEntry(3, "біг", running, listOf(ParsedSet.cardio(30.0, 5.0)))
        val squats = DraftEntry(1, "присід", squat, listOf(ParsedSet(80.0, 5), ParsedSet(80.0, 5)))
        val both = state(listOf(squats, run))
        assertTrue(both.canSave)
        assertEquals(2, both.setCount)
        assertEquals(1, both.cardioCount)
        assertEquals(WorkoutKind.LEGS, both.kind)

        val distanceOnly = run.copy(sets = listOf(ParsedSet.cardio(null, 5.0)))
        assertTrue(distanceOnly.needsTime)
        assertFalse(distanceOnly.needsWeight)
        assertFalse(state(listOf(distanceOnly)).canSave)
        assertFalse(state(listOf(run.copy(sets = emptyList()))).canSave)
        assertEquals(WorkoutKind.CARDIO, state(listOf(run)).kind)

        // Unknown activity with minutes is a cardio card waiting for an exercise.
        val unknown = DraftEntry(4, "йога", null, listOf(ParsedSet.cardio(30.0, null)))
        assertTrue(unknown.isCardio)
        assertFalse(unknown.isReady)
    }
}
