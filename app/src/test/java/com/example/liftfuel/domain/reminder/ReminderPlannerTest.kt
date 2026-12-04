package com.example.liftfuel.domain.reminder

import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDateTime
import java.time.LocalTime

class ReminderPlannerTest {

    private val everyDay = DayOfWeek.entries.toSet()
    private val workoutDays = setOf(MONDAY, WEDNESDAY, FRIDAY)

    // 2026-12-04 is a Friday.
    private val fridayMorning = LocalDateTime.of(2026, 12, 4, 9, 0)

    private val noFacts = ReminderFacts(
        mealTypesLogged = emptySet(),
        entryCount = 0,
        kcal = 0.0,
        proteinG = 0.0,
        kcalTarget = 2200,
        proteinTargetG = 150,
        workedOutToday = false,
        lastWorkoutName = null,
    )

    @Test
    fun `next run is later today when the time hasn't come yet`() {
        assertEquals(
            LocalDateTime.of(2026, 12, 4, 13, 30),
            ReminderPlanner.nextOccurrence(fridayMorning, LocalTime.of(13, 30), everyDay),
        )
    }

    @Test
    fun `next run moves to tomorrow once today's time has passed or is now`() {
        val lunch = LocalTime.of(13, 30)
        assertEquals(LocalDateTime.of(2026, 12, 5, 13, 30), ReminderPlanner.nextOccurrence(fridayMorning.withHour(14), lunch, everyDay))
        assertEquals(
            LocalDateTime.of(2026, 12, 5, 13, 30),
            ReminderPlanner.nextOccurrence(LocalDateTime.of(2026, 12, 4, 13, 30), lunch, everyDay),
        )
    }

    @Test
    fun `workout reminder skips to the next chosen weekday`() {
        // Friday 18:00, after the 17:00 slot → next is Monday 7 December.
        assertEquals(
            LocalDateTime.of(2026, 12, 7, 17, 0),
            ReminderPlanner.nextOccurrence(fridayMorning.withHour(18), LocalTime.of(17, 0), workoutDays),
        )
        // Only Friday chosen and it's past the time → a week later.
        assertEquals(
            LocalDateTime.of(2026, 12, 11, 8, 0),
            ReminderPlanner.nextOccurrence(fridayMorning, LocalTime.of(8, 0), setOf(FRIDAY)),
        )
        assertNull(ReminderPlanner.nextOccurrence(fridayMorning, LocalTime.of(8, 0), emptySet()))
    }

    @Test
    fun `a run counts only on a chosen day, from 5 minutes early to 3 hours late`() {
        val summary = LocalTime.of(21, 0)
        val friday9pm = LocalDateTime.of(2026, 12, 4, 21, 0)
        assertTrue(ReminderPlanner.isOnTime(friday9pm, summary, everyDay))
        assertTrue(ReminderPlanner.isOnTime(friday9pm.plusMinutes(170), summary, everyDay))
        assertTrue(ReminderPlanner.isOnTime(friday9pm.minusMinutes(4), summary, everyDay))
        assertFalse(ReminderPlanner.isOnTime(friday9pm.minusMinutes(30), summary, everyDay))
        // Phone asleep overnight: the summary arriving at 1 am the next day is dropped.
        assertFalse(ReminderPlanner.isOnTime(LocalDateTime.of(2026, 12, 5, 1, 0), summary, everyDay))
        assertFalse(ReminderPlanner.isOnTime(friday9pm, summary, setOf(MONDAY)))
    }

    @Test
    fun `meal reminder is about breakfast, lunch or dinner depending on its time`() {
        assertEquals(MealType.BREAKFAST, ReminderPlanner.mealTypeFor(LocalTime.of(8, 30)))
        assertEquals(MealType.LUNCH, ReminderPlanner.mealTypeFor(LocalTime.of(11, 0)))
        assertEquals(MealType.LUNCH, ReminderPlanner.mealTypeFor(LocalTime.of(13, 30)))
        assertEquals(MealType.DINNER, ReminderPlanner.mealTypeFor(LocalTime.of(19, 0)))
    }

    @Test
    fun `meal reminder stays quiet when that meal is already logged, unless it's a test`() {
        val lunch = LocalTime.of(13, 30)
        assertEquals(ReminderNotice.LogMeal(MealType.LUNCH), ReminderPlanner.decide(ReminderType.MEAL_LOGGING, lunch, noFacts))
        val loggedLunch = noFacts.copy(mealTypesLogged = setOf(MealType.BREAKFAST, MealType.LUNCH), entryCount = 3)
        assertNull(ReminderPlanner.decide(ReminderType.MEAL_LOGGING, lunch, loggedLunch))
        assertEquals(
            ReminderNotice.LogMeal(MealType.LUNCH),
            ReminderPlanner.decide(ReminderType.MEAL_LOGGING, lunch, loggedLunch, force = true),
        )
        // Only breakfast logged: the lunch reminder still comes.
        val onlyBreakfast = noFacts.copy(mealTypesLogged = setOf(MealType.BREAKFAST), entryCount = 1)
        assertEquals(ReminderNotice.LogMeal(MealType.LUNCH), ReminderPlanner.decide(ReminderType.MEAL_LOGGING, lunch, onlyBreakfast))
    }

    @Test
    fun `workout reminder mentions the last workout and skips days already trained`() {
        val five = LocalTime.of(17, 0)
        assertEquals(
            ReminderNotice.WorkoutDay("Full body A"),
            ReminderPlanner.decide(ReminderType.WORKOUT_DAY, five, noFacts.copy(lastWorkoutName = "Full body A")),
        )
        assertNull(ReminderPlanner.decide(ReminderType.WORKOUT_DAY, five, noFacts.copy(workedOutToday = true)))
    }

    @Test
    fun `daily summary compares the day with the goals`() {
        val nine = LocalTime.of(21, 0)
        assertEquals(ReminderNotice.NothingLogged, ReminderPlanner.decide(ReminderType.DAILY_SUMMARY, nine, noFacts))

        val day = noFacts.copy(mealTypesLogged = setOf(MealType.LUNCH), entryCount = 4, kcal = 1849.6, proteinG = 95.4)
        val summary = ReminderPlanner.decide(ReminderType.DAILY_SUMMARY, nine, day) as ReminderNotice.DailySummary
        assertEquals(ReminderNotice.DailySummary(kcal = 1850, kcalTarget = 2200, proteinG = 95, proteinTargetG = 150), summary)
        assertTrue(summary.hasTargets)
        assertTrue(summary.proteinLow) // 95 < 90 % of 150

        val enoughProtein = ReminderPlanner.decide(ReminderType.DAILY_SUMMARY, nine, day.copy(proteinG = 140.0)) as ReminderNotice.DailySummary
        assertFalse(enoughProtein.proteinLow) // 140 ≥ 135

        val noProfile = ReminderPlanner.decide(ReminderType.DAILY_SUMMARY, nine, day.copy(kcalTarget = 0, proteinTargetG = 0)) as ReminderNotice.DailySummary
        assertFalse(noProfile.hasTargets)
        assertFalse(noProfile.proteinLow)
    }
}
