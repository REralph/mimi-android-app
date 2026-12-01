package com.example.a2.ui.calendar

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a2.data.AppDatabase
import com.example.a2.data.RecurringTask
import com.example.a2.data.RecurringTaskRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Backs Manage Tasks — every task regardless of active state (see RecurringTaskDao.allTasks), so
 * a disabled task can still be found, re-enabled, edited or deleted rather than becoming
 * unreachable once it drops out of the Tasks card's active list. */
class ManageTasksViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = RecurringTaskRepository(application, AppDatabase.getInstance(application).recurringTaskDao())

    val tasks: StateFlow<List<RecurringTask>> = repository.allTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(task: RecurringTask) {
        viewModelScope.launch { repository.save(task) }
    }

    fun setActive(task: RecurringTask, active: Boolean) {
        viewModelScope.launch { repository.setActive(task, active) }
    }
}
