package com.example.a2.ui.habits

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.CustomHabit
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.HabitNoteRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HabitNotesViewModel(application: Application) : AndroidViewModel(application) {
    private val habitRepository = CustomHabitRepository(AppDatabase.getInstance(application).customHabitDao())
    private val noteRepository = HabitNoteRepository(AppDatabase.getInstance(application).habitNoteDao())

    /** The candidate pool offered in "Select Habits" — reads live from [CustomHabit] itself, so a
     * rename/recolour/emoji change or a newly created/deleted habit is reflected automatically,
     * with no separate copy of habit data kept here. Which of these are actually picked for the
     * page is a separate, independent choice — see [selectedHabitIds]. */
    val eligibleHabits: StateFlow<List<CustomHabit>> = habitRepository.allHabits()
        .map { habits -> habits.filter { it.showInInformation } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val allNotes = noteRepository.allNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedHabitIds: StateFlow<Set<Long>> = allNotes
        .map { notes -> notes.filter { it.selected }.map { it.habitId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val notesByHabitId: StateFlow<Map<Long, String>> = allNotes
        .map { notes -> notes.associate { it.habitId to it.text } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun setSelected(habitId: Long, selected: Boolean) {
        viewModelScope.launch { noteRepository.setSelected(habitId, selected) }
    }

    fun updateNote(habitId: Long, text: String) {
        viewModelScope.launch { noteRepository.setNote(habitId, text) }
    }
}
