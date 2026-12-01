package com.example.a2.data

import android.content.Context
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "day_off_countdown"
private const val KEY_MINUTES = "time_minutes_of_day"
private const val KEY_PICKED_DAY = "picked_epoch_day"

/**
 * Keeps what the user chose for the 👾 countdown, so it is always there as they left it: the time of day (midday until they change it) and, if they
 * picked one, the date. Nothing is sent anywhere. A choice stays until the user changes it — a picked date that has passed is not thrown away.
 */
class DayOffCountdownRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<CountdownSettings> = _settings

    private fun read() = countdownSettingsOf(
        minutesOfDay = prefs.takeIf { it.contains(KEY_MINUTES) }?.getInt(KEY_MINUTES, -1),
        pickedEpochDay = prefs.takeIf { it.contains(KEY_PICKED_DAY) }?.getLong(KEY_PICKED_DAY, 0L),
    )

    /** Aims the countdown at [time] (to the minute) from now on. */
    @Synchronized
    fun setTime(time: LocalTime) {
        prefs.edit().putInt(KEY_MINUTES, minutesOfDay(time)).apply()
        _settings.value = _settings.value.copy(time = LocalTime.of(time.hour, time.minute))
    }

    /** Counts to [date] at [time] (to the minute): the pick-your-own pop-up sets both together. */
    @Synchronized
    fun pick(date: LocalDate, time: LocalTime) {
        prefs.edit().putInt(KEY_MINUTES, minutesOfDay(time)).putLong(KEY_PICKED_DAY, date.toEpochDay()).apply()
        _settings.value = CountdownSettings(time = LocalTime.of(time.hour, time.minute), pickedDate = date)
    }

    /** Goes back to working the date out from the work times. */
    @Synchronized
    fun useAutomatic() {
        prefs.edit().remove(KEY_PICKED_DAY).apply()
        _settings.value = _settings.value.copy(pickedDate = null)
    }

    companion object {
        @Volatile
        private var instance: DayOffCountdownRepository? = null

        fun getInstance(context: Context): DayOffCountdownRepository =
            instance ?: synchronized(this) {
                instance ?: DayOffCountdownRepository(context.applicationContext).also { instance = it }
            }
    }
}
