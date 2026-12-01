package com.example.a2.ui.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2.care.DoseState
import com.example.a2.care.Slot
import com.example.a2.ui.theme.NeonCheck
import com.example.a2.ui.theme.NeonGreen
import com.example.a2.ui.theme.NeonTick
import com.example.a2.ui.theme.NeonVerticalDivider

// The sections of the Calendar page below the month (2026-11-27), drawn from plain values: the Tasks and the Skin care side by side, the Journal drop-down (the day's habits, with what each is worth, and the repeating
// things) and the Supplements drop-down (the day's tablets, close together). Plain Compose + Material3 with no Android classes, so the desktop project can draw them at phone size in its tests. They hold no data: the
// stateful pieces in UpcomingSection.kt, CareCards.kt and CalendarScreen.kt read the phone's records and hand these what to draw and what to do when something is pressed. They have no box round them — the page puts
// a line of white neon between one section and the next.

/** How the controls of the sections get their Reference-mode number (the phone's `refId`): the page passes one in, everywhere else it draws nothing. */
val LocalSectionRef = staticCompositionLocalOf<(String) -> Modifier> { { Modifier } }

@Composable
private fun ref(id: String): Modifier = LocalSectionRef.current(id)

private val NegativeRed = Color(0xFFEB5757)

/** The side of the small round buttons in the section headers (the "+", the gear): smaller than a card's 30 dp so the headers stay a thin row. */
internal const val SECTION_BUTTON_DP = 26

@Composable
internal fun SectionButton(glyph: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.size(SECTION_BUTTON_DP.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface) }
}

/** A points figure as text: "+5" for what is earned, "−15" (a real minus sign) for what a bad habit costs, "0" for something that isn't scored. */
internal fun pointsText(points: Int): String = when {
    points < 0 -> "−${-points}"
    points == 0 -> "0"
    else -> "+$points"
}

/** The points something is worth, as a small muted "+5" beside (or under) it — for a dose, earned only when it is taken, never twice; for a bad habit a red-tinted "−15". */
@Composable
internal fun PointsTag(points: Int, modifier: Modifier = Modifier) {
    Text(
        pointsText(points),
        style = MaterialTheme.typography.labelSmall,
        color = if (points < 0) NegativeRed.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

/** The colour of a time of day's name on the Supplements section (the desktop's): morning a pale gold, midday orange, evening a periwinkle blue, training a teal. */
internal fun Slot.tint(): Color = when (this) {
    Slot.MORNING -> Color(0xFFE9C46A)
    Slot.MIDDAY -> Color(0xFFF4A261)
    Slot.EVENING -> Color(0xFF7B9CFF)
    Slot.TRAINING -> Color(0xFF4FD1C5)
}

/** A time of day's name as the Supplements section writes it: one short word. */
internal fun Slot.shortName(): String = when (this) {
    Slot.MORNING -> "MORNING"
    Slot.MIDDAY -> "MIDDAY"
    Slot.EVENING -> "EVENING"
    Slot.TRAINING -> "TRAINING"
}

// ---- Tasks and Skin care side by side ----

/** One line of the Tasks list as it is drawn: what it is, how far off, how strongly (a repeating thing far from its day is dim) and whether it is overdue. [key] is what a press reports. */
internal data class TaskRowView(val key: String, val emoji: String?, val title: String, val time: String?, val label: String, val overdue: Boolean, val strength: Float)

/**
 * The row under the month: the Tasks on the left and the Skin care on the right, a line of neon standing between them. Each half is [left] / [right]; they share the width and the height of the taller one.
 */
@Composable
internal fun TasksAndSkinRow(left: @Composable () -> Unit, right: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(modifier = Modifier.weight(1f).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) { left() }
        NeonVerticalDivider()
        Box(modifier = Modifier.weight(1f).padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp)) { right() }
    }
}

/**
 * The Tasks half: "Tasks" with a "+" that adds an event or a task, and under it the list — each row is its emoji (shaded, it is still to do), the title with how far off it is (or how overdue) under it, and a tick
 * at the right that marks it done. [doneNote] says so when a tick would record another day than today. The arrow folds the list.
 */
@Composable
internal fun TasksHalf(
    rows: List<TaskRowView>,
    doneNote: String?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onAdd: () -> Unit,
    onRowClick: (String) -> Unit,
    onTick: (String) -> Unit,
    modifier: Modifier = Modifier,
    // The pencil at the right (2026-12-01): which things keep reminding, and from how many days before.
    onEdit: (() -> Unit)? = null,
    // At the bottom: the repeating things as one row of emoji to press (done = lit), and a + that adds an event.
    chores: List<JournalChoreView> = emptyList(),
    onChore: (String) -> Unit = {},
    onAddEvent: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().heightIn(min = SECTION_BUTTON_DP.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "To do", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onToggleExpanded).padding(end = 6.dp).then(ref("0.3.1")),
            )
            SectionButton("+", modifier = ref("0.3.2"), onClick = onAdd)
            Spacer(Modifier.weight(1f))
            if (onEdit != null) SectionButton("✎", modifier = Modifier.padding(end = 4.dp).then(ref("0.14.6")), onClick = onEdit)
            Text(if (expanded) "▴" else "▾", fontSize = 12.sp, color = colors.onSurfaceVariant, modifier = Modifier.clip(CircleShape).clickable(onClick = onToggleExpanded).padding(horizontal = 6.dp, vertical = 4.dp))
        }
        if (expanded) {
            if (doneNote != null) Text(doneNote, style = MaterialTheme.typography.labelSmall, color = colors.primary, modifier = Modifier.padding(top = 2.dp))
            if (rows.isEmpty()) {
                Text("Nothing to do", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            } else {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().alpha(row.strength).clickable { onRowClick(row.key) }.then(ref("0.14.4")),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (row.emoji != null) Text(row.emoji, fontSize = 14.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 5.dp).alpha(SHADED_EMOJI_ALPHA))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.title, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                row.label + (row.time?.let { " · $it" } ?: ""),
                                fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (row.overdue) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (row.overdue) colors.error else colors.onSurfaceVariant,
                            )
                        }
                        NeonTick(done = false, box = 30.dp, modifier = ref("0.14.5"), onClick = { onTick(row.key) })
                    }
                }
            }
            // The bottom row (2026-12-01): the repeating things as one row of emoji to press, and a + that adds an event (an appointment, seeing a friend), which then shows in the list above.
            if (chores.isNotEmpty() || onAddEvent != null) {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()).then(ref("0.14.7")), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        chores.forEach { chore -> ChoreEmojiButton(chore, onClick = { onChore(chore.key) }) }
                    }
                    if (onAddEvent != null) SectionButton("＋", modifier = Modifier.padding(start = 6.dp).then(ref("0.14.8")), onClick = onAddEvent)
                }
            }
        }
    }
}

/** One repeating thing as only its emoji: a rounded square, lit green once it is done on the day shown and a little faint until then. Pressing one says it is done (a done one is left alone). */
@Composable
private fun ChoreEmojiButton(chore: JournalChoreView, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(shape)
            .background(if (chore.done) NeonGreen.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(if (chore.done) 1.dp else 0.dp, if (chore.done) NeonGreen.copy(alpha = 0.55f) else Color.Transparent, shape)
            .then(if (chore.done) Modifier else Modifier.clickable(onClick = onClick))
            .then(ref("0.14.9")),
        contentAlignment = Alignment.Center,
    ) { Text(chore.emoji, fontSize = 17.sp, lineHeight = 19.sp, maxLines = 1, softWrap = false, modifier = Modifier.alpha(if (chore.done) 1f else 0.7f)) }
}

/** One product choice for an evening: its short code ("N"), its name, its colour and whether it is the one in use. [key] is what choosing it reports. */
internal data class SkinChoiceView(val key: String, val letter: String, val label: String, val color: Color, val current: Boolean)

/** The Skin care half as it is drawn: which evening ([dayLabel]), what goes on it, where it stands, and the choices for changing it. */
internal data class SkinHalfView(
    val dayLabel: String,
    val isToday: Boolean,
    val letter: String,
    val label: String,
    val color: Color,
    val rest: Boolean,
    val skipped: Boolean,
    val done: Boolean,
    val tickable: Boolean,
    val choices: List<SkinChoiceView>,
    /** Whether this evening was picked by hand (so "Follow the plan again" is offered). */
    val picked: Boolean,
    /** The small line above the day (2026-11-28): "Rest day · day before: Vitamin C" — whether it is a rest day and what was used the evening before (see skinNote); empty for none. */
    val note: String = "",
)

/**
 * The Skin care half: one evening at a time — its day with an arrow each side to go to the evening before or after (the later ones are planned again at once when one is changed), the product it puts on with its
 * short code, and a tick at the right when it can have been done (today and earlier). HOLD the product's name to change it for that evening. A rest night says so quietly.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SkinHalf(
    view: SkinHalfView,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTick: () -> Unit,
    onChoose: (String) -> Unit,
    onFollowPlan: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    menuOpen: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    var choosing by remember { mutableStateOf(menuOpen) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().heightIn(min = SECTION_BUTTON_DP.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🧴 Skin care", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
            // The pencil (2026-12-01): change the product for this evening (the same choices as holding its name), or add one back.
            if (!view.choices.isEmpty()) SectionButton("✎", modifier = Modifier.padding(end = 4.dp).then(ref("0.23.11")), onClick = { choosing = true })
            SectionButton("⚙", modifier = ref("0.23.6"), onClick = onSettings)
        }
        // Above the day, smaller and quiet: whether this evening is a rest day and what the evening before it was.
        if (view.note.isNotEmpty()) {
            Text(
                view.note,
                fontSize = 9.sp, lineHeight = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth().then(ref("0.23.10")),
            )
        }
        // One row (2026-12-01, the whole width of the page now): the day with its date, short, at the left (an arrow each side); at the right what goes on that evening — or "Rest night" — and the tick.
        Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            DayArrow("‹", "Evening before", onPrevious, ref("0.23.8"))
            Text(
                view.dayLabel, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                fontWeight = if (view.isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (view.isToday) colors.onSurface else colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            DayArrow("›", "Evening after", onNext, ref("0.23.9"))
            Box(modifier = Modifier.weight(1f).padding(start = 6.dp), contentAlignment = Alignment.CenterEnd) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        // Holding it opens the choices; a plain press does nothing, so a finger passing over it cannot change the evening.
                        .combinedClickable(onClick = {}, onLongClick = { choosing = true })
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                        .then(ref("0.23.1")),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!view.rest) {
                        Box(
                            modifier = Modifier.size(if (view.letter.length > 1) 26.dp else 20.dp, 20.dp)
                                .background(view.color.copy(alpha = if (view.skipped) 0.3f else 0.9f), RoundedCornerShape(5.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Text(view.letter, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF101018)) }
                    }
                    Text(
                        if (view.skipped) "${view.label} — skipped" else view.label,
                        fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (view.rest) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (view.rest || view.skipped) colors.onSurfaceVariant else colors.onSurface,
                        modifier = Modifier.padding(start = if (view.rest) 2.dp else 6.dp),
                    )
                }
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    Text("Evening of ${view.dayLabel}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    view.choices.forEach { choice ->
                        DropdownMenuItem(
                            modifier = ref("0.23.3"),
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier.size(if (choice.letter.length > 1) 26.dp else 18.dp, 18.dp).background(choice.color.copy(alpha = 0.9f), RoundedCornerShape(4.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) { Text(choice.letter, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF101018)) }
                                    Text(
                                        choice.label + if (choice.current) "  ✓" else "",
                                        fontWeight = if (choice.current) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.padding(start = 10.dp),
                                    )
                                }
                            },
                            onClick = { onChoose(choice.key); choosing = false },
                        )
                    }
                    if (view.picked) {
                        DropdownMenuItem(modifier = ref("0.23.4"), text = { Text("Follow the plan again", color = colors.primary) }, onClick = { onFollowPlan(); choosing = false })
                    }
                }
            }
            if (view.tickable) NeonTick(done = view.done, box = 34.dp, modifier = ref("0.23.2"), onClick = onTick)
        }
    }
}

@Composable
private fun DayArrow(glyph: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(28.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, fontSize = 20.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp)) }
}

// ---- Journal ----

/** One habit button of the Journal: its emoji and colour, whether it is logged on the day, and what it is worth there (null for a habit with no figure, e.g. the streak habit). */
internal data class JournalHabitView(val id: Long, val emoji: String, val color: Color, val on: Boolean, val points: Int?)

/** One repeating thing of the Journal: its emoji, its title, whether it was done on the day, what doing it is worth and how far off it is. [key] is what a press reports. */
internal data class JournalChoreView(val key: String, val emoji: String, val title: String, val done: Boolean, val points: Int?, val label: String)

/**
 * The Journal drop-down (it replaced the little pop-up that opened when a date was pressed): the day's habits — press one to log it on the day, press it again to take that back, the figure under it is what it is
 * worth (a minus for a bad habit, bigger the more often it was done lately) — and the repeating things, press one to say it is done. [dayLabel] is the day it is all for (the one picked on the month).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JournalSection(
    open: Boolean,
    onToggle: () -> Unit,
    dayLabel: String,
    isToday: Boolean,
    habits: List<JournalHabitView>,
    onHabit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle).then(ref("0.35.1")),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Journal", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(dayLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (isToday) colors.primary else colors.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp))
            Spacer(Modifier.weight(1f))
            Text(if (open) "▴" else "▾", fontSize = 14.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
        }
        if (open) {
            if (habits.isNotEmpty()) {
                Text("Habits", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, bottom = 3.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.then(ref("0.35.2"))) {
                    habits.forEach { habit -> JournalHabitButton(habit, onClick = { onHabit(habit.id) }) }
                }
            }
            if (habits.isEmpty()) Text("Nothing to log yet.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

@Composable
private fun JournalHabitButton(habit: JournalHabitView, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (habit.on) habit.color else habit.color.copy(alpha = 0.15f))
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 9.dp)
                .then(ref("0.35.4")),
            contentAlignment = Alignment.Center,
        ) { Text(habit.emoji, fontSize = 19.sp, lineHeight = 22.sp, maxLines = 1, softWrap = false) }
        if (habit.points != null) PointsTag(habit.points)
    }
}

// ---- Supplements ----

/** One dose of the day as the Supplements drop-down draws it: [key] is what a press reports; [mix] is what a mixture is made of, in small type under its name (the morning shot's; empty for the others). */
internal data class DoseView(val key: String, val name: String, val slot: Slot, val state: DoseState, val points: Int, val mix: String = "")

/**
 * The Supplements drop-down: closed it is one thin row — the name, how many of the day's doses are taken and the day; open it lists the doses by the time of day they are taken (morning, midday, evening, training),
 * each time of day's name at the left and its tablets beside it as small chips that run along the row and wrap on to the next — close together, no air between the lines. Press a chip to tick that dose (press it
 * again to take the tick back); a day still to come has no ticks.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SupplementsSection(
    open: Boolean,
    onToggle: () -> Unit,
    dayLabel: String,
    isToday: Boolean,
    doses: List<DoseView>,
    tickable: Boolean,
    onDose: (String) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    // A + beside the ⚙ (2026-12-01): add a supplement of your own (it opens the settings window, where the form is).
    onAdd: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val taken = doses.count { it.state.countsAsTaken }
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f).heightIn(min = 34.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle).then(ref("0.24.8")),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("💊 Supplements", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                if (doses.isNotEmpty()) {
                    Text(
                        "$taken of ${doses.size}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                        color = if (taken == doses.size) NeonGreen else colors.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp),
                    )
                }
                Text(dayLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (isToday) colors.primary else colors.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                Spacer(Modifier.weight(1f))
                Text(if (open) "▴" else "▾", fontSize = 14.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
            }
            if (onAdd != null) SectionButton("+", modifier = Modifier.padding(end = 4.dp).then(ref("0.24.13")), onClick = onAdd)
            SectionButton("⚙", modifier = ref("0.24.11"), onClick = onSettings)
        }
        if (open) {
            if (doses.isEmpty()) Text("Nothing to take on this day", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp).then(ref("0.24.9")))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.then(ref("0.24.12"))) {
                Slot.entries.forEach { slot ->
                    val inSlot = doses.filter { it.slot == slot }
                    if (inSlot.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                slot.shortName(), fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = slot.tint(), maxLines = 1, softWrap = false,
                                modifier = Modifier.width(54.dp).padding(top = 7.dp),
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                                inSlot.forEach { dose -> DoseChip(dose, tickable, onClick = { onDose(dose.key) }) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DoseChip(dose: DoseView, tickable: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val taken = dose.state == DoseState.TAKEN
    val shape = RoundedCornerShape(13.dp)
    Row(
        modifier = Modifier
            .heightIn(min = 24.dp)
            .clip(shape)
            .background(if (taken) NeonGreen.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (taken) NeonGreen.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f), shape)
            .then(if (tickable) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 9.dp, end = if (tickable) 6.dp else 9.dp)
            .then(ref("0.24.10")),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(modifier = Modifier.padding(vertical = if (dose.mix.isEmpty()) 0.dp else 3.dp)) {
            Text(
                dose.name, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                color = if (dose.state == DoseState.NOT_TAKEN) colors.onSurfaceVariant else colors.onSurface,
            )
            // What the morning shot is a mixture of (2026-11-29): one group, one tick — the words are the same as on the desktop.
            if (dose.mix.isNotEmpty()) {
                Text(dose.mix, fontSize = 9.sp, lineHeight = 11.sp, maxLines = 2, color = colors.onSurfaceVariant, modifier = Modifier.widthIn(max = 210.dp))
            }
        }
        PointsTag(dose.points)
        if (tickable) NeonCheck(done = taken, presumed = dose.state == DoseState.PRESUMED, size = 14.dp)
    }
}
