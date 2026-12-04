package com.example.liftfuel.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.liftfuel.data.local.entity.User
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface UserDao {

    @Query("SELECT * FROM users WHERE id = :id")
    fun observe(id: Long): Flow<User?>

    @Query("SELECT * FROM users WHERE id = :id")
    suspend fun getById(id: Long): User?

    /** [login] must already be trimmed and lower-cased. */
    @Query("SELECT * FROM users WHERE login = :login LIMIT 1")
    suspend fun findByLogin(login: String): User?

    /** Fails with a constraint error if the login is taken (checked first by the repository). */
    @Insert
    suspend fun insert(user: User): Long

    @Query("UPDATE users SET lastLoginAt = :at WHERE id = :id")
    suspend fun setLastLogin(id: Long, at: Instant)

    /** Also deletes everything the user logged (all user tables use ON DELETE CASCADE). */
    @Query("DELETE FROM users WHERE id = :id")
    suspend fun delete(id: Long)
}
