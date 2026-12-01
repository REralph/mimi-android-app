package com.example.a2.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime

// The 👾 countdown: the section it drops down — a card with the time left and a button at its side to pick a day of your own, which drops down a month calendar to choose it on and a box to type the
// time in. Since 2026-11-29 it is shown by the chip on the Habits section (DayOffChip.kt), not by a button in the Calendar's top row. Only Compose and Material3 here (no Android classes, no app theme), so the
// desktop project can compile this very file and draw it at phone size — see its DayOffCountdownContentTest.

/** The green of the 👾 button and the countdown. */
val CountdownGreen = Color(0xFF4CAF50)

/** Everything the section says, as plain text, worked out by the caller from the countdown (see data/DayOffCountdown.kt). */
data class DayOffCountdownUi(
    /** The time left: "2 days 4 hours 12 minutes", or "Now". */
    val headline: String,
    /** The same in hours and minutes when it is a day or more ("52 hours 12 minutes"), else null. */
    val total: String?,
    /** What it counts to: "until Friday 20 November at 12:00". */
    val until: String,
    /** Where that came from: the next days off from the work times, Sunday because none was found, or a date the user picked. */
    val source: String,
    /** The day it counts to (filled in on the calendar): the date picked, or the next days off. */
    val pickerDate: LocalDate,
    /** The time of day the time box shows. */
    val pickerTime: LocalTime,
    /** The day it counts to by itself when nothing is picked, the next days off (the calendar's 👾); the same as [pickerDate] until a date is picked. */
    val automaticDate: LocalDate,
    /** Today: days before it can't be picked, and the month the arrows stop at. */
    val today: LocalDate,
    /** Whether the user picked a date (Use automatic is offered), or it is working the date out itself. */
    val isPicked: Boolean,
)

/**
 * The small green 👾 button that used to be in the top row of the Calendar page (0.1.8, retired 2026-11-29 when the chip on the Habits section took its place): just the emoji. [open] lights it while the
 * section is down. Not on any page now; kept (with its test) as the plain-Compose version of the old button.
 */
@Composable
fun DayOffCountdownButton(onClick: () -> Unit, modifier: Modifier = Modifier, open: Boolean = false) {
    Box(
        modifier = modifier
            .height(30.dp)
            .defaultMinSize(minWidth = 30.dp)
            .clip(CircleShape)
            .background(CountdownGreen.copy(alpha = if (open) 0.55f else 0.28f))
            .border(if (open) 2.dp else 1.dp, CountdownGreen, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
            .semantics {
                role = Role.Button
                contentDescription = if (open) "Hide the countdown to my next days off" else "Countdown to my next days off"
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("👾", fontSize = 15.sp)
    }
}

// ---- the time box ----

/** "08:30" — how a time is written in the time box. */
fun clockText(time: LocalTime): String = "%02d:%02d".format(time.hour, time.minute)

/**
 * What is typed in the time box, laid out as a time as the digits come: only digits are kept (at most four) and the colon goes in by itself — "830" becomes "8:30",
 * "0830" becomes "08:30", "17" stays "17". Three digits whose first two are a possible hour ("173") wait for the fourth: "17:3".
 */
fun formatTypedTime(typed: String): String {
    val digits = typed.filter { it.isDigit() }.take(4)
    return when (digits.length) {
        3 -> if (digits.substring(0, 2).toInt() <= 23) "${digits.substring(0, 2)}:${digits[2]}" else "${digits[0]}:${digits.substring(1)}"
        4 -> "${digits.substring(0, 2)}:${digits.substring(2)}"
        else -> digits
    }
}

/** Whether [text] is a whole clock time as the time box lays it out — one or two hour digits, a colon and two minute digits — ready to be used the moment it is typed. */
fun isCompleteClockText(text: String): Boolean = Regex("""\d{1,2}:\d{2}""").matches(text)

/**
 * The time [text] means, or null if it isn't one: "8:30", "08:30", "830", "0830", "8.30", "8 30", "17" (17:00), "8:5" (08:05). Hours 0–23, minutes 0–59.
 */
fun parseClockTime(text: String): LocalTime? {
    val parts = text.trim().split(Regex("[:.\\s]+")).filter { it.isNotEmpty() }
    val (hour, minute) = when {
        parts.size == 2 && parts.all { it.length in 1..2 && it.all(Char::isDigit) } -> parts[0].toInt() to parts[1].toInt()
        parts.size == 1 && parts[0].all(Char::isDigit) -> when (parts[0].length) {
            1, 2 -> parts[0].toInt() to 0
            3 -> parts[0].substring(0, 1).toInt() to parts[0].substring(1).toInt()
            4 -> parts[0].substring(0, 2).toInt() to parts[0].substring(2).toInt()
            else -> return null
        }
        else -> return null
    }
    return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
}

/**
 * The box the time is typed in (number keys; the colon puts itself in). A whole time — "830" or "0830" — is used at once, so what is counted to changes as the last digit
 * goes in; a short one ("17") is used when Done is pressed or the box is left. [time] is what is in use; [onTime] is told each new time. While the box is being typed in it
 * is left alone; otherwise it shows [time] as written elsewhere.
 */
@Composable
fun TimeBox(time: LocalTime, onTime: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    var field by remember { mutableStateOf(TextFieldValue(clockText(time), TextRange(5))) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(time) {
        if (!focused) field = TextFieldValue(clockText(time), TextRange(5))
    }
    fun finish() {
        val typed = parseClockTime(field.text)
        if (typed != null) {
            onTime(typed)
            field = TextFieldValue(clockText(typed), TextRange(5))
        } else {
            field = TextFieldValue(clockText(time), TextRange(5))
        }
    }
    OutlinedTextField(
        value = field,
        onValueChange = { changed ->
            val shown = formatTypedTime(changed.text)
            field = TextFieldValue(shown, TextRange(shown.length))
            if (isCompleteClockText(shown)) parseClockTime(shown)?.let(onTime)
        },
        modifier = modifier.width(132.dp).onFocusChanged { state ->
            if (focused && !state.isFocused) finish()
            focused = state.isFocused
        },
        singleLine = true,
        label = { Text("Time") },
        placeholder = { Text("HH:MM") },
        isError = isCompleteClockText(field.text) && parseClockTime(field.text) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { finish() }),
    )
}

// ---- the section ----

/**
 * The section that drops down on the Calendar when the 👾 is pressed: a card with the time left in big green type, what it counts to and where that came from, and at its side a
 * **Pick date** button. That drops down (everything below moves down with it) a card with the month calendar — your work times in each day, the 👾 on the next days off, a tap on a day
 * picks it ([onPickDate]) — and under it the time box ([onChangeTime]), with Use automatic ([onUseAutomatic]) while a day is picked. Whatever is picked changes the time left in the card
 * at once. [work] says what each day's cell shows of work; [pickerOpen] is whether the calendar is down and [onTogglePicker] flips it. [ref] gives the controls their Reference-mode
 * numbers (it is the phone app's, so it is passed in).
 */
@Composable
fun DayOffPanel(
    ui: DayOffCountdownUi,
    pickerOpen: Boolean,
    onTogglePicker: () -> Unit,
    work: (LocalDate) -> CellWork?,
    onPickDate: (LocalDate) -> Unit,
    onChangeTime: (LocalTime) -> Unit,
    onUseAutomatic: () -> Unit,
    modifier: Modifier = Modifier,
    ref: (id: String, name: String) -> Modifier = { _, _ -> Modifier },
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CountdownCard {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("👾  ${ui.source}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    // Smaller than it was (2026-11-29: "I don't need it to be that big in the text"): 18 sp, it was 26.
                    Text(ui.headline, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, color = CountdownGreen)
                    ui.total?.let { Text("$it in total", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Spacer(Modifier.height(4.dp))
                    Text(ui.until, style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.width(8.dp))
                PickDateButton(open = pickerOpen, onClick = onTogglePicker, modifier = ref("0.28.1", "Pick date button"))
            }
        }
        AnimatedVisibility(visible = pickerOpen, enter = expandVertically(), exit = shrinkVertically()) {
            CountdownCard {
                Text("Choose the day", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Your work times. The 👾 is on your next days off; tap any other day to count to it instead.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
                DayOffCalendar(
                    today = ui.today, chosen = ui.pickerDate, automatic = ui.automaticDate, work = work, onDate = onPickDate,
                    modifier = ref("0.28.2", "Day calendar"),
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimeBox(time = ui.pickerTime, onTime = onChangeTime, modifier = ref("0.28.3", "Time box"))
                    Spacer(Modifier.weight(1f))
                    if (ui.isPicked) TextButton(onClick = onUseAutomatic, modifier = ref("0.28.4", "Use automatic button")) { Text("Use automatic") }
                }
                Text(
                    "Type the time as 0830 — the colon goes in by itself. It counts to that time on the day you chose, or on your next days off until you choose one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** The button at the side of the countdown card: "📅 Pick date" while the calendar is up, "📅 Hide" while it is down. */
@Composable
private fun PickDateButton(open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CountdownGreen.copy(alpha = if (open) 0.35f else 0.18f))
            .border(1.dp, CountdownGreen, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .semantics {
                role = Role.Button
                contentDescription = if (open) "Hide the calendar" else "Pick my own date"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("📅", fontSize = 15.sp)
        Spacer(Modifier.width(6.dp))
        Text(if (open) "Hide" else "Pick date", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A rounded, slightly see-through card with a thin edge, like the app's glass cards but made from Material3 alone (so this file stays portable). */
@Composable
private fun CountdownCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        // Said outright: a see-through colour isn't one of the theme's, so Material can't work out which text colour goes on it and would leave black.
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}
