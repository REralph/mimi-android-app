package com.example.a2.ui.habits

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.CustomHabit
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.GoalStartMode
import com.example.a2.data.HabitDisplayValue
import com.example.a2.ui.calendar.HabitStatsTracker
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ManageHabitsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CustomHabitRepository(AppDatabase.getInstance(application).customHabitDao())

    val habits: StateFlow<List<CustomHabit>> = repository.allHabits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val today = MutableStateFlow(LocalDate.now())

    /** Real current streak/last-logged/total per habit, for the Edit Habit live preview — see
     * HabitStatsTracker.kt. Shared with CalendarViewModel so the Information section and the Edit
     * Habit preview can never disagree about a habit's numbers. */
    private val habitStats = HabitStatsTracker(repository, viewModelScope, habits, today)
    val habitStreaks: StateFlow<Map<Long, Int>> = habitStats.habitStreaks
    val lastLoggedPerHabit: StateFlow<Map<Long, LocalDate>> = habitStats.lastLoggedPerHabit
    val totalCountPerHabit: StateFlow<Map<Long, Int>> = habitStats.totalCountPerHabit
    val recordedDatesPerHabit: StateFlow<Map<Long, List<LocalDate>>> = habitStats.recordedDatesPerHabit

    fun createHabit(
        emoji: String,
        name: String,
        nickname: String,
        colorArgb: Int,
        showInInformation: Boolean,
        isStreakHabit: Boolean,
        breaksStreakOfHabitId: Long?,
        displayValues: Set<HabitDisplayValue>,
        totalPeriodMonths: Int?,
        goalDurationDays: Int,
        goalStartMode: GoalStartMode,
        goalStartDateEpochDay: Long?,
        goalCompletionDateEpochDay: Long?,
        linkedToCalendar: Boolean,
    ) {
        viewModelScope.launch {
            val sortOrder = habits.value.size
            repository.createHabit(
                emoji, name, nickname, colorArgb, showInInformation, sortOrder,
                isStreakHabit, breaksStreakOfHabitId, displayValues,
                totalPeriodMonths, goalDurationDays, goalStartMode, goalStartDateEpochDay, goalCompletionDateEpochDay, linkedToCalendar,
            )
        }
    }

    fun updateHabit(habit: CustomHabit) {
        viewModelScope.launch { repository.updateHabit(habit) }
    }

    fun deleteHabit(habit: CustomHabit) {
        viewModelScope.launch { repository.deleteHabit(habit) }
    }

    /** Swaps [a] and [b]'s sortOrder — used by the ▲▼ reorder controls in ManageHabitsScreen. */
    fun swapOrder(a: CustomHabit, b: CustomHabit) {
        viewModelScope.launch {
            repository.updateHabit(a.copy(sortOrder = b.sortOrder))
            repository.updateHabit(b.copy(sortOrder = a.sortOrder))
        }
    }
}
