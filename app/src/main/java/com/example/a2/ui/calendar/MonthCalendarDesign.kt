package com.example.a2.ui.calendar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2.ui.theme.SELECT_FILL_ALPHA
import com.example.a2.ui.theme.habitNeon
import com.example.a2.ui.theme.neonGlow
import com.example.a2.ui.theme.neonLine
import com.example.a2.ui.theme.refId
import com.example.a2.ui.theme.selectedDay
import com.example.a2.ui.theme.todayRestSize
import com.example.a2.ui.theme.todayWhiteGlow
import com.example.a2.ui.theme.todayWhiteTube
import com.example.a2.vitality.CellPoints
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.ui.Alignment

// The Calendar's month grid, in the style of the Fourth Better app's calendar — rounded day cells, the day number at the top and the work times underneath — but in a2's own colours (everything here comes from
// MaterialTheme, nothing is hard-coded). Takes plain values only, so it knows nothing about habits, events or Fourth Better: CalendarScreen turns those into habit colours and [CellWork]. What is written inside a
// cell is DayCellBody.kt.

/** Compact: the number row (16 dp) plus two lines of work times (2 x 11 dp), and a little air. */
internal val CalendarCellHeight: Dp = 46.dp

/** "Mon Tue … Sun", as in Fourth Better (not capitals). Weeks start on Monday, like the grid. Tight against the month's first row (2026-11-27: it was 2 dp above and below). */
@Composable
internal fun CalendarWeekdayRow() {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        listOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY,
        ).forEach { day ->
            Text(
                text = day.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Whether today's frame is white: it is when the day has a habit colour (so it cannot be lost among them), red when it has none — the desktop's rule. */
internal fun whiteTodayFrame(isToday: Boolean, habitColors: List<Color>): Boolean = isToday && habitColors.isNotEmpty()

/**
 * One day. The day number at the top left, the day's task and event emoji at the top right and, under the number, the shift's start (in the accent colour) and end (dimmer) — or a small OFF on a day known to be off
 * (see [DayCellBody]). The day's habits are two lines of neon down its left and right edges in the habit colours ([habitColors]; see ui/theme/HabitNeon.kt) — they replaced the dots (2026-11-27) as on the desktop.
 *
 * The selected day RISES (2026-11-28): its box lifts a little and a soft white light comes up round it, from under the box (see ui/theme/SelectedDay.kt) — it is no longer filled in blue and outlined; its fill is a faint white.
 * Today wears a neon frame — red, or a thin white line round the edge when the day has a habit colour — with its number in the accent colour; a day with a shift gets a faint card tint. The [flash] is the brief highlight the
 * Today button plays on today's cell.
 */
@Composable
internal fun CalendarDayCell(
    day: Int,
    isSelected: Boolean,
    isToday: Boolean,
    flash: Boolean,
    habitColors: List<Color>,
    work: CellWork?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emojis: List<DayEmoji> = emptyList(),
    // The day the 👾 countdown goes to (2026-11-29): the 👾 lands in its bottom corner and the cell is ringed in green neon.
    dayOffMarker: Boolean = false,
    // What the day banked and fell short of (2026-11-30): "+85" in green and "−15" in red at the cell's top right; null for a day with no record (before ticking began, or still to come).
    points: CellPoints? = null,
    // Which edges of the cell face the white month line (see monthLineEdges): those sides of the cell are a little smaller, so the line has air on both sides (2026-12-01).
    monthLine: MonthLineEdges = MonthLineEdges(),
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val fill = when {
        isSelected -> Color.White.copy(alpha = SELECT_FILL_ALPHA)
        flash -> colors.tertiary.copy(alpha = 0.45f)
        work?.hasShift == true -> colors.onSurface.copy(alpha = 0.06f)
        else -> Color.Transparent
    }
    val background by animateColorAsState(fill, animationSpec = tween(500), label = "dayCellFill")
    val white = whiteTodayFrame(isToday, habitColors)

    Box(
        modifier = modifier
            .padding(
                start = 1.5.dp + (if (monthLine.start) MONTH_LINE_MARGIN_DP.dp else 0.dp), top = 1.5.dp + (if (monthLine.top) MONTH_LINE_MARGIN_DP.dp else 0.dp),
                end = 1.5.dp + (if (monthLine.end) MONTH_LINE_MARGIN_DP.dp else 0.dp), bottom = 1.5.dp + (if (monthLine.bottom) MONTH_LINE_MARGIN_DP.dp else 0.dp),
            )
            .height(CalendarCellHeight)
            // Today's cell is always a little bigger than the others.
            .todayRestSize(isToday)
            // The selected day rises a very little (the cells are 3 dp apart: 1.5 dp of padding each) and its white light comes up inside it: first, so that everything on the cell goes up with it.
            .selectedDay(isSelected, corner = 8.dp, gap = 3.dp)
            // The neon glow spills a little outside the cell, so it is drawn before the clip.
            .neonGlow(8.dp, enabled = isToday && !white)
            .todayWhiteGlow(8.dp, enabled = white)
            // The day the countdown goes to has a green ring (today keeps its own frame: the 👾 alone marks it).
            .dayOffGlow(8.dp, enabled = dayOffMarker && !isToday)
            .clip(shape)
            .background(background)
            // The habit lines sit inside the cell, a little further in on today's (its white frame goes round the very edge) so they never run into it.
            .habitNeon(habitColors, corner = 8.dp, inset = if (white) 2.dp else 0.dp)
            .neonLine(8.dp, enabled = isToday && !white)
            .todayWhiteTube(8.dp, enabled = white)
            .clickable(onClick = onClick)
            .refId("0.1.9"),
    ) {
        DayCellBody(day = day, isToday = isToday, work = work, emojis = emojis, points = points)
        if (dayOffMarker) DayOffMarker(Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp))
    }
}
