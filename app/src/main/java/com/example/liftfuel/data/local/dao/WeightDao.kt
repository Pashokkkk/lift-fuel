package com.example.liftfuel.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.liftfuel.data.local.entity.WeightEntry
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface WeightDao {

    @Query("SELECT * FROM weight_entries WHERE userId = :userId ORDER BY date ASC")
    fun observeAll(userId: Long): Flow<List<WeightEntry>>

    @Query("SELECT * FROM weight_entries WHERE userId = :userId AND date BETWEEN :from AND :to ORDER BY date ASC")
    fun observeBetween(userId: Long, from: LocalDate, to: LocalDate): Flow<List<WeightEntry>>

    @Query("SELECT * FROM weight_entries WHERE userId = :userId AND date BETWEEN :from AND :to ORDER BY date ASC")
    suspend fun getBetween(userId: Long, from: LocalDate, to: LocalDate): List<WeightEntry>

    @Query("SELECT * FROM weight_entries WHERE userId = :userId ORDER BY date DESC LIMIT 1")
    fun observeLatest(userId: Long): Flow<WeightEntry?>

    @Query("SELECT * FROM weight_entries WHERE userId = :userId ORDER BY date DESC LIMIT 1")
    suspend fun getLatest(userId: Long): WeightEntry?

    /** (userId, date) is unique, so logging twice on one day replaces the earlier value. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(entry: WeightEntry): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<WeightEntry>): List<Long>

    @Query("DELETE FROM weight_entries WHERE id = :id AND userId = :userId")
    suspend fun delete(userId: Long, id: Long)
}
