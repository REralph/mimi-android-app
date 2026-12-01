package com.example.a2.ui.gym

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.DayKind
import com.example.a2.data.GymRepository
import com.example.a2.data.ProgrammeDay
import com.example.a2.data.ProgrammeExercise
import com.example.a2.data.WorkoutProgramme
import kotlinx.coroutines.launch

private var nextLocalId = -1L
private fun localId(): Long = nextLocalId--

data class EditableExercise(
    val localId: Long = localId(),
    val name: String = "",
    val targetSets: String = "3",
    val targetReps: String = "8",
    val restSeconds: String = "90",
)

data class EditableDay(
    val localId: Long = localId(),
    val label: String = "",
    val kind: DayKind = DayKind.STRENGTH,
    val exercises: List<EditableExercise> = emptyList(),
)

class GymProgrammeEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GymRepository(application, AppDatabase.getInstance(application).gymDao())

    var programmeId: Long = 0L
        private set
    private var loadedProgramme: WorkoutProgramme? = null

    var name by mutableStateOf("")
    var days by mutableStateOf(listOf<EditableDay>())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var isNew by mutableStateOf(true)
        private set

    fun load(id: Long) {
        programmeId = id
        isNew = id == 0L
        if (id == 0L) {
            name = ""
            days = listOf(EditableDay(label = "Push Day"))
            return
        }
        isLoading = true
        viewModelScope.launch {
            val programme = repository.programmeById(id)
            loadedProgramme = programme
            name = programme?.name ?: ""
            days = repository.daysForProgrammeOnce(id).map { day ->
                EditableDay(
                    label = day.label,
                    kind = day.kind,
                    exercises = repository.exercisesForDayOnce(day.id).map { e ->
                        EditableExercise(
                            name = e.name,
                            targetSets = e.targetSets.toString(),
                            targetReps = e.targetReps.toString(),
                            restSeconds = e.restSeconds.toString(),
                        )
                    },
                )
            }
            isLoading = false
        }
    }

    fun addDay() {
        days = days + EditableDay(label = "Day ${days.size + 1}")
    }

    fun removeDay(dayId: Long) {
        days = days.filterNot { it.localId == dayId }
    }

    /** Reorders days — the list's order becomes each [ProgrammeDay.orderIndex] on save (see
     * [save]), and order is what a weekly rotation like Mon/Tue/Wed relies on, so it needs to be
     * fixable without deleting and re-adding every day after it. */
    fun moveDay(dayId: Long, delta: Int) {
        val index = days.indexOfFirst { it.localId == dayId }
        if (index == -1) return
        val target = (index + delta).coerceIn(0, days.lastIndex)
        if (target == index) return
        days = days.toMutableList().apply { add(target, removeAt(index)) }
    }

    fun updateDayLabel(dayId: Long, label: String) {
        days = days.map { if (it.localId == dayId) it.copy(label = label) else it }
    }

    fun updateDayKind(dayId: Long, kind: DayKind) {
        days = days.map { if (it.localId == dayId) it.copy(kind = kind) else it }
    }

    fun addExercise(dayId: Long) {
        days = days.map { if (it.localId == dayId) it.copy(exercises = it.exercises + EditableExercise()) else it }
    }

    fun removeExercise(dayId: Long, exerciseId: Long) {
        days = days.map {
            if (it.localId == dayId) it.copy(exercises = it.exercises.filterNot { e -> e.localId == exerciseId }) else it
        }
    }

    fun updateExercise(dayId: Long, exerciseId: Long, transform: (EditableExercise) -> EditableExercise) {
        days = days.map { day ->
            if (day.localId != dayId) return@map day
            day.copy(exercises = day.exercises.map { e -> if (e.localId == exerciseId) transform(e) else e })
        }
    }

    fun canSave(): Boolean = name.isNotBlank() && days.isNotEmpty() && days.all { it.label.isNotBlank() }

    fun save(onDone: () -> Unit) {
        if (!canSave()) return
        viewModelScope.launch {
            val id = if (programmeId == 0L) {
                repository.createProgramme(name.trim())
            } else {
                val existing = loadedProgramme ?: WorkoutProgramme(id = programmeId, name = name.trim())
                repository.renameProgramme(existing, name.trim())
                programmeId
            }

            val dayEntities = days.mapIndexed { index, d ->
                ProgrammeDay(programmeId = id, orderIndex = index, label = d.label.trim(), kind = d.kind)
            }
            val exercisesByDay = days.map { d ->
                if (d.kind != DayKind.STRENGTH) return@map emptyList()
                d.exercises.filter { it.name.isNotBlank() }.mapIndexed { index, e ->
                    ProgrammeExercise(
                        programmeDayId = 0,
                        orderIndex = index,
                        name = e.name.trim(),
                        targetSets = e.targetSets.toIntOrNull()?.coerceAtLeast(1) ?: 3,
                        targetReps = e.targetReps.toIntOrNull()?.coerceAtLeast(1) ?: 8,
                        restSeconds = e.restSeconds.toIntOrNull()?.coerceAtLeast(0) ?: 90,
                    )
                }
            }
            repository.saveProgrammeStructure(id, dayEntities, exercisesByDay)
            onDone()
        }
    }
}
