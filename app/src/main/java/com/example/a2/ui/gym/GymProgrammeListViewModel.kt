package com.example.a2.ui.gym

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.GymRepository
import com.example.a2.data.ProgrammeWithDays
import com.example.a2.data.WorkoutProgramme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GymProgrammeListViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GymRepository(application, AppDatabase.getInstance(application).gymDao())

    val programmes: StateFlow<List<ProgrammeWithDays>> = repository.allProgrammesWithDays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun activate(programmeId: Long) {
        viewModelScope.launch { repository.setActiveProgramme(programmeId) }
    }

    fun delete(programme: WorkoutProgramme) {
        viewModelScope.launch { repository.deleteProgramme(programme) }
    }
}
