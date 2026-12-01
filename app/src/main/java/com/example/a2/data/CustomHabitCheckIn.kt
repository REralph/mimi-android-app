package com.example.a2.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Marks a date as having had its daily check-in completed, independent of which (if any)
 * habits were actually toggled — lets an explicit "None" be told apart from "never answered". */
@Entity(tableName = "custom_habit_checkins")
data class CustomHabitCheckIn(
    @PrimaryKey val dateEpochDay: Long,
)
