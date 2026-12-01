package com.example.a2.ui.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.PromptFormat
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassCard
import com.example.a2.ui.theme.GlassPageHeader

/** Configures what both the Copy Prompt with Data and Copy Data actions (see AppMenuDrawerContent)
 * include and how it's formatted — they share this one settings object and the same underlying
 * data sections (see InsightsPrompt.kt's buildDataSections), so a toggle here affects both. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptSettingsScreen(viewModel: AiInsightsViewModel = viewModel(), onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsState()

    Scaffold(
        topBar = { GlassPageHeader(title = "Prompt Settings", onBack = onBack) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            DevId("0.12", "Prompt Settings")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SettingSwitchRow(
                    title = "Include AI analysis instructions",
                    description = "Adds the full analysis instructions; turn off to copy just the raw data.",
                    checked = settings.includeAiInstructions,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(includeAiInstructions = it) } },
                )
                SettingSwitchRow(
                    title = "Include workout data",
                    description = "Adds your Gym session history to the prompt.",
                    checked = settings.includeWorkoutData,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(includeWorkoutData = it) } },
                )
                SettingSwitchRow(
                    title = "Include historical data",
                    description = "Adds full history detail (all dates, gap statistics, past streaks) rather than just the current status.",
                    checked = settings.includeHistoricalData,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(includeHistoricalData = it) } },
                )
                SettingSwitchRow(
                    title = "Include custom habits",
                    description = "Adds your habit sections to the prompt.",
                    checked = settings.includeCustomHabits,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(includeCustomHabits = it) } },
                )
                SettingSwitchRow(
                    title = "Include events",
                    description = "Adds your Calendar events and reminders to the prompt.",
                    checked = settings.includeEvents,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(includeEvents = it) } },
                )
                SettingSwitchRow(
                    title = "Include Habit Notes",
                    description = "Adds your personal per-habit guidance (see Habit Notes) as context. Off by default — this is personal writing, not something to share automatically.",
                    checked = settings.includeHabitNotes,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(includeHabitNotes = it) } },
                )
            }

            GlassCard(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text("Prompt format", style = MaterialTheme.typography.titleSmall)
                FormatOptionRow(
                    label = "Detailed",
                    description = "Full breakdown per habit — dates, gaps, streak history.",
                    selected = settings.format == PromptFormat.DETAILED,
                    onClick = { viewModel.updateSettings { s -> s.copy(format = PromptFormat.DETAILED) } },
                )
                FormatOptionRow(
                    label = "Compact",
                    description = "One condensed line per habit — shorter prompt, less token usage.",
                    selected = settings.format == PromptFormat.COMPACT,
                    onClick = { viewModel.updateSettings { s -> s.copy(format = PromptFormat.COMPACT) } },
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun FormatOptionRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
