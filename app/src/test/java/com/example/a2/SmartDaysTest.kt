package com.example.a2

import com.example.a2.data.CalendarEvent
import com.example.a2.data.CalendarExtras
import com.example.a2.data.DayPick
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import com.example.a2.data.Repeat
import com.example.a2.data.RepeatUnit
import com.example.a2.data.WorkSchedule
import com.example.a2.data.WorkShift
import com.example.a2.data.isSmartProjected
import com.example.a2.data.occurrenceOnOrBefore
import com.example.a2.data.repeatOf
import com.example.a2.data.shownDate
import com.example.a2.data.smartRepeat
import com.example.a2.data.smartRepeatOf
import com.example.a2.data.snapDay
import com.example.a2.data.windowDays
import com.example.a2.ui.calendar.SmartDayContext
import com.example.a2.ui.calendar.UpcomingItem
import com.example.a2.ui.calendar.visibleUpcomingItems
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Smart days: which day of its period a repeating task or event lands on, worked out from the user's rota. The rota used here is four days
 * on and three off from Monday 2 November 2026 (known up to the 30th): work 2–5, off 6–8, work 9–12, off 13–15, work 16–19, off 20–22,
 * work 23–26, off 27–29, work the 30th. The first two days of each stretch start early (08:00), the last two late (12:30).
 */
class SmartDaysTest {
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    private val schedule: WorkSchedule = run {
        val shifts = mutableMapOf<LocalDate, List<WorkShift>>()
        val covered = mutableSetOf<LocalDate>()
        for (n in 0..28) {
            val date = nov(2).plusDays(n.toLong())
            covered += date
            if (n % 7 < 4) {
                val early = n % 7 < 2
                shifts[date] = listOf(WorkShift(date, if (early) LocalTime.of(8, 0) else LocalTime.of(12, 30), LocalTime.of(20, 0), false))
            }
        }
        WorkSchedule(shifts, covered)
    }

    private fun days(pick: DayPick) = (1..30).filter { pick.matches(nov(it), schedule) }

    private fun task(name: String, due: LocalDate, interval: Int, unit: RepeatUnit, weekday: Int? = null, showBefore: Int? = null) = RecurringTask(
        id = name.hashCode().toLong(), name = name, startDateEpochDay = due.toEpochDay(), nextDueDateEpochDay = due.toEpochDay(),
        repeatInterval = interval, repeatUnit = unit, preferredWeekday = weekday, showDaysBefore = showBefore,
    )

    private fun event(title: String, date: LocalDate, every: Int?, paused: Boolean = false) = CalendarEvent(
        id = title.hashCode().toLong(), title = title, dateEpochDay = date.toEpochDay(), startMinuteOfDay = NO_TIME_MINUTE,
        repeatIntervalDays = every, isRecurringPaused = paused,
    )

    // ---- the kinds of day ----

    @Test fun eachKindOfDayIsRecognisedInTheRota() {
        assertEquals(listOf(6, 7, 8, 13, 14, 15, 20, 21, 22, 27, 28, 29), days(DayPick.DAY_OFF))
        assertEquals(listOf(6, 13, 20, 27), days(DayPick.FIRST_DAY_OFF))
        assertEquals(listOf(8, 15, 22, 29), days(DayPick.LAST_DAY_OFF))
        assertEquals(listOf(5, 12, 19, 26), days(DayPick.LAST_WORK_DAY))
        assertEquals(listOf(9, 16, 23, 30), days(DayPick.FIRST_WORK_DAY))
        assertEquals(listOf(2, 3, 9, 10, 16, 17, 23, 24, 30), days(DayPick.EARLY_START))
        assertEquals(listOf(4, 5, 11, 12, 18, 19, 25, 26), days(DayPick.LATE_START))
        assertEquals(listOf(2, 3, 4, 8, 9, 10, 11, 15, 16, 17, 18, 22, 23, 24, 25, 29), days(DayPick.DAY_BEFORE_WORK))
    }

    @Test fun aDayTheRotaDoesNotCoverIsNeitherWorkNorOffAndNothingIsGuessed() {
        val unknown = LocalDate.of(2026, 12, 5)
        DayPick.entries.filter { it != DayPick.ANY }.forEach { assertFalse("$it must not guess beyond the rota", it.matches(unknown, schedule)) }
        val none = WorkSchedule.EMPTY
        DayPick.entries.filter { it != DayPick.ANY }.forEach { assertTrue("$it with no rota", (1..30).none { d -> it.matches(nov(d), none) }) }
        assertFalse(snapDay(DayPick.DAY_OFF, nov(10), 7, nov(1), none).matched)
        assertEquals(nov(10), snapDay(DayPick.DAY_OFF, nov(10), 7, nov(1), none).date)
    }

    // ---- where an occurrence lands ----

    @Test fun anOccurrenceMovesToTheFirstDayOfThatKindFromItsDateOnAndNeverEarly() {
        assertEquals(nov(13), snapDay(DayPick.DAY_OFF, nov(9), 7, nov(1), schedule).date)
        assertEquals(nov(13), snapDay(DayPick.DAY_OFF, nov(13), 7, nov(1), schedule).date)
        assertEquals(nov(20), snapDay(DayPick.FIRST_DAY_OFF, nov(14), 7, nov(1), schedule).date)
        assertEquals(nov(9), snapDay(DayPick.ANY, nov(9), 7, nov(1), schedule).date)
    }

    @Test fun anOccurrenceNeverMovesPastTheRoomItHasAndAnOverdueOneIsLookedForFromToday() {
        val none = snapDay(DayPick.DAY_OFF, nov(2), 2, nov(1), schedule)
        assertEquals(nov(2), none.date)
        assertFalse(none.matched)
        assertEquals(nov(6), snapDay(DayPick.DAY_OFF, nov(2), 7, nov(1), schedule).date)
        assertEquals("already late: from today, not a day that has gone", nov(9), snapDay(DayPick.WORK_DAY, nov(2), 14, nov(7), schedule).date)
        val gone = snapDay(DayPick.DAY_OFF, nov(2), 7, nov(20), schedule)
        assertEquals("the whole window is past: it stays where it was due", nov(2), gone.date)
        assertTrue(gone.matched)
    }

    @Test fun theRoomIsTheGapToTheNextOneAndThePeriodStartIsFoundStepByStep() {
        assertEquals(14, windowDays(nov(2), Repeat(2, ChronoUnit.WEEKS)))
        assertEquals(30, windowDays(nov(2), Repeat(1, ChronoUnit.MONTHS)))
        val weekly = Repeat(1, ChronoUnit.WEEKS)
        assertNull(occurrenceOnOrBefore(nov(2), weekly, nov(8)))
        assertEquals(nov(16), occurrenceOnOrBefore(nov(2), weekly, nov(20)))
        assertEquals(LocalDate.of(2027, 2, 28), occurrenceOnOrBefore(LocalDate.of(2027, 1, 31), Repeat(1, ChronoUnit.MONTHS), LocalDate.of(2027, 3, 5)))
    }

    @Test fun laterOccurrencesLandOnTheDayOfThatKindInTheirOwnPeriod() {
        val weekly = Repeat(1, ChronoUnit.WEEKS)
        // Due Monday 2nd; today is the 3rd. The periods after it start on the 9th, 16th, 23rd: the first day off in each is the 13th, 20th, 27th
        // (the period starting on the 30th can't be worked out — the rota ends that day — so it stays on its plain date).
        val projected = (4..30).filter { isSmartProjected(DayPick.DAY_OFF, nov(2), weekly, nov(3), nov(it), schedule) }
        assertEquals(listOf(13, 20, 27, 30), projected)
        assertFalse("a period that started before today isn't a new occurrence", isSmartProjected(DayPick.DAY_OFF, nov(2), weekly, nov(10), nov(13), schedule))
        assertFalse("a repeat too short never projects", isSmartProjected(DayPick.DAY_OFF, nov(2), Repeat(3, ChronoUnit.DAYS), nov(3), nov(8), schedule))
    }

    // ---- what can have a smart day ----

    @Test fun onlyARepeatOfAWeekOrMoreCanHaveASmartDay() {
        assertEquals(Repeat(2, ChronoUnit.WEEKS), smartRepeat(Repeat(2, ChronoUnit.WEEKS)))
        assertEquals(Repeat(7, ChronoUnit.DAYS), smartRepeat(Repeat(7, ChronoUnit.DAYS)))
        assertNull(smartRepeat(Repeat(3, ChronoUnit.DAYS)))
        assertNull(smartRepeat(null))
        assertEquals(Repeat(6, ChronoUnit.DAYS), repeatOf(task("Bed cover", nov(2), 6, RepeatUnit.DAYS)))
        assertNull("six days is too short", smartRepeatOf(task("Bed cover", nov(2), 6, RepeatUnit.DAYS)))
        assertNull("a one-time task has no repeat", repeatOf(task("Once", nov(2), 1, RepeatUnit.NONE)))
        assertEquals(Repeat(14, ChronoUnit.DAYS), smartRepeatOf(event("Haircut", nov(2), 14)))
        assertNull("a paused repeating event repeats nowhere", repeatOf(event("Haircut", nov(2), 14, paused = true)))
    }

    @Test fun aTaskPinnedToAWeekdayKeepsThatWeekdayAndTakesNoSmartDay() {
        assertNull(smartRepeatOf(task("Bins", nov(2), 1, RepeatUnit.WEEKS, weekday = 1)))
        assertEquals(Repeat(1, ChronoUnit.WEEKS), smartRepeatOf(task("Bins", nov(2), 1, RepeatUnit.WEEKS)))
    }

    // ---- the Tasks list ----

    @Test fun theTasksListShowsARepeatingTaskOnItsSmartDayAndOrdersAndWindowsItByThatDay() {
        val haircut = event("Haircut", nov(9), 14) // every 14 days, due Monday 9th (a work day)
        val bins = task("Bins", nov(11), 1, RepeatUnit.WEEKS, showBefore = 14)
        val extras = CalendarExtras().withDayPick("Haircut", DayPick.DAY_OFF)
        val smart = SmartDayContext(extras, schedule)
        val items = visibleUpcomingItems(listOf(bins), listOf(haircut), nov(3), emptySet(), smart)
        assertEquals("Bins (11th) comes before the haircut now shown on the 13th", listOf("Bins", "Haircut"), items.map { it.title })
        val shown = items.first { it.title == "Haircut" }
        assertEquals("the first day off from the 9th", nov(13), shown.shownDate)
        assertEquals("but its real date is untouched", nov(9), shown.date)
        // Without the smart context (the desktop link) everything is on its plain date.
        val plain = visibleUpcomingItems(listOf(bins), listOf(haircut), nov(3))
        assertEquals(listOf("Haircut", "Bins"), plain.map { it.title })
        assertTrue(plain.all { it.shownDate == it.date })
    }

    @Test fun anItemIsOnlyListedWithinItsWindowOfTheDayItIsShownOn() {
        val haircut = event("Haircut", nov(9), 14).copy(showDaysBefore = 7)
        val smart = SmartDayContext(CalendarExtras().withDayPick("Haircut", DayPick.DAY_OFF), schedule)
        // Shown on the 13th with a 7-day window: on the 5th it is 8 days off (hidden), on the 6th 7 days off (listed).
        assertTrue(visibleUpcomingItems(emptyList(), listOf(haircut), nov(5), emptySet(), smart).isEmpty())
        assertEquals(1, visibleUpcomingItems(emptyList(), listOf(haircut), nov(6), emptySet(), smart).size)
    }

    @Test fun aTaskIsListedWithinItsWindowOfTheDayItIsShownOnNotOfTheDateItIsDue() {
        val water = task("Water change", nov(9), 2, RepeatUnit.WEEKS) // due Monday 9th, the default 3-day window
        val smart = SmartDayContext(CalendarExtras().withDayPick("Water change", DayPick.DAY_OFF), schedule)
        // Shown on the 13th (the first day off from the 9th): on the 9th that is 4 days off (hidden), on the 10th 3 days off (listed).
        assertTrue("due today, but not shown until its day is near", visibleUpcomingItems(listOf(water), emptyList(), nov(9), emptySet(), smart).isEmpty())
        assertEquals(1, visibleUpcomingItems(listOf(water), emptyList(), nov(10), emptySet(), smart).size)
        assertEquals("with no smart day it is listed on its due date", 1, visibleUpcomingItems(listOf(water), emptyList(), nov(9)).size)
    }

    @Test fun anItemWithNoSmartDayIsAsItAlwaysWas() {
        val bins = task("Bins", nov(11), 1, RepeatUnit.WEEKS)
        val items = visibleUpcomingItems(listOf(bins), emptyList(), nov(10), emptySet(), SmartDayContext(CalendarExtras(), schedule))
        val item = items.single() as UpcomingItem.TaskItem
        assertEquals(nov(11), item.shownDate)
        assertNull(item.shown)
    }

    @Test fun shownDateIgnoresAOneOffAndAShortRepeat() {
        assertEquals(nov(13), shownDate(DayPick.DAY_OFF, nov(9), Repeat(1, ChronoUnit.WEEKS), nov(1), schedule).date)
        assertEquals(nov(9), shownDate(DayPick.DAY_OFF, nov(9), null, nov(1), schedule).date)
        assertEquals(nov(9), shownDate(DayPick.DAY_OFF, nov(9), Repeat(2, ChronoUnit.DAYS), nov(1), schedule).date)
        assertEquals(nov(9), shownDate(DayPick.ANY, nov(9), Repeat(1, ChronoUnit.WEEKS), nov(1), schedule).date)
    }
}
