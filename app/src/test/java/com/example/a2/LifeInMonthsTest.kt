package com.example.a2

import com.example.a2.ui.calendar.LIFE_MONTHS
import com.example.a2.ui.calendar.LifeMonthState
import com.example.a2.ui.calendar.fiveYearMarkPassed
import com.example.a2.ui.calendar.fiveYearMarksPassed
import com.example.a2.ui.calendar.isFiveYearMark
import com.example.a2.ui.calendar.lifeAgeText
import com.example.a2.ui.calendar.lifeColumnAt
import com.example.a2.ui.calendar.lifeMonthLine
import com.example.a2.ui.calendar.lifeRowHeightDp
import com.example.a2.ui.calendar.lifeMonthEnd
import com.example.a2.ui.calendar.lifeMonthStart
import com.example.a2.ui.calendar.lifeMonthState
import com.example.a2.ui.calendar.lifeProgress
import com.example.a2.ui.calendar.wholeMonthsLived
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LifeInMonthsTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun exactlyTwentyEightYearsOldIs336MonthsLived() {
        val p = lifeProgress(d(1998, 3, 12), d(2026, 3, 12))
        assertEquals(336, p.monthsLived)
        assertEquals(624, p.monthsRemaining)
        assertEquals(336, p.currentMonthIndex)
        assertEquals(28, p.ageYears)
        assertEquals(0, p.ageMonths)
        assertEquals(35.0, p.percent, 0.0001)
    }

    @Test
    fun aMonthCompletesOnItsClosingAnniversaryNotBefore() {
        val dob = d(2026, 1, 12)
        assertEquals(0, wholeMonthsLived(dob, d(2026, 2, 11))) // last day of month 0
        assertEquals(1, wholeMonthsLived(dob, d(2026, 2, 12))) // month 1 begins, month 0 is complete
        assertEquals(335, lifeProgress(d(1998, 3, 12), d(2026, 3, 11)).monthsLived)
    }

    @Test
    fun birthDayThatDoesNotExistInAMonthClampsToItsLastDay() {
        val dob = d(2026, 1, 31)
        assertEquals(0, wholeMonthsLived(dob, d(2026, 2, 27)))
        assertEquals(1, wholeMonthsLived(dob, d(2026, 2, 28))) // 31 Jan + 1 month clamps to 28 Feb
        assertEquals(1, wholeMonthsLived(dob, d(2026, 3, 30)))
        assertEquals(2, wholeMonthsLived(dob, d(2026, 3, 31)))
        assertEquals(d(2026, 2, 28), lifeMonthStart(dob, 1))
        assertEquals(d(2026, 3, 30), lifeMonthEnd(dob, 1))
    }

    @Test
    fun leapDayBirthdaysCountThroughLeapAndNonLeapYears() {
        val dob = d(2000, 2, 29)
        assertEquals(11, wholeMonthsLived(dob, d(2001, 2, 27)))
        assertEquals(12, wholeMonthsLived(dob, d(2001, 2, 28)))
        assertEquals(47, wholeMonthsLived(dob, d(2004, 2, 28)))
        assertEquals(48, wholeMonthsLived(dob, d(2004, 2, 29)))
    }

    @Test
    fun newbornHasNothingLivedAndTheFirstMonthIsCurrent() {
        val p = lifeProgress(d(2026, 10, 12), d(2026, 10, 12))
        assertEquals(0, p.monthsLived)
        assertEquals(LIFE_MONTHS, p.monthsRemaining)
        assertEquals(0, p.currentMonthIndex)
        assertEquals(LifeMonthState.CURRENT, lifeMonthState(0, p))
        assertEquals(LifeMonthState.FUTURE, lifeMonthState(1, p))
    }

    @Test
    fun theEightyYearMarkFillsEverythingWithNoCurrentMonth() {
        val dob = d(1946, 6, 15)
        val p = lifeProgress(dob, dob.plusYears(80))
        assertEquals(LIFE_MONTHS, p.monthsLived)
        assertEquals(0, p.monthsRemaining)
        assertNull(p.currentMonthIndex)
        assertEquals(100.0, p.percent, 0.0001)
        assertEquals(LifeMonthState.COMPLETED, lifeMonthState(LIFE_MONTHS - 1, p))
        // The day before, the final month is still in progress.
        val before = lifeProgress(dob, dob.plusYears(80).minusDays(1))
        assertEquals(LIFE_MONTHS - 1, before.monthsLived)
        assertEquals(LIFE_MONTHS - 1, before.currentMonthIndex)
        assertEquals(1, before.monthsRemaining)
    }

    @Test
    fun olderThanEightyNeverGoesNegativeAndKeepsTheRealAge() {
        val p = lifeProgress(d(1940, 5, 5), d(2026, 10, 12))
        assertEquals(LIFE_MONTHS, p.monthsLived)
        assertEquals(0, p.monthsRemaining)
        assertNull(p.currentMonthIndex)
        assertEquals(86, p.ageYears)
        assertEquals(5, p.ageMonths)
    }

    @Test
    fun aDateOfBirthInTheFutureIsClampedNotNegative() {
        val p = lifeProgress(d(2030, 1, 1), d(2026, 10, 12))
        assertEquals(0, p.monthsLived)
        assertEquals(LIFE_MONTHS, p.monthsRemaining)
    }

    @Test
    fun todayAlwaysFallsInsideTheCurrentMonthAndEveryMonthTilesWithoutGaps() {
        val dobs = listOf(d(1998, 3, 12), d(1996, 1, 31), d(2000, 2, 29), d(1999, 12, 31), d(2003, 8, 30))
        var day = d(2026, 1, 1)
        repeat(800) {
            dobs.forEach { dob ->
                val p = lifeProgress(dob, day)
                val i = p.currentMonthIndex!!
                assertTrue("$dob $day", !day.isBefore(lifeMonthStart(dob, i)) && !day.isAfter(lifeMonthEnd(dob, i)))
                assertEquals(lifeMonthEnd(dob, i).plusDays(1), lifeMonthStart(dob, i + 1))
            }
            day = day.plusDays(1)
        }
    }

    @Test
    fun monthStatesFollowTheCounts() {
        val p = lifeProgress(d(1998, 3, 12), d(2026, 7, 20)) // 28 years 4 months
        assertEquals(340, p.monthsLived)
        assertEquals(LifeMonthState.COMPLETED, lifeMonthState(339, p))
        assertEquals(LifeMonthState.CURRENT, lifeMonthState(340, p))
        assertEquals(LifeMonthState.FUTURE, lifeMonthState(341, p))
        assertEquals(LifeMonthState.FUTURE, lifeMonthState(LIFE_MONTHS - 1, p))
    }

    @Test
    fun ageTextUsesSingularForms() {
        assertEquals("28 years and 4 months", lifeAgeText(28, 4))
        assertEquals("1 year and 1 month", lifeAgeText(1, 1))
        assertEquals("0 years and 0 months", lifeAgeText(0, 0))
    }

    // ---- Layout and gesture helpers for the compact page ----

    @Test
    fun rowsAreSizedSoAllEightyYearsFitTheAvailableHeight() {
        assertEquals(10f, lifeRowHeightDp(800f), 0.0001f) // 80 rows x 10 dp = 800 dp: no scrolling
        assertEquals(9f, lifeRowHeightDp(500f), 0.0001f) // too short a screen: rows stop at 9 dp and it scrolls
        assertTrue(80 * lifeRowHeightDp(800f) <= 800f + 0.001f)
    }

    @Test
    fun aPressIsMappedToTheRightMonthColumnOrNothing() {
        // A 400 px wide row whose first 40 px is the "Age N" label: 360 px of grid, 30 px per month.
        assertEquals(0, lifeColumnAt(40f, 40f, 400f))
        assertEquals(0, lifeColumnAt(69f, 40f, 400f))
        assertEquals(1, lifeColumnAt(70f, 40f, 400f))
        assertEquals(11, lifeColumnAt(399f, 40f, 400f))
        assertEquals(null, lifeColumnAt(39f, 40f, 400f)) // on the label
        assertEquals(null, lifeColumnAt(400f, 40f, 400f)) // past the row
        assertEquals(null, lifeColumnAt(10f, 500f, 400f)) // degenerate: label wider than the row
    }

    @Test
    fun aLongPressedMonthIsDescribedOnOneLine() {
        // Born 12 Mar 1998: circle 340 = Year 28, Month 4 = 12 Jul 2026 .. 11 Aug 2026.
        assertEquals("Year 28, Month 4 · 12 Jul 2026 – 11 Aug 2026", lifeMonthLine(d(1998, 3, 12), 340))
        assertEquals("Year 0, Month 0 · 12 Mar 1998 – 11 Apr 1998", lifeMonthLine(d(1998, 3, 12), 0))
    }

    // ---- Five-year marks (age 5, 10 ... 75) ----

    @Test
    fun theFiveYearMarksAreAges5To75InStepsOfFive() {
        val marked = (0..80).filter { isFiveYearMark(it) }
        assertEquals(listOf(5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75), marked)
        assertEquals(15, marked.size)
    }

    @Test
    fun aMarkIsPassedExactlyWhenThatManyWholeYearsAreDone() {
        val dob = d(1998, 3, 12)
        // 28 years to the day: the marks at 5, 10, 15, 20, 25 are behind; 30 is not.
        val exactly28 = lifeProgress(dob, d(2026, 3, 12))
        assertTrue(fiveYearMarkPassed(25, exactly28))
        assertTrue(!fiveYearMarkPassed(30, exactly28))
        assertEquals(5, fiveYearMarksPassed(exactly28))
        // The day before the 30th birthday it is still 5; on it the 30 mark is reached.
        assertEquals(5, fiveYearMarksPassed(lifeProgress(dob, d(2028, 3, 11))))
        assertEquals(6, fiveYearMarksPassed(lifeProgress(dob, d(2028, 3, 12))))
    }

    @Test
    fun theCountMatchesTheFilledCirclesAtTheEdges() {
        val dob = d(2000, 1, 1)
        assertEquals(0, fiveYearMarksPassed(lifeProgress(dob, d(2000, 1, 1)))) // just born
        assertEquals(0, fiveYearMarksPassed(lifeProgress(dob, d(2004, 12, 31)))) // 4 years 11 months
        assertEquals(1, fiveYearMarksPassed(lifeProgress(dob, d(2005, 1, 1)))) // 5 on the dot
        assertEquals(14, fiveYearMarksPassed(lifeProgress(dob, d(2074, 12, 31)))) // 74 years 11 months
        assertEquals(15, fiveYearMarksPassed(lifeProgress(dob, d(2075, 1, 1)))) // 75: last mark reached
        assertEquals(15, fiveYearMarksPassed(lifeProgress(dob, d(2090, 6, 1)))) // over 80: all of them, never more
    }
}
