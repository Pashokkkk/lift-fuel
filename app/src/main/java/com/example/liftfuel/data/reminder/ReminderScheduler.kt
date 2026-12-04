package com.example.liftfuel.data.reminder

import java.time.Duration

/** Plans when a reminder runs; the app uses WorkManager ([WorkManagerReminderScheduler]). */
interface ReminderScheduler {
    /** Runs the reminder once after [delay]; replaces any earlier plan for the same reminder. */
    fun schedule(reminderId: Long, delay: Duration)

    fun cancel(reminderId: Long)

    /** "Send a test now": runs it right away, without changing the daily plan. */
    fun runTestNow(reminderId: Long)
}
