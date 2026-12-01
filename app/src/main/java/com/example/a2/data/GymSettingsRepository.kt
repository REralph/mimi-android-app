package com.example.a2.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "gym_settings"
private const val KEY_VIBRATE = "vibrate_on_rest_timer_finish"
private const val KEY_KEEP_SCREEN_ON = "keep_screen_on_during_workout"

/** Singleton (like PromptSettingsRepository) so the Gym Settings screen and the background
 * RestTimerWorker — which isn't backed by a ViewModel — read the same persisted values. */
class GymSettingsRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<GymSettings> = _settings

    private fun readSettings() = GymSettings(
        vibrateOnRestTimerFinish = prefs.getBoolean(KEY_VIBRATE, true),
        keepScreenOnDuringWorkout = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
    )

    fun update(transform: (GymSettings) -> GymSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_VIBRATE, updated.vibrateOnRestTimerFinish)
            .putBoolean(KEY_KEEP_SCREEN_ON, updated.keepScreenOnDuringWorkout)
            .apply()
        _settings.value = updated
    }

    /** Plain synchronous read for callers without a StateFlow subscriber, e.g. RestTimerWorker. */
    fun currentSettings(): GymSettings = readSettings()

    companion object {
        @Volatile
        private var instance: GymSettingsRepository? = null

        fun getInstance(context: Context): GymSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: GymSettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
