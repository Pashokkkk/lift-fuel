package com.example.liftfuel.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.liftfuel.data.local.entity.Recommendation
import com.example.liftfuel.data.local.entity.RecommendationStatus
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface RecommendationDao {

    @Query("SELECT * FROM recommendations WHERE userId = :userId AND status = 'ACTIVE' ORDER BY createdAt DESC")
    fun observeActive(userId: Long): Flow<List<Recommendation>>

    /** Returns -1 when this user already has a tip with the same dedupeKey. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(recommendation: Recommendation): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfNew(recommendations: List<Recommendation>): List<Long>

    /** What the rule engine needs to avoid repeating itself: active tips and everything from the last two weeks. */
    @Query("SELECT * FROM recommendations WHERE userId = :userId AND (status = 'ACTIVE' OR createdAt >= :since)")
    suspend fun getActiveOrCreatedSince(userId: Long, since: Instant): List<Recommendation>

    @Query("SELECT * FROM recommendations WHERE id = :id")
    suspend fun getById(id: Long): Recommendation?

    @Query("UPDATE recommendations SET status = :status, resolvedAt = :resolvedAt WHERE id = :id")
    suspend fun setStatus(id: Long, status: RecommendationStatus, resolvedAt: Instant)
}
