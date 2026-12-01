package com.example.a2

import com.example.a2.ui.calendar.OVERVIEW_NUMBER_MAX_DP
import com.example.a2.ui.calendar.OVERVIEW_NUMBER_MIN_DP
import com.example.a2.ui.calendar.OVERVIEW_NUMBER_MIN_SHOWN
import com.example.a2.ui.calendar.habitOverviewNumbers
import com.example.a2.ui.calendar.overviewNumberSizeDp
import com.example.a2.ui.calendar.streakDates
import com.example.a2.ui.calendar.withStreakBackfill
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The small numbers on Month Overview (page 0.7): Streak's streak and the other habits' days-since-previous. */
class OverviewNumbersTest {
    private val streak = 1L
    private val sweets = 2L
    private val doomscrolling = 4L

    private val today = LocalDate.of(2026, 11, 4)

    private fun d(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

    private fun run(from: LocalDate, days: Int) = (0 until days).map { from.plusDays(it.toLong()) }

    private fun numbers(recorded: Map<Long, List<LocalDate>>, year: Int = 2026, now: LocalDate = today) =
        habitOverviewNumbers(recorded, streak, year, now)

    // ---- other habits: days since the previous occurrence of the same habit ----

    @Test fun sweetsShowsTheDaysSinceItsPreviousOccurrence() {
        val result = numbers(mapOf(sweets to listOf(d(9, 11), d(10, 26))))
        assertEquals(45, result[d(10, 26)]?.get(sweets)) // 11 September to 26 October
    }

    @Test fun doomscrollingShowsTheDaysSinceItsPreviousOccurrence() {
        val result = numbers(mapOf(doomscrolling to listOf(d(10, 23), d(11, 4))))
        assertEquals(12, result[d(11, 4)]?.get(doomscrolling)) // 23 October to 4 November
    }

    @Test fun theFirstOccurrenceEverHasNoNumber() {
        val result = numbers(mapOf(sweets to listOf(d(9, 11), d(10, 26))))
        assertNull(result[d(9, 11)])
    }

    @Test fun aHabitRecordedOnlyOnceHasNoNumberAtAll() {
        assertTrue(numbers(mapOf(doomscrolling to listOf(d(10, 23)))).isEmpty())
    }

    @Test fun theNumberUsesTheSameHabitsPreviousOccurrenceNotAnyOtherHabits() {
        // Doomscrolling happened on 20 Oct, between the two sweets days: sweets still counts from its own 11 September.
        val result = numbers(mapOf(sweets to listOf(d(9, 11), d(10, 26)), doomscrolling to listOf(d(10, 20), d(10, 23))))
        assertEquals(45, result[d(10, 26)]?.get(sweets))
        assertEquals(3, result[d(10, 23)]?.get(doomscrolling))
        assertNull("doomscrolling's first occurrence", result[d(10, 20)])
    }

    @Test fun twoHabitsOnTheSameDateEachShowTheirOwnNumber() {
        val result = numbers(mapOf(sweets to listOf(d(10, 1), d(10, 26)), doomscrolling to listOf(d(10, 23), d(10, 26))))
        assertEquals(mapOf(sweets to 25, doomscrolling to 3), result[d(10, 26)])
    }

    // ---- a 1 is never shown ----

    @Test fun aHabitRecordedTheDayAfterItsPreviousOccurrenceShowsNothing() {
        assertTrue(numbers(mapOf(doomscrolling to listOf(d(10, 25), d(10, 26)))).isEmpty())
    }

    @Test fun aHabitRecordedTwoDaysAfterItsPreviousOccurrenceShowsTwo() {
        assertEquals(2, numbers(mapOf(doomscrolling to listOf(d(10, 24), d(10, 26))))[d(10, 26)]?.get(doomscrolling))
    }

    @Test fun theGapsAbove1AreAllShownAndOnlyTheGapOf1IsLeftOut() {
        // 1, 2, 7 and 45 days apart, one after another.
        val dates = listOf(d(6, 1), d(6, 2), d(6, 4), d(6, 11), d(7, 26))
        val result = numbers(mapOf(sweets to dates))
        assertNull("1 day", result[d(6, 2)])
        assertEquals(2, result[d(6, 4)]?.get(sweets))
        assertEquals(7, result[d(6, 11)]?.get(sweets))
        assertEquals(45, result[d(7, 26)]?.get(sweets))
        assertEquals(OVERVIEW_NUMBER_MIN_SHOWN, 2)
    }

    @Test fun aDailyHabitShowsNothingUntilItStartsAgainAfterABreak() {
        val dates = run(d(10, 1), 10) + listOf(d(10, 17)) // every day 1-10 Oct, then back on the 17th
        val result = numbers(mapOf(sweets to dates))
        assertEquals("only the restart carries a number: the full gap since the previous occurrence", mapOf(d(10, 17) to mapOf(sweets to 7)), result) // 10 Oct -> 17 Oct
    }

    @Test fun aStreakRunOfOneDayShowsNothingAndTwoOrMoreShowTheirLength() {
        val recorded = mapOf(streak to listOf(d(10, 3)) + run(d(10, 7), 2) + run(d(10, 12), 3))
        val result = numbers(recorded, now = d(10, 20))
        assertNull("a run of one day", result[d(10, 3)])
        assertEquals(2, result[d(10, 8)]?.get(streak))
        assertEquals(3, result[d(10, 14)]?.get(streak))
        assertEquals(2, result.size)
    }

    @Test fun aStreakStreakThatIsOnlyTodayShowsNothingUntilItReachesTwoDays() {
        assertTrue(numbers(mapOf(streak to listOf(d(11, 4))), now = d(11, 4)).isEmpty())
        assertEquals(2, numbers(mapOf(streak to run(d(11, 3), 2)), now = d(11, 4))[d(11, 4)]?.get(streak))
    }

    @Test fun addingARecordThatClosesAGapTo1RemovesItsNumberAndDeletingOneOpensItAgain() {
        assertEquals(2, numbers(mapOf(sweets to listOf(d(10, 1), d(10, 3))))[d(10, 3)]?.get(sweets))
        assertNull("a record on the 2nd closes the gap", numbers(mapOf(sweets to listOf(d(10, 1), d(10, 2), d(10, 3))))[d(10, 3)])
        assertEquals("and deleting it again brings the 2 back", 2, numbers(mapOf(sweets to listOf(d(10, 1), d(10, 3))))[d(10, 3)]?.get(sweets))
    }

    @Test fun aDuplicateDateDoesNotBecomeItsOwnPrevious() {
        assertEquals(3, numbers(mapOf(doomscrolling to listOf(d(10, 23), d(10, 26), d(10, 26))))[d(10, 26)]?.get(doomscrolling))
    }

    @Test fun datesAreSortedWhateverOrderTheyArriveIn() {
        assertEquals(45, numbers(mapOf(sweets to listOf(d(10, 26), d(9, 11))))[d(10, 26)]?.get(sweets))
    }

    // ---- month, year and leap-year boundaries ----

    @Test fun theCountCrossesAMonthEnd() {
        assertEquals(5, numbers(mapOf(sweets to listOf(d(1, 29), d(2, 3))))[d(2, 3)]?.get(sweets)) // 29 Jan -> 3 Feb
    }

    @Test fun theCountCrossesTheYearEndAndIsShownInTheNewYear() {
        val recorded = mapOf(sweets to listOf(d(12, 20, 2025), d(1, 5)))
        assertEquals(16, numbers(recorded, year = 2026)[d(1, 5)]?.get(sweets))
        assertTrue("the 2025 table has nothing for the first-ever occurrence", numbers(recorded, year = 2025).isEmpty())
    }

    @Test fun aFebruary29CountsInALeapYearAndNotOtherwise() {
        assertEquals(2, numbers(mapOf(sweets to listOf(d(2, 28, 2024), d(3, 1, 2024))), year = 2024, now = d(12, 31, 2024))[d(3, 1, 2024)]?.get(sweets))
        assertNull("one day apart in a non-leap year shows nothing", numbers(mapOf(sweets to listOf(d(2, 28, 2023), d(3, 1, 2023))), year = 2023, now = d(12, 31, 2023))[d(3, 1, 2023)])
        assertEquals(29, numbers(mapOf(sweets to listOf(d(2, 1, 2024), d(3, 1, 2024))), year = 2024, now = d(12, 31, 2024))[d(3, 1, 2024)]?.get(sweets))
        assertEquals(28, numbers(mapOf(sweets to listOf(d(2, 1, 2023), d(3, 1, 2023))), year = 2023, now = d(12, 31, 2023))[d(3, 1, 2023)]?.get(sweets))
        assertEquals(366, numbers(mapOf(sweets to listOf(d(3, 1, 2023), d(3, 1, 2024))), year = 2024, now = d(12, 31, 2024))[d(3, 1, 2024)]?.get(sweets))
        assertEquals(365, numbers(mapOf(sweets to listOf(d(3, 1, 2024), d(3, 1, 2025))), year = 2025, now = d(12, 31, 2025))[d(3, 1, 2025)]?.get(sweets))
    }

    @Test fun onlyTheShownYearsDatesAreReturned() {
        val result = numbers(mapOf(sweets to listOf(d(9, 11, 2025), d(10, 26, 2025), d(1, 3))), year = 2026)
        assertEquals(setOf(d(1, 3)), result.keys)
        assertEquals(timeBetween(d(10, 26, 2025), d(1, 3)), result[d(1, 3)]?.get(sweets)) // counted back into 2025
    }

    private fun timeBetween(a: LocalDate, b: LocalDate) = java.time.temporal.ChronoUnit.DAYS.between(a, b).toInt()

    // ---- Streak: the streak on the last square of each run ----

    @Test fun streakShowsTheRunLengthOnlyOnTheRunsLastDay() {
        val result = numbers(mapOf(streak to run(d(10, 21), 15)), now = d(11, 4)) // 21 Oct .. 4 Nov: 15 days, ending today
        assertEquals(mapOf(streak to 15), result[d(11, 4)])
        assertEquals("only one square of the run carries a number", 1, result.size)
    }

    @Test fun theNumberGrowsByOneAsEachNewStreakDayIsReached() {
        val days = run(d(10, 21), 15)
        assertEquals(14, numbers(mapOf(streak to days.dropLast(1)), now = d(11, 3))[d(11, 3)]?.get(streak))
        assertEquals(15, numbers(mapOf(streak to days), now = d(11, 4))[d(11, 4)]?.get(streak))
    }

    @Test fun aRunThatWasBrokenKeepsItsLengthAndTheNextRunCountsFromScratch() {
        // Streak 1-5 Oct (5 days), a sweets day on the 6th, then Streak 7-9 Oct (3 days).
        val recorded = mapOf(streak to run(d(10, 1), 5) + run(d(10, 7), 3))
        val result = numbers(recorded, now = d(10, 9))
        assertEquals(5, result[d(10, 5)]?.get(streak))
        assertEquals(3, result[d(10, 9)]?.get(streak))
        assertEquals(2, result.size)
    }

    @Test fun aSingleStreakDayBetweenTwoOthersIsARunOfOneAndShowsNothing() {
        assertTrue(numbers(mapOf(streak to listOf(d(10, 7))), now = d(10, 20)).isEmpty())
    }

    @Test fun aStreakDayInTheFutureIsNeverCounted() {
        val recorded = mapOf(streak to run(d(11, 1), 10)) // 1 .. 10 Nov, but today is 4 Nov
        val result = numbers(recorded, now = d(11, 4))
        assertEquals(mapOf(streak to 4), result[d(11, 4)])
        assertNull(result[d(11, 10)])
    }

    @Test fun aStreakRunThatCrossesTheYearEndCountsAllItsDaysAndIsNumberedInTheYearItEnds() {
        val recorded = mapOf(streak to run(d(12, 20, 2025), 22)) // 20 Dec .. 10 Jan
        assertEquals(22, numbers(recorded, year = 2026, now = d(1, 10))[d(1, 10)]?.get(streak))
        // In the 2025 table the run is still going on 31 December: that square is not the run's last.
        assertTrue(numbers(recorded, year = 2025, now = d(1, 10)).isEmpty())
    }

    @Test fun aStreakRunEndingOnThe31stOfDecemberIsNumberedThere() {
        val recorded = mapOf(streak to run(d(12, 25, 2025), 7)) // 25 .. 31 Dec, then a conflicting habit on 1 Jan
        assertEquals(7, numbers(recorded, year = 2025, now = d(1, 15))[d(12, 31, 2025)]?.get(streak))
    }

    @Test fun withNoStreakHabitNothingIsTreatedAsAStreakRun() {
        val result = habitOverviewNumbers(mapOf(sweets to listOf(d(10, 1), d(10, 3))), null, 2026, today)
        assertEquals(mapOf(d(10, 3) to mapOf(sweets to 2)), result)
    }

    // ---- editing the history changes what follows ----

    @Test fun addingAnEarlierOccurrenceRecalculatesTheNumbersAfterIt() {
        val before = numbers(mapOf(sweets to listOf(d(9, 11), d(10, 26))))
        assertEquals(45, before[d(10, 26)]?.get(sweets))
        val added = numbers(mapOf(sweets to listOf(d(9, 11), d(10, 1), d(10, 26))))
        assertEquals(20, added[d(10, 1)]?.get(sweets))
        assertEquals(25, added[d(10, 26)]?.get(sweets))
    }

    @Test fun deletingAnOccurrenceRecalculatesTheNumbersAfterIt() {
        val full = numbers(mapOf(sweets to listOf(d(9, 11), d(10, 1), d(10, 26))))
        assertEquals(25, full[d(10, 26)]?.get(sweets))
        val deleted = numbers(mapOf(sweets to listOf(d(9, 11), d(10, 26))))
        assertEquals(45, deleted[d(10, 26)]?.get(sweets))
        assertNull(deleted[d(10, 1)])
        val firstDeleted = numbers(mapOf(sweets to listOf(d(10, 1), d(10, 26))))
        assertNull("the new first occurrence loses its number", firstDeleted[d(10, 1)])
        assertEquals(25, firstDeleted[d(10, 26)]?.get(sweets))
    }

    @Test fun recordingAConflictingHabitInsideAStreakRunSplitsItAndShortensTheNumber() {
        // The real derivation: Streak is every tracked day without a conflicting habit (here Doomscrolling and Sweets).
        val tracked = d(10, 1)
        val now = d(10, 20)
        val conflicting = setOf(sweets, doomscrolling)
        fun streak(raw: Map<LocalDate, Set<Long>>): Map<Long, List<LocalDate>> {
            val derived = withStreakBackfill(raw, streak, conflicting, tracked, LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1), now)
            return mapOf(streak to streakDates(derived, streak, now))
        }
        val clean = habitOverviewNumbers(streak(emptyMap()), streak, 2026, now)
        assertEquals(mapOf(streak to 20), clean[d(10, 20)])
        val withSlip = habitOverviewNumbers(streak(mapOf(d(10, 12) to setOf(doomscrolling))), streak, 2026, now)
        assertEquals("the run before the slip", 11, withSlip[d(10, 11)]?.get(streak))
        assertEquals("the new run, from scratch", 8, withSlip[d(10, 20)]?.get(streak))
        assertNull("the slip day itself is not Streak", withSlip[d(10, 12)])
        val slipDeleted = habitOverviewNumbers(streak(emptyMap()), streak, 2026, now)
        assertEquals("deleting the slip joins the runs again", 20, slipDeleted[d(10, 20)]?.get(streak))
        assertNull(slipDeleted[d(10, 11)])
    }

    // ---- how big the number is, so it fits the square on small and large screens ----

    private fun textWidth(sizeDp: Float, digits: Int) = digits * sizeDp * 0.56f // the default font's digits are about 0.56 em wide

    @Test fun theNumberFitsAcrossTheSquareWheneverTheMinimumSizeAllows() {
        // A phone's table is ~27 dp per month column, shared by up to three habits that day.
        for (widthDp in listOf(27f, 13.5f, 9f, 40f, 70f)) {
            for (digits in 1..3) {
                val size = overviewNumberSizeDp(widthDp, 20f, digits)
                if (size > OVERVIEW_NUMBER_MIN_DP) assertTrue("$digits digits in $widthDp dp at $size dp", textWidth(size, digits) <= widthDp)
            }
        }
    }

    @Test fun theNumberIsBetweenTheMinimumAndMaximumSizeAndFitsTheHeight() {
        for (heightDp in listOf(12f, 20f, 25f, 40f, 90f)) {
            val size = overviewNumberSizeDp(300f, heightDp, 2)
            assertTrue(size in OVERVIEW_NUMBER_MIN_DP..OVERVIEW_NUMBER_MAX_DP)
            if (size > OVERVIEW_NUMBER_MIN_DP) assertTrue("$size dp tall in a $heightDp dp square", size * 1.2f <= heightDp)
        }
    }

    @Test fun moreDigitsOrANarrowerSquareMeanASmallerNumberAndABiggerSquareNeverShrinksIt() {
        assertTrue(overviewNumberSizeDp(27f, 40f, 3) <= overviewNumberSizeDp(27f, 40f, 2))
        assertTrue(overviewNumberSizeDp(13f, 40f, 2) <= overviewNumberSizeDp(27f, 40f, 2))
        assertTrue(overviewNumberSizeDp(60f, 60f, 2) >= overviewNumberSizeDp(27f, 20f, 2))
        assertEquals(OVERVIEW_NUMBER_MAX_DP, overviewNumberSizeDp(200f, 200f, 1), 0.001f)
    }
}
