package com.example.a2.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "prompt_settings"
private const val KEY_AI_INSTRUCTIONS = "include_ai_instructions"
private const val KEY_WORKOUT = "include_workout_data"
private const val KEY_HISTORICAL = "include_historical_data"
private const val KEY_CUSTOM_HABITS = "include_custom_habits"
private const val KEY_COMPACT = "compact_format"
private const val KEY_CUSTOM_PROMPT = "custom_prompt"

/** Singleton (like AppDatabase) so every screen that reads or writes Prompt Settings — the
 * Calendar menu and the Prompt Settings screen live in separate NavHost destinations with their
 * own ViewModelStores — shares the same in-memory state instead of drifting out of sync. */
class PromptSettingsRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<PromptSettings> = _settings

    private fun readSettings() = PromptSettings(
        includeAiInstructions = prefs.getBoolean(KEY_AI_INSTRUCTIONS, true),
        includeWorkoutData = prefs.getBoolean(KEY_WORKOUT, true),
        includeHistoricalData = prefs.getBoolean(KEY_HISTORICAL, true),
        includeCustomHabits = prefs.getBoolean(KEY_CUSTOM_HABITS, true),
        format = if (prefs.getBoolean(KEY_COMPACT, false)) PromptFormat.COMPACT else PromptFormat.DETAILED,
        customPrompt = prefs.getString(KEY_CUSTOM_PROMPT, null) ?: DEFAULT_CUSTOM_PROMPT,
    )

    fun update(transform: (PromptSettings) -> PromptSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_AI_INSTRUCTIONS, updated.includeAiInstructions)
            .putBoolean(KEY_WORKOUT, updated.includeWorkoutData)
            .putBoolean(KEY_HISTORICAL, updated.includeHistoricalData)
            .putBoolean(KEY_CUSTOM_HABITS, updated.includeCustomHabits)
            .putBoolean(KEY_COMPACT, updated.format == PromptFormat.COMPACT)
            .putString(KEY_CUSTOM_PROMPT, updated.customPrompt)
            .apply()
        _settings.value = updated
    }

    companion object {
        @Volatile
        private var instance: PromptSettingsRepository? = null

        fun getInstance(context: Context): PromptSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: PromptSettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
