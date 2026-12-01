package com.example.a2.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.a2.data.CalendarInformationSettings
import com.example.a2.data.CustomHabit
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.refId
import com.example.a2.ui.theme.GlassCard
import java.time.LocalDate

private const val SECTION_COLLAPSE_ANIM_MS = 200

/**
 * The Calendar page's dashboard card: Habits (current status, always "as of today"). The combined
 * Tasks section (see UpcomingSection.kt) — Tasks and Events merged into one chronological "what do
 * I need to do or what's coming up" stream, with a collapsed-by-default History underneath — is the
 * last thing on the Calendar page, below the Skin care and Supplements cards (see CalendarScreen).
 * (There used to be a "Habit" button above these that opened a "Yesterday —
 * what did you do?" row; it was removed — habits are recorded from the Log Habit panel.) Independent of which
 * Calendar date is currently selected — tapping a date still opens its own Log Habit/Add Event
 * popup (see CalendarScreen), this dashboard just always reflects [today].
 */
@Composable
fun InformationBox(
    today: LocalDate,
    habits: List<CustomHabit>,
    lastLoggedPerHabit: Map<Long, LocalDate>,
    recordedDatesPerHabit: Map<Long, List<LocalDate>>,
    habitStreaks: Map<Long, Int>,
    onOpenHabitNotes: () -> Unit,
    sectionSettings: CalendarInformationSettings,
    onToggleHabitsExpanded: () -> Unit,
    // The 👾 chip at the right of the title (2026-11-29: the Calendar's top-row 👾 moved here): the emoji with the time left beside it; null shows nothing.
    dayOffChip: (@Composable () -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        DevId("0.3", "Calendar Information")
        InfoSection(
            title = "Habits",
            expanded = sectionSettings.habitsExpanded,
            onToggleExpanded = onToggleHabitsExpanded,
            onOpenNotes = onOpenHabitNotes,
            trailing = dayOffChip,
        ) {
            HabitEmojiInfo(
                habits = habits,
                lastLoggedPerHabit = lastLoggedPerHabit,
                recordedDatesPerHabit = recordedDatesPerHabit,
                habitStreaks = habitStreaks,
                today = today,
            )
        }
    }
}

/**
 * One compact glass card with a small title row (optional "+" [onAction] right beside the title)
 * and collapsible body — the shared shape for the Habits / Upcoming sections (page 0.3). The whole
 * header row toggles [expanded] on tap (the nested Add button, when present, consumes its own tap
 * first, so it never also toggles the section). [expanded] is owned by the
 * caller (CalendarViewModel, backed by CalendarInformationSettingsRepository) rather than local
 * Composable state, so each section's choice survives leaving and reopening the Calendar page.
 */
@Composable
internal fun InfoSection(
    title: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onAction: (() -> Unit)? = null,
    onOpenNotes: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val chevronRotation by animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "sectionChevronRotation")

    // No box round it (2026-11-27): the page is one stack with a line of neon between the sections.
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleExpanded).refId("0.3.1"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (onAction != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onAction, modifier = Modifier.padding(start = 4.dp).size(20.dp).refId("0.3.2")) {
                            Icon(Icons.Filled.Add, contentDescription = "Add to $title", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                trailing?.invoke()
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    modifier = Modifier.padding(start = 4.dp).size(20.dp).rotate(chevronRotation),
                )
                // Deliberately after the chevron, not before like onAction — its own separate tap
                // target either way, so it never toggles the section it sits on.
                if (onOpenNotes != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onOpenNotes, modifier = Modifier.size(20.dp).padding(start = 2.dp).refId("0.3.3")) {
                            Icon(Icons.Filled.Edit, contentDescription = "Habit Notes", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(SECTION_COLLAPSE_ANIM_MS)) + fadeIn(tween(SECTION_COLLAPSE_ANIM_MS)),
            exit = shrinkVertically(tween(SECTION_COLLAPSE_ANIM_MS)) + fadeOut(tween(SECTION_COLLAPSE_ANIM_MS)),
        ) {
            Column(content = content)
        }
    }
}

/**
 * The Habits as a row of emoji (2026-12-01; they were a list of lines, one for each habit, always on show): press a habit and its figures — streak, last time, total, goal, whatever it is set to show — come up under the row in its
 * own colour, with no box round them; press it again (or another) to put it away. Only the habits set to show in the Information are in the row.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HabitEmojiInfo(
    habits: List<CustomHabit>,
    lastLoggedPerHabit: Map<Long, LocalDate>,
    recordedDatesPerHabit: Map<Long, List<LocalDate>>,
    habitStreaks: Map<Long, Int>,
    today: LocalDate,
) {
    val shown = habits.filter { it.showInInformation }
    if (shown.isEmpty()) {
        Text(
            "No habits shown here yet — enable \"Show in Information\" on a habit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        return
    }
    var selectedId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = shown.firstOrNull { it.id == selectedId }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp).refId("0.3.5")) {
        shown.forEach { habit ->
            Text(
                habit.emoji,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .clickable { selectedId = if (selectedId == habit.id) null else habit.id }
                    .alpha(if (selected == null || selected.id == habit.id) 1f else 0.4f)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
    if (selected != null) {
        Column(modifier = Modifier.padding(top = 2.dp).refId("0.3.6")) {
            val habit = selected
            val lastDate = lastLoggedPerHabit[habit.id]
            val total = totalForPeriod(recordedDatesPerHabit[habit.id] ?: emptyList(), today, habit.totalPeriodMonths)
            val line = habitDisplayLine(
                emoji = habit.emoji,
                displayValues = habit.displayValues,
                goalDurationDays = habit.goalDurationDays,
                goalStartMode = habit.goalStartMode,
                goalStartDateEpochDay = habit.goalStartDateEpochDay,
                goalCompletionDateEpochDay = habit.goalCompletionDateEpochDay,
                streakDays = habitStreaks[habit.id] ?: 0,
                lastDate = lastDate,
                total = total,
                totalPeriodMonths = habit.totalPeriodMonths,
                today = today,
            )
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                color = Color(habit.colorArgb),
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

