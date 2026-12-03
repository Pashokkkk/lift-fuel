package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.Reminder
import com.example.liftfuel.data.local.model.TableCounts
import kotlinx.coroutines.flow.Flow

/** Settings-level data for one user: reminders and what is stored. */
class AppDataRepository(private val db: LiftFuelDatabase) {

    fun observeReminders(userId: Long): Flow<List<Reminder>> = db.reminderDao().observeAll(userId)

    fun observeCounts(userId: Long): Flow<TableCounts> = db.statsDao().observeCounts(userId)

    suspend fun setReminderEnabled(userId: Long, id: Long, enabled: Boolean) =
        db.reminderDao().setEnabled(userId, id, enabled)
}
