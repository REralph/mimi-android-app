package com.example.a2.ui.gym

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.SeedOldGymRow
import com.example.a2.data.WorkoutEntry
import com.example.a2.data.WorkoutSession
import com.example.a2.data.WorkoutSessionWithEntries
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassPageHeader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val dateFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

private val exerciseColWidth = 130.dp
private val weightColWidth = 66.dp
private val setsColWidth = 60.dp
private val newWeightColWidth = 72.dp
private val nextWeightColWidth = 72.dp
private val timerColWidth = 40.dp

/**
 * The legacy free-text session log + old-programme reference, kept as "Workout History" behind
 * the Gym ☰ menu — the Gym timeline's inline expandable cards are now how workouts get
 * logged day-to-day, but ad-hoc manual entry and the original programme reference stay available
 * here so no existing functionality is lost.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymHistoryScreen(viewModel: GymViewModel = viewModel(), onBack: () -> Unit) {
    val sessions by viewModel.sessions.collectAsState()
    val activeExercise by viewModel.activeExercise.collectAsState()
    var tabIndex by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { GlassPageHeader(title = "Workout History", onBack = onBack) },
        floatingActionButton = {
            if (tabIndex == 0) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FloatingActionButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Add session")
                    }
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            DevId("1.13", "Workout History", modifier = Modifier.padding(start = 16.dp, top = 4.dp))
            TabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("Log") },
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("Program") },
                )
            }
            if (tabIndex == 0) {
                TimerBar(activeExercise = activeExercise)
                SessionLog(
                    sessions = sessions,
                    onDelete = viewModel::deleteSession,
                    onNewWeightChange = viewModel::updateNewWeight,
                    onNextWeightChange = viewModel::updateNextWeight,
                    onSelectExercise = viewModel::selectExercise,
                    activeExerciseId = activeExercise?.id,
                )
            } else {
                ProgramReference(rows = viewModel.oldGymReference)
            }
        }
    }

    if (showAddDialog) {
        AddSessionDialog(
            onDismiss = { showAddDialog = false },
            onSave = { date, label, entriesText ->
                viewModel.saveSession(date, label, entriesText)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun SessionLog(
    sessions: List<WorkoutSessionWithEntries>,
    onDelete: (WorkoutSession) -> Unit,
    onNewWeightChange: (WorkoutEntry, String) -> Unit,
    onNextWeightChange: (WorkoutEntry, String) -> Unit,
    onSelectExercise: (WorkoutEntry) -> Unit,
    activeExerciseId: Long?,
) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        items(sessions, key = { it.session.id }) { item ->
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    val date = LocalDate.ofEpochDay(item.session.dateEpochDay)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "${date.format(dateFormatter)}${item.session.label?.let { " — $it" } ?: ""}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(onClick = { onDelete(item.session) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete session")
                            }
                        }
                    }

                    val structuredEntries = item.entries.filter { it.notes.isBlank() }
                    val noteEntries = item.entries.filter { it.notes.isNotBlank() }

                    if (structuredEntries.isNotEmpty()) {
                        val scrollState = rememberScrollState()
                        Column(modifier = Modifier.horizontalScroll(scrollState)) {
                            ExerciseTableHeader()
                            HorizontalDivider()
                            structuredEntries.forEach { entry ->
                                ExerciseRow(
                                    entry = entry,
                                    isActive = entry.id == activeExerciseId,
                                    onNewWeightChange = { onNewWeightChange(entry, it) },
                                    onNextWeightChange = { onNextWeightChange(entry, it) },
                                    onSelect = { onSelectExercise(entry) },
                                )
                            }
                        }
                    }
                    noteEntries.forEach { entry ->
                        Text(
                            text = "${entry.name}: ${entry.notes}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseTableHeader() {
    Row(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Exercise", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(exerciseColWidth))
        Text("Weight", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(weightColWidth))
        Text("Sets", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(setsColWidth))
        Text("New wt", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(newWeightColWidth))
        Text("Next wt", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(nextWeightColWidth))
        Text("", modifier = Modifier.width(timerColWidth))
    }
}

@Composable
private fun ExerciseRow(
    entry: WorkoutEntry,
    isActive: Boolean,
    onNewWeightChange: (String) -> Unit,
    onNextWeightChange: (String) -> Unit,
    onSelect: () -> Unit,
) {
    var newWeightField by remember(entry.id) { mutableStateOf(entry.newWeight) }
    var nextWeightField by remember(entry.id) {
        mutableStateOf(entry.nextWeight.ifBlank { suggestNextWeight(entry.newWeight.ifBlank { entry.weight }) })
    }

    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.width(exerciseColWidth)) {
            Text(
                entry.name,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            if (entry.rest.isNotBlank()) {
                Text("Rest: ${entry.rest}", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text(entry.weight, modifier = Modifier.width(weightColWidth), style = MaterialTheme.typography.bodySmall)
        Text(entry.sets, modifier = Modifier.width(setsColWidth), style = MaterialTheme.typography.bodySmall)
        TextField(
            value = newWeightField,
            onValueChange = {
                newWeightField = it
                onNewWeightChange(it)
            },
            modifier = Modifier.width(newWeightColWidth),
            singleLine = true,
        )
        TextField(
            value = nextWeightField,
            onValueChange = {
                nextWeightField = it
                onNextWeightChange(it)
            },
            modifier = Modifier.width(nextWeightColWidth),
            singleLine = true,
        )
        Column {
            IconButton(onClick = onSelect, modifier = Modifier.width(timerColWidth)) {
                Icon(Icons.Filled.Timer, contentDescription = "Use timer for ${entry.name}")
            }
        }
    }
}

@Composable
private fun ProgramReference(rows: List<SeedOldGymRow>) {
    LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        items(rows) { row ->
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(text = row.name, style = MaterialTheme.typography.titleSmall)
                    if (row.detail.isNotBlank()) {
                        Text(text = row.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSessionDialog(
    onDismiss: () -> Unit,
    onSave: (LocalDate, String, String) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var entriesText by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
    val selectedDate = datePickerState.selectedDateMillis?.let {
        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
    } ?: LocalDate.now()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New workout session") },
        text = {
            Column {
                Column {
                    TextButton(onClick = { showDatePicker = true }) {
                        Text("Date: ${selectedDate.format(dateFormatter)}")
                    }
                }
                TextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label (e.g. Push, Legs, Rest)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    value = entriesText,
                    onValueChange = { entriesText = it },
                    label = { Text("Exercise: weight, sets, rest (one per line)") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    minLines = 4,
                )
            }
        },
        confirmButton = {
            Column {
                TextButton(onClick = { onSave(selectedDate, label, entriesText) }) { Text("Save") }
            }
        },
        dismissButton = {
            Column {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = { TextButton(onClick = { showDatePicker = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
