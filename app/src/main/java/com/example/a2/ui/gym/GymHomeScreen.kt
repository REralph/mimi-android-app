package com.example.a2.ui.gym

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.data.DayKind
import com.example.a2.data.GymSettingsRepository
import com.example.a2.data.ProgrammeDay
import com.example.a2.data.RunSession
import com.example.a2.data.WorkoutSessionFull
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassCard
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val timelineDateFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy")
private val headerDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")
private val amberWarningColor = Color(0xFFFFA000)

private fun headerDateText(date: LocalDate, isToday: Boolean): String =
    if (isToday) "Today • ${date.format(headerDateFormatter)}" else date.format(timelineDateFormatter)

/**
 * The Gym section's home screen: a vertically scrollable programme timeline, newest workout at
 * the top, oldest at the bottom — a completely separate layout from the Calendar page. Tapping a
 * compact card expands it in place (exercise cards / run form, workout timer, rest timer) rather
 * than navigating to a separate screen, so browsing history stays a single continuous scroll. The
 * programme selector lives in the ☰ menu; a compact "Recommended" card up top shows what's next
 * in the rotation, computed from the most recently completed workout rather than a calendar date.
 * While a workout is open, the calendar shrinks to a thin header strip (see [GymCalendarWidget])
 * and a floating "+ Add Exercise" button appears for searching in a new exercise.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymHomeScreen(
    viewModel: GymHomeViewModel = viewModel(),
    onSelectProgramme: () -> Unit,
    onEditProgramme: () -> Unit,
    onCreateProgramme: () -> Unit,
    onDailyMobility: () -> Unit,
    onWorkoutHistory: () -> Unit,
    onSettings: () -> Unit,
) {
    val activeProgramme by viewModel.activeProgramme.collectAsState()
    val timeline by viewModel.timeline.collectAsState()
    val recommendedDay by viewModel.recommendedDay.collectAsState()
    val mobilityDone by viewModel.todayMobilityDone.collectAsState()
    val trainedDates by viewModel.trainedDates.collectAsState()
    val gymHabitColor by viewModel.gymHabitColor.collectAsState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showExercisePicker by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val view = LocalView.current
    val expandedKey = viewModel.expandedKey
    val workoutActive = expandedKey != null
    DisposableEffect(expandedKey) {
        val keepOn = expandedKey != null && GymSettingsRepository.getInstance(context).currentSettings().keepScreenOnDuringWorkout
        if (keepOn) view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            GymMenuDrawerContent(
                onSelectProgramme = { coroutineScope.launch { drawerState.close() }; onSelectProgramme() },
                onEditProgramme = { coroutineScope.launch { drawerState.close() }; onEditProgramme() },
                onCreateProgramme = { coroutineScope.launch { drawerState.close() }; onCreateProgramme() },
                onContinueProgramme = { coroutineScope.launch { drawerState.close() }; viewModel.continueProgramme() },
                onDailyMobility = { coroutineScope.launch { drawerState.close() }; onDailyMobility() },
                onWorkoutHistory = { coroutineScope.launch { drawerState.close() }; onWorkoutHistory() },
                onSettings = { coroutineScope.launch { drawerState.close() }; onSettings() },
            )
        },
    ) {
        Scaffold(
            topBar = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menu")
                        }
                    }
                    Text(
                        activeProgramme?.programme?.name ?: "Gym",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    MobilityChip(done = mobilityDone, onToggle = viewModel::toggleTodayMobility)
                }
            },
            floatingActionButton = {
                // Icon-only and small rather than an ExtendedFloatingActionButton — Add Exercise
                // is a secondary action, so it shouldn't compete visually with the workout itself.
                if (workoutActive && viewModel.editKind == DayKind.STRENGTH && !viewModel.editLoading) {
                    SmallFloatingActionButton(
                        onClick = {
                            viewModel.loadExercisePickerCandidatesIfNeeded()
                            showExercisePicker = true
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add Exercise")
                    }
                }
            },
        ) { padding ->
            Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                DevId("1.1", "Gym Home", modifier = Modifier.padding(start = 16.dp, top = 4.dp))
                GymCalendarWidget(
                    trainedDates = trainedDates,
                    trainedColor = gymHabitColor ?: MaterialTheme.colorScheme.primaryContainer,
                    workoutActive = workoutActive,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onDateClick = { date ->
                        val card = timeline.find { it.date == date } ?: return@GymCalendarWidget
                        viewModel.openCard(card)
                        val prefix = (if (recommendedDay != null) 1 else 0) +
                            (if (timeline.isNotEmpty()) 1 else 0)
                        val index = prefix + timeline.indexOf(card)
                        coroutineScope.launch { listState.animateScrollToItem(index) }
                    },
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    if (recommendedDay != null) {
                        item(key = "recommended") {
                            RecommendedCard(recommendedDay!!, onContinue = viewModel::continueProgramme)
                        }
                    }
                    if (timeline.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                "No workouts yet. Select or create a programme from the ☰ menu to see it here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    } else {
                        items(timeline, key = { it.timelineKey() }) { card ->
                            TimelineCardView(
                                card = card,
                                expanded = viewModel.expandedKey == card.timelineKey(),
                                viewModel = viewModel,
                                onToggle = { viewModel.toggleExpand(card) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showExercisePicker) {
        ExercisePickerSheet(
            candidates = viewModel.exercisePickerCandidates,
            onPick = { name -> viewModel.addExerciseFromPicker(name); showExercisePicker = false },
            onDismiss = { showExercisePicker = false },
        )
    }
}

/**
 * Three sizes in one widget. Default: a compact grid (small cells) with trained-day dots, exactly
 * like the redesign spec's "Gym home" state. While a workout is open ([workoutActive]) and the
 * user hasn't manually re-expanded it, it shrinks to a single-line "August 2026 ⤢" strip instead
 * — tapping that strip (or the header, once expanded) reveals the full-size grid without ever
 * touching the workout timer/rest timer, which keep running underneath regardless of calendar size.
 */
@Composable
private fun GymCalendarWidget(
    trainedDates: Set<LocalDate>,
    trainedColor: Color,
    workoutActive: Boolean,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    // A bit taller than before at both sizes — the old 22dp/40dp cells left too little margin
    // around the day-number text at this circle-to-cell ratio and could clip two-digit dates.
    val cellHeight by animateDpAsState(if (expanded) 44.dp else 26.dp, label = "gymCalendarCell")
    val minimized = workoutActive && !expanded

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = { expanded = !expanded },
            ),
        contentPadding = if (minimized) 8.dp else 10.dp,
    ) {
        if (minimized) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${displayedMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${displayedMonth.year}",
                    style = MaterialTheme.typography.labelMedium,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.OpenInFull, contentDescription = "Expand calendar", modifier = Modifier.size(14.dp))
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month")
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${displayedMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${displayedMonth.year}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Filled.ChevronRight, contentDescription = "Next month")
                        }
                    }
                    Icon(
                        if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse calendar" else "Expand calendar",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            GymMonthGrid(month = displayedMonth, trainedDates = trainedDates, trainedColor = trainedColor, cellHeight = cellHeight, onDateClick = onDateClick)
        }
    }
}

/**
 * Day-number size follows the cell's actual height (same technique as AnnualTableScreen's table)
 * instead of a fixed sp value, and the circle behind it fills most of the cell rather than a fixed
 * 0.72 ratio — together these are what stop two-digit dates clipping at the compact 26dp size while
 * still scaling up cleanly once expanded. [trainedColor] is the Gym habit's own colour (see
 * GymHomeViewModel.gymHabitColor) rather than a hardcoded one, so re-colouring that habit
 * re-colours these dots too; "today" always wins over "trained" so the current date stays a
 * distinct landmark even on a day you've already trained.
 */
@Composable
private fun GymMonthGrid(month: YearMonth, trainedDates: Set<LocalDate>, trainedColor: Color, cellHeight: Dp, onDateClick: (LocalDate) -> Unit) {
    val firstDay = month.atDay(1)
    val leadingBlanks = (firstDay.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val daysInMonth = month.lengthOfMonth()
    val totalCells = leadingBlanks + daysInMonth
    val paddedTotal = ((totalCells + 6) / 7) * 7
    val today = LocalDate.now()
    val fontSize = (cellHeight.value * 0.42f).coerceIn(9f, 16f).sp
    val circleSize = cellHeight * 0.88f

    Column(modifier = Modifier.padding(top = 4.dp)) {
        (0 until paddedTotal).chunked(7).forEach { rowIndices ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowIndices.forEach { index ->
                    if (index < leadingBlanks || index >= totalCells) {
                        Box(modifier = Modifier.weight(1f).height(cellHeight))
                    } else {
                        val day = index - leadingBlanks + 1
                        val date = month.atDay(day)
                        val trained = date in trainedDates
                        val isToday = date == today
                        Box(
                            modifier = Modifier.weight(1f).height(cellHeight).clickable { onDateClick(date) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(circleSize)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isToday -> MaterialTheme.colorScheme.primary
                                            trained -> trainedColor
                                            else -> Color.Transparent
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    day.toString(),
                                    fontSize = fontSize,
                                    softWrap = false,
                                    maxLines = 1,
                                    color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedCard(day: ProgrammeDay, onContinue: () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Recommended", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(day.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onContinue) {
                    Icon(Icons.Filled.Add, contentDescription = "Continue programme into another week")
                }
            }
        }
    }
}

@Composable
private fun MobilityChip(done: Boolean, onToggle: () -> Unit) {
    GlassCard(
        modifier = Modifier.clickable(onClick = onToggle),
        shape = RoundedCornerShape(50),
        contentPadding = 0.dp,
        color = if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.SelfImprovement, contentDescription = "Daily Morning Mobility", modifier = Modifier.padding(end = 4.dp))
                Text(if (done) "Mobility ✓" else "Mobility", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun TimelineCardView(card: TimelineCard, expanded: Boolean, viewModel: GymHomeViewModel, onToggle: () -> Unit) {
    when (card) {
        is TimelineCard.Session -> SessionCard(card, expanded, viewModel, onToggle)
        is TimelineCard.Scheduled -> if (card.entry.day.kind == DayKind.REST) {
            RestSlotCard(card)
        } else {
            ScheduledSlotCard(card, expanded, viewModel, onToggle)
        }
        is TimelineCard.RestPlaceholder -> RestPlaceholderCard(card)
    }
}

@Composable
private fun DateLabel(date: LocalDate, emphasize: Boolean) {
    Text(
        date.format(timelineDateFormatter),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Normal,
        color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun CardHeaderRow(title: String, expanded: Boolean, onToggle: () -> Unit, badge: (@Composable () -> Unit)? = null) {
    DevId("1.3", "Workout")
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        badge?.invoke()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
            )
        }
    }
}

@Composable
private fun SessionCard(card: TimelineCard.Session, expanded: Boolean, viewModel: GymHomeViewModel, onToggle: () -> Unit) {
    val full = card.full
    Column {
        DateLabel(card.date, card.isToday)
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            color = if (card.isToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ) {
            if (!expanded) {
                CardHeaderRow(
                    title = full.session.label ?: "Workout",
                    expanded = expanded,
                    onToggle = onToggle,
                    badge = { if (card.isToday) Icon(Icons.Filled.CheckCircle, contentDescription = "Today", tint = MaterialTheme.colorScheme.primary) },
                )
                if (full.run != null) {
                    runSummaryLine(full.run)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    }
                } else {
                    Text(
                        strengthSummaryLine(full),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            } else {
                ExpandedContent(viewModel, title = full.session.label ?: "Workout", date = card.date, isToday = card.isToday, onBack = onToggle)
            }
        }
    }
}

private fun runSummaryLine(run: RunSession): String? {
    val parts = listOfNotNull(
        run.distance.takeIf { it.isNotBlank() },
        run.movingTime.takeIf { it.isNotBlank() },
        run.avgPace.takeIf { it.isNotBlank() },
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
}

/** "6 exercises • 19 sets • 54 min" — the collapsed card's one-line summary, replacing a full
 * exercise-name list so a finished workout stays glanceable in the timeline. */
private fun strengthSummaryLine(full: WorkoutSessionFull): String {
    val entries = full.entries.filter { it.name.isNotBlank() }
    val setCount = entries.sumOf { e ->
        val logged = parseSetLog(e.setLog).ifEmpty { legacySetsFrom(e.weight, e.sets) }
        if (logged.isNotEmpty()) logged.size else targetSetCountFrom(e.sets)
    }
    val durationText = full.session.durationSeconds?.takeIf { it > 0 }?.let { formatDurationMinutes(it) }
    return listOfNotNull(
        "${entries.size} exercise${if (entries.size == 1) "" else "s"}",
        "$setCount set${if (setCount == 1) "" else "s"}",
        durationText,
    ).joinToString("   •   ")
}

@Composable
private fun ScheduledSlotCard(card: TimelineCard.Scheduled, expanded: Boolean, viewModel: GymHomeViewModel, onToggle: () -> Unit) {
    val label = card.entry.day.label
    val isRun = card.entry.day.kind == DayKind.RUN
    val (color, prefix) = when (card.status) {
        ScheduledStatus.TODAY -> MaterialTheme.colorScheme.primaryContainer to "Today — "
        ScheduledStatus.FUTURE -> MaterialTheme.colorScheme.surfaceVariant to ""
        ScheduledStatus.SKIPPED_PAST -> MaterialTheme.colorScheme.surface to "Skipped — "
    }
    Column {
        DateLabel(card.date, card.status == ScheduledStatus.TODAY)
        GlassCard(modifier = Modifier.fillMaxWidth(), color = color) {
            if (!expanded) {
                CardHeaderRow(title = "$prefix$label", expanded = expanded, onToggle = onToggle)
                if (isRun) {
                    Text("Run", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            } else {
                ExpandedContent(viewModel, title = label, date = card.date, isToday = card.status == ScheduledStatus.TODAY, onBack = onToggle)
            }
        }
    }
}

@Composable
private fun RestSlotCard(card: TimelineCard.Scheduled) {
    Column {
        DateLabel(card.date, card.status == ScheduledStatus.TODAY)
        GlassCard(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, contentPadding = 16.dp) {
            Text("Rest", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RestPlaceholderCard(card: TimelineCard.RestPlaceholder) {
    Column {
        DateLabel(card.date, true)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Today — Rest Day", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "No workout scheduled.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// ---- Expanded editing content: focused header, workout timer, progress bar, exercise cards / run form ----

@Composable
private fun ExpandedContent(viewModel: GymHomeViewModel, title: String, date: LocalDate, isToday: Boolean, onBack: () -> Unit) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        DevId("1.4", "Expanded Workout")

        // Name and date share one row (rather than the date stacked underneath) so the header
        // costs no more vertical space than a single line.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp).weight(1f),
            )
            Text(
                headerDateText(date, isToday),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        if (viewModel.editLoading) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        when (viewModel.editKind) {
            DayKind.STRENGTH -> {
                WorkoutTimeRow(
                    elapsedSeconds = viewModel.elapsedSeconds,
                    running = viewModel.stopwatchRunning,
                    onStartPause = { if (viewModel.stopwatchRunning) viewModel.pauseStopwatch() else viewModel.startStopwatch() },
                    onReset = viewModel::resetStopwatch,
                )
                WorkoutProgressBar(viewModel.editRows)
                WorkoutExerciseTable(viewModel)
                if (viewModel.editRows.any { it.name.isNotBlank() }) WorkoutRestTimerBar(viewModel)
            }
            DayKind.RUN -> {
                DevId("1.6", "Running Session")
                WorkoutTimeRow(
                    elapsedSeconds = viewModel.elapsedSeconds,
                    running = viewModel.stopwatchRunning,
                    onStartPause = { if (viewModel.stopwatchRunning) viewModel.pauseStopwatch() else viewModel.startStopwatch() },
                    onReset = viewModel::resetStopwatch,
                )
                RunFormFields(viewModel)
            }
            DayKind.REST -> {
                Text("Rest day — nothing to log.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
            }
        }

        if (viewModel.editKind != DayKind.REST) {
            var showFinishDialog by remember { mutableStateOf(false) }
            val isStrength = viewModel.editKind == DayKind.STRENGTH

            Button(
                onClick = { if (isStrength) showFinishDialog = true else viewModel.saveExpanded() },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(46.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (isStrength) "Finish Workout" else "Save Workout")
            }

            if (showFinishDialog) {
                FinishWorkoutDialog(
                    summary = viewModel.buildWorkoutSummary(),
                    onConfirm = { viewModel.saveExpanded(); showFinishDialog = false },
                    onDismiss = { showFinishDialog = false },
                )
            }
        }
    }
}

@Composable
private fun WorkoutTimeRow(elapsedSeconds: Int, running: Boolean, onStartPause: () -> Unit, onReset: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "Workout Time",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp).weight(1f),
        )
        Text(formatDuration(elapsedSeconds), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onStartPause, modifier = Modifier.size(30.dp)) {
                Icon(if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onReset, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun WorkoutProgressBar(rows: List<ExerciseRow>) {
    val allSets = rows.filter { it.name.isNotBlank() }.flatMap { it.sets }
    if (allSets.isEmpty()) return
    val done = allSets.count { it.isLogged() }
    val fraction = done.toFloat() / allSets.size
    Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp)) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
        Text(
            "$done / ${allSets.size} sets completed",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/**
 * The compact exercise table: every exercise stays visible as one fixed-height block — no
 * accordion/focus state, so nothing else on screen moves when you log a set. Each block is a
 * bold name heading over a 4-column Weight / Sets / Rest / New Weight row, all sharing the same
 * typography (see [WorkoutExerciseRow]) — dropping the old "Exercise" name column widens the
 * remaining four. Tapping the name opens [SetLogBottomSheet] targeting its first unlogged set (or
 * the last set, for correcting an already-finished exercise); the small chevron independently
 * expands the row in place for Previous Weight, target/completion detail and Remove Exercise,
 * which no longer sits in the always-visible row.
 */
@Composable
private fun WorkoutExerciseTable(viewModel: GymHomeViewModel) {
    var logSheetRowIndex by remember(viewModel.expandedKey) { mutableStateOf<Int?>(null) }
    var detailExpandedIndex by remember(viewModel.expandedKey) { mutableStateOf<Int?>(null) }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("Weight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.2f))
            Text("Sets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
            Text("Rest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("New Weight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.3f))
        }
        viewModel.editRows.forEachIndexed { index, row ->
            WorkoutExerciseRow(
                row = row,
                expanded = detailExpandedIndex == index,
                justFinishedNonce = if (viewModel.restJustFinishedFor == row.name) viewModel.restJustFinishedNonce else null,
                onTap = { logSheetRowIndex = index },
                onToggleExpand = { detailExpandedIndex = if (detailExpandedIndex == index) null else index },
                onNewWeightChange = { text -> viewModel.updateNewWeightText(index, text) },
                onRemove = {
                    viewModel.removeExerciseRow(index)
                    if (detailExpandedIndex == index) detailExpandedIndex = null
                },
            )
        }
    }

    val rowIndex = logSheetRowIndex
    if (rowIndex != null) {
        val row = viewModel.editRows.getOrNull(rowIndex)
        if (row == null) {
            logSheetRowIndex = null
        } else {
            val targetSetIndex = row.sets.indexOfFirst { !it.isLogged() }
                .let { if (it == -1) row.sets.lastIndex.coerceAtLeast(0) else it }
            val existingSet = row.sets.getOrNull(targetSetIndex)
            SetLogBottomSheet(
                exerciseName = row.name,
                setNumber = targetSetIndex + 1,
                restLabel = row.rest,
                initialWeight = existingSet?.weightKg?.let { formatWeight(it) } ?: "",
                initialReps = existingSet?.reps?.toString() ?: "",
                onDismiss = { logSheetRowIndex = null },
                onSave = { weightText, repsText ->
                    viewModel.logSet(rowIndex, targetSetIndex, weightText, repsText)
                    logSheetRowIndex = null
                },
            )
        }
    }
}

@Composable
private fun WorkoutExerciseRow(
    row: ExerciseRow,
    expanded: Boolean,
    justFinishedNonce: Int?,
    onTap: () -> Unit,
    onToggleExpand: () -> Unit,
    onNewWeightChange: (String) -> Unit,
    onRemove: () -> Unit,
) {
    var flash by remember { mutableStateOf(false) }
    LaunchedEffect(justFinishedNonce) {
        if (justFinishedNonce != null) {
            flash = true
            delay(600)
            flash = false
        }
    }
    val rowColor by animateColorAsState(
        if (flash) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        label = "exerciseRowFlash",
    )
    val hasPrevious = row.previousSets.isNotEmpty()
    val weightLine = formatWeightSeries(row.sets.map { it.weightKg })
    val hasUnlogged = row.sets.any { !it.isLogged() }
    val loggedCount = row.sets.count { it.isLogged() }
    // Shared by every cell — Weight/Sets/Rest/New Weight/Previous Weight are deliberately the
    // same size and weight as each other, the amber colour on Weight aside (a functional signal,
    // not a typography difference).
    val cellStyle = MaterialTheme.typography.bodyMedium

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowColor, RoundedCornerShape(8.dp))
            .padding(vertical = 8.dp),
    ) {
        Text(
            row.name,
            style = cellStyle,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onTap),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                weightLine,
                style = cellStyle,
                color = if (hasUnlogged) amberWarningColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1.2f).clickable(onClick = onTap),
            )
            Text(row.setsReps, style = cellStyle, modifier = Modifier.weight(0.8f).clickable(onClick = onTap))
            Text(row.rest, style = cellStyle, modifier = Modifier.weight(1f).clickable(onClick = onTap))
            NewWeightField(
                value = row.newWeightText,
                onValueChange = onNewWeightChange,
                style = cellStyle,
                modifier = Modifier.weight(1.3f),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onToggleExpand, modifier = Modifier.size(24.dp)) {
                    Icon(
                        if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse ${row.name}" else "Expand ${row.name}",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (expanded) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(
                    "Previous Weight: " + (if (hasPrevious) formatWeightSeries(row.previousSets.map { it.weightKg }) else "—"),
                    style = cellStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Target ${row.setsReps}   •   $loggedCount / ${row.sets.size} sets logged",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onRemove, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                        Text("Remove Exercise", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(top = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        )
    }
}

/** New Weight's inline direct-edit field — plain text with just enough of a background tint to
 * read as "tap to edit" rather than a full OutlinedTextField box, so it visually matches the
 * other three plain-text columns beside it (see the typography-consistency requirement) while
 * still being a real, always-editable field. */
@Composable
private fun NewWeightField(value: String, onValueChange: (String) -> Unit, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 3.dp),
    )
}

/** "20 × 22 × 24 × 30" (one number per set, "?" for any set missing that value) — the Weight/PW
 * lines' shared format. */
private fun formatWeightSeries(values: List<Double?>): String =
    if (values.isEmpty()) "?" else values.joinToString(" × ") { it?.let { w -> formatWeight(w) } ?: "?" }

/**
 * The rest timer, pinned once at the bottom of the page rather than appearing inline under
 * whichever exercise happens to be resting — it always references [GymHomeViewModel.timerTargetRow]
 * (whatever's currently resting, else the first exercise), so there's exactly one place to look
 * regardless of which exercise it's for. A circular Canvas-arc countdown (no chart library) plus
 * Start/Pause/Reset — Start when nothing has rested yet, Pause/Resume once it has — with the
 * existing quick-adjust chips kept alongside for dialling a range like "2–3 min" to the exact
 * desired duration, and Skip to clear it entirely.
 */
@Composable
private fun WorkoutRestTimerBar(viewModel: GymHomeViewModel) {
    val target = viewModel.timerTargetRow ?: return
    val isActive = viewModel.restExerciseName != null
    val total = (if (isActive) viewModel.restTotalSeconds else target.restSeconds).coerceAtLeast(1)
    val remaining = viewModel.restSecondsRemaining ?: target.restSeconds
    val fraction = remaining.toFloat() / total
    // Once a countdown reaches zero restRunning drops out on its own (see resumeRest), but
    // restExerciseName is deliberately left set so the bar keeps naming that exercise — without
    // this check the button would misleadingly read "Resume" with nothing left to resume from 0.
    val hasTimeLeft = isActive && remaining > 0
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val progressColor = MaterialTheme.colorScheme.primary

    GlassCard(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        DevId("1.5", "Rest Timer")
        Text(
            "${target.name} — Rest",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 6.dp.toPx()
                    drawArc(color = trackColor, startAngle = -90f, sweepAngle = 360f, useCenter = false, style = Stroke(width = strokePx, cap = StrokeCap.Round))
                    drawArc(color = progressColor, startAngle = -90f, sweepAngle = 360f * fraction, useCenter = false, style = Stroke(width = strokePx, cap = StrokeCap.Round))
                }
                Text(formatDuration(remaining), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            }
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            when {
                                !hasTimeLeft -> viewModel.startRestForExercise(viewModel.editRows.indexOf(target))
                                viewModel.restRunning -> viewModel.pauseRest()
                                else -> viewModel.resumeRest()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(if (!hasTimeLeft) "Start" else if (viewModel.restRunning) "Pause" else "Resume")
                    }
                    OutlinedButton(
                        onClick = viewModel::resetRest,
                        enabled = isActive,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) { Text("Reset") }
                }
                if (isActive) {
                    Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(-15, -5, 5, 15).forEach { delta ->
                            OutlinedButton(
                                onClick = { viewModel.adjustRestTimer(delta) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(if (delta > 0) "+${delta}s" else "${delta}s", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        TextButton(onClick = viewModel::cancelRestTimer, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
                            Text("Skip", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetLogBottomSheet(
    exerciseName: String,
    setNumber: Int,
    restLabel: String,
    initialWeight: String,
    initialReps: String,
    onDismiss: () -> Unit,
    onSave: (weight: String, reps: String) -> Unit,
) {
    var weight by remember(exerciseName, setNumber) { mutableStateOf(initialWeight) }
    var reps by remember(exerciseName, setNumber) { mutableStateOf(initialReps) }
    val sheetState = rememberModalBottomSheetState()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            DevId("1.8", "Set Log")
            Text("$exerciseName — Set $setNumber", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = weight,
                onValueChange = { weight = it },
                label = { Text("Weight (kg)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            OutlinedTextField(
                value = reps,
                onValueChange = { reps = it },
                label = { Text("Reps") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            if (restLabel.isNotBlank()) {
                Text(
                    "Rest timer: $restLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Column(modifier = Modifier.padding(top = 10.dp)) {
                Button(onClick = { onSave(weight, reps) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Save set")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExercisePickerSheet(candidates: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState()
    val filtered = remember(candidates, query) {
        if (query.isBlank()) candidates else candidates.filter { it.contains(query, ignoreCase = true) }
    }
    val exactMatch = candidates.any { it.equals(query.trim(), ignoreCase = true) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
            DevId("1.9", "Add Exercise")
            Text("Add Exercise", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp).padding(top = 4.dp)) {
                if (query.isNotBlank() && !exactMatch) {
                    item(key = "add-new") {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onPick(query.trim()) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text("Add \"${query.trim()}\"", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                items(filtered, key = { it }) { name ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onPick(name) }.padding(vertical = 12.dp),
                    ) {
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (filtered.isEmpty() && query.isBlank()) {
                    item(key = "empty") {
                        Text(
                            "No exercises logged yet — type a name above to add a new one.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FinishWorkoutDialog(summary: WorkoutSummary, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Workout complete") },
        text = {
            Column {
                DevId("1.10", "Finish Workout")
                Text("Duration: ${formatDurationMinutes(summary.durationSeconds)}")
                Text("Exercises: ${summary.exerciseCount}")
                Text("Sets: ${summary.setCount}")
                Text("Estimated volume: ${formatWeight(summary.volumeKg)} kg")
                if (summary.incompleteSetCount > 0) {
                    Text(
                        "${summary.incompleteSetCount} set${if (summary.incompleteSetCount == 1) "" else "s"} still show \"?\" — they'll be saved as unlogged.",
                        color = amberWarningColor,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onConfirm) { Text("Save Workout") }
            }
        },
        dismissButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun RunFormFields(viewModel: GymHomeViewModel) {
    val form = viewModel.editRunForm
    Column {
        RunField("Distance", form.distance) { v -> viewModel.updateEditRunForm { it.copy(distance = v) } }
        RunField("Moving time", form.movingTime) { v -> viewModel.updateEditRunForm { it.copy(movingTime = v) } }
        RunField("Elapsed time", form.elapsedTime) { v -> viewModel.updateEditRunForm { it.copy(elapsedTime = v) } }
        RunField("Average pace", form.avgPace) { v -> viewModel.updateEditRunForm { it.copy(avgPace = v) } }
        RunField("400 m split", form.split400m) { v -> viewModel.updateEditRunForm { it.copy(split400m = v) } }
        RunField("½ mile split", form.splitHalfMile) { v -> viewModel.updateEditRunForm { it.copy(splitHalfMile = v) } }
        RunField("1 km split", form.split1km) { v -> viewModel.updateEditRunForm { it.copy(split1km = v) } }
        RunField("1 mile split", form.split1Mile) { v -> viewModel.updateEditRunForm { it.copy(split1Mile = v) } }
        RunField("Elevation gain", form.elevationGain) { v -> viewModel.updateEditRunForm { it.copy(elevationGain = v) } }
        RunField("Max speed", form.maxSpeed) { v -> viewModel.updateEditRunForm { it.copy(maxSpeed = v) } }
        RunField("Notes", form.notes) { v -> viewModel.updateEditRunForm { it.copy(notes = v) } }
    }
}

@Composable
private fun RunField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    )
}

private fun formatDuration(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun formatDurationMinutes(totalSeconds: Int): String = "${(totalSeconds + 30) / 60} min"
