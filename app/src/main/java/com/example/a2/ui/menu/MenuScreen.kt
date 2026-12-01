package com.example.a2.ui.menu

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.a2.data.DeveloperSettingsRepository
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.refId

private const val EXPAND_ANIM_MS = 180

/**
 * Side-menu content opened from the ☰ button on the Calendar page's top bar. **Copy data** (it was "Copy Prompt" until 2026-12-01) expands
 * in place — pushing Manage Habits (and any other main items) down — rather than navigating to another page. It holds two rows: **Copy with
 * prompt and data** (0.6.2), with a pencil at its end (0.6.3) that opens the prompt to edit, and **Copy data** (0.6.4) — all plain taps handled
 * by the caller. The two copies share the exact same underlying data sections (see InsightsPrompt.kt's buildDataSections); Copy data just omits
 * the AI Prompt section. The separate Edit Prompt and Prompt Settings rows are gone (the pencil replaces the first; the Prompt Settings page
 * is kept in the code but no longer reached from here — the choices it saved stay as they were).
 */
@Composable
fun AppMenuDrawerContent(
    onCopyPromptWithData: () -> Unit,
    onCopyData: () -> Unit,
    onEditPrompt: () -> Unit,
    onManageHabits: () -> Unit,
    onSettings: () -> Unit,
    onGym: () -> Unit,
    onDesktopLink: () -> Unit,
) {
    var copyPromptExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val devSettings = DeveloperSettingsRepository.getInstance(context)
    val devModeEnabled by devSettings.developerModeEnabled.collectAsState()

    // Same translucent-over-black glass language as GlassSurface, adapted to ModalDrawerSheet's
    // own API (drawerContainerColor/border modifier) since it owns its slide-in animation and
    // scrim — not worth reimplementing that just to reuse GlassSurface directly.
    val drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
    ModalDrawerSheet(
        drawerShape = drawerShape,
        drawerContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.border(BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)), drawerShape),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            DevId("0.6", "Menu")
            Text(text = "Menu", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            HorizontalDivider()

            // Same global DeveloperSettingsRepository that Settings' own toggle reads from —
            // flipping it here takes effect everywhere instantly, no separate per-page state.
            NavigationDrawerItem(
                label = { Text("Reference mode") },
                icon = { Icon(Icons.Filled.BugReport, contentDescription = null) },
                badge = { Switch(checked = devModeEnabled, onCheckedChange = devSettings::setDeveloperModeEnabled) },
                selected = devModeEnabled,
                onClick = { devSettings.setDeveloperModeEnabled(!devModeEnabled) },
            )

            NavigationDrawerItem(
                label = { Text("Copy data") },
                icon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                badge = { Icon(if (copyPromptExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null) },
                selected = false,
                onClick = { copyPromptExpanded = !copyPromptExpanded },
                modifier = Modifier.padding(top = 8.dp).refId("0.6.1"),
            )
            AnimatedVisibility(
                visible = copyPromptExpanded,
                enter = expandVertically(tween(EXPAND_ANIM_MS)) + fadeIn(tween(EXPAND_ANIM_MS)),
                exit = shrinkVertically(tween(EXPAND_ANIM_MS)) + fadeOut(tween(EXPAND_ANIM_MS)),
            ) {
                Column(modifier = Modifier.padding(start = 8.dp)) {
                    // The prompt and the data, with the pencil at the end that opens the prompt to edit (it was a row of its own, "Edit Prompt").
                    NavigationDrawerItem(
                        label = { Text("Copy with prompt and data") },
                        icon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        badge = {
                            IconButton(onClick = onEditPrompt, modifier = Modifier.refId("0.6.3")) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit the prompt")
                            }
                        },
                        selected = false,
                        onClick = onCopyPromptWithData,
                        modifier = Modifier.refId("0.6.2"),
                    )
                    // Just the data, no prompt.
                    NavigationDrawerItem(
                        label = { Text("Copy data") },
                        icon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        selected = false,
                        onClick = onCopyData,
                        modifier = Modifier.refId("0.6.4"),
                    )
                }
            }

            NavigationDrawerItem(
                label = { Text("Manage Habits") },
                icon = { Icon(Icons.Filled.Checklist, contentDescription = null) },
                selected = false,
                onClick = onManageHabits,
            )
            NavigationDrawerItem(
                label = { Text("Settings") },
                icon = { Icon(Icons.Filled.Tune, contentDescription = null) },
                selected = false,
                onClick = onSettings,
            )
            // Quick access alongside the bottom-nav Gym tab — same reset-to-home navigation
            // behaviour, just reachable from the menu too.
            NavigationDrawerItem(
                label = { Text("Gym") },
                icon = { Icon(Icons.Filled.FitnessCenter, contentDescription = null) },
                selected = false,
                onClick = onGym,
            )
            // Shares a read-only copy of this phone's data with the desktop app over Wi-Fi — see
            // DesktopLinkScreen. The link only runs while that page is open.
            NavigationDrawerItem(
                label = { Text("Desktop link") },
                icon = { Icon(Icons.Filled.Computer, contentDescription = null) },
                selected = false,
                onClick = onDesktopLink,
            )
        }
    }
}
