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
import com.example.liftfuel.data.local.model.DailyNutrition
import com.example.liftfuel.data.local.model.SessionWithSets
import com.example.liftfuel.data.local.model.WorkoutSetWithExercise
import com.example.liftfuel.data.seed.DemoHistory
import com.example.liftfuel.data.seed.TestCatalog
import com.example.liftfuel.domain.workout.ParsedSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class RecommendationEngineTest {

    private val today = TestCatalog.today
    private val now: Instant = today.atTime(9, 0).atZone(TestCatalog.zone).toInstant()
    private val history = TestCatalog.demoHistory()
    private val profile = history.profile
    private fun exercise(name: String): Exercise = TestCatalog.exercises.first { it.name == name }
    private val squat = exercise("Back squat")
    private val bench = exercise("Barbell bench press")
    private val pullUp = exercise("Pull-up")

    // ---- Building inputs

    /** The demo history as RecommendationRepository would load it. */
    private fun demoInputs(history: DemoHistory = this.history, day: LocalDate = today, existing: List<Recommendation> = emptyList()): TipInputs {
        val byId = TestCatalog.exercises.associateBy { it.id }
        val meals = history.meals + history.photoMeals.flatMap { it.entries }
        val daily = meals.groupBy { it.date }.map { (date, list) ->
            DailyNutrition(date, list.sumOf { it.kcal }, list.sumOf { it.proteinG }, list.sumOf { it.carbsG }, list.sumOf { it.fatG }, list.sumOf { it.fiberG }, list.size)
        }
        var setId = 0L
        val sessions = history.workouts.mapIndexed { index, workout ->
            val sessionId = index + 1L
            SessionWithSets(
                workout.session.copy(id = sessionId),
                workout.sets.map { WorkoutSetWithExercise(it.copy(id = ++setId, sessionId = sessionId), byId.getValue(it.exerciseId)) },
            )
        }
        return TipInputs(
            today = day,
            now = day.atTime(9, 0).atZone(TestCatalog.zone).toInstant(),
            profile = history.profile,
            weights = history.weights,
            dailyNutrition = daily,
            sessions = sessions,
            existingTips = existing,
        )
    }

    private fun inputs(
        profile: UserProfile = this.profile,
        weights: List<WeightEntry> = emptyList(),
        daily: List<DailyNutrition> = emptyList(),
        sessions: List<SessionWithSets> = emptyList(),
        existing: List<Recommendation> = emptyList(),
    ) = TipInputs(today, now, profile, weights, daily, sessions, existing)

    /** One weigh-in a day for the last 21 days, changing by [perDayKg]. */
    private fun weights(startKg: Double, perDayKg: Double) = (20L downTo 0L).mapIndexed { i, ago ->
        WeightEntry(userId = 1, date = today.minusDays(ago), weightKg = startKg + i * perDayKg, createdAt = now)
    }

    private var nextSetId = 100L

    private fun session(id: Long, daysAgo: Long, vararg sets: Pair<Exercise, ParsedSet>, targetReps: Int? = null): SessionWithSets {
        val date = today.minusDays(daysAgo)
        val start = date.atTime(18, 0).atZone(TestCatalog.zone).toInstant()
        val numbers = mutableMapOf<Long, Int>()
        return SessionWithSets(
            WorkoutSession(id = id, userId = 1, templateId = null, name = "x", date = date, startedAt = start, finishedAt = start.plusSeconds(3600)),
            sets.map { (exercise, set) ->
                val number = (numbers[exercise.id] ?: 0) + 1
                numbers[exercise.id] = number
                WorkoutSetWithExercise(
                    WorkoutSet(
                        id = nextSetId++, sessionId = id, exerciseId = exercise.id, setNumber = number,
                        weightKg = set.weightKg, reps = set.reps, targetReps = targetReps, completedAt = start,
                    ),
                    exercise,
                )
            },
        )
    }

    private fun times(n: Int, exercise: Exercise, weight: Double, reps: Int) = Array(n) { exercise to ParsedSet(weight, reps) }

    private fun tip(type: RecommendationType, key: String, daysAgo: Long, status: RecommendationStatus = RecommendationStatus.ACTIVE, exerciseId: Long? = null, id: Long = 1) =
        Recommendation(
            id = id, userId = 1, type = type, title = "t", message = "m", reason = "r", dedupeKey = key,
            relatedExerciseId = exerciseId, status = status, createdAt = now.minus(Duration.ofDays(daysAgo)),
        )

    private fun day(daysAgo: Long, protein: Double) =
        DailyNutrition(today.minusDays(daysAgo), 2000.0, protein, 200.0, 60.0, 25.0, entryCount = 4)

    // ---- The demo account

    @Test
    fun demoHistoryEarnsAllThreeTips() {
        val tips = RecommendationEngine.evaluate(demoInputs()).newTips
        assertEquals(
            setOf(RecommendationType.CALORIE_ADJUSTMENT, RecommendationType.INCREASE_WEIGHT, RecommendationType.PROTEIN_REMINDER),
            tips.map { it.type }.toSet(),
        )
        val calorie = tips.filterIsInstance<TipDraft.Calorie>().single()
        assertEquals(CalorieReason.LOSE_STALLED, calorie.reason)
        assertEquals(-150, calorie.deltaKcal)
        assertTrue(calorie.weeklyChangeKg > -0.25)

        val benchTip = tips.filterIsInstance<TipDraft.IncreaseWeight>().single { it.exercise.id == bench.id }
        assertTrue(benchTip.planned)
        assertEquals(benchTip.weightKg + 2.5, benchTip.nextWeightKg, 0.0)

        val protein = tips.filterIsInstance<TipDraft.Protein>().single()
        assertTrue(protein.percent in 70..89)
        assertTrue(tips.count { it.type == RecommendationType.INCREASE_WEIGHT } <= RecommendationEngine.MAX_WEIGHT_TIPS)
    }

    @Test
    fun demoTipsForAnySeedDay() {
        (0L..6L).forEach { offset ->
            val day = today.plusDays(offset)
            val tips = RecommendationEngine.evaluate(demoInputs(TestCatalog.demoHistory(today = day), day)).newTips
            assertEquals("seed day +$offset", 3, tips.map { it.type }.toSet().size)
        }
    }

    // ---- 1. Calories

    @Test
    fun calorieTipFollowsTheGoal() {
        val flat = weights(80.0, 0.0)
        assertNull(RecommendationEngine.evaluate(inputs(profile.copy(goal = Goal.MAINTAIN), flat)).newTips.firstOrNull())

        val gainStalled = RecommendationEngine.evaluate(inputs(profile.copy(goal = Goal.GAIN_MUSCLE), flat)).newTips.single() as TipDraft.Calorie
        assertEquals(CalorieReason.GAIN_STALLED, gainStalled.reason)
        assertEquals(150, gainStalled.deltaKcal)

        val drifting = RecommendationEngine.evaluate(inputs(profile.copy(goal = Goal.MAINTAIN), weights(80.0, 0.06))).newTips.single() as TipDraft.Calorie
        assertEquals(CalorieReason.MAINTAIN_DRIFT, drifting.reason)
        assertEquals(-100, drifting.deltaKcal)

        val tooFast = RecommendationEngine.evaluate(inputs(profile, weights(90.0, -0.2))).newTips.single() as TipDraft.Calorie
        assertEquals(CalorieReason.LOSE_TOO_FAST, tooFast.reason)
        assertEquals(150, tooFast.deltaKcal)

        // Losing 0.5 kg a week is on track: nothing to say.
        assertTrue(RecommendationEngine.evaluate(inputs(profile, weights(90.0, -0.5 / 7))).newTips.isEmpty())
    }

    @Test
    fun calorieTipNeedsEnoughWeighInsAndRespectsTheFloor() {
        assertTrue(RecommendationEngine.evaluate(inputs(weights = weights(80.0, 0.0).takeLast(7))).newTips.isEmpty())
        val small = profile.copy(sex = Sex.FEMALE, baseCalorieTarget = 1300, calorieAdjustment = 0)
        assertTrue(RecommendationEngine.evaluate(inputs(small, weights(60.0, 0.0))).newTips.isEmpty())
    }

    @Test
    fun calorieTipAtMostEveryTwoWeeks() {
        val flat = weights(80.0, 0.0)
        val recent = tip(RecommendationType.CALORIE_ADJUSTMENT, "CALORIE_ADJUSTMENT:old", daysAgo = 3, status = RecommendationStatus.DISMISSED)
        assertTrue(RecommendationEngine.evaluate(inputs(weights = flat, existing = listOf(recent))).newTips.isEmpty())
        val old = recent.copy(createdAt = now.minus(Duration.ofDays(15)))
        assertEquals(1, RecommendationEngine.evaluate(inputs(weights = flat, existing = listOf(old))).newTips.size)
        // An active one nobody touched for two weeks is withdrawn.
        val forgotten = old.copy(id = 7, status = RecommendationStatus.ACTIVE)
        assertEquals(listOf(7L), RecommendationEngine.evaluate(inputs(existing = listOf(forgotten))).expiredIds)
    }

    // ---- 2. Add weight

    @Test
    fun textLoggedSetsEarnAWeightTip() {
        val sameSets = session(1, daysAgo = 2, *times(3, squat, 100.0, 5))
        val tip = RecommendationEngine.evaluate(inputs(sessions = listOf(sameSets))).newTips.single() as TipDraft.IncreaseWeight
        assertEquals(squat.id, tip.exercise.id)
        assertEquals(105.0, tip.nextWeightKg, 0.0)
        assertEquals(false, tip.planned)
        assertEquals("INCREASE_WEIGHT:${squat.id}:${today.minusDays(2)}", tip.dedupeKey)

        val uneven = session(2, daysAgo = 2, squat to ParsedSet(100.0, 5), squat to ParsedSet(100.0, 5), squat to ParsedSet(100.0, 4))
        assertTrue(RecommendationEngine.evaluate(inputs(sessions = listOf(uneven))).newTips.isEmpty())
        val twoSets = session(3, daysAgo = 2, *times(2, squat, 100.0, 5))
        assertTrue(RecommendationEngine.evaluate(inputs(sessions = listOf(twoSets))).newTips.isEmpty())
        val tooOld = session(4, daysAgo = 20, *times(3, squat, 100.0, 5))
        assertTrue(RecommendationEngine.evaluate(inputs(sessions = listOf(tooOld))).newTips.isEmpty())
    }

    @Test
    fun plannedRepsAndBodyweight() {
        val planned = session(1, daysAgo = 1, *times(2, bench, 60.0, 8), targetReps = 8)
        val plannedTip = RecommendationEngine.evaluate(inputs(sessions = listOf(planned))).newTips.single() as TipDraft.IncreaseWeight
        assertTrue(plannedTip.planned)
        val missed = session(2, daysAgo = 1, bench to ParsedSet(60.0, 8), bench to ParsedSet(60.0, 7), targetReps = 8)
        assertTrue(RecommendationEngine.evaluate(inputs(sessions = listOf(missed))).newTips.isEmpty())

        val pullUps = session(3, daysAgo = 1, *times(3, pullUp, 0.0, 10))
        val repsTip = RecommendationEngine.evaluate(inputs(sessions = listOf(pullUps))).newTips.single() as TipDraft.IncreaseWeight
        assertTrue(repsTip.isBodyweight)
        assertEquals(11.0, repsTip.suggestedValue, 0.0)
    }

    @Test
    fun onlyTheLatestWorkoutCountsAndOldTipsAreWithdrawn() {
        val good = session(1, daysAgo = 5, *times(3, squat, 100.0, 5))
        val worse = session(2, daysAgo = 1, squat to ParsedSet(105.0, 5), squat to ParsedSet(105.0, 3), squat to ParsedSet(105.0, 3))
        val oldTip = tip(
            RecommendationType.INCREASE_WEIGHT, "INCREASE_WEIGHT:${squat.id}:${today.minusDays(5)}",
            daysAgo = 4, exerciseId = squat.id, id = 9,
        )
        val result = RecommendationEngine.evaluate(inputs(sessions = listOf(good, worse), existing = listOf(oldTip)))
        assertTrue(result.newTips.isEmpty())
        assertEquals(listOf(9L), result.expiredIds)
    }

    @Test
    fun atMostTwoWeightTips() {
        val names = listOf("Back squat", "Barbell bench press", "Deadlift", "Barbell row")
        val sessions = names.mapIndexed { i, name -> session(i + 1L, daysAgo = i.toLong(), *times(3, exercise(name), 80.0, 5)) }
        val tips = RecommendationEngine.evaluate(inputs(sessions = sessions)).newTips
        assertEquals(2, tips.size)
        // The most recent workouts first.
        assertEquals(listOf(squat.id, bench.id), tips.map { it.relatedExerciseId })

        val active = tip(RecommendationType.INCREASE_WEIGHT, "INCREASE_WEIGHT:99:${today}", daysAgo = 0, exerciseId = 99)
        assertEquals(1, RecommendationEngine.evaluate(inputs(sessions = sessions, existing = listOf(active))).newTips.size)
    }

    // ---- 3. Protein

    @Test
    fun proteinReminderAndItsWithdrawal() {
        val target = profile.proteinTargetG.toDouble()
        val low = (1L..7L).map { day(it, target * 0.7) }
        val tip = RecommendationEngine.evaluate(inputs(daily = low)).newTips.single() as TipDraft.Protein
        assertEquals(70, tip.percent)

        // Three logged days are not enough to judge; today doesn't count.
        assertTrue(RecommendationEngine.evaluate(inputs(daily = low.take(3) + day(0, 0.0))).newTips.isEmpty())

        val active = tip(RecommendationType.PROTEIN_REMINDER, "PROTEIN_REMINDER:x", daysAgo = 2, id = 5)
        assertTrue(RecommendationEngine.evaluate(inputs(daily = low, existing = listOf(active))).newTips.isEmpty())
        val good = (1L..7L).map { day(it, target) }
        assertEquals(listOf(5L), RecommendationEngine.evaluate(inputs(daily = good, existing = listOf(active))).expiredIds)
    }

    @Test
    fun theSameTipIsNeverCreatedTwice() {
        val first = RecommendationEngine.evaluate(demoInputs()).newTips
        val saved = first.mapIndexed { i, draft -> tip(draft.type, draft.dedupeKey, daysAgo = 0, exerciseId = draft.relatedExerciseId, id = i + 1L) }
        assertTrue(RecommendationEngine.evaluate(demoInputs(existing = saved)).newTips.isEmpty())
    }
}
