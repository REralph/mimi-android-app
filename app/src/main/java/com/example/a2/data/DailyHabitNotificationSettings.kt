package com.example.a2.data

/** User-configurable daily habit-logging notification — see DailyHabitNotificationScheduler (when
 * it fires), DailyHabitNotifier (what it looks like) and SettingsScreen (where it's configured).
 * Always silent regardless of [enabled] — there is no separate sound toggle because the
 * notification must never make noise, only [enabled]/[hour]/[minute] are user-adjustable. */
data class DailyHabitNotificationSettings(
    val enabled: Boolean = false,
    val hour: Int = 6,
    val minute: Int = 0,
)
