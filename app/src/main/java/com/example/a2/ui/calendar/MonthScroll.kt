package com.example.a2.ui.calendar

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.a2.ui.theme.NEON_DIVIDER_LAYERS
import com.example.a2.ui.theme.NEON_DIVIDER_STRENGTH
import com.example.a2.ui.theme.NeonLineWhite
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

// The Calendar's month grid scrolls (2026-11-28), the way the desktop's does: one long list of week rows (Monday to Sunday) from five years back to five years ahead, so a finger moves it smoothly, a little at a
// time, down through the months — it no longer jumps a whole month at a swipe. You can stop anywhere, with the end of one month and the start of the next on show together, and scroll back and forth between
// them. Where a month begins a line of white neon (the same soft white as the lines between the sections of the page) runs between its days and the days of the month before — a staircase along the cell edges,
// since a week row usually holds the end of one month and the start of the next. The arrows, Today and the other buttons that name a month scroll the list to that month's first week.
// The helpers are plain functions of dates and mirror the desktop's MonthScroll.kt (a test compares the two); the list itself is plain Compose (no Android classes), so the desktop project can drive it in its tests.

/** How many years before this one the grid goes back, and how many years after it goes on. */
internal const val GRID_YEARS_BACK = 5
internal const val GRID_YEARS_AHEAD = 5

/** How many week rows are on show at once: six, enough for any month from its first week to its last (the grid is always this tall, so nothing under it moves as the months go by). */
internal const val GRID_VISIBLE_ROWS = 6

/** How tall one week row is, in dp: a day's cell ([CalendarCellHeight], 46) and the 1.5 dp of air the cell keeps above and below itself. */
internal const val CALENDAR_ROW_DP = 49

/** A jump (an arrow, Today) of up to this many rows slides there; a longer one goes at once, so a far month is not a long ride. */
internal const val JUMP_ANIMATED_ROWS = 8

/** The most a single fling carries the weeks, in rows: about two months (8.7 rows), then it comes to rest; another fling, or a finger still dragging, goes on from there (2026-12-01). */
internal const val FLING_MAX_ROWS = 8.5f

/**
 * A fling of the month grid that never carries it further than [maxDistance] pixels (about two months of weeks): the finger's speed is slowed to what would carry exactly that far, and the list then coasts to a stop
 * the usual way (an exponential slow-down, with no snapping), so it still feels like the same smooth scroll — it just doesn't run away through half a year on one flick. The user's wish (2026-12-01): "stop after about
 * two months, a brief pause, and a second fling can go on". A finger that goes on dragging is not touched by this, only the coasting after it lets go.
 */
internal class CappedFlingBehavior(
    private val maxDistance: () -> Float,
    private val decay: DecayAnimationSpec<Float> = exponentialDecay(frictionMultiplier = 1.15f),
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val cap = maxDistance().coerceAtLeast(1f)
        val natural = abs(decay.calculateTargetValue(0f, initialVelocity))
        // The distance a decay carries is in proportion to the speed it starts at, so slowing the start slows the whole ride to the cap.
        val start = if (natural > cap) initialVelocity * (cap / natural) else initialVelocity
        var lastValue = 0f
        var velocityLeft = start
        AnimationState(0f, start).animateDecay(decay) {
            val delta = value - lastValue
            val consumed = scrollBy(delta)
            lastValue = value
            velocityLeft = velocity
            // The list hit its end: nothing more to carry.
            if (abs(delta - consumed) > 0.5f) cancelAnimation()
        }
        return velocityLeft
    }
}

/** The Monday of the week [date] is in — the grid starts its rows on Mondays, like every calendar in the app. */
internal fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** The Monday of the first week row of the grid: the week with 1 January, [GRID_YEARS_BACK] years before [today]'s year. */
internal fun gridAnchor(today: LocalDate): LocalDate = mondayOf(LocalDate.of(today.year - GRID_YEARS_BACK, 1, 1))

/** How many week rows the grid has: through the week with 31 December, [GRID_YEARS_AHEAD] years after [today]'s year. */
internal fun gridWeeks(today: LocalDate): Int =
    ChronoUnit.WEEKS.between(gridAnchor(today), mondayOf(LocalDate.of(today.year + GRID_YEARS_AHEAD, 12, 31))).toInt() + 1

/** The row of the grid that holds [date]. */
internal fun gridRowOf(anchor: LocalDate, date: LocalDate): Int = ChronoUnit.WEEKS.between(anchor, mondayOf(date)).toInt()

/** The row that holds the 1st of [month]: put at the top of the grid it shows that month from its first day, as the grid always did. */
internal fun monthStartRow(anchor: LocalDate, month: YearMonth): Int = gridRowOf(anchor, month.atDay(1))

/** The Monday that row [row] of the grid starts on. */
internal fun gridRowMonday(anchor: LocalDate, row: Int): LocalDate = anchor.plusWeeks(row.toLong())

/**
 * The month the grid is showing when row [topRow] is the first in view: the month of the Thursday of the third row — six rows are in view, so that is the month most of them belong to. With a month's first
 * row at the top (the grid's resting place for a month) it is always that month. The month name above the grid follows this as the list moves.
 */
internal fun monthShownAt(anchor: LocalDate, topRow: Int): YearMonth = YearMonth.from(gridRowMonday(anchor, topRow + 2).plusDays(3))

/** Where in the week starting [monday] a new month begins: the column (0 = Monday … 6 = Sunday) of the 1st, or null when no 1st falls in that week. */
internal fun firstOfMonthColumn(monday: LocalDate): Int? = (0..6).firstOrNull { monday.plusDays(it.toLong()).dayOfMonth == 1 }

/** Asks the grid to scroll to a month ([nonce] is new each time, so asking for the same month twice still scrolls). */
internal data class MonthJump(val month: YearMonth, val nonce: Int)

/**
 * How much room, in dp, the cells next to the white month line give up on the side that faces it (2026-12-01: "keep a gap at the line between the months … make both boxes smaller"): the last days of a month and
 * the first days of the next are smaller by this much on the edge toward the line, so the line has air on both sides of it. (The user said "2 centimetres" each side, which can't be meant literally; this is about
 * 1.3 mm on the phone's small cells.) One number to change if it should be more or less. The desktop has its own number for its own cell size.
 */
internal const val MONTH_LINE_MARGIN_DP = 7

/** Which edges of a day's cell face the white month line. */
internal data class MonthLineEdges(val top: Boolean = false, val bottom: Boolean = false, val start: Boolean = false, val end: Boolean = false) {
    val any: Boolean get() = top || bottom || start || end
}

/**
 * Which sides of [date]'s cell face the month line (a staircase along the cell edges between the last days of a month and the first of the next, so a cell has none, one or two): the top of a day in the first seven
 * days of its month (the cell above it is last month's), the bottom of one in the last seven, the left of the 1st and the right of the month's last day (unless that is the edge of the week, where the line is the one
 * above or below). Plain function of the date: the desktop's MonthScroll.kt has the same one.
 */
internal fun monthLineEdges(date: LocalDate): MonthLineEdges {
    val column = date.dayOfWeek.value - 1
    val length = date.lengthOfMonth()
    return MonthLineEdges(
        top = date.dayOfMonth <= 7,
        bottom = date.dayOfMonth > length - 7,
        start = date.dayOfMonth == 1 && column > 0,
        end = date.dayOfMonth == length && column < 6,
    )
}

/**
 * The days the Calendar needs facts for (which habits were done, which emoji to show) while [month] is the one in view: two whole months either side of it. The weeks on show reach well into the months beside
 * the one named above the grid — the end of the one before, the start of the next, and a little more while a flick is carrying the list faster than the name catches up — so the facts are worked out for all of
 * them, not just the month itself. (first day, last day)
 */
fun gridDataRange(month: YearMonth): Pair<LocalDate, LocalDate> = month.minusMonths(2).atDay(1) to month.plusMonths(2).atEndOfMonth()

/** How far, in dp, the soft haze of the month line reaches beyond its bright rim: the line is clipped to the grid with just this much to spare. */
private const val MONTH_LINE_REACH_DP = 5f

/**
 * Draws the soft white neon line for a month that begins in the week row at [top] (its y in the grid, [height] tall), between its cells and the cells of the month before: if the 1st is a Monday, straight
 * across the top of the row; otherwise along the top of the new month's cells to the right of the 1st, down the edge between the last day of the old month and the 1st, and along the bottom of the old month's
 * cells to its left. [edge] is the space left and right of the seven columns (the line runs between the cells, down the middle of the little gap their own padding leaves).
 * The strokes are the ones the neon lines between the sections are made of (wide and faint under narrow and bright), drawn into one layer shown at half strength so they don't add up where they overlap.
 */
internal fun DrawScope.drawMonthLine(column: Int, top: Float, height: Float, edge: Float) {
    val left = edge
    val right = size.width - edge
    val xEdge = left + column * ((right - left) / 7f)
    val path = Path().apply {
        if (column == 0) {
            moveTo(left, top)
            lineTo(right, top)
        } else {
            moveTo(right, top)
            lineTo(xEdge, top)
            lineTo(xEdge, top + height)
            lineTo(left, top + height)
        }
    }
    val reach = MONTH_LINE_REACH_DP.dp.toPx()
    drawIntoCanvas { it.saveLayer(Rect(-reach, -reach, size.width + reach, size.height + reach), Paint().apply { alpha = NEON_DIVIDER_STRENGTH }) }
    for ((width, strength) in NEON_DIVIDER_LAYERS) {
        drawPath(path, NeonLineWhite.copy(alpha = strength), style = Stroke(width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    drawIntoCanvas { it.restore() }
}

/**
 * The month grid as one long scrolling list of week rows: a finger moves it smoothly, a little at a time, through the months (it never jumps a month for you), and a white neon line is drawn where each new
 * month begins. It is [GRID_VISIBLE_ROWS] rows tall, always, and rests with [month]'s first week at the top, as a month always looked; it scrolls to a month's first week again when [jump] asks (the arrows, Today).
 * [onMonthShown] is told which month is in view as the list moves (the name above the grid shows it); while a jump is on its way it is not told, so the name the button set stays instead of flicking through the
 * months in between. [onJumpDone] says a jump got there (it is not called when a finger took the list over on the way).
 *
 * [row] draws one week: it is given the week's Monday and the modifier to put on its root (full width, [rowHeight] tall) — and must put it on, so the list can size and order the rows. A week that holds the
 * selected day should be raised with `zIndex(1f)` there, so the selected day's light is never covered by the row under it. The rows are [sideInset] in from the left and right edges (the neon lines go in that
 * far too). Pass your own [state] only to look at where the list is (the tests do).
 */
@Composable
internal fun ScrollingWeeks(
    today: LocalDate,
    month: YearMonth,
    jump: MonthJump,
    onMonthShown: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    rowHeight: Dp = CALENDAR_ROW_DP.dp,
    sideInset: Dp = 8.dp,
    onJumpDone: () -> Unit = {},
    state: LazyListState = rememberLazyListState(initialFirstVisibleItemIndex = monthStartRow(gridAnchor(today), month).coerceIn(0, gridWeeks(today) - 1)),
    row: @Composable (monday: LocalDate, modifier: Modifier) -> Unit,
) {
    // The rows stay where they are for as long as the grid is on screen — also past midnight on New Year's Eve, when "five years back" moves on by a year: the first row is fixed when the grid appears.
    val anchor = remember { gridAnchor(today) }
    val rowCount = remember { gridWeeks(today) }
    val reportMonth by rememberUpdatedState(onMonthShown)
    val jumpDone by rememberUpdatedState(onJumpDone)
    val newestJump by rememberUpdatedState(jump.nonce)
    // A jump already handled when the grid appeared is not run again: coming back to the Calendar from the Month Overview must not slide to a month asked for long ago.
    var handledJump by remember { mutableIntStateOf(jump.nonce) }
    // The jump that is on its way (0 = none): a jump that finishes late never clears the flag of the one that replaced it.
    var jumpingNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(jump.nonce) {
        val mine = jump.nonce
        if (mine != handledJump) {
            handledJump = mine
            jumpingNonce = mine
            try {
                val target = monthStartRow(anchor, jump.month).coerceIn(0, rowCount - 1)
                if (abs(target - state.firstVisibleItemIndex) <= JUMP_ANIMATED_ROWS) state.animateScrollToItem(target) else state.scrollToItem(target)
                jumpDone()
            } finally {
                if (jumpingNonce == mine) jumpingNonce = 0
                // A finger that took the list over on the way leaves it in some other month: say which (unless a newer jump has taken over, which will say its own).
                if (newestJump == mine) reportMonth(monthShownAt(anchor, state.firstVisibleItemIndex))
            }
        }
    }
    LaunchedEffect(state, anchor) {
        snapshotFlow { monthShownAt(anchor, state.firstVisibleItemIndex) }.collect { if (jumpingNonce == 0) reportMonth(it) }
    }
    val reach = MONTH_LINE_REACH_DP.dp
    // A fling carries the weeks about two months at most, then they rest (see CappedFlingBehavior).
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    val fling = remember(rowPx) { CappedFlingBehavior(maxDistance = { rowPx * FLING_MAX_ROWS }) }
    LazyColumn(
        state = state,
        flingBehavior = fling,
        contentPadding = PaddingValues(horizontal = sideInset),
        modifier = modifier
            .fillMaxWidth()
            .height(rowHeight * GRID_VISIBLE_ROWS)
            .drawWithContent {
                drawContent()
                // The white neon line where a month begins, over the rows (so the cells never cover half of it). It stays inside the grid with only the reach of its haze to spare: a month that begins in a row half
                // scrolled out of view must not draw its line up over the weekday names or down over what is under the grid.
                val spare = reach.toPx()
                clipRect(left = -spare, top = -spare, right = size.width + spare, bottom = size.height + spare) {
                    state.layoutInfo.visibleItemsInfo.forEach { info ->
                        firstOfMonthColumn(gridRowMonday(anchor, info.index))?.let { column -> drawMonthLine(column, info.offset.toFloat(), info.size.toFloat(), sideInset.toPx()) }
                    }
                }
            },
    ) {
        items(rowCount, key = { it }) { index -> row(gridRowMonday(anchor, index), Modifier.fillMaxWidth().height(rowHeight)) }
    }
}
