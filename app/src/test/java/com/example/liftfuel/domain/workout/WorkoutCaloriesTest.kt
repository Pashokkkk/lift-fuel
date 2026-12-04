package com.example.liftfuel.domain.workout

import com.example.liftfuel.data.local.entity.WeightEntry
import com.example.liftfuel.data.local.entity.WorkoutSession
import com.example.liftfuel.data.local.entity.WorkoutSet
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.data.local.model.WorkoutSetWithExercise
import com.example.liftfuel.data.seed.TestCatalog
import com.example.liftfuel.ui.stats.StatsPeriod
import com.example.liftfuel.ui.stats.buildStatsUiState
import com.example.liftfuel.ui.workouts.toUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class WorkoutCaloriesTest {

    @Test
    fun `an hour of usual resistance training at 80 kg`() {
        // 3.5 MET × 3.5 × 80 kg ÷ 200 × 60 min = 294 kcal
        val estimate = WorkoutCalories.estimate(List(15) { 10 }, recordedMinutes = 60, bodyWeightKg = 80.0)!!
        assertEquals(294, estimate.kcal)
        assertEquals(60, estimate.minutes)
        assertEquals(WorkoutCalories.MET_GENERAL, estimate.met!!, 0.0)
        assertFalse(estimate.minutesFromSets)
    }

    @Test
    fun `a workout typed in afterwards counts 2,5 minutes per set`() {
        // 12 sets → 30 min; 3.5 × 3.5 × 70 ÷ 200 × 30 = 128.6
        val estimate = WorkoutCalories.estimate(List(12) { 10 }, recordedMinutes = 0, bodyWeightKg = 70.0)!!
        assertEquals(30, estimate.minutes)
        assertEquals(129, estimate.kcal)
        assertTrue(estimate.minutesFromSets)
        // At least 10 minutes even for one set.
        assertEquals(10, WorkoutCalories.estimate(listOf(10), null, 70.0)!!.minutes)
    }

    @Test
    fun `mostly heavy sets use the higher MET`() {
        val heavy = WorkoutCalories.estimate(listOf(5, 5, 5, 3, 10), recordedMinutes = 45, bodyWeightKg = 90.0)!!
        assertEquals(WorkoutCalories.MET_HEAVY, heavy.met!!, 0.0)
        assertEquals(354, heavy.kcal) // 5 × 3.5 × 90 ÷ 200 × 45 = 354.4
    }

    @Test
    fun `no weigh-in or no sets means no estimate`() {
        assertNull(WorkoutCalories.estimate(listOf(10, 10), 40, bodyWeightKg = null))
        assertNull(WorkoutCalories.estimate(emptyList(), 40, bodyWeightKg = 80.0))
    }

    private val today = LocalDate.of(2026, 12, 4)
    private val bench = TestCatalog.exercises.first { it.name == "Barbell bench press" }

    private fun session(id: Long, date: LocalDate, minutes: Long, sets: Int, reps: Int = 10, warmups: Int = 0): SessionWithSets {
        val start = date.atTime(18, 0).atZone(TestCatalog.zone).toInstant()
        val all = List(warmups) { true } + List(sets) { false }
        return SessionWithSets(
            WorkoutSession(id = id, userId = 1, templateId = null, name = "Push", date = date, startedAt = start, finishedAt = start.plusSeconds(minutes * 60)),
            all.mapIndexed { i, warmup ->
                WorkoutSetWithExercise(
                    WorkoutSet(id = id * 100 + i, sessionId = id, exerciseId = bench.id, setNumber = i + 1, weightKg = 60.0, reps = reps, isWarmup = warmup, completedAt = start),
                    bench,
                )
            },
        )
    }

    @Test
    fun `workout card shows the estimate`() {
        val ui = session(1, today, minutes = 60, sets = 15, warmups = 2).toUi(emptyList(), bodyWeightKg = 80.0)
        assertEquals(294, ui.kcalBurned)
        assertNull(session(2, today, minutes = 60, sets = 15).toUi(emptyList(), bodyWeightKg = null).kcalBurned)
    }

    @Test
    fun `stats count the period's workouts with the weigh-in closest before each one`() {
        val weights = listOf(
            WeightEntry(userId = 1, date = today.minusDays(10), weightKg = 80.0, createdAt = Instant.EPOCH),
            WeightEntry(userId = 1, date = today.minusDays(2), weightKg = 70.0, createdAt = Instant.EPOCH),
        )
        val sessions = listOf(
            session(1, today.minusDays(5), minutes = 60, sets = 15, warmups = 2), // 80 kg → 294
            session(2, today.minusDays(1), minutes = 0, sets = 12),               // 70 kg, 30 min → 129
            session(3, today.minusDays(20), minutes = 60, sets = 15),             // outside the week
        )
        val state = buildStatsUiState(StatsPeriod.WEEK, today, emptyList(), weights, profile = null, sessions = sessions, latestWeightKg = 70.0)
        assertEquals(2, state.workoutCount)
        assertEquals(27, state.workoutSets) // warm-ups not counted
        assertEquals(27 * 600.0, state.workoutVolumeKg, 0.0)
        assertEquals(294 + 129, state.burnedTotalKcal)
        assertEquals((294 + 129) / 2, state.burnedPerWorkoutKcal)
        assertEquals(7, state.burnedKcal.size)
        assertEquals(294.0, state.burnedKcal[1], 0.0) // 5 days ago is the 2nd of 7 days
        assertEquals(129.0, state.burnedKcal[5], 0.0)
        assertEquals(0, state.workoutsWithoutEstimate)

        val noWeight = buildStatsUiState(StatsPeriod.WEEK, today, emptyList(), emptyList(), profile = null, sessions = sessions, latestWeightKg = null)
        assertEquals(2, noWeight.workoutsWithoutEstimate)
        assertNull(noWeight.burnedPerWorkoutKcal)
    }

    // ---- Cardio

    private val running = TestCatalog.exercises.first { it.name == "Running" }

    private fun bout(name: String, minutes: Double, km: Double? = null) = WorkoutCalories.CardioBout(name, minutes, km)

    @Test
    fun `cardio uses the activity's MET and running by speed`() {
        // No distance: running, general 8.0 MET. 8 × 3.5 × 80 ÷ 200 × 40 = 448
        assertEquals(448, WorkoutCalories.estimate(emptyList(), null, 80.0, listOf(bout("Running", 40.0)))!!.kcal)
        // 5 km in 30 min = 10 km/h → 9.3 MET. 9.3 × 3.5 × 70 ÷ 200 × 30 = 341.8
        assertEquals(342, WorkoutCalories.estimate(emptyList(), null, 70.0, listOf(bout("Running", 30.0, 5.0)))!!.kcal)
        // Walking 5 km in an hour → 3.8 MET. 3.8 × 3.5 × 70 ÷ 200 × 60 = 279.3
        assertEquals(279, WorkoutCalories.estimate(emptyList(), null, 70.0, listOf(bout("Walking", 60.0, 5.0)))!!.kcal)
        // A typo (30 km in 10 min) is not a speed: general value.
        assertEquals(CardioActivities.met("Running", 10.0, null), CardioActivities.met("Running", 10.0, 30.0), 0.0)
        assertEquals(6.8, CardioActivities.met("Stationary bike", 20.0, 8.0), 0.0)
        assertEquals(CardioActivities.DEFAULT_MET, CardioActivities.met("Yoga", 30.0, null), 0.0)
        val cardioOnly = WorkoutCalories.estimate(emptyList(), null, 80.0, listOf(bout("Running", 40.0)))!!
        assertNull(cardioOnly.met)
        assertEquals(40, cardioOnly.minutes)
    }

    @Test
    fun `lifting plus cardio adds both, and recorded time is shared`() {
        // 12 sets typed afterwards → 30 min at 3.5 MET = 147, running 20 min at 8 MET = 224
        val typed = WorkoutCalories.estimate(List(12) { 10 }, null, 80.0, listOf(bout("Running", 20.0)))!!
        assertEquals(147 + 224, typed.kcal)
        assertEquals(224, typed.cardioKcal)
        assertEquals(50, typed.minutes)
        // A live 60-minute workout with 20 min of running: 40 min of lifting = 196
        assertEquals(196 + 224, WorkoutCalories.estimate(List(12) { 10 }, 60, 80.0, listOf(bout("Running", 20.0)))!!.kcal)
    }

    private fun cardioSession(id: Long, date: LocalDate, minutes: Double, km: Double?): SessionWithSets {
        val start = date.atTime(7, 0).atZone(TestCatalog.zone).toInstant()
        return SessionWithSets(
            WorkoutSession(id = id, userId = 1, templateId = null, name = "Cardio", date = date, startedAt = start, finishedAt = start),
            listOf(
                WorkoutSetWithExercise(
                    WorkoutSet(id = id * 100, sessionId = id, exerciseId = running.id, setNumber = 1, weightKg = 0.0, reps = 0, completedAt = start, durationMin = minutes, distanceKm = km),
                    running,
                ),
            ),
        )
    }

    @Test
    fun `cardio workouts on the card and in stats`() {
        val ui = cardioSession(1, today, 30.0, 5.0).toUi(emptyList(), bodyWeightKg = 70.0)
        assertEquals(342, ui.kcalBurned)
        assertEquals(30.0, ui.cardioMinutes, 0.0)
        assertEquals(0.0, ui.volumeKg, 0.0)
        val set = ui.exercises.single().sets.single()
        assertTrue(set.isCardio)
        assertFalse(set.isRecord)
        assertEquals(5.0, set.distanceKm!!, 0.0)

        val sessions = listOf(
            cardioSession(1, today.minusDays(1), 30.0, 5.0),
            session(2, today, minutes = 0, sets = 12),
        )
        val state = buildStatsUiState(StatsPeriod.WEEK, today, emptyList(), emptyList(), profile = null, sessions = sessions, latestWeightKg = 70.0)
        assertEquals(2, state.workoutCount)
        assertEquals(12, state.workoutSets) // cardio is not counted as sets
        assertEquals(30.0, state.cardioMinutes, 0.0)
        assertEquals(5.0, state.cardioKm, 0.0)
        assertEquals(342 + 129, state.burnedTotalKcal)
    }
}
