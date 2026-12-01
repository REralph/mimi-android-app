package com.example.a2.ui.insights

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.CalendarEvent
import com.example.a2.data.CustomHabit
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.DailyRoutineLog
import com.example.a2.data.DailyRoutineWithExercises
import com.example.a2.data.EventRepository
import com.example.a2.data.GymRepository
import com.example.a2.data.HabitNoteRepository
import com.example.a2.data.PromptSettings
import com.example.a2.data.PromptSettingsRepository
import com.example.a2.data.streakConflictingHabitIds
import com.example.a2.data.WorkoutSessionFull
import com.example.a2.ui.calendar.withStreakBackfill
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val HISTORY_START: LocalDate = LocalDate.of(2000, 1, 1)
private val HISTORY_END: LocalDate = LocalDate.of(2100, 1, 1)

class AiInsightsViewModel(application: Application) : AndroidViewModel(application) {
    private val gymRepository = GymRepository(application, AppDatabase.getInstance(application).gymDao())
    private val customHabitRepository = CustomHabitRepository(AppDatabase.getInstance(application).customHabitDao())
    private val eventRepository = EventRepository(application, AppDatabase.getInstance(application).eventDao())
    private val habitNoteRepository = HabitNoteRepository(AppDatabase.getInstance(application).habitNoteDao())
    private val promptSettingsRepository = PromptSettingsRepository.getInstance(application)

    val settings: StateFlow<PromptSettings> = promptSettingsRepository.settings

    fun updateSettings(transform: (PromptSettings) -> PromptSettings) = promptSettingsRepository.update(transform)

    // Eagerly, not WhileSubscribed: promptWithData() reads these via .value on a single button
    // tap rather than collecting them from Compose, so nothing ever subscribes to them — under
    // WhileSubscribed that meant the underlying Room queries never actually ran, and .value sat
    // at its empty initial default forever. That was the actual bug behind "Copy Prompt with
    // Data only copies the prompt": the Habit/Gym sections were always empty, not missing code.
    private val customHabits: StateFlow<List<CustomHabit>> = customHabitRepository.allHabits()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val streakHabitId: StateFlow<Long?> = customHabits
        .map { habits -> habits.firstOrNull { it.isStreakHabit }?.id }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val streakConflictingIds: StateFlow<Set<Long>> = combine(customHabits, streakHabitId) { habits, streakId ->
        habits.streakConflictingHabitIds(streakId)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val earliestTrackedDate: StateFlow<LocalDate?> = customHabitRepository.earliestTrackedDate()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Full history, Streak-derived exactly like the Calendar views — so streaks/last-recorded
     * figures in a copied prompt match what's shown on screen. */
    private val habitsByDate: StateFlow<Map<LocalDate, Set<Long>>> = combine(
        customHabitRepository.habitsInRange(HISTORY_START, LocalDate.now()),
        streakHabitId,
        streakConflictingIds,
        earliestTrackedDate,
    ) { raw, streakId, conflictingIds, trackedStart ->
        val today = LocalDate.now()
        withStreakBackfill(raw, streakId, conflictingIds, trackedStart, HISTORY_START, today, today)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** [WorkoutSessionFull] rather than the entries-only shape — Copy Prompt/Copy Data need each
     * session's [com.example.a2.data.RunSession] too, not just its strength entries. */
    private val sessions: StateFlow<List<WorkoutSessionFull>> = gymRepository.sessionsFull()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val events: StateFlow<List<CalendarEvent>> = eventRepository.eventsInRange(HISTORY_START, HISTORY_END)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val dailyRoutines: StateFlow<List<DailyRoutineWithExercises>> = gymRepository.allRoutinesWithExercises()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val routineLogs: StateFlow<List<DailyRoutineLog>> = gymRepository.allRoutineLogs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Keyed by habit id — only ever read when [PromptSettings.includeHabitNotes] is on (see
     * InsightsPrompt.kt's Habit Notes section), but always kept loaded like everything else here
     * so that first opt-in tap doesn't read a still-empty Flow. */
    private val habitNotesByHabitId: StateFlow<Map<Long, String>> = habitNoteRepository.allNotes()
        .map { notes -> notes.associate { it.habitId to it.text } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Builds the "Copy Prompt with Data" text on demand using the latest cached data — no need
     * for a continuously-recomputed prompt string since this only runs on a menu tap. */
    fun promptWithData(): String = buildPromptWithData(
        customHabits = customHabits.value,
        habitsByDate = habitsByDate.value,
        events = events.value,
        sessions = sessions.value,
        dailyRoutines = dailyRoutines.value,
        routineLogs = routineLogs.value,
        habitNotesByHabitId = habitNotesByHabitId.value,
        today = LocalDate.now(),
        settings = settings.value,
    )

    /** "Copy Data" — exactly the same data sections as [promptWithData], just without the AI
     * Prompt section prepended (see InsightsPrompt.kt's buildDataSections, which both share). */
    fun dataOnly(): String = buildDataOnly(
        customHabits = customHabits.value,
        habitsByDate = habitsByDate.value,
        events = events.value,
        sessions = sessions.value,
        dailyRoutines = dailyRoutines.value,
        routineLogs = routineLogs.value,
        habitNotesByHabitId = habitNotesByHabitId.value,
        today = LocalDate.now(),
        settings = settings.value,
    )
}
