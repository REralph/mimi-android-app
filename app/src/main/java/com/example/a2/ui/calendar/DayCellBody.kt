package com.example.a2.ui.calendar

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2.ui.theme.NeonGreen
import com.example.a2.ui.vitality.DamageRed
import com.example.a2.vitality.CellPoints

// What is written inside one day of the month grid (2026-11-27): the day number at the top left, the day's task and event emoji at the top right (under the day's points, from 2026-11-30), and the shift's times underneath on the left. Where the habit dots used to
// sit there are no dots any more — the day's habits are two lines of neon down its left and right edges (ui/theme/HabitNeon.kt), so the middle is left to the words. Plain Compose with no Android classes, so the desktop
// project can draw it at phone size in its tests; the frame, the fill and the neon are put round it by CalendarDayCell (MonthCalendarDesign.kt).

/** One emoji on a day: [done] means full colour, otherwise it is shaded (still to do). */
data class DayEmoji(val emoji: String, val done: Boolean)

/** How faint an emoji is drawn while what it stands for is not done yet (the desktop's strength: 0.32 raised 5%). */
const val SHADED_EMOJI_ALPHA = 0.336f

/** How many emoji a month cell has room for; a day with more shows the first one and "+n". */
const val MAX_CELL_EMOJI = 2

/** What a month cell shows of [emojis]: at most [MAX_CELL_EMOJI] entries — the first ones, or the first one and "+n" for the rest. */
fun cellEmojiLine(emojis: List<DayEmoji>): List<String> = when {
    emojis.size <= MAX_CELL_EMOJI -> emojis.map { it.emoji }
    else -> listOf(emojis.first().emoji, "+${emojis.size - 1}")
}

/** How far in from the cell's left and right edges its words start, leaving room for the neon lines at the edges. */
internal val DAY_CELL_SIDE_PADDING: Dp = 6.5.dp

/** A cell narrower than this (a small phone) has no room for a second emoji beside the shift's times: only the first is drawn. */
internal val DAY_CELL_TIGHT_WIDTH: Dp = 47.dp

/**
 * The day's points (2026-11-30), in the top right corner of its cell: "+85" in green — what the day banked, out of 100 — and, under it in red, "−15" — how far it fell short of 100; the red line is only there when it did.
 * Tiny, so that it fits beside the number and above the shift's times: the first line is the same height as the number's line, and the cell is tall enough for both lines and two emoji under them.
 */
@Composable
internal fun CellPointsLabel(points: CellPoints, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        Text("+${points.plus}", color = NeonGreen.copy(alpha = 0.9f), fontSize = 8.sp, lineHeight = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        if (points.minus > 0) Text("−${points.minus}", color = DamageRed.copy(alpha = 0.9f), fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, softWrap = false)
    }
}

/**
 * The inside of a day's cell: the number ([isToday] makes it bold and in the accent colour) at the top left; at the top right the day's [points] (see [CellPointsLabel]) and, one under the other beneath them, the emoji, at most
 * two lines (a third and later ones become "+n"), shaded while what they stand for is still to do and in full colour once it is done; and under the number, on the left, the shift's start time (in the accent colour) and end
 * (dimmer) — or a small OFF on a day known to be off. [sidePadding] is the space kept free at the left and right (more on today's cell, whose frame is thicker).
 */
@Composable
internal fun DayCellBody(
    day: Int,
    isToday: Boolean,
    work: CellWork?,
    emojis: List<DayEmoji>,
    modifier: Modifier = Modifier,
    sidePadding: Dp = DAY_CELL_SIDE_PADDING,
    points: CellPoints? = null,
    pointsModifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // On a narrow cell the shift's times fill the width: the second emoji would run into them, so it is left out.
        val tight = maxWidth < DAY_CELL_TIGHT_WIDTH && work?.start != null
        // The number and the shift's times take the whole width; the emoji sit over the top right corner (they only meet the times when there is a second one, on the line below).
        Column(modifier = Modifier.fillMaxSize().padding(start = sidePadding, end = sidePadding, top = 3.dp)) {
            Text(
                text = day.toString(),
                color = if (isToday) colors.primary else colors.onSurface,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = if (isToday) FontWeight.Black else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            when {
                work == null -> Unit
                work.start != null -> {
                    Text(work.start, color = colors.primary, fontSize = 9.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    if (work.end != null) Text(work.end, color = colors.onSurfaceVariant, fontSize = 9.5.sp, lineHeight = 11.sp, maxLines = 1, softWrap = false)
                }
                work.off -> Text("OFF", color = colors.onSurfaceVariant.copy(alpha = 0.8f), fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
        if (points != null || emojis.isNotEmpty()) {
            Column(modifier = Modifier.align(Alignment.TopEnd).padding(end = sidePadding, top = 3.dp), horizontalAlignment = Alignment.End) {
                if (points != null) CellPointsLabel(points, pointsModifier)
                cellEmojiLine(emojis).take(if (tight) 1 else MAX_CELL_EMOJI).forEachIndexed { index, text ->
                    val isMore = emojis.size > MAX_CELL_EMOJI && index == 1
                    Text(
                        text = text,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        color = if (isMore) colors.onSurfaceVariant else colors.onSurface,
                        modifier = Modifier.alpha(if (isMore || emojis[index].done) 1f else SHADED_EMOJI_ALPHA),
                    )
                }
            }
        }
    }
}
