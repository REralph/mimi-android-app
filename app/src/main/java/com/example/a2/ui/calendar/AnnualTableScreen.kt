package com.example.a2.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2.data.CustomHabit
import com.example.a2.ui.theme.DevId
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

private val gridLineColor = Color.White
private val dateColWidth = 18.dp
// header + 31 date rows, all given equal weight so every row (including the header) is exactly
// (available height − divider lines) / 32 — this is what guarantees dates 1–31 and the month
// row can never be clipped or pushed off screen: Compose's weight layout physically cannot
// overflow its parent, it only ever shrinks cells to fit, in either orientation.
private const val TOTAL_ROWS = 32

/**
 * "Month Overview" — the full-year table, reached directly from the main Calendar by tapping the
 * month/year header title (the former Year Overview stepping-stone page, 0.2, was removed — this
 * page always shows [CalendarViewModel.overviewYear], seeded from the currently displayed month's
 * year at the moment the header is tapped). Purely for viewing (no per-cell tap targets); tapping
 * anywhere on the page moves on to Life in Months (0.21) — Main Calendar → Month Overview → Life in
 * Months. Tapping anywhere on Life in Months exits straight to the Main Calendar; the system back
 * gesture steps back one page at a time (Life in Months → Month Overview → Main Calendar). See
 * CalendarScreen.
 */
@Composable
fun AnnualTableScreen(viewModel: CalendarViewModel, onTap: () -> Unit) {
    val year by viewModel.overviewYear.collectAsState()
    val habitsByDate by viewModel.habitsForOverviewYear.collectAsState()
    val customHabits by viewModel.customHabits.collectAsState()
    val numbers by viewModel.overviewNumbers.collectAsState()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onTap),
    ) {
        val fontSize = ((maxHeight / TOTAL_ROWS).value * 0.45f).coerceIn(6f, 14f).sp

        Column(modifier = Modifier.fillMaxSize()) {
            DevId("0.7", "Month Overview", modifier = Modifier.padding(start = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.width(dateColWidth))
                VerticalDivider()
                Month.entries.forEachIndexed { index, month ->
                    Text(
                        text = month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        fontWeight = FontWeight.Bold,
                        fontSize = fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    if (index < Month.entries.lastIndex) VerticalDivider()
                }
            }
            HorizontalDivider()
            for (day in 1..31) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = day.toString(),
                        fontWeight = FontWeight.Bold,
                        fontSize = fontSize,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(dateColWidth),
                    )
                    VerticalDivider()
                    Month.entries.forEachIndexed { index, month ->
                        val date = runCatching { LocalDate.of(year, month, day) }.getOrNull()
                        AnnualTableCell(
                            customHabits = customHabits,
                            activeHabitIds = date?.let { habitsByDate[it] } ?: emptySet(),
                            numbers = date?.let { numbers[it] } ?: emptyMap(),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        if (index < Month.entries.lastIndex) VerticalDivider()
                    }
                }
                if (day < 31) HorizontalDivider()
            }
        }
    }
}

@Composable
private fun VerticalDivider() {
    Box(modifier = Modifier.fillMaxHeight().width(1.dp).background(gridLineColor))
}

@Composable
private fun HorizontalDivider() {
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(gridLineColor))
}

/**
 * One day's square: a neon band for each linked habit recorded that day, side by side, each with its small number if it has one (Streak's streak, or the days since the habit's previous occurrence — see [habitOverviewNumbers]).
 * The drawing is YearNeon.kt, the one file the desktop's year page shares, so the two look the same.
 */
@Composable
private fun AnnualTableCell(
    customHabits: List<CustomHabit>,
    activeHabitIds: Set<Long>,
    numbers: Map<Long, Int>,
    modifier: Modifier = Modifier,
) {
    val bands = customHabits.filter { it.id in activeHabitIds && it.linkedToCalendar }.map { YearBand(Color(it.colorArgb), numbers[it.id]) }
    YearNeonSquare(bands, modifier)
}
