package com.example.liftfuel.data.repository

import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.model.TableCounts
import kotlinx.coroutines.flow.Flow

/** What this user has stored (the More tab). Reminders: see ReminderRepository. */
class AppDataRepository(private val db: LiftFuelDatabase) {

    fun observeCounts(userId: Long): Flow<TableCounts> = db.statsDao().observeCounts(userId)
}
