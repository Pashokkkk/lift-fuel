package com.example.liftfuel.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.LocalTime

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("userId")],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val type: ReminderType,
    val label: String,
    val timeOfDay: LocalTime,
    /** Stored as a 7-bit mask (Monday = bit 0), see Converters. */
    val days: Set<DayOfWeek>,
    val enabled: Boolean = false,
)
