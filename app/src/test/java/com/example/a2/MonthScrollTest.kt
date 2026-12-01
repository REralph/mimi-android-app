package com.example.a2

import com.example.a2.ui.calendar.CALENDAR_ROW_DP
import com.example.a2.ui.calendar.CalendarCellHeight
import com.example.a2.ui.calendar.GRID_VISIBLE_ROWS
import com.example.a2.ui.calendar.GRID_YEARS_AHEAD
import com.example.a2.ui.calendar.GRID_YEARS_BACK
import com.example.a2.ui.calendar.JUMP_ANIMATED_ROWS
import com.example.a2.ui.calendar.firstOfMonthColumn
import com.example.a2.ui.calendar.gridAnchor
import com.example.a2.ui.calendar.gridDataRange
import com.example.a2.ui.calendar.gridRowMonday
import com.example.a2.ui.calendar.gridRowOf
import com.example.a2.ui.calendar.gridWeeks
import com.example.a2.ui.calendar.monthShownAt
import com.example.a2.ui.calendar.monthStartRow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The dates behind the Calendar's scrolling month grid (the same ones the desktop's grid is built on): which week is which row, which month a position shows, where a month begins in a week, how tall the grid is,
 * and which days the habits and emoji are worked out for while a month is in view.
 */
class MonthScrollTest {
    private val today = LocalDate.of(2026, 11, 11)
    private val anchor = gridAnchor(today)

    @Test fun theGridStartsOnTheMondayOfTheWeekWithNewYearFiveYearsBack() {
        assertEquals(DayOfWeek.MONDAY, anchor.dayOfWeek)
        assertEquals(LocalDate.of(2020, 12, 28), anchor, "1 January 2021 is a Friday: its week starts on Mon 28 Dec 2020")
        assertEquals(0, gridRowOf(anchor, LocalDate.of(2021, 1, 1)))
        assertEquals(0, gridRowOf(anchor, LocalDate.of(2020, 12, 28)))
    }

    @Test fun theGridGoesOnToTheWeekWithTheLastDayOfTheYearFiveYearsAhead() {
        val lastRow = gridWeeks(today) - 1
        val lastMonday = gridRowMonday(anchor, lastRow)
        val newYearsEve = LocalDate.of(GRID_YEARS_AHEAD + 2026, 12, 31)
        assertTrue(!lastMonday.isAfter(newYearsEve) && !lastMonday.plusDays(6).isBefore(newYearsEve), "the last row holds 31 Dec 2031: $lastMonday")
        assertEquals(2026 - GRID_YEARS_BACK, 2021)
        assertTrue(gridWeeks(today) in 570..580, "about eleven years of weeks: ${gridWeeks(today)}")
    }

    @Test fun aRowIsItsMondayAndAWeekHoldsSevenDays() {
        val row = gridRowOf(anchor, today)
        assertEquals(LocalDate.of(2026, 11, 9), gridRowMonday(anchor, row), "Wed 11 Nov 2026 is in the week of Mon 9 Nov")
        assertEquals(row, gridRowOf(anchor, LocalDate.of(2026, 11, 15)), "Sunday is still that week")
        assertEquals(row + 1, gridRowOf(anchor, LocalDate.of(2026, 11, 16)))
    }

    @Test fun aMonthRestsWithTheWeekOfItsFirstDayAtTheTop() {
        assertEquals(LocalDate.of(2026, 10, 26), gridRowMonday(anchor, monthStartRow(anchor, YearMonth.of(2026, 11))), "1 Nov 2026 is a Sunday, in the week that starts on Mon 26 Oct")
        assertEquals(LocalDate.of(2026, 11, 30), gridRowMonday(anchor, monthStartRow(anchor, YearMonth.of(2026, 12))), "1 Dec is a Tuesday")
        assertEquals(LocalDate.of(2027, 2, 1), gridRowMonday(anchor, monthStartRow(anchor, YearMonth.of(2027, 2))), "1 Feb 2027 is a Monday: the week starts on it")
    }

    @Test fun withAMonthsFirstWeekAtTheTopTheMonthShownIsThatMonthForEveryMonthInTheGrid() {
        var month = YearMonth.of(2021, 1)
        val last = YearMonth.of(2031, 12)
        while (!month.isAfter(last)) {
            assertEquals(month, monthShownAt(anchor, monthStartRow(anchor, month)), "resting on $month")
            month = month.plusMonths(1)
        }
    }

    @Test fun theMonthShownChangesWhenMostOfTheRowsInViewBelongToTheNextOne() {
        val novemberTop = monthStartRow(anchor, YearMonth.of(2026, 11))
        assertEquals(YearMonth.of(2026, 11), monthShownAt(anchor, novemberTop + 1), "from Mon 2 Nov: the third row is Mon 16 Nov")
        assertEquals(YearMonth.of(2026, 11), monthShownAt(anchor, novemberTop + 2), "from Mon 9 Nov: the third row is Mon 23 Nov")
        assertEquals(YearMonth.of(2026, 12), monthShownAt(anchor, novemberTop + 3), "from Mon 16 Nov the third row is Mon 30 Nov, whose Thursday (3 Dec) is in December: most of what is in view is December now")
    }

    @Test fun aNewMonthBeginsInTheColumnOfItsFirstDay() {
        assertEquals(6, firstOfMonthColumn(LocalDate.of(2026, 10, 26)), "1 Nov 2026 is a Sunday")
        assertEquals(1, firstOfMonthColumn(LocalDate.of(2026, 11, 30)), "1 Dec 2026 is a Tuesday")
        assertEquals(0, firstOfMonthColumn(LocalDate.of(2027, 2, 1)), "1 Feb 2027 is a Monday")
        assertNull(firstOfMonthColumn(LocalDate.of(2026, 11, 9)), "no month begins in the week of Mon 9 Nov")
    }

    @Test fun everyMonthInTheGridBeginsInExactlyOneRow() {
        val rows = (0 until gridWeeks(today)).count { firstOfMonthColumn(gridRowMonday(anchor, it)) != null }
        // January 2021 to December 2031 is 132 months, and the last row (Mon 29 Dec 2031 to Sun 4 Jan 2032) also holds 1 January 2032: every month's 1st sits in exactly one row, 133 in all.
        assertEquals(133, rows)
    }

    @Test fun theGridIsAlwaysSixRowsOf49DpAndARowIsADaysCellWithItsAir() {
        assertEquals(6, GRID_VISIBLE_ROWS, "six weeks: any month from its first week to its last")
        assertEquals(CalendarCellHeight.value + 3f, CALENDAR_ROW_DP.toFloat(), "the 46 dp cell plus 1.5 dp above and below")
    }

    @Test fun aButtonThatNamesAMonthSlidesThereOnlyAShortWay() {
        // An arrow is about four or five rows; a far month (Today from years away) goes at once.
        assertTrue(JUMP_ANIMATED_ROWS in 6..12, "$JUMP_ANIMATED_ROWS rows")
        val rowsToNextMonth = monthStartRow(anchor, YearMonth.of(2026, 12)) - monthStartRow(anchor, YearMonth.of(2026, 11))
        assertTrue(rowsToNextMonth <= JUMP_ANIMATED_ROWS, "an arrow slides: $rowsToNextMonth rows")
    }

    // ---- the days the facts are worked out for ----

    @Test fun theFactsAreWorkedOutForTwoMonthsEitherSideOfTheMonthInView() {
        val (first, last) = gridDataRange(YearMonth.of(2026, 11))
        assertEquals(LocalDate.of(2026, 9, 1), first)
        assertEquals(LocalDate.of(2027, 1, 31), last)
        val (leapFirst, leapLast) = gridDataRange(YearMonth.of(2028, 2))
        assertEquals(LocalDate.of(2027, 12, 1), leapFirst)
        assertEquals(LocalDate.of(2028, 4, 30), leapLast)
    }

    @Test fun everyWeekThatCanBeOnShowWhileAMonthIsNamedIsCoveredEvenWithAFlickAheadOfTheName() {
        // For every month the grid can name and every position that names it: the six rows in view, the part of a seventh, and three more rows either side (a flick runs ahead of the name) all fall inside the days
        // the facts are worked out for.
        val rows = gridWeeks(today)
        val positionsByMonth = (0 until rows).groupBy { monthShownAt(anchor, it) }
        val everyMonth = generateSequence(YearMonth.of(2021, 1)) { it.plusMonths(1) }.takeWhile { !it.isAfter(YearMonth.of(2031, 12)) }.toList()
        assertTrue(positionsByMonth.keys.containsAll(everyMonth), "every month from January 2021 to December 2031 is named by some position")
        positionsByMonth.forEach { (month, tops) ->
            val (first, last) = gridDataRange(month)
            tops.forEach { top ->
                val from = gridRowMonday(anchor, top - 3)
                val to = gridRowMonday(anchor, top + GRID_VISIBLE_ROWS + 3).plusDays(6)
                assertTrue(!from.isBefore(first) && !to.isAfter(last), "$month with row $top on top shows $from .. $to; the facts cover $first .. $last")
            }
        }
    }
}
