package com.example.a2

import com.example.a2.data.GoalStartMode
import com.example.a2.data.HabitDisplayValue
import com.example.a2.ui.calendar.habitDisplayLine
import com.example.a2.ui.calendar.totalForPeriod
import com.example.a2.ui.calendar.totalPeriodLabel
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HabitDisplayLineTest {
    private val today = LocalDate.of(2026, 10, 15)

    private fun line(
        values: Set<HabitDisplayValue>,
        total: Int = 20,
        periodMonths: Int? = 2,
        streak: Int = 4,
        last: LocalDate? = today.minusDays(3),
    ) = habitDisplayLine(
        emoji = "E",
        displayValues = values,
        goalDurationDays = 60,
        goalStartMode = GoalStartMode.LAST_RECORDED,
        goalStartDateEpochDay = null,
        goalCompletionDateEpochDay = today.plusDays(10).toEpochDay(),
        streakDays = streak,
        lastDate = last,
        total = total,
        totalPeriodMonths = periodMonths,
        today = today,
    )

    // ---- The new wording ----

    @Test fun aTwoMonthTotalOfTwentyShowsTheDaysItCovers() {
        // From 15 Oct, "2 months" reaches back to 15 Aug: 61 days.
        assertEquals("E — Total: 20 / 61 days", line(setOf(HabitDisplayValue.TOTAL)))
    }

    @Test fun everyMonthPeriodIsShownAsTheNumberOfDaysItCoversToday() {
        assertEquals("E — Total: 20 / 30 days", line(setOf(HabitDisplayValue.TOTAL), periodMonths = 1))
        assertEquals("E — Total: 20 / 92 days", line(setOf(HabitDisplayValue.TOTAL), periodMonths = 3))
        assertEquals("E — Total: 20 / 183 days", line(setOf(HabitDisplayValue.TOTAL), periodMonths = 6))
        assertEquals("E — Total: 20 / 365 days", line(setOf(HabitDisplayValue.TOTAL), periodMonths = 12))
        assertEquals("E — Total: 20 / 548 days", line(setOf(HabitDisplayValue.TOTAL), periodMonths = 18)) // a custom number of months
    }

    @Test fun theDayCountIsTheRealLengthOfTheWindowSoItFollowsTheCalendar() {
        fun days(months: Int, on: LocalDate) = totalPeriodLabel(months, on)
        assertEquals("61 days", days(2, LocalDate.of(2026, 10, 15))) // back to 15 Aug
        assertEquals("59 days", days(2, LocalDate.of(2026, 3, 15))) // back to 15 Jan: a short February
        assertEquals("60 days", days(2, LocalDate.of(2028, 3, 15))) // …and in a leap year
        assertEquals("31 days", days(1, LocalDate.of(2026, 3, 31))) // 28 Feb .. 31 Mar
        assertEquals("28 days", days(1, LocalDate.of(2026, 3, 28)))
    }

    @Test fun allTimeIsLabelledAllTime() {
        assertEquals("E — Total: 20 / All Time", line(setOf(HabitDisplayValue.TOTAL), periodMonths = null))
        assertEquals("All Time", totalPeriodLabel(null, today))
    }

    @Test fun nothingIsAddedWhenTotalIsNotSelected() {
        val text = line(setOf(HabitDisplayValue.LAST_TIME, HabitDisplayValue.STREAK))
        assertFalse(text, "Total" in text || "/" in text)
    }

    // ---- Everything else on the line is exactly as it was ----

    @Test fun theOtherPartsAreUnchangedAndStillInTheSameOrder() {
        val all = setOf(
            HabitDisplayValue.STREAK, HabitDisplayValue.LAST_TIME, HabitDisplayValue.TOTAL,
            HabitDisplayValue.TWO_WEEK_PROGRESS, HabitDisplayValue.NINETY_DAY_PROGRESS,
            HabitDisplayValue.LAST_DATE, HabitDisplayValue.GOAL_PROGRESS,
        )
        assertEquals(
            "E — Streak: 4 days • Last: 3 days ago • Total: 20 / 61 days • 2 Week: 4/14 • 10 days remaining • " +
                "90 Day: 4/90 • 86 days remaining • 12 Oct 2026 • Goal: 3/60 • 57 days remaining • Until 25 Oct 2026",
            line(all),
        )
        // The same line without the Total part, which is the only thing that may differ.
        assertEquals(
            "E — Streak: 4 days • Last: 3 days ago • 2 Week: 4/14 • 10 days remaining • 90 Day: 4/90 • 86 days remaining • " +
                "12 Oct 2026 • Goal: 3/60 • 57 days remaining • Until 25 Oct 2026",
            line(all - HabitDisplayValue.TOTAL),
        )
    }

    @Test fun anEmptySelectionIsStillJustTheEmoji() {
        assertEquals("E", line(emptySet()))
    }

    // ---- The number still reflects the real records in the chosen period ----

    @Test fun theCountComesFromTheRecordsInsideThePeriodAndThePeriodOnlyChangesTheWording() {
        val records = listOf(
            today, today.minusDays(10), today.minusMonths(1).plusDays(1), // inside 1 month
            today.minusMonths(2).plusDays(1), // inside 2 months only
            today.minusMonths(2), // exactly on the 2-month boundary: outside (the window is "after" it)
            today.minusMonths(5), // inside 6 months only
            today.minusMonths(30), // all time only
        )
        val expected = mapOf<Int?, Int>(1 to 3, 2 to 4, 6 to 6, null to 7)
        expected.forEach { (months, count) ->
            val total = totalForPeriod(records, today, months)
            assertEquals("count for $months months", count, total)
            assertEquals(
                "E — Total: $count / ${totalPeriodLabel(months, today)}",
                line(setOf(HabitDisplayValue.TOTAL), total = total, periodMonths = months),
            )
        }
    }

    @Test fun thePreviewAndTheInformationPageAskForTheSameLineSoTheyCannotDiffer() {
        // Both screens build their text with this one function from the same inputs.
        val preview = line(setOf(HabitDisplayValue.TOTAL, HabitDisplayValue.LAST_TIME), total = 7, periodMonths = 3)
        val information = line(setOf(HabitDisplayValue.LAST_TIME, HabitDisplayValue.TOTAL), total = 7, periodMonths = 3)
        assertEquals(preview, information) // selection order never matters
        assertEquals("E — Last: 3 days ago • Total: 7 / 92 days", information)
    }
}
