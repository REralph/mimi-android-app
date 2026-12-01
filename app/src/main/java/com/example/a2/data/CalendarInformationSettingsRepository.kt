package com.example.a2.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "calendar_information_settings"
private const val KEY_HABITS_EXPANDED = "habits_expanded"
private const val KEY_UPCOMING_EXPANDED = "upcoming_expanded"
private const val KEY_UPCOMING_HISTORY_EXPANDED = "upcoming_history_expanded"
private const val KEY_JOURNAL_EXPANDED = "journal_expanded"
private const val KEY_SUPPLEMENTS_EXPANDED = "supplements_expanded"

/** Singleton (like GymSettingsRepository) so each Information card's expand/collapse state
 * (Habits/Upcoming, plus Upcoming's own internal History — see InformationBox.kt) survives
 * navigating away and reopening the Calendar page, and across app restarts. The old separate
 * "events_expanded"/"tasks_expanded" keys from before Events and Tasks were merged into one
 * Upcoming section are simply no longer read — harmless orphaned entries in SharedPreferences,
 * not worth a migration step. */
class CalendarInformationSettingsRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<CalendarInformationSettings> = _settings

    private fun readSettings() = CalendarInformationSettings(
        habitsExpanded = prefs.getBoolean(KEY_HABITS_EXPANDED, true),
        upcomingExpanded = prefs.getBoolean(KEY_UPCOMING_EXPANDED, true),
        upcomingHistoryExpanded = prefs.getBoolean(KEY_UPCOMING_HISTORY_EXPANDED, false),
        journalExpanded = prefs.getBoolean(KEY_JOURNAL_EXPANDED, false),
        supplementsExpanded = prefs.getBoolean(KEY_SUPPLEMENTS_EXPANDED, false),
    )

    fun update(transform: (CalendarInformationSettings) -> CalendarInformationSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_HABITS_EXPANDED, updated.habitsExpanded)
            .putBoolean(KEY_UPCOMING_EXPANDED, updated.upcomingExpanded)
            .putBoolean(KEY_UPCOMING_HISTORY_EXPANDED, updated.upcomingHistoryExpanded)
            .putBoolean(KEY_JOURNAL_EXPANDED, updated.journalExpanded)
            .putBoolean(KEY_SUPPLEMENTS_EXPANDED, updated.supplementsExpanded)
            .apply()
        _settings.value = updated
    }

    companion object {
        @Volatile
        private var instance: CalendarInformationSettingsRepository? = null

        fun getInstance(context: Context): CalendarInformationSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: CalendarInformationSettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
