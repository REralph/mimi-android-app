package com.example.a2.data

enum class PromptFormat { DETAILED, COMPACT }

const val DEFAULT_CUSTOM_PROMPT =
    "Analyse my habits this week. Tell me directly what is improving, what is getting worse, " +
        "what is happening based on my current streaks and usage, and what I should do next."

/** User-configurable shape of the Copy Prompt output — see PromptSettingsScreen,
 * AppMenuDrawerContent (the editable Prompt box) and InsightsPrompt.kt (buildPrompt) for where
 * each field takes effect. */
data class PromptSettings(
    val includeAiInstructions: Boolean = true,
    val includeWorkoutData: Boolean = true,
    val includeHistoricalData: Boolean = true,
    val includeCustomHabits: Boolean = true,
    val includeEvents: Boolean = true,
    /** Off by default — Habit Notes (see HabitNote.kt) is personal guidance the user writes for
     * themselves, not something that should reach an AI prompt without deliberately opting in. */
    val includeHabitNotes: Boolean = false,
    val format: PromptFormat = PromptFormat.DETAILED,
    /** The user's own editable "what I want the AI to do" text — copied verbatim into the
     * Prompt section, above the automatically generated Data section. */
    val customPrompt: String = DEFAULT_CUSTOM_PROMPT,
)
