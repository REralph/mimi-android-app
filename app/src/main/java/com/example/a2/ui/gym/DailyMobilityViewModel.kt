package com.example.a2.ui.gym

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.DailyRoutineWithExercises
import com.example.a2.data.GymRepository
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class DailyMobilityViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GymRepository(application, AppDatabase.getInstance(application).gymDao())

    val routines: StateFlow<List<DailyRoutineWithExercises>> = repository.allRoutinesWithExercises()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val doneToday: StateFlow<Boolean> = routines
        .flatMapLatest { list ->
            val routine = list.firstOrNull()
            if (routine == null) flowOf(false) else repository.isRoutineLoggedFlow(LocalDate.now(), routine.routine.id)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun toggleDoneToday() {
        val routine = routines.value.firstOrNull() ?: return
        viewModelScope.launch { repository.setRoutineLogged(LocalDate.now(), routine.routine.id, !doneToday.value) }
    }
}
