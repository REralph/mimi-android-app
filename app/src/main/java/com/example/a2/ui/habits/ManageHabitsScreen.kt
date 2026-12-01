package com.example.a2.ui.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.CustomHabit
import com.example.a2.ui.calendar.CustomHabitEditorDialog
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassPageHeader
import com.example.a2.ui.theme.GlassSurface

private sealed class EditorTarget {
    data object Hidden : EditorTarget()
    data object Creating : EditorTarget()
    data class Editing(val habit: CustomHabit) : EditorTarget()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageHabitsScreen(viewModel: ManageHabitsViewModel = viewModel(), onBack: () -> Unit = {}) {
    val habits by viewModel.habits.collectAsState()
    val habitStreaks by viewModel.habitStreaks.collectAsState()
    val lastLoggedPerHabit by viewModel.lastLoggedPerHabit.collectAsState()
    val totalCountPerHabit by viewModel.totalCountPerHabit.collectAsState()
    val recordedDatesPerHabit by viewModel.recordedDatesPerHabit.collectAsState()
    var editorTarget by remember { mutableStateOf<EditorTarget>(EditorTarget.Hidden) }

    Scaffold(
        topBar = { GlassPageHeader(title = "Manage Habits", onBack = onBack) },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FloatingActionButton(onClick = { editorTarget = EditorTarget.Creating }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add habit")
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            DevId("0.9", "Manage Habits", modifier = Modifier.padding(start = 16.dp, top = 4.dp))
            if (habits.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No habits yet — tap + to create one.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                GlassSurface(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)) {
                        itemsIndexed(habits, key = { _, habit -> habit.id }) { index, habit ->
                            HabitRow(
                                habit = habit,
                                onClick = { editorTarget = EditorTarget.Editing(habit) },
                                onMoveUp = { viewModel.swapOrder(habit, habits[index - 1]) }.takeIf { index > 0 },
                                onMoveDown = { viewModel.swapOrder(habit, habits[index + 1]) }.takeIf { index < habits.lastIndex },
                            )
                            if (index < habits.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        }
                    }
                }
            }
        }
    }

    when (val target = editorTarget) {
        is EditorTarget.Creating -> {
            CustomHabitEditorDialog(
                existing = null,
                streakHabits = habits.filter { it.isStreakHabit },
                onSave = { emoji, name, nickname, colorArgb, showInInformation, isStreakHabit, breaksStreakOfHabitId, displayValues, totalPeriodMonths, goalDurationDays, goalStartMode, goalStartDateEpochDay, goalCompletionDateEpochDay, linkedToCalendar ->
                    viewModel.createHabit(
                        emoji, name, nickname, colorArgb, showInInformation,
                        isStreakHabit, breaksStreakOfHabitId, displayValues,
                        totalPeriodMonths, goalDurationDays, goalStartMode, goalStartDateEpochDay, goalCompletionDateEpochDay, linkedToCalendar,
                    )
                    editorTarget = EditorTarget.Hidden
                },
                onDelete = null,
                onDismiss = { editorTarget = EditorTarget.Hidden },
            )
        }
        is EditorTarget.Editing -> {
            CustomHabitEditorDialog(
                existing = target.habit,
                streakHabits = habits.filter { it.isStreakHabit && it.id != target.habit.id },
                currentStreakDays = habitStreaks[target.habit.id] ?: 0,
                currentTotal = totalCountPerHabit[target.habit.id] ?: 0,
                currentLastDate = lastLoggedPerHabit[target.habit.id],
                recordedDates = recordedDatesPerHabit[target.habit.id] ?: emptyList(),
                onSave = { emoji, name, nickname, colorArgb, showInInformation, isStreakHabit, breaksStreakOfHabitId, displayValues, totalPeriodMonths, goalDurationDays, goalStartMode, goalStartDateEpochDay, goalCompletionDateEpochDay, linkedToCalendar ->
                    viewModel.updateHabit(
                        target.habit.copy(
                            emoji = emoji,
                            name = name,
                            nickname = nickname,
                            colorArgb = colorArgb,
                            showInInformation = showInInformation,
                            isStreakHabit = isStreakHabit,
                            breaksStreakOfHabitId = breaksStreakOfHabitId,
                            displayValues = displayValues,
                            totalPeriodMonths = totalPeriodMonths,
                            goalDurationDays = goalDurationDays,
                            goalStartMode = goalStartMode,
                            goalStartDateEpochDay = goalStartDateEpochDay,
                            goalCompletionDateEpochDay = goalCompletionDateEpochDay,
                            linkedToCalendar = linkedToCalendar,
                        ),
                    )
                    editorTarget = EditorTarget.Hidden
                },
                onDelete = {
                    viewModel.deleteHabit(target.habit)
                    editorTarget = EditorTarget.Hidden
                },
                onDismiss = { editorTarget = EditorTarget.Hidden },
            )
        }
        EditorTarget.Hidden -> Unit
    }
}

@Composable
private fun HabitRow(
    habit: CustomHabit,
    onClick: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Color(habit.colorArgb)),
        )
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Text(text = "${habit.emoji} ${habit.name}", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = habit.nickname,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (habit.isStreakHabit) {
            Text(
                text = "Streak",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        // Reordering: swaps sortOrder with the adjacent habit; disabled (invisible) at the ends
        // of the list rather than removed, so the row's width stays consistent.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onMoveUp ?: {}, enabled = onMoveUp != null, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up")
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onMoveDown ?: {}, enabled = onMoveDown != null, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down")
            }
        }
    }
}
