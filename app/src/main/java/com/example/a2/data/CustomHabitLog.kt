package com.example.a2.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "custom_habit_logs",
    primaryKeys = ["dateEpochDay", "habitId"],
    foreignKeys = [
        ForeignKey(
            entity = CustomHabit::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("habitId")],
)
data class CustomHabitLog(
    val dateEpochDay: Long,
    val habitId: Long,
)
