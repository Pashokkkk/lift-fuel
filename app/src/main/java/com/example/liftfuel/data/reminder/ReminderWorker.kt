package com.example.liftfuel.data.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.liftfuel.LiftFuelApp

/** Runs when a reminder is due: asks the repository what to say and shows the notification. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_REMINDER_ID, -1L)
        if (id < 0) return Result.success()
        val container = (applicationContext as LiftFuelApp).container
        container.databaseReady.await()
        val notice = container.reminderRepository.onDue(id, test = inputData.getBoolean(KEY_TEST, false))
        if (notice != null) ReminderNotifier(applicationContext).show(id, notice)
        return Result.success()
    }

    companion object {
        const val KEY_REMINDER_ID = "reminderId"
        const val KEY_TEST = "test"
    }
}
