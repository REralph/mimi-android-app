package com.example.a2.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassSurface
import androidx.compose.ui.window.Dialog
import com.example.a2.data.CustomHabit
import com.example.a2.data.GoalStartMode
import com.example.a2.data.HabitDisplayValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Fallback preview data used only when creating a brand-new habit, which has no real
 * streak/history yet ([existing] is null — see the [CustomHabitEditorDialog] doc comment); see the
 * worked examples in the redesign spec. 9 (rather than a round number) is chosen so a 90-day goal
 * previews as in-progress ("9/90 • 81 days remaining") instead of showing "Complete". */
private const val PREVIEW_STREAK_DAYS = 9
private const val PREVIEW_TOTAL = 24
private val PREVIEW_LAST_DATE = LocalDate.now().minusDays(8)

/** Short labels for the compact checkbox row — order matches the 0.10 spec's "Final intended
 * structure" (Streak, Last Time, Total, Last Date, 2 Week Progress, 90 Day Progress, Goal),
 * independent of the fixed canonical order habitDisplayLine renders the final combined text in. */
private val DISPLAY_VALUE_OPTIONS = listOf(
    "Streak" to HabitDisplayValue.STREAK,
    "Last" to HabitDisplayValue.LAST_TIME,
    "Total" to HabitDisplayValue.TOTAL,
    "Date" to HabitDisplayValue.LAST_DATE,
    "2 Week" to HabitDisplayValue.TWO_WEEK_PROGRESS,
    "90 Day" to HabitDisplayValue.NINETY_DAY_PROGRESS,
    "Goal" to HabitDisplayValue.GOAL_PROGRESS,
)

/** Preset choices for the single configured goal's duration — "Custom" is any value outside this
 * list, which is why these must stay distinct from [DEFAULT_CUSTOM_DURATION_DAYS]. */
private val PRESET_GOAL_DURATIONS = listOf(7, 14, 30, 60, 90)
private const val DEFAULT_CUSTOM_DURATION_DAYS = 45

/** The scrollable Total Period row's preset month counts — "continue to support larger periods
 * without requiring a separate option for every possible number" is what [DEFAULT_CUSTOM_TOTAL_MONTHS]
 * (via the trailing Custom chip) is for. */
private val TOTAL_PERIOD_PRESET_MONTHS = 1..12
private const val DEFAULT_CUSTOM_TOTAL_MONTHS = 18

private val goalDateFmt = DateTimeFormatter.ofPattern("d MMMM yyyy")

private val colorPalette = listOf(
    "Red" to Color(0xFFE53935),
    "Orange" to Color(0xFFFB8C00),
    "Yellow" to Color(0xFFFDD835),
    "Green" to Color(0xFF43A047),
    "Teal" to Color(0xFF00ACC1),
    "Blue" to Color(0xFF1E88E5),
    "Purple" to Color(0xFF5E35B1),
    "Pink" to Color(0xFFD81B60),
    "Brown" to Color(0xFF6D4C41),
    "Grey" to Color(0xFF757575),
)

/**
 * Create or edit a custom habit — one consistent, compact, card-based layout for every habit:
 * Basic Details (emoji+colour and name+nickname each share a row); Calendar Linking; Information
 * Section Display (a single Show-in-Information toggle that reveals a one-line checklist of
 * display values only when on — a habit can combine any number of them, e.g. Streak showing both
 * Streak and Total — with Total's period and Goal's duration/start/completion revealed underneath
 * only when those checkboxes are on); Habit Behaviour (an OFF-by-default "Link with other habits"
 * toggle — habits are independent unless explicitly linked, see
 * CalendarViewModel.toggleHabitExclusive for how a configured link plays out when logging); a live
 * Preview of the exact Information line the chosen display values will produce (see
 * HabitDisplayLine.kt, shared with InformationBox so the two can never drift apart); then a single
 * full-width Save Habit action. Emoji is a plain text field — Android's own keyboard already offers
 * an emoji picker via its input method, so no custom picker UI is needed.
 *
 * [streakHabits] lists the habits eligible to be linked to by this one (every habit currently
 * including Streak in its display values, excluding this one when editing) — Habit Behaviour only
 * appears when at least one exists and this habit isn't itself one of them, since linking is
 * currently always "this habit affects a streak habit's streak" (e.g. Sweets → Streak).
 *
 * Goal (see HabitDisplayLine.kt's [goalElapsedDays]/[goalEffectiveStartDate]/[goalCompletionDate]):
 * fully independent of the Streak checkbox/[CustomHabit.isStreakHabit] — Goal Start has its own
 * four choices (Current Streak / Start Today / Last Recorded / Choose Date), so a habit's Goal
 * Progress keeps computing the exact same number whether or not Streak is also selected for
 * display. Goal Completion is shown as a pickable date — editing Duration recomputes Completion
 * (start + duration), and editing Completion recomputes Duration (days between start and the picked
 * date) — but unlike Start/Duration, Completion is then stored as its own real value
 * ([CustomHabit.goalCompletionDateEpochDay]) rather than only ever derived, so it can genuinely
 * fall behind and read as overdue if elapsed progress later resets.
 *
 * [currentStreakDays]/[currentTotal]/[currentLastDate]/[recordedDates] are [existing]'s real, live
 * numbers (from CalendarViewModel/ManageHabitsViewModel's shared HabitStatsTracker) so the Preview
 * reflects this habit's actual Calendar history rather than a guess — used whenever [existing] is
 * non-null, even if that real data is zero/never-recorded, since a real habit's Preview should
 * never silently show made-up numbers. Ignored (sample data shown instead) only when creating a
 * brand-new habit ([existing] is null), which has no real history yet. [recordedDates] specifically
 * feeds Total's configured period (see [totalForPeriod]) — every date this habit was actually
 * recorded, never backfilled/estimated.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomHabitEditorDialog(
    existing: CustomHabit?,
    streakHabits: List<CustomHabit>,
    currentStreakDays: Int = 0,
    currentTotal: Int = 0,
    currentLastDate: LocalDate? = null,
    recordedDates: List<LocalDate> = emptyList(),
    onSave: (
        emoji: String,
        name: String,
        nickname: String,
        colorArgb: Int,
        showInInformation: Boolean,
        isStreakHabit: Boolean,
        breaksStreakOfHabitId: Long?,
        displayValues: Set<HabitDisplayValue>,
        totalPeriodMonths: Int?,
        goalDurationDays: Int,
        goalStartMode: GoalStartMode,
        goalStartDateEpochDay: Long?,
        goalCompletionDateEpochDay: Long?,
        linkedToCalendar: Boolean,
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val today = remember { LocalDate.now() }

    var emoji by remember { mutableStateOf(existing?.emoji ?: "") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var nickname by remember { mutableStateOf(existing?.nickname ?: "") }
    var selectedColor by remember { mutableStateOf(existing?.colorArgb?.let { Color(it) } ?: colorPalette.first().second) }
    var showInInformation by remember { mutableStateOf(existing?.showInInformation ?: true) }
    var displayValues by remember { mutableStateOf(existing?.displayValues ?: setOf(HabitDisplayValue.LAST_TIME)) }
    var breaksStreakOfHabitId by remember { mutableStateOf(existing?.breaksStreakOfHabitId) }
    var linkedToCalendar by remember { mutableStateOf(existing?.linkedToCalendar ?: true) }
    var totalPeriodMonths by remember { mutableStateOf(existing?.totalPeriodMonths) }
    var goalDurationDays by remember { mutableStateOf(existing?.goalDurationDays ?: 90) }
    var goalStartMode by remember { mutableStateOf(existing?.goalStartMode ?: GoalStartMode.LAST_RECORDED) }
    var goalStartDateEpochDay by remember { mutableStateOf(existing?.goalStartDateEpochDay) }
    var goalCompletionDateEpochDay by remember { mutableStateOf(existing?.goalCompletionDateEpochDay) }
    var showGoalStartDatePicker by remember { mutableStateOf(false) }
    var showGoalCompletionDatePicker by remember { mutableStateOf(false) }

    val canSave = emoji.isNotBlank() && name.isNotBlank() && nickname.isNotBlank()
    // Sticky: ticking Streak designates a habit as THE Streak/streak habit, but unticking it (or
    // changing Total/Goal/anything else) never un-designates one — that would silently switch off
    // the Calendar's automatic Streak days. Streak here is only a display choice.
    val isStreakHabitNow = existing?.isStreakHabit == true || HabitDisplayValue.STREAK in displayValues
    val lastDateForGoal = if (existing != null) currentLastDate else PREVIEW_LAST_DATE
    val streakForGoal = if (existing != null) currentStreakDays else PREVIEW_STREAK_DAYS
    val goalEffectiveStart = goalEffectiveStartDate(goalStartMode, goalStartDateEpochDay, streakForGoal, lastDateForGoal, today)
    val goalCompletion = goalCompletionDateEpochDay?.let(LocalDate::ofEpochDay)

    /** Recomputes and stores Completion from the CURRENT effective start + [duration] — called
     * whenever Start or Duration changes, so Completion stays in sync until the user directly
     * overrides it via its own picker (see [CustomHabitEditorDialog]'s own doc comment). */
    fun recomputeCompletion(newStart: LocalDate?, duration: Int) {
        goalCompletionDateEpochDay = goalCompletionDate(newStart, duration)?.toEpochDay()
    }

    val fieldTextStyle = MaterialTheme.typography.bodyMedium

    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(shape = RoundedCornerShape(20.dp), alpha = 0.92f) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DevId("0.10", "Edit Habit")
                Text(
                    text = if (existing == null) "Create Habit" else "Edit Habit",
                    style = MaterialTheme.typography.titleMedium,
                )

                SectionCard("Basic Details") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = emoji,
                            onValueChange = { emoji = it },
                            label = { Text("Emoji") },
                            singleLine = true,
                            textStyle = fieldTextStyle,
                            modifier = Modifier.width(84.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val colorName = colorPalette.firstOrNull { it.second == selectedColor }?.first ?: "Custom"
                            Text("Colour: $colorName", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                colorPalette.forEach { (_, color) ->
                                    val selected = color == selectedColor
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .border(
                                                width = if (selected) 2.dp else 0.dp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                shape = CircleShape,
                                            )
                                            .clickable { selectedColor = color },
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Name") },
                            singleLine = true,
                            textStyle = fieldTextStyle,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = nickname,
                            onValueChange = { nickname = it },
                            label = { Text("Nickname") },
                            singleLine = true,
                            textStyle = fieldTextStyle,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                SectionCard("Calendar Linking") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SelectableChip(label = "Linked", selected = linkedToCalendar, onClick = { linkedToCalendar = true })
                        SelectableChip(label = "Do Not Link", selected = !linkedToCalendar, onClick = { linkedToCalendar = false })
                    }
                    Text(
                        text = if (linkedToCalendar) {
                            "Recording this habit adds its colour to the Calendar's date grids."
                        } else {
                            "Still fully tracked (streak/total/etc.), but never adds a colour to the Calendar."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SectionCard("Information Section Display") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Show in Information", style = MaterialTheme.typography.bodyMedium)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(checked = showInInformation, onCheckedChange = { showInInformation = it })
                        }
                    }

                    if (showInInformation) {
                        Text(
                            "Display:",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        // Wraps onto as many lines as needed instead of scrolling off-screen, so
                        // every option is always visible at once.
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            DISPLAY_VALUE_OPTIONS.forEach { (label, value) ->
                                CompactCheckbox(
                                    label = label,
                                    checked = value in displayValues,
                                    onCheckedChange = { checked ->
                                        displayValues = if (checked) displayValues + value else displayValues - value
                                        if (value == HabitDisplayValue.STREAK && checked) breaksStreakOfHabitId = null
                                        if (value == HabitDisplayValue.GOAL_PROGRESS && checked && goalCompletionDateEpochDay == null) {
                                            recomputeCompletion(goalEffectiveStart, goalDurationDays)
                                        }
                                    },
                                )
                            }
                        }

                        if (HabitDisplayValue.TOTAL in displayValues) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(top = 6.dp),
                            ) {
                                Text("Total Period", style = MaterialTheme.typography.labelMedium)
                                TotalPeriodRow(periodMonths = totalPeriodMonths, onPeriodChange = { totalPeriodMonths = it })
                            }
                        }

                        if (HabitDisplayValue.GOAL_PROGRESS in displayValues) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 6.dp),
                            ) {
                                Text("Goal Duration", style = MaterialTheme.typography.labelMedium)
                                GoalDurationRow(
                                    duration = goalDurationDays,
                                    onDurationChange = { newDuration ->
                                        goalDurationDays = newDuration
                                        recomputeCompletion(goalEffectiveStart, newDuration)
                                    },
                                    onRemove = null,
                                )

                                // Fully independent of the Streak checkbox — Current Streak is
                                // just one of four choices here, never tied to whether "Streak" is
                                // also selected for display (page 0.10's independence rule).
                                Text("Goal Start", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    SelectableChip(
                                        label = "Current Streak",
                                        selected = goalStartMode == GoalStartMode.CURRENT_STREAK,
                                        onClick = {
                                            goalStartMode = GoalStartMode.CURRENT_STREAK
                                            val newStart = goalEffectiveStartDate(GoalStartMode.CURRENT_STREAK, goalStartDateEpochDay, streakForGoal, lastDateForGoal, today)
                                            recomputeCompletion(newStart, goalDurationDays)
                                        },
                                    )
                                    SelectableChip(
                                        label = "Start Today",
                                        selected = goalStartMode == GoalStartMode.TODAY,
                                        onClick = {
                                            goalStartMode = GoalStartMode.TODAY
                                            goalStartDateEpochDay = today.toEpochDay()
                                            recomputeCompletion(today, goalDurationDays)
                                        },
                                    )
                                    SelectableChip(
                                        label = "Last Recorded",
                                        selected = goalStartMode == GoalStartMode.LAST_RECORDED,
                                        onClick = {
                                            goalStartMode = GoalStartMode.LAST_RECORDED
                                            recomputeCompletion(lastDateForGoal, goalDurationDays)
                                        },
                                    )
                                    SelectableChip(
                                        label = "Choose Date",
                                        selected = goalStartMode == GoalStartMode.CHOSEN_DATE,
                                        onClick = { goalStartMode = GoalStartMode.CHOSEN_DATE },
                                    )
                                }
                                if (goalStartMode == GoalStartMode.CHOSEN_DATE) {
                                    TextButton(onClick = { showGoalStartDatePicker = true }, modifier = Modifier.padding(0.dp)) {
                                        Text(goalStartDateEpochDay?.let { LocalDate.ofEpochDay(it).format(goalDateFmt) } ?: "Pick a date")
                                    }
                                }

                                Text("Goal Completion", style = MaterialTheme.typography.labelMedium)
                                TextButton(
                                    onClick = { if (goalEffectiveStart != null) showGoalCompletionDatePicker = true },
                                    enabled = goalEffectiveStart != null,
                                    modifier = Modifier.padding(0.dp),
                                ) {
                                    Text(goalCompletion?.format(goalDateFmt) ?: "— (no start date yet)")
                                }
                            }
                        }
                    }
                }

                if (!isStreakHabitNow && streakHabits.isNotEmpty()) {
                    SectionCard("Habit Behaviour") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Link with other habits", style = MaterialTheme.typography.bodyMedium)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Switch(
                                    checked = breaksStreakOfHabitId != null,
                                    onCheckedChange = { on ->
                                        breaksStreakOfHabitId = if (on) streakHabits.first().id else null
                                    },
                                )
                            }
                        }

                        if (breaksStreakOfHabitId != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Link with:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 6.dp))
                                streakHabits.forEach { streakHabit ->
                                    SelectableChip(
                                        label = "${streakHabit.emoji} ${streakHabit.name}",
                                        selected = breaksStreakOfHabitId == streakHabit.id,
                                        onClick = { breaksStreakOfHabitId = streakHabit.id },
                                    )
                                }
                            }
                            Text(
                                text = "Recording this habit will affect that habit's streak.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = "Independent — can be recorded alongside any other habit.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (showInInformation) {
                    SectionCard("Preview") {
                        val total = if (existing != null) totalForPeriod(recordedDates, today, totalPeriodMonths) else PREVIEW_TOTAL
                        Text(
                            text = habitDisplayLine(
                                emoji = emoji.ifBlank { "🙂" },
                                displayValues = displayValues,
                                goalDurationDays = goalDurationDays,
                                goalStartMode = goalStartMode,
                                goalStartDateEpochDay = goalStartDateEpochDay,
                                goalCompletionDateEpochDay = goalCompletionDateEpochDay,
                                streakDays = streakForGoal,
                                lastDate = lastDateForGoal,
                                total = total,
                                totalPeriodMonths = totalPeriodMonths,
                                today = today,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = selectedColor,
                        )
                    }
                }

                Button(
                    onClick = {
                        onSave(
                            emoji.trim(),
                            name.trim(),
                            nickname.trim(),
                            selectedColor.toArgb(),
                            showInInformation,
                            isStreakHabitNow,
                            breaksStreakOfHabitId,
                            displayValues,
                            totalPeriodMonths,
                            goalDurationDays,
                            goalStartMode,
                            goalStartDateEpochDay,
                            goalCompletionDateEpochDay,
                            linkedToCalendar,
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Save Habit")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (onDelete != null) {
                        Column {
                            TextButton(onClick = onDelete) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else {
                        Box(modifier = Modifier)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                    }
                }
            }
        }
    }

    if (showGoalStartDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = (goalStartDateEpochDay?.let(LocalDate::ofEpochDay) ?: today)
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showGoalStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            goalStartDateEpochDay = picked.toEpochDay()
                            recomputeCompletion(picked, goalDurationDays)
                        }
                        showGoalStartDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showGoalStartDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showGoalCompletionDatePicker && goalEffectiveStart != null) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = (goalCompletion ?: goalEffectiveStart).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showGoalCompletionDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            goalDurationDays = ChronoUnit.DAYS.between(goalEffectiveStart, picked).toInt().coerceAtLeast(1)
                            goalCompletionDateEpochDay = picked.toEpochDay()
                        }
                        showGoalCompletionDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showGoalCompletionDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/** Consistent card shell — same corner radius, background tint and internal spacing for every
 * section, so every habit-edit screen feels identical regardless of which section it is. */
@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

/** A checkbox scaled down and paired tightly with its label so several can sit on one line —
 * used for the Display Values row (e.g. "☑ Streak ☑ Total ☐ Last ☐ Date"). */
@Composable
private fun CompactCheckbox(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.size(30.dp).scale(0.85f),
        )
        Text(text = label, style = MaterialTheme.typography.bodySmall)
    }
}

/** A small pill that highlights when [selected] — used for "Link with:" habit choices, Goal
 * Start's mode choice, and every preset/Custom duration or period choice. */
@Composable
private fun SelectableChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val background = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .padding(end = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 10.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = contentColor)
    }
}

/** The single configured goal's duration: a row of preset duration chips (plus Custom) — shown
 * under the Goal checkbox once it's selected. When Custom is the active choice, an editable
 * day-count field appears underneath. [onRemove] is always null now (kept as a parameter only so
 * this composable's shape doesn't need to change if a future goal ever needs one again) — Goal
 * used to support several simultaneous durations; the redesigned single-goal model no longer does. */
@Composable
private fun GoalDurationRow(duration: Int, onDurationChange: (Int) -> Unit, onRemove: (() -> Unit)?) {
    val isCustom = duration !in PRESET_GOAL_DURATIONS
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                PRESET_GOAL_DURATIONS.forEach { preset ->
                    SelectableChip(
                        label = "$preset",
                        selected = !isCustom && duration == preset,
                        onClick = { onDurationChange(preset) },
                    )
                }
                SelectableChip(
                    label = "Custom",
                    selected = isCustom,
                    onClick = { if (!isCustom) onDurationChange(DEFAULT_CUSTOM_DURATION_DAYS) },
                )
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove goal", modifier = Modifier.size(16.dp))
                }
            }
        }
        if (isCustom) {
            OutlinedTextField(
                value = duration.toString(),
                onValueChange = { text -> text.toIntOrNull()?.takeIf { it > 0 }?.let(onDurationChange) },
                label = { Text("Number of days") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp).width(160.dp),
            )
        }
    }
}

/** Total's configured period: "All Time" plus a horizontally scrollable 1–12 month range, plus a
 * trailing Custom chip (with a typed number-of-months field) for anything beyond that range —
 * "continue to support larger periods without requiring a separate option for every possible
 * number" (page 0.10's own wording). [periodMonths] null is All Time. */
@Composable
private fun TotalPeriodRow(periodMonths: Int?, onPeriodChange: (Int?) -> Unit) {
    val isCustom = periodMonths != null && periodMonths !in TOTAL_PERIOD_PRESET_MONTHS
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SelectableChip(label = "All Time", selected = periodMonths == null, onClick = { onPeriodChange(null) })
            TOTAL_PERIOD_PRESET_MONTHS.forEach { months ->
                SelectableChip(
                    label = if (months == 1) "1 Month" else "$months Months",
                    selected = !isCustom && periodMonths == months,
                    onClick = { onPeriodChange(months) },
                )
            }
            SelectableChip(
                label = "Custom",
                selected = isCustom,
                onClick = { if (!isCustom) onPeriodChange(DEFAULT_CUSTOM_TOTAL_MONTHS) },
            )
        }
        if (isCustom) {
            OutlinedTextField(
                value = periodMonths.toString(),
                onValueChange = { text -> text.toIntOrNull()?.takeIf { it > 0 }?.let(onPeriodChange) },
                label = { Text("Number of months") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp).width(160.dp),
            )
        }
    }
}
