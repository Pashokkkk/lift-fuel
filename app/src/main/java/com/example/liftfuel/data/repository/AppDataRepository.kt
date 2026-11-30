package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.Reminder
import com.example.liftfuel.data.local.model.TableCounts
import com.example.liftfuel.data.seed.DatabaseSeeder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Settings-level data: reminders, table counts and "reset all data". */
class AppDataRepository(
    private val db: LiftFuelDatabase,
    private val seeder: DatabaseSeeder,
    private val seedDemoData: Boolean,
) {
    fun observeReminders(): Flow<List<Reminder>> = db.reminderDao().observeAll()

    fun observeCounts(): Flow<TableCounts> = db.statsDao().observeCounts()

    suspend fun setReminderEnabled(id: Long, enabled: Boolean) = db.reminderDao().setEnabled(id, enabled)

    /** Deletes everything and seeds again (catalog, plus the demo user in debug builds). */
    suspend fun resetAllData() {
        withContext(Dispatchers.IO) { db.clearAllTables() }
        seeder.seedIfEmpty(includeDemoData = seedDemoData)
    }
}
