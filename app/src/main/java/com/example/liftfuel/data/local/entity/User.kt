package com.example.liftfuel.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * A local account. Every user-owned table has a `userId` column pointing here, so each person
 * sees only their own data, and deleting the user deletes all of it (ON DELETE CASCADE).
 *
 * The password is never stored: only a salted PBKDF2 hash (see PasswordHasher).
 */
@Entity(
    tableName = "users",
    indices = [Index(value = ["login"], unique = true)],
)
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Email or username, trimmed and lower-cased. */
    val login: String,
    val displayName: String,
    /** Base64 PBKDF2-HMAC-SHA256 hash. */
    val passwordHash: String,
    /** Base64 random salt, unique per user. */
    val passwordSalt: String,
    val createdAt: Instant,
    val lastLoginAt: Instant? = null,
)
