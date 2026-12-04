package com.example.liftfuel.data.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * One unique WorkManager job per reminder ("reminder-<id>"). WorkManager keeps the plan across
 * app restarts and reboots; the run can be a few minutes late when the phone saves battery.
 */
class WorkManagerReminderScheduler(context: Context) : ReminderScheduler {

    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun schedule(reminderId: Long, delay: Duration) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReminderWorker.KEY_REMINDER_ID to reminderId))
            .addTag(TAG)
            .build()
        workManager.enqueueUniqueWork(uniqueName(reminderId), ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel(reminderId: Long) {
        workManager.cancelUniqueWork(uniqueName(reminderId))
    }

    override fun runTestNow(reminderId: Long) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInputData(workDataOf(ReminderWorker.KEY_REMINDER_ID to reminderId, ReminderWorker.KEY_TEST to true))
            .addTag(TAG)
            .build()
        workManager.enqueue(request)
    }

    private fun uniqueName(reminderId: Long) = "reminder-$reminderId"

    companion object {
        const val TAG = "reminders"
    }
}
