package com.example.a2.ui.calendar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2.data.LifeSettingsRepository
import com.example.a2.ui.theme.DevId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.delay

private val yearLabelWidth = 34.dp
private val topStripHeight = 24.dp

/**
 * "Life in Months" (page 0.21) — an estimated 80-year life as 960 monthly circles, one row per year
 * of age (12 per row, age 0 first), measured from the user's own date of birth. Reached from Month
 * Overview (0.7) by tapping it — see CalendarScreen. The month-counting rules (boundaries, short
 * months, leap years, over-80) are documented on [LifeProgress]; this screen is only the view.
 *
 * Deliberately all grid: no header, no information panel — just one slim strip at the top (the
 * progress percentage and a tiny edit-date-of-birth pencil), and the rows sized so that on a normal
 * phone all 80 years are on screen at once ([lifeRowHeightDp]).
 *
 * Gestures — one screen, three jobs, kept apart by *how* you touch it:
 *  - **Tap anywhere** (grid, labels, empty space, the strip) exits via [onBack] — to the Main
 *    Calendar, not back to Month Overview (see CalendarScreen).
 *  - **Long-press a circle** shows that month (year/month and dates) in the top strip; long-press
 *    the same one again to clear it.
 *  - **Drag** scrolls (only needed on a very short screen); a drag is never mistaken for a tap.
 *  - The **pencil** has its own small tap target for editing the date of birth, so it never exits.
 *
 * Nothing is stored per month and no Calendar habit records are ever created — the picture is
 * recomputed from the stored date of birth and today's date, and re-checked every minute so it
 * rolls forward on its own when the day (and so potentially the month) changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifeInMonthsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { LifeSettingsRepository.getInstance(context) }
    val dateOfBirth by repository.dateOfBirth.collectAsState()
    val currentOnBack by rememberUpdatedState(onBack)

    var today by remember { mutableStateOf(LocalDate.now()) }
    // The very first open (no date of birth yet) goes straight to the picker; dismissing it leaves
    // the empty state with a button, so nothing is ever assumed.
    var showPicker by remember { mutableStateOf(repository.dateOfBirth.value == null) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            val now = LocalDate.now()
            if (now != today) today = now
        }
    }

    val dob = dateOfBirth
    val progress = remember(dob, today) { dob?.let { lifeProgress(it, today) } }

    // The whole page is one big tap target for "exit"; anything inside that needs its own touch
    // (the pencil, the Choose button, long-press on the grid) handles it before it gets here.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { currentOnBack() },
    ) {
        if (dob == null || progress == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "Enter your date of birth to see your life as 960 months.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Button(onClick = { showPicker = true }, modifier = Modifier.padding(top = 16.dp)) {
                    Text("Choose date of birth")
                }
                Text(
                    "Tap anywhere else to go back.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                TopStrip(
                    text = selectedIndex?.let { lifeMonthLine(dob, it) } ?: String.format(Locale.getDefault(), "%.1f%%", progress.percent),
                    onEdit = { showPicker = true },
                )
                LifeGrid(
                    progress = progress,
                    selectedIndex = selectedIndex,
                    onSelect = { index -> selectedIndex = if (selectedIndex == index) null else index },
                    onExit = { currentOnBack() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
        DevId("0.21", "Life in Months", modifier = Modifier.padding(start = 4.dp))
    }

    if (showPicker) {
        DateOfBirthPicker(
            initial = dob,
            today = today,
            onConfirm = { date ->
                repository.setDateOfBirth(date)
                selectedIndex = null
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

/** The page's only chrome: a small text (progress, or the long-pressed month) and a tiny pencil. */
@Composable
private fun TopStrip(text: String, onEdit: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(topStripHeight).padding(start = 10.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 10.sp,
            lineHeight = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        // 12 dp pencil inside a 24 dp touch target — present, but barely there.
        Box(modifier = Modifier.size(topStripHeight).clickable(onClick = onEdit), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = "Change date of birth",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun LifeGrid(
    progress: LifeProgress,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        // Just under the available height so rounding can never push the last row off the bottom.
        val rowHeight = lifeRowHeightDp(maxHeight.value - 1f).dp
        LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            items(LIFE_YEARS) { year ->
                LifeYearRow(year, rowHeight, progress, selectedIndex, onSelect, onExit)
            }
        }
    }
}

/** The five-year marks' colour, readable on both the light and the dark theme. */
@Composable
private fun fiveYearMarkColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF4ADE80) else Color(0xFF1E8E4E)

/**
 * One year of life: an "Age N" label, then that year's 12 months as circles. Every fifth year
 * (age 5, 10 … 75) is marked in green: its label, and a line running across the months at the top of
 * the row — the point where that many years are done. Marks already reached are solid, marks still
 * ahead are faded, so counting the solid lines shows how many five-year blocks have gone by.
 */
@Composable
private fun LifeYearRow(
    year: Int,
    rowHeight: Dp,
    progress: LifeProgress,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    onExit: () -> Unit,
) {
    val completedColor = MaterialTheme.colorScheme.primary
    val currentColor = MaterialTheme.colorScheme.tertiary
    val futureColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val selectedColor = MaterialTheme.colorScheme.onSurface
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val mark = isFiveYearMark(year)
    val markColor = fiveYearMarkColor().copy(alpha = if (fiveYearMarkPassed(year, progress)) 1f else 0.45f)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnExit by rememberUpdatedState(onExit)
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .drawBehind {
                if (mark) {
                    val thickness = 1.5.dp.toPx()
                    drawLine(markColor, Offset(0f, thickness / 2f), Offset(size.width, thickness / 2f), strokeWidth = thickness)
                }
            }
            // The whole row (labels included) takes part: a short tap leaves the page, a long press
            // on a circle selects it. A drag is neither — it scrolls — so scrolling never exits.
            .pointerInput(year) {
                val labelPx = yearLabelWidth.toPx()
                detectTapGestures(
                    onTap = { currentOnExit() },
                    onLongPress = { offset ->
                        lifeColumnAt(offset.x, labelPx, size.width.toFloat())?.let { column ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnSelect(year * MONTHS_PER_YEAR + column)
                        }
                    },
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Age $year",
            fontSize = 8.sp,
            lineHeight = 8.sp,
            color = if (mark) markColor else labelColor,
            fontWeight = if (mark) FontWeight.Bold else null,
            maxLines = 1,
            modifier = Modifier.width(yearLabelWidth),
        )
        Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val cell = size.width / MONTHS_PER_YEAR
            val radius = minOf(cell * 0.40f, size.height * 0.42f)
            for (column in 0 until MONTHS_PER_YEAR) {
                val index = year * MONTHS_PER_YEAR + column
                val center = Offset(cell * (column + 0.5f), size.height / 2f)
                when (lifeMonthState(index, progress)) {
                    LifeMonthState.COMPLETED -> drawCircle(completedColor, radius, center)
                    LifeMonthState.CURRENT -> {
                        drawCircle(currentColor.copy(alpha = 0.28f), radius, center)
                        drawCircle(currentColor, radius, center, style = Stroke(minOf(2.dp.toPx(), radius * 0.55f)))
                    }
                    LifeMonthState.FUTURE -> drawCircle(futureColor, radius, center, style = Stroke(1.dp.toPx()))
                }
                if (index == selectedIndex) {
                    drawCircle(selectedColor, radius + 1.5.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateOfBirthPicker(
    initial: LocalDate?,
    today: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    fun LocalDate.utcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val todayMillis = today.utcMillis()
    val state = rememberDatePickerState(
        // No pre-selected date when none is stored — only the browsing position starts ~25 years
        // back so a birth year isn't a long scroll away. Nothing is assumed until "OK" is tapped.
        initialSelectedDateMillis = initial?.utcMillis(),
        initialDisplayedMonthMillis = (initial ?: today.minusYears(25)).utcMillis(),
        yearRange = 1900..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onConfirm(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}
