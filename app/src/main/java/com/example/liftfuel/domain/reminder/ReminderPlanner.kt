package com.example.liftfuel.domain.reminder

import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.ReminderType
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What the user has done today: reminders skip what is already logged. */
data class ReminderFacts(
    val mealTypesLogged: Set<MealType>,
    val entryCount: Int,
    val kcal: Double,
    val proteinG: Double,
    /** 0 when the user has no profile yet. */
    val kcalTarget: Int,
    val proteinTargetG: Int,
    val workedOutToday: Boolean,
    /** Name of the most recent earlier workout, for "Last time: …". */
    val lastWorkoutName: String?,
)

/** A reminder worth showing. The Android side turns it into notification text. */
sealed interface ReminderNotice {
    data class LogMeal(val mealType: MealType) : ReminderNotice

    data class WorkoutDay(val lastWorkoutName: String?) : ReminderNotice

    data class DailySummary(
        val kcal: Int,
        val kcalTarget: Int,
        val proteinG: Int,
        val proteinTargetG: Int,
    ) : ReminderNotice {
        /** Below 90 % of the protein target, the same threshold as the protein tip. */
        val proteinLow: Boolean get() = proteinTargetG > 0 && proteinG < proteinTargetG * 0.9

        /** Targets are 0 only if the profile is missing; then the text shows plain totals. */
        val hasTargets: Boolean get() = kcalTarget > 0 && proteinTargetG > 0
    }

    data object NothingLogged : ReminderNotice
}

/** Pure rules for daily reminders: when the next one is due and whether it is worth showing. */
object ReminderPlanner {

    /** A late reminder (phone asleep, battery saver) is dropped after this, so a 21:00 summary never comes at 3 am. */
    val LATE_LIMIT: Duration = Duration.ofHours(3)

    /** The first day-and-time slot strictly after [now]; null when no day is chosen. */
    fun nextOccurrence(now: LocalDateTime, time: LocalTime, days: Set<DayOfWeek>): LocalDateTime? {
        if (days.isEmpty()) return null
        for (offset in 0L..7L) {
            val date = now.toLocalDate().plusDays(offset)
            val slot = date.atTime(time)
            if (date.dayOfWeek in days && slot.isAfter(now)) return slot
        }
        return null
    }

    /** True when [now] is today's slot or a little after it (WorkManager may run a few minutes late, never early). */
    fun isOnTime(now: LocalDateTime, time: LocalTime, days: Set<DayOfWeek>): Boolean {
        val today: LocalDate = now.toLocalDate()
        if (today.dayOfWeek !in days) return false
        val slot = today.atTime(time)
        return !now.isBefore(slot.minusMinutes(5)) && !now.isAfter(slot.plus(LATE_LIMIT))
    }

    /** Which meal a meal reminder is about, from its time: before 11 breakfast, before 16 lunch, then dinner. */
    fun mealTypeFor(time: LocalTime): MealType = when {
        time.isBefore(LocalTime.of(11, 0)) -> MealType.BREAKFAST
        time.isBefore(LocalTime.of(16, 0)) -> MealType.LUNCH
        else -> MealType.DINNER
    }

    /**
     * Null = nothing to say (the meal or workout is already logged). [force] is the "Send a test now"
     * button: always returns a notice so the user can see what it looks like.
     */
    fun decide(type: ReminderType, time: LocalTime, facts: ReminderFacts, force: Boolean = false): ReminderNotice? =
        when (type) {
            ReminderType.MEAL_LOGGING -> {
                val meal = mealTypeFor(time)
                if (meal in facts.mealTypesLogged && !force) null else ReminderNotice.LogMeal(meal)
            }
            ReminderType.WORKOUT_DAY ->
                if (facts.workedOutToday && !force) null else ReminderNotice.WorkoutDay(facts.lastWorkoutName)
            ReminderType.DAILY_SUMMARY -> when {
                facts.entryCount == 0 -> ReminderNotice.NothingLogged
                else -> ReminderNotice.DailySummary(
                    kcal = Math.round(facts.kcal).toInt(),
                    kcalTarget = facts.kcalTarget,
                    proteinG = Math.round(facts.proteinG).toInt(),
                    proteinTargetG = facts.proteinTargetG,
                )
            }
        }
}
