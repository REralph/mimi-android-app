package com.example.a2.ui.gym

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.a2.data.DeveloperSettingsRepository
import com.example.a2.ui.theme.DevId

/**
 * The Gym section's own ☰ side menu — deliberately separate from the Calendar's menu (different
 * icon set, different destinations) so Gym reads as its own dedicated area of the app rather than
 * an extension of the Calendar page. The programme selector lives entirely in here so it never
 * takes up space on the main workout screen.
 */
@Composable
fun GymMenuDrawerContent(
    onSelectProgramme: () -> Unit,
    onEditProgramme: () -> Unit,
    onCreateProgramme: () -> Unit,
    onContinueProgramme: () -> Unit,
    onDailyMobility: () -> Unit,
    onWorkoutHistory: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val devSettings = DeveloperSettingsRepository.getInstance(context)
    val devModeEnabled by devSettings.developerModeEnabled.collectAsState()

    val drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
    ModalDrawerSheet(
        drawerShape = drawerShape,
        drawerContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.border(BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)), drawerShape),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            DevId("1.11", "Gym Menu")
            Text(text = "Gym Menu", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            HorizontalDivider()

            // Same global toggle as the Calendar menu's — one DeveloperSettingsRepository, so
            // flipping it here or there changes Reference mode everywhere at once.
            NavigationDrawerItem(
                label = { Text("Reference mode") },
                icon = { Icon(Icons.Filled.BugReport, contentDescription = null) },
                badge = { Switch(checked = devModeEnabled, onCheckedChange = devSettings::setDeveloperModeEnabled) },
                selected = devModeEnabled,
                onClick = { devSettings.setDeveloperModeEnabled(!devModeEnabled) },
                modifier = Modifier.padding(top = 8.dp),
            )

            NavigationDrawerItem(
                label = { Text("Select Programme") },
                icon = { Icon(Icons.Filled.PlaylistAddCheck, contentDescription = null) },
                selected = false,
                onClick = onSelectProgramme,
                modifier = Modifier.padding(top = 8.dp),
            )
            NavigationDrawerItem(
                label = { Text("Edit Programme") },
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                selected = false,
                onClick = onEditProgramme,
            )
            NavigationDrawerItem(
                label = { Text("Create Programme") },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                selected = false,
                onClick = onCreateProgramme,
            )
            NavigationDrawerItem(
                label = { Text("Continue Programme") },
                icon = { Icon(Icons.Filled.SkipNext, contentDescription = null) },
                selected = false,
                onClick = onContinueProgramme,
            )
            NavigationDrawerItem(
                label = { Text("Daily Mobility") },
                icon = { Icon(Icons.Filled.SelfImprovement, contentDescription = null) },
                selected = false,
                onClick = onDailyMobility,
            )
            NavigationDrawerItem(
                label = { Text("Workout History") },
                icon = { Icon(Icons.Filled.History, contentDescription = null) },
                selected = false,
                onClick = onWorkoutHistory,
            )
            NavigationDrawerItem(
                label = { Text("Settings") },
                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                selected = false,
                onClick = onSettings,
            )
        }
    }
}
