package com.example.a2.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.Icons.Filled
import androidx.compose.material.icons.Icons.Outlined
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.a2.ui.calendar.CalendarScreen
import com.example.a2.ui.calendar.CalendarHistoryScreen
import com.example.a2.ui.calendar.ManageTasksScreen
import com.example.a2.ui.dreams.DreamsHomeScreen
import com.example.a2.ui.dreams.RecordDreamScreen
import java.time.LocalDate
import com.example.a2.ui.gym.DailyMobilityScreen
import com.example.a2.ui.gym.GymHomeScreen
import com.example.a2.ui.gym.GymHistoryScreen
import com.example.a2.ui.gym.GymProgrammeEditorScreen
import com.example.a2.ui.gym.GymProgrammeListScreen
import com.example.a2.ui.gym.GymSettingsScreen
import com.example.a2.ui.habits.HabitNotesScreen
import com.example.a2.ui.habits.ManageHabitsScreen
import com.example.a2.ui.insights.PromptSettingsScreen
import com.example.a2.ui.link.DesktopLinkScreen
import com.example.a2.ui.settings.SettingsScreen
import com.example.a2.ui.voice.AskMimiScreen
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface

sealed class Screen(val route: String, val label: String) {
    data object Calendar : Screen("calendar", "Calendar")
    data object Gym : Screen("gym", "Gym")
    data object Dreams : Screen("dreams", "Dreams")
    data object RecordDream : Screen("record_dream/{dreamId}/{defaultDateEpochDay}", "Record Dream") {
        /** [dreamId] 0 means "create new" — same id=0 convention used throughout this app's Room
         * entities. [defaultDateEpochDay] only matters for a new dream; editing an existing one
         * reads its real date from the row itself once loaded. */
        fun route(dreamId: Long, defaultDateEpochDay: Long) = "record_dream/$dreamId/$defaultDateEpochDay"
    }
    data object ManageHabits : Screen("manage_habits", "Habits")
    data object HabitNotes : Screen("habit_notes", "Habit Notes")
    data object ManageTasks : Screen("manage_tasks", "Manage Tasks")
    data object CalendarHistory : Screen("calendar_history", "Calendar History")
    data object PromptSettings : Screen("prompt_settings", "Prompt Settings")
    data object GymProgrammeList : Screen("gym_programmes", "Programmes")
    data object GymProgrammeEditor : Screen("gym_programme_editor/{programmeId}", "Edit Programme") {
        /** [programmeId] 0 means "create new" — same id=0 convention used throughout this app's
         * Room entities (e.g. CustomHabit, WorkoutSession) for an unsaved/new row. */
        fun route(programmeId: Long) = "gym_programme_editor/$programmeId"
    }
    data object GymWorkoutHistory : Screen("gym_workout_history", "Workout History")
    data object GymSettings : Screen("gym_settings", "Gym Settings")
    data object GymDailyMobility : Screen("gym_daily_mobility", "Daily Mobility")
    data object Settings : Screen("settings", "Settings")
    data object DesktopLink : Screen("desktop_link", "Desktop link")
    data object AskMimi : Screen("ask_mimi", "Ask Mimi")
}

/** Just the three primary destinations live in the bottom bar. Manage Habits is reachable only via
 * the Calendar page's ☰ menu (see AppMenuDrawerContent) — same for Copy Prompt and Prompt
 * Settings, which are actions/settings rather than pages. Dreams has no sub-pages of its own (its
 * Add/Edit/Details are all popups over Dreams Home), so it needs no menu at all. */
private val tabs = listOf(Screen.Calendar, Screen.Gym, Screen.Dreams)

/** [openLogHabitSignal] is MainActivity's incrementing "the daily notification's + action was
 * tapped" signal — see MainActivity.EXTRA_OPEN_LOG_HABIT. Any non-zero change navigates back to
 * Calendar (matching the bottom-nav tabs' own reset-to-home behaviour) so CalendarScreen's own
 * LaunchedEffect on the same value can open the Log Habit panel, even if some other tab/page was
 * showing when the notification was tapped. */
@Composable
fun AppRoot(openLogHabitSignal: Int = 0, askMimiSignal: Int = 0) {
    val navController = rememberNavController()
    var showBottomBar by remember { mutableStateOf(true) }
    // Whether the Ask Mimi page should open the microphone as it appears: the Ask Mimi icon (and "Hey Google, open Ask Mimi") raise askMimiSignal; the page says when it has done it.
    var askMimiListen by remember { mutableStateOf(false) }

    LaunchedEffect(askMimiSignal) {
        if (askMimiSignal > 0) {
            askMimiListen = true
            navController.navigate(Screen.AskMimi.route) { launchSingleTop = true }
        }
    }

    LaunchedEffect(openLogHabitSignal) {
        if (openLogHabitSignal > 0) {
            navController.navigate(Screen.Calendar.route) {
                popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                GlassBottomBar(navController = navController)
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Calendar.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Screen.Calendar.route) {
                CalendarScreen(
                    openLogHabitSignal = openLogHabitSignal,
                    onFullScreenChange = { fullScreen -> showBottomBar = !fullScreen },
                    onNavigateToManageHabits = { navController.navigate(Screen.ManageHabits.route) },
                    // (The Prompt Settings page, Screen.PromptSettings, is kept below but the menu no longer opens it — the Copy data menu lost that row on 2026-12-01.)
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToGym = {
                        // Same reset-to-home semantics as tapping the bottom-nav Gym tab (see
                        // GlassBottomBar) — the menu's Gym entry is just another way in, not a
                        // separate navigation behaviour.
                        navController.navigate(Screen.Gym.route) {
                            popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToHabitNotes = { navController.navigate(Screen.HabitNotes.route) },
                    onNavigateToDesktopLink = { navController.navigate(Screen.DesktopLink.route) },
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(onBack = { navController.popBackStack() }, onOpenAskMimi = { navController.navigate(Screen.AskMimi.route) { launchSingleTop = true } })
            }
            composable(Screen.Gym.route) {
                GymHomeScreen(
                    onSelectProgramme = { navController.navigate(Screen.GymProgrammeList.route) },
                    onEditProgramme = { navController.navigate(Screen.GymProgrammeList.route) },
                    onCreateProgramme = { navController.navigate(Screen.GymProgrammeEditor.route(0L)) },
                    onDailyMobility = { navController.navigate(Screen.GymDailyMobility.route) },
                    onWorkoutHistory = { navController.navigate(Screen.GymWorkoutHistory.route) },
                    onSettings = { navController.navigate(Screen.GymSettings.route) },
                )
            }
            composable(Screen.GymDailyMobility.route) {
                DailyMobilityScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.GymProgrammeList.route) {
                GymProgrammeListScreen(
                    onBack = { navController.popBackStack() },
                    onEditProgramme = { id -> navController.navigate(Screen.GymProgrammeEditor.route(id)) },
                    onCreateProgramme = { navController.navigate(Screen.GymProgrammeEditor.route(0L)) },
                )
            }
            composable(
                route = Screen.GymProgrammeEditor.route,
                arguments = listOf(navArgument("programmeId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val programmeId = backStackEntry.arguments?.getLong("programmeId") ?: 0L
                GymProgrammeEditorScreen(
                    programmeId = programmeId,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Screen.GymWorkoutHistory.route) {
                GymHistoryScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.GymSettings.route) {
                GymSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.Dreams.route) {
                DreamsHomeScreen(
                    onRecordDream = { dreamId, defaultDateEpochDay ->
                        navController.navigate(Screen.RecordDream.route(dreamId, defaultDateEpochDay))
                    },
                )
            }
            composable(
                route = Screen.RecordDream.route,
                arguments = listOf(
                    navArgument("dreamId") { type = NavType.LongType },
                    navArgument("defaultDateEpochDay") { type = NavType.LongType },
                ),
            ) { backStackEntry ->
                RecordDreamScreen(
                    dreamId = backStackEntry.arguments?.getLong("dreamId") ?: 0L,
                    defaultDateEpochDay = backStackEntry.arguments?.getLong("defaultDateEpochDay") ?: LocalDate.now().toEpochDay(),
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Screen.ManageHabits.route) {
                ManageHabitsScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.HabitNotes.route) {
                HabitNotesScreen()
            }
            composable(Screen.ManageTasks.route) {
                ManageTasksScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.CalendarHistory.route) {
                CalendarHistoryScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.PromptSettings.route) {
                PromptSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.DesktopLink.route) {
                DesktopLinkScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.AskMimi.route) {
                AskMimiScreen(listen = askMimiListen, onListenHandled = { askMimiListen = false }, onBack = { navController.popBackStack() })
            }
        }
    }
}

private val bottomBarHeight = 44.dp
private val navIconSize = 30.dp

/**
 * A thin floating pill rather than a flush-edge Material NavigationBar — icon-only (no text
 * labels, which is what makes the slim height possible) with a pure-black glossy surface that
 * stays black regardless of the app's own light/dark theme; see [GlossyBlackBar].
 */
@Composable
private fun GlassBottomBar(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
        DevId("0.18", "Bottom Navigation", modifier = Modifier.padding(start = 4.dp))
        GlossyBlackBar(modifier = Modifier.fillMaxWidth().heightIn(min = bottomBarHeight)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { screen ->
                    val selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true
                    GlassNavItem(
                        screen = screen,
                        selected = selected,
                        onClick = {
                            // Deliberately no saveState/restoreState: every tap resets that
                            // section to a fresh home instance (see the redesign spec — tapping a
                            // tab always returns to Calendar/Gym Home, never a restored sub-page
                            // or leftover expanded-workout state), popping and discarding whatever
                            // sub-pages/ViewModels were on top rather than preserving them.
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * Pure-black (`#000000`) base with just enough glass character to avoid looking like a flat
 * cutout: a faint top-down white sheen standing in for a reflection, a hairline white-on-black
 * border for edge lighting, and a soft shadow — all intentionally subtle so the bar still reads
 * as clean black glass rather than a busy gradient. Deliberately its own thing rather than reusing
 * [GlassSurface], which tints toward the app's theme colors; this bar stays black in both themes.
 */
@Composable
private fun GlossyBlackBar(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.94f),
        contentColor = Color.White,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0f)),
                        endY = size.height * 0.65f,
                    ),
                )
            },
        ) {
            content()
        }
    }
}

@Composable
private fun RowScope.GlassNavItem(screen: Screen, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
            modifier = Modifier.size(navIconSize),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    iconFor(screen, selected),
                    contentDescription = screen.label,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun iconFor(screen: Screen, selected: Boolean): ImageVector = when (screen) {
    is Screen.Calendar -> if (selected) Filled.CalendarMonth else Outlined.CalendarMonth
    is Screen.Gym -> if (selected) Filled.FitnessCenter else Outlined.FitnessCenter
    is Screen.Dreams -> if (selected) Filled.Bedtime else Outlined.Bedtime
    else -> Filled.CalendarMonth
}
