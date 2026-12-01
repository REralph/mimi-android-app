package com.example.a2.data

import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "life_settings"
private const val KEY_DATE_OF_BIRTH = "date_of_birth_epoch_day"

/** Singleton (like DeveloperSettingsRepository/GymSettingsRepository) holding the user's date of
 * birth for the Life in Months page. Null means "never set" — nothing is ever assumed or invented;
 * the page asks for it instead. */
class LifeSettingsRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _dateOfBirth = MutableStateFlow(
        if (prefs.contains(KEY_DATE_OF_BIRTH)) LocalDate.ofEpochDay(prefs.getLong(KEY_DATE_OF_BIRTH, 0L)) else null,
    )
    val dateOfBirth: StateFlow<LocalDate?> = _dateOfBirth

    fun setDateOfBirth(date: LocalDate) {
        prefs.edit().putLong(KEY_DATE_OF_BIRTH, date.toEpochDay()).apply()
        _dateOfBirth.value = date
    }

    companion object {
        @Volatile
        private var instance: LifeSettingsRepository? = null

        fun getInstance(context: Context): LifeSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: LifeSettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
