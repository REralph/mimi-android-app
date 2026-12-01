package com.example.a2.ui.gym

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.DayKind
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassPageHeader

/** Create/edit a programme: name, then an ordered list of days, each with its own ordered list
 * of exercises (name + target sets/reps + recommended rest). Saving wholesale-replaces the
 * programme's day/exercise structure — see GymProgrammeEditorViewModel.save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymProgrammeEditorScreen(
    viewModel: GymProgrammeEditorViewModel = viewModel(),
    programmeId: Long,
    onBack: () -> Unit,
) {
    LaunchedEffect(programmeId) { viewModel.load(programmeId) }

    Scaffold(
        topBar = {
            GlassPageHeader(
                title = if (viewModel.isNew) "Create Programme" else "Edit Programme",
                onBack = onBack,
                actions = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { viewModel.save(onBack) }, enabled = viewModel.canSave()) {
                            Icon(Icons.Filled.Check, contentDescription = "Save")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DevId("1.7", "Programme Editor")
            OutlinedTextField(
                value = viewModel.name,
                onValueChange = { viewModel.name = it },
                label = { Text("Programme name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            viewModel.days.forEachIndexed { index, day ->
                DayCard(
                    day = day,
                    canMoveUp = index > 0,
                    canMoveDown = index < viewModel.days.lastIndex,
                    onMoveUp = { viewModel.moveDay(day.localId, -1) },
                    onMoveDown = { viewModel.moveDay(day.localId, 1) },
                    onLabelChange = { viewModel.updateDayLabel(day.localId, it) },
                    onKindChange = { viewModel.updateDayKind(day.localId, it) },
                    onRemoveDay = { viewModel.removeDay(day.localId) },
                    onAddExercise = { viewModel.addExercise(day.localId) },
                    onRemoveExercise = { exId -> viewModel.removeExercise(day.localId, exId) },
                    onUpdateExercise = { exId, transform -> viewModel.updateExercise(day.localId, exId, transform) },
                )
            }

            Column {
                OutlinedButton(onClick = { viewModel.addDay() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("Add Day")
                }
            }
        }
    }
}

@Composable
private fun DayCard(
    day: EditableDay,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onLabelChange: (String) -> Unit,
    onKindChange: (DayKind) -> Unit,
    onRemoveDay: () -> Unit,
    onAddExercise: () -> Unit,
    onRemoveExercise: (Long) -> Unit,
    onUpdateExercise: (Long, (EditableExercise) -> EditableExercise) -> Unit,
) {
    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Order matters for a weekly rotation (Mon/Tue/Wed...), so it needs to be
                // fixable without deleting and re-adding every day that comes after it.
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move day earlier")
                    }
                    IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move day later")
                    }
                }
                OutlinedTextField(
                    value = day.label,
                    onValueChange = onLabelChange,
                    label = { Text("Day label") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onRemoveDay) { Icon(Icons.Filled.Delete, contentDescription = "Remove day") }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayKind.entries.forEach { kind ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilterChip(
                            selected = day.kind == kind,
                            onClick = { onKindChange(kind) },
                            label = { Text(kind.label()) },
                        )
                    }
                }
            }

            if (day.kind == DayKind.STRENGTH) {
                if (day.exercises.isNotEmpty()) HorizontalDivider()

                day.exercises.forEach { exercise ->
                    ExerciseFields(
                        exercise = exercise,
                        onChange = { transform -> onUpdateExercise(exercise.localId, transform) },
                        onRemove = { onRemoveExercise(exercise.localId) },
                    )
                }

                Column {
                    TextButton(onClick = onAddExercise) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text("Add Exercise")
                    }
                }
            }
        }
    }
}

private fun DayKind.label(): String = when (this) {
    DayKind.STRENGTH -> "Strength"
    DayKind.REST -> "Rest"
    DayKind.RUN -> "Run"
}

@Composable
private fun ExerciseFields(
    exercise: EditableExercise,
    onChange: ((EditableExercise) -> EditableExercise) -> Unit,
    onRemove: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = exercise.name,
                onValueChange = { v -> onChange { it.copy(name = v) } },
                label = { Text("Exercise") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, contentDescription = "Remove exercise") }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = exercise.targetSets,
                onValueChange = { v -> onChange { it.copy(targetSets = v.filter { c -> c.isDigit() }) } },
                label = { Text("Sets") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(80.dp),
            )
            OutlinedTextField(
                value = exercise.targetReps,
                onValueChange = { v -> onChange { it.copy(targetReps = v.filter { c -> c.isDigit() }) } },
                label = { Text("Reps") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(80.dp),
            )
            OutlinedTextField(
                value = exercise.restSeconds,
                onValueChange = { v -> onChange { it.copy(restSeconds = v.filter { c -> c.isDigit() }) } },
                label = { Text("Rest (sec)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
