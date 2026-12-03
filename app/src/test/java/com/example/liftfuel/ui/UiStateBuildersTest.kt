package com.example.liftfuel.ui

import com.example.liftfuel.data.local.entity.EntrySource
import com.example.liftfuel.data.local.entity.MealEntry
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.WeightEntry
import com.example.liftfuel.data.local.model.DailyNutrition
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.data.local.model.SetHistoryPoint
import com.example.liftfuel.data.local.model.WorkoutSetWithExercise
import com.example.liftfuel.data.seed.TestCatalog
import com.example.liftfuel.domain.TrendCalculator
import com.example.liftfuel.ui.common.mealTypeFor
import com.example.liftfuel.ui.common.toDailyTargets
import com.example.liftfuel.ui.stats.StatsPeriod
import com.example.liftfuel.ui.stats.buildStatsUiState
import com.example.liftfuel.ui.today.buildTodayUiState
import com.example.liftfuel.ui.workouts.buildWorkoutsUiState
import com.example.liftfuel.ui.workouts.toUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class UiStateBuildersTest {

    private val today = TestCatalog.today
    private val history = TestCatalog.demoHistory()

    private fun entry(meal: MealType, kcal: Double, protein: Double = 10.0, date: LocalDate = today) = MealEntry(
        userId = TestCatalog.USER_ID,
        date = date,
        mealType = meal,
        foodId = null,
        foodName = "x",
        grams = 100.0,
        kcal = kcal,
        proteinG = protein,
        carbsG = 20.0,
        fatG = 5.0,
        fiberG = 2.0,
        source = EntrySource.SEARCH,
        loggedAt = Instant.EPOCH,
    )

    @Test
    fun todayGroupsMealsInDayOrderAndSumsTotals() {
        val state = buildTodayUiState(
            date = today,
            today = today,
            profile = history.profile,
            entries = listOf(entry(MealType.DINNER, 600.0), entry(MealType.BREAKFAST, 400.0), entry(MealType.BREAKFAST, 100.0)),
            tips = emptyList(),
        )
        assertEquals(listOf(MealType.BREAKFAST, MealType.DINNER), state.meals.map { it.mealType })
        assertEquals(500.0, state.meals.first().kcal, 0.001)
        assertEquals(1100.0, state.eaten.kcal, 0.001)
        assertEquals(6.0, state.eaten.fiberG, 0.001)
        assertEquals(3, state.entryCount)
        assertEquals(history.profile.toDailyTargets().kcal - 1100, state.remainingKcal)
        assertTrue(state.isToday)
    }

    @Test
    fun todayWithoutProfileHasNoTargets() {
        val state = buildTodayUiState(today.minusDays(1), today, null, emptyList(), emptyList())
        assertEquals(null, state.targets)
        assertEquals(null, state.remainingKcal)
        assertFalse(state.isToday)
    }

    @Test
    fun fiberTargetFollows14gPer1000kcal() {
        val targets = history.profile.toDailyTargets()
        assertEquals(Math.round(targets.kcal * 14 / 1000.0).toInt(), targets.fiberG)
    }

    @Test
    fun defaultMealTypeFollowsTheClock() {
        assertEquals(MealType.BREAKFAST, mealTypeFor(LocalTime.of(8, 0)))
        assertEquals(MealType.LUNCH, mealTypeFor(LocalTime.of(13, 0)))
        assertEquals(MealType.SNACK, mealTypeFor(LocalTime.of(16, 30)))
        assertEquals(MealType.DINNER, mealTypeFor(LocalTime.of(19, 0)))
        assertEquals(MealType.SNACK, mealTypeFor(LocalTime.of(23, 0)))
    }

    /** Demo workouts with the ids Room would assign (sessions 1.., sets 1..). */
    private fun demoSessions(): List<SessionWithSets> {
        var setId = 0L
        val exercises = TestCatalog.exercises.associateBy { it.id }
        return history.workouts.mapIndexed { index, workout ->
            val sessionId = index + 1L
            SessionWithSets(
                session = workout.session.copy(id = sessionId),
                sets = workout.sets.map { set ->
                    WorkoutSetWithExercise(set.copy(id = ++setId, sessionId = sessionId), exercises.getValue(set.exerciseId))
                },
            )
        }
    }

    private fun historyOf(sessions: List<SessionWithSets>) = sessions.flatMap { s ->
        s.sets.filterNot { it.workoutSet.isWarmup }.map {
            SetHistoryPoint(s.session.id, it.exercise.id, it.workoutSet.weightKg, s.session.startedAt)
        }
    }

    @Test
    fun firstSessionOfEachExerciseIsARecordAndRepeatsAreNot() {
        val sessions = demoSessions()
        val points = historyOf(sessions)
        val bench = TestCatalog.exercises.first { it.name == "Barbell bench press" }
        val benchSessions = sessions.filter { s -> s.sets.any { it.exercise.id == bench.id } }

        val first = benchSessions.first().toUi(points).exercises.first { it.exerciseId == bench.id }
        assertTrue(first.hasRecord)
        assertEquals(1, first.sets.count { it.isRecord })
        assertTrue(first.sets.first().isWarmup) // bench opens Push Day, so it has the warm-up set

        // Bench stays at 50 kg (reps go up), so later sessions are not weight records.
        val later = benchSessions.last().toUi(points).exercises.first { it.exerciseId == bench.id }
        assertFalse(later.hasRecord)
        assertTrue(later.sets.none { it.isRecord })
    }

    @Test
    fun heavierWeightThanEverBeforeIsARecord() {
        val sessions = demoSessions()
        val points = historyOf(sessions)
        // Find any exercise whose weight went up during the demo history.
        val progressed = sessions.flatMap { it.toUi(points).exercises.map { e -> e } }
            .groupBy { it.exerciseId }
            .filterValues { blocks -> blocks.count { it.hasRecord } >= 2 }
        assertTrue("Some exercise should set a second record after a weight increase", progressed.isNotEmpty())
    }

    @Test
    fun weekStateCountsSessionsVolumeAndSelectedDay() {
        val sessions = demoSessions()
        val lastMonday = today.minusDays(1) // 2026-11-16 is a Monday
        val week = sessions.filter { it.session.date >= lastMonday && it.session.date <= lastMonday.plusDays(6) }
        val state = buildWorkoutsUiState(lastMonday, today, lastMonday, week, historyOf(sessions))

        assertEquals(7, state.days.size)
        assertEquals(1, state.weekSessionCount) // only Monday before "today" (Tuesday)
        assertTrue(state.days.first().hasWorkout)
        assertTrue(state.days[1].isToday)
        assertEquals(1, state.selectedSessions.size)
        assertEquals("Push Day", state.selectedSessions.single().name)
        assertTrue(state.weekVolumeKg > 0)
        assertEquals(state.weekVolumeKg, state.selectedSessions.single().volumeKg, 0.001)
    }

    @Test
    fun statsAverageOnlyLoggedDaysAndCountDaysOnTarget() {
        val targets = history.profile.toDailyTargets()
        val daily = listOf(
            DailyNutrition(today.minusDays(1), targets.kcal.toDouble(), 100.0, 200.0, 60.0, 20.0, 5),
            DailyNutrition(today.minusDays(3), targets.kcal * 1.5, 80.0, 300.0, 90.0, 10.0, 4),
        )
        val state = buildStatsUiState(StatsPeriod.WEEK, today, daily, emptyList(), history.profile)
        assertEquals(7, state.days.size)
        assertEquals(today, state.days.last())
        assertEquals(2, state.loggedDays)
        assertEquals(50, state.inTargetPercent)
        assertEquals(targets.kcal * 1.25, state.average.kcal, 0.001)
        assertEquals(0.0, state.kcal.first(), 0.001)
        assertEquals(null, state.weightChangeKg)
    }

    @Test
    fun statsWeightTrendUsesSevenDayAverage() {
        val weights = (0L..13L).map { WeightEntry(userId = TestCatalog.USER_ID, date = today.minusDays(13 - it), weightKg = 80.0 - it * 0.1, createdAt = Instant.EPOCH) }
        val state = buildStatsUiState(StatsPeriod.WEEK, today, emptyList(), weights, history.profile)
        assertEquals(7, state.weights.count { it != null })
        val expectedLast = weights.takeLast(7).map { it.weightKg }.average()
        assertEquals(expectedLast, state.weightTrend.last()!!, 0.0001)
        assertTrue(state.weightChangeKg!! < 0)
    }

    @Test
    fun movingAverageSkipsDaysWithoutWeighIns() {
        val result = TrendCalculator.movingAverage(
            entries = listOf(WeightEntry(userId = TestCatalog.USER_ID, date = today.minusDays(20), weightKg = 80.0, createdAt = Instant.EPOCH)),
            days = listOf(today),
        )
        assertEquals(listOf<Double?>(null), result)
    }
}
