package com.example.a2.ui.dreams

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.Dream
import com.example.a2.data.DreamRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Owns the Dreams section's own data end to end — never reads or writes any habit, event or gym
 * repository, so nothing here can affect Calendar dots, streaks or Gym records. */
class DreamViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DreamRepository(AppDatabase.getInstance(application).dreamDao())

    /** Null means "no filter" — Dreams Home shows the full newest-first timeline. Non-null narrows
     * it to just that date, per the date selector's "selecting a date filters" behaviour. */
    private val _selectedDate = MutableStateFlow<LocalDate?>(null)
    val selectedDate: StateFlow<LocalDate?> = _selectedDate

    val allDreams: StateFlow<List<Dream>> = repository.allDreams()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectDate(date: LocalDate?) {
        _selectedDate.value = date
    }

    fun save(dream: Dream) {
        viewModelScope.launch { repository.save(dream) }
    }

    fun delete(dream: Dream) {
        viewModelScope.launch { repository.delete(dream) }
    }

    fun dreamById(id: Long): Flow<Dream?> = repository.byId(id)

    /** One-shot load for Record Dream's initial-state seeding — deliberately not a collected
     * StateFlow, since after this the screen owns the fields as local editable state (same
     * "seed a local buffer once" convention as Habit Notes/Edit Prompt) and must not have a live
     * Room emission fight the user's typing. */
    suspend fun loadDraft(): Dream? = repository.draftOnce()

    /** A genuine suspend call (not fire-and-forget via viewModelScope.launch) so Record Dream's
     * debounced autosave can await the saved-or-updated row back and keep drafting into that same
     * one instead of inserting a duplicate on the next tick. */
    suspend fun saveDraft(current: Dream?, title: String, description: String, dateEpochDay: Long): Dream? =
        repository.saveDraft(current, title, description, dateEpochDay)
}
