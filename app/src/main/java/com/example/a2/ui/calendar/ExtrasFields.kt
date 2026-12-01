package com.example.a2.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.a2.data.CalendarExtras
import com.example.a2.data.DayPick
import com.example.a2.data.FourthBetterShifts
import com.example.a2.data.Repeat
import com.example.a2.data.WorkSchedule
import com.example.a2.data.emojisIn
import com.example.a2.data.firstEmoji
import com.example.a2.data.firstOneText
import com.example.a2.data.frequentEmojis
import com.example.a2.data.shownDate
import com.example.a2.ui.theme.DevId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The two things the Add/Edit Task and Event forms ask for beyond what the database holds, both kept per title (see CalendarExtras):
// an EMOJI to show on the Calendar's day and beside the item in the Tasks list, and — for something that repeats at least weekly — WHICH
// DAY of its period it should land on (a day off, the day before work…), worked out from the work times Fourth Better shares.

/** What to offer when nothing has been picked yet: a few things a to-do list tends to need. Anything already used comes first. */
private val STARTER_EMOJI = listOf("✂️", "🛏️", "🐠", "🦷", "💊", "🧴", "🏋️", "🚗", "🧹", "🗑️", "💰", "📞", "🎂", "✈️", "🩺", "🛒")

/** The work times the phone reads from Fourth Better, loaded off the main thread (empty until they are, or if Fourth Better isn't there). */
@Composable
internal fun rememberWorkSchedule(): State<WorkSchedule> {
    val context = LocalContext.current
    return produceState(WorkSchedule.EMPTY) {
        value = withContext(Dispatchers.IO) { runCatching { FourthBetterShifts.load(context) }.getOrDefault(WorkSchedule.EMPTY) }
    }
}

/**
 * The emoji box (DevId 0.25): one emoji, typed or pasted from the keyboard's emoji button — whatever else is typed is dropped — and a row of
 * favourites to tap. Leaving it empty means nothing chosen, so only an emoji typed into the NAME is shown (and the box says which).
 */
@Composable
internal fun EmojiField(title: String, emoji: String?, onEmoji: (String?) -> Unit, extras: CalendarExtras) {
    DevId("0.25", "Emoji")
    Text("Emoji", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
    val typedInTitle = emojisIn(title).firstOrNull()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
        TextField(
            value = emoji ?: "",
            onValueChange = { typed -> onEmoji(firstEmoji(typed)) },
            singleLine = true,
            placeholder = { Text(typedInTitle ?: "None") },
            modifier = Modifier.width(96.dp),
        )
        if (emoji == null && typedInTitle != null) {
            Text("from the name", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val offered = (frequentEmojis(emptyMap(), extras.uses) + STARTER_EMOJI).distinct().take(16)
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        offered.forEach { candidate ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (candidate == emoji) MaterialTheme.colorScheme.primary.copy(alpha = 0.30f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                    .clickable { onEmoji(if (candidate == emoji) null else candidate) },
            ) { Text(candidate) }
        }
    }
}

private val doneOnFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

/**
 * "Mark as done" (DevId 0.27) in the Edit form: says it has been done today or on an earlier day — the day it was really done, when the
 * tick was forgotten. Exactly as ticking it in the Tasks list on that day does: it is logged in History on that day, and a repeating
 * one's next date is counted from THAT day. A day that hasn't come yet is refused.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MarkDoneField(today: LocalDate, onMarkDone: (LocalDate) -> Unit) {
    DevId("0.27", "Mark as done")
    var day by remember { mutableStateOf(today) }
    var showPicker by remember { mutableStateOf(false) }
    val problem = completionDayProblem(day, today)
    Text("Mark as done", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = day == today, onClick = { day = today }, label = { Text("Today") })
        FilterChip(selected = day == today.minusDays(1), onClick = { day = today.minusDays(1) }, label = { Text("Yesterday") })
        FilterChip(selected = day != today && day != today.minusDays(1), onClick = { showPicker = true }, label = { Text("Another day") })
    }
    Text("Done on ${day.format(doneOnFmt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    TextButton(enabled = problem == null, onClick = { onMarkDone(day) }) { Text("Mark done") }

    if (showPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

/**
 * "Which day" (DevId 0.26) — only for something that repeats at least weekly ([repeat] non-null; shorter repeats have no room to move,
 * and a weekday-pinned task keeps its weekday). One chip per kind of day, what it means, and where the first one would land.
 */
@Composable
internal fun DayPickField(
    pick: DayPick,
    onPick: (DayPick) -> Unit,
    repeat: Repeat?,
    nominal: LocalDate,
    today: LocalDate,
    schedule: WorkSchedule,
) {
    if (repeat == null) return
    DevId("0.26", "Which day")
    Text("Which day", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayPick.entries.forEach { option ->
            FilterChip(selected = pick == option, onClick = { onPick(option) }, label = { Text(option.label) })
        }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(pick.explain, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (pick != DayPick.ANY) {
            Text(
                firstOneText(shownDate(pick, nominal, repeat, today, schedule), nominal),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
