package com.example.a2.ui.gym

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.GymRepository
import com.example.a2.data.SeedOldGymRow
import com.example.a2.data.WorkoutEntry
import com.example.a2.data.WorkoutSession
import com.example.a2.data.WorkoutSessionWithEntries
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GymViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GymRepository(application, AppDatabase.getInstance(application).gymDao())

    val sessions: StateFlow<List<WorkoutSessionWithEntries>> = repository.sessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val oldGymReference: List<SeedOldGymRow> by lazy { repository.loadOldGymReference() }

    private val _activeExercise = MutableStateFlow<WorkoutEntry?>(null)
    val activeExercise: StateFlow<WorkoutEntry?> = _activeExercise

    init {
        viewModelScope.launch { repository.seedIfEmpty() }
        viewModelScope.launch {
            sessions.collect { list ->
                if (_activeExercise.value == null) {
                    val first = list.firstOrNull()?.entries?.firstOrNull { it.notes.isBlank() }
                    if (first != null) _activeExercise.value = first
                }
            }
        }
    }

    fun selectExercise(entry: WorkoutEntry) {
        _activeExercise.value = entry
    }

    /**
     * Each line: "Exercise: weight, sets, rest" — weight/sets/rest are optional.
     */
    fun saveSession(date: LocalDate, label: String, entriesText: String) {
        val entries = entriesText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val parts = line.split(":", limit = 2)
                val name = parts[0].trim()
                val fields = parts.getOrElse(1) { "" }.split(",").map { it.trim() }
                WorkoutEntry(
                    sessionId = 0,
                    name = name,
                    weight = fields.getOrElse(0) { "" },
                    sets = fields.getOrElse(1) { "" },
                    rest = fields.getOrElse(2) { "" },
                )
            }
        viewModelScope.launch {
            repository.saveSession(
                WorkoutSession(dateEpochDay = date.toEpochDay(), label = label.ifBlank { null }),
                entries,
            )
        }
    }

    fun deleteSession(session: WorkoutSession) {
        viewModelScope.launch { repository.deleteSession(session) }
    }

    fun updateNewWeight(entry: WorkoutEntry, newWeight: String) {
        viewModelScope.launch { repository.updateNewWeight(entry, newWeight) }
    }

    fun updateNextWeight(entry: WorkoutEntry, nextWeight: String) {
        viewModelScope.launch { repository.updateNextWeight(entry, nextWeight) }
    }
}
