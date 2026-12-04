package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.Reminder
import com.example.liftfuel.data.local.entity.dailyCalorieTarget
import com.example.liftfuel.data.reminder.ReminderScheduler
import com.example.liftfuel.domain.reminder.ReminderFacts
import com.example.liftfuel.domain.reminder.ReminderNotice
import com.example.liftfuel.domain.reminder.ReminderPlanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Daily reminders: settings for the More tab, plus what a due reminder should say.
 * Each enabled reminder has one planned run; when it runs, the next one is planned.
 */
class ReminderRepository(
    private val db: LiftFuelDatabase,
    private val scheduler: ReminderScheduler,
    /** Who is logged in now: reminders of other accounts on this phone stay quiet. */
    private val currentUserId: () -> Long?,
    private val clock: Clock,
) {
    private val dao get() = db.reminderDao()

    fun observe(userId: Long): Flow<List<Reminder>> = dao.observeAll(userId)

    suspend fun setEnabled(userId: Long, id: Long, enabled: Boolean) {
        dao.setEnabled(userId, id, enabled)
        val reminder = dao.get(id)?.takeIf { it.userId == userId } ?: return
        if (enabled) planNext(reminder) else scheduler.cancel(id)
    }

    /** New time and days; returns false when nothing was saved (not this user's reminder, or no day chosen). */
    suspend fun update(userId: Long, id: Long, time: LocalTime, days: Set<DayOfWeek>): Boolean {
        if (days.isEmpty()) return false
        val reminder = dao.get(id)?.takeIf { it.userId == userId } ?: return false
        val updated = reminder.copy(timeOfDay = time.withSecond(0).withNano(0), days = days)
        dao.update(updated)
        if (updated.enabled) planNext(updated)
        return true
    }

    /** "Send a test now" in the edit dialog. */
    suspend fun sendTest(userId: Long, id: Long) {
        val reminder = dao.get(id)?.takeIf { it.userId == userId } ?: return
        scheduler.runTestNow(reminder.id)
    }

    /** On app start: make sure every enabled reminder on this phone has its next run planned. */
    suspend fun syncAll() {
        dao.getEnabled().forEach { planNext(it) }
    }

    /**
     * Called by the worker when a reminder is due. Plans the next run, then returns what to show,
     * or null when there is nothing to say (already logged, someone else logged in, or far too late).
     */
    suspend fun onDue(id: Long, test: Boolean): ReminderNotice? {
        val reminder = dao.get(id) ?: return null // deleted with its account
        val now = LocalDateTime.now(clock)
        if (!test) {
            if (!reminder.enabled) return null
            planNext(reminder, after = now.plusMinutes(1))
            if (!ReminderPlanner.isOnTime(now, reminder.timeOfDay, reminder.days)) return null
        }
        if (reminder.userId != currentUserId()) return null
        val facts = factsFor(reminder.userId, now.toLocalDate())
        return ReminderPlanner.decide(reminder.type, reminder.timeOfDay, facts, force = test)
    }

    private suspend fun planNext(reminder: Reminder, after: LocalDateTime = LocalDateTime.now(clock)) {
        val next = ReminderPlanner.nextOccurrence(after, reminder.timeOfDay, reminder.days)
        if (next == null) {
            scheduler.cancel(reminder.id)
            return
        }
        // Through ZonedDateTime, so a daylight-saving change doesn't shift the reminder by an hour.
        val delay = Duration.between(ZonedDateTime.now(clock), next.atZone(clock.zone))
        scheduler.schedule(reminder.id, if (delay.isNegative) Duration.ZERO else delay)
    }

    private suspend fun factsFor(userId: Long, today: LocalDate): ReminderFacts {
        val entries = db.mealEntryDao().observeForDate(userId, today).first()
        val totals = db.mealEntryDao().observeTotalsForDate(userId, today).first()
        val profile = db.userProfileDao().get(userId)
        return ReminderFacts(
            mealTypesLogged = entries.map { it.mealType }.toSet(),
            entryCount = entries.size,
            kcal = totals.kcal,
            proteinG = totals.proteinG,
            kcalTarget = profile?.dailyCalorieTarget ?: 0,
            proteinTargetG = profile?.proteinTargetG ?: 0,
            workedOutToday = db.workoutDao().getLatestSessionOn(userId, today) != null,
            lastWorkoutName = db.workoutDao().getLastSessionBefore(userId, today)?.name,
        )
    }
}
