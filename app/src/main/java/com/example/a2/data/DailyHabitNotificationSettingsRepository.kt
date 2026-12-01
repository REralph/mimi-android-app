package com.example.a2.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "daily_habit_notification_settings"
private const val KEY_ENABLED = "enabled"
private const val KEY_HOUR = "hour"
private const val KEY_MINUTE = "minute"
private const val DEFAULT_HOUR = 6
private const val DEFAULT_MINUTE = 0

/** Singleton (like GymSettingsRepository) so the Settings screen and the background
 * DailyHabitNotificationWorker — which isn't backed by a ViewModel — read the same persisted
 * values. */
class DailyHabitNotificationSettingsRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<DailyHabitNotificationSettings> = _settings

    private fun readSettings() = DailyHabitNotificationSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        hour = prefs.getInt(KEY_HOUR, DEFAULT_HOUR),
        minute = prefs.getInt(KEY_MINUTE, DEFAULT_MINUTE),
    )

    fun update(transform: (DailyHabitNotificationSettings) -> DailyHabitNotificationSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_ENABLED, updated.enabled)
            .putInt(KEY_HOUR, updated.hour)
            .putInt(KEY_MINUTE, updated.minute)
            .apply()
        _settings.value = updated
    }

    /** Plain synchronous read for callers without a StateFlow subscriber, e.g.
     * DailyHabitNotificationWorker. */
    fun currentSettings(): DailyHabitNotificationSettings = readSettings()

    companion object {
        @Volatile
        private var instance: DailyHabitNotificationSettingsRepository? = null

        fun getInstance(context: Context): DailyHabitNotificationSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: DailyHabitNotificationSettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
