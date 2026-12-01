package com.example.a2.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.RecurringTask
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassPageHeader
import com.example.a2.ui.theme.GlassSurface

private sealed class TaskEditorTarget {
    data object Hidden : TaskEditorTarget()
    data object Creating : TaskEditorTarget()
    data class Editing(val task: RecurringTask) : TaskEditorTarget()
}

/**
 * Every task regardless of active state — see ManageTasksViewModel — reached from the Tasks
 * card's own "Manage Tasks" entry. Disabling a task here (or re-enabling one) is the same
 * reversible toggle used everywhere else (see RecurringTaskRepository.setActive): nothing about
 * its schedule, history or reminder setting is touched either way.
 */
@Composable
fun ManageTasksScreen(viewModel: ManageTasksViewModel = viewModel(), onBack: () -> Unit = {}) {
    val tasks by viewModel.tasks.collectAsState()
    var editorTarget by remember { mutableStateOf<TaskEditorTarget>(TaskEditorTarget.Hidden) }

    Scaffold(
        topBar = { GlassPageHeader(title = "Manage Tasks", onBack = onBack) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FloatingActionButton(onClick = { editorTarget = TaskEditorTarget.Creating }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add task")
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            DevId("0.17", "Manage Tasks")
            if (tasks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No tasks yet — tap + to create one.", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                GlassSurface(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)) {
                        items(tasks, key = { it.id }) { task ->
                            ManagedTaskRow(
                                task = task,
                                onClick = { editorTarget = TaskEditorTarget.Editing(task) },
                                onSetActive = { active -> viewModel.setActive(task, active) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        }
                    }
                }
            }
        }
    }

    when (val target = editorTarget) {
        is TaskEditorTarget.Creating -> {
            TaskDialog(
                initialTask = null,
                onDismiss = { editorTarget = TaskEditorTarget.Hidden },
                onSave = { task -> viewModel.save(task); editorTarget = TaskEditorTarget.Hidden },
                onDelete = null,
            )
        }
        is TaskEditorTarget.Editing -> {
            TaskDialog(
                initialTask = target.task,
                onDismiss = { editorTarget = TaskEditorTarget.Hidden },
                onSave = { task -> viewModel.save(task); editorTarget = TaskEditorTarget.Hidden },
                onDelete = { viewModel.setActive(target.task, false); editorTarget = TaskEditorTarget.Hidden },
            )
        }
        TaskEditorTarget.Hidden -> Unit
    }
}

@Composable
private fun ManagedTaskRow(task: RecurringTask, onClick: () -> Unit, onSetActive: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(task.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                repeatLabel(task.repeatInterval, task.repeatUnit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Switch(checked = task.isActive, onCheckedChange = onSetActive)
        }
    }
}
