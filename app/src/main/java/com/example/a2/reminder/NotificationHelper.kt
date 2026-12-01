package com.example.a2.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object NotificationHelper {
    const val CHANNEL_ID = "event_reminders"
    const val REST_TIMER_CHANNEL_ID = "rest_timer"
    const val DAILY_HABIT_CHANNEL_ID = "daily_habit_notification"
    const val TASK_CHANNEL_ID = "task_reminders"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Event reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders for calendar events"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(TASK_CHANNEL_ID, "Task reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders for recurring tasks"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(REST_TIMER_CHANNEL_ID, "Rest timer", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts when a workout rest timer finishes"
                enableVibration(true)
            },
        )
        // IMPORTANCE_LOW (never HIGH/DEFAULT) plus an explicit null sound/no vibration: this
        // channel must never make noise, regardless of anything else — see
        // DailyHabitNotificationSettings' doc comment.
        manager.createNotificationChannel(
            NotificationChannel(DAILY_HABIT_CHANNEL_ID, "Daily habit log", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Silent daily reminder to log today's habits"
                setSound(null, null)
                enableVibration(false)
            },
        )
    }
}
