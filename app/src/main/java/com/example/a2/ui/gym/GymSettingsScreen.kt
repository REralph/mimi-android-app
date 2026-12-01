package com.example.a2.ui.gym

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassCard
import com.example.a2.ui.theme.GlassPageHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymSettingsScreen(viewModel: GymSettingsViewModel = viewModel(), onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsState()

    Scaffold(
        topBar = { GlassPageHeader(title = "Gym Settings", onBack = onBack) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            DevId("1.12", "Gym Settings")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SettingSwitchRow(
                    title = "Vibrate on rest timer finish",
                    description = "When off, the \"Next Set\" alert still sounds but won't vibrate.",
                    checked = settings.vibrateOnRestTimerFinish,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(vibrateOnRestTimerFinish = it) } },
                )
                SettingSwitchRow(
                    title = "Keep screen on during workout",
                    description = "Prevents the screen from sleeping while the active workout screen is open.",
                    checked = settings.keepScreenOnDuringWorkout,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(keepScreenOnDuringWorkout = it) } },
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
