package com.example.liftfuel.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.liftfuel.data.local.entity.UserProfile
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface UserProfileDao {

    /** Emits null until the user has finished onboarding. */
    @Query("SELECT * FROM user_profile WHERE userId = :userId")
    fun observe(userId: Long): Flow<UserProfile?>

    @Query("SELECT * FROM user_profile WHERE userId = :userId")
    suspend fun get(userId: Long): UserProfile?

    @Upsert
    suspend fun upsert(profile: UserProfile)

    @Query("UPDATE user_profile SET calorieAdjustment = :adjustment, updatedAt = :updatedAt WHERE userId = :userId")
    suspend fun setCalorieAdjustment(userId: Long, adjustment: Int, updatedAt: Instant)
}
