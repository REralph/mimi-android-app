package com.example.a2

import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.data.nextDueAfterCompletion
import com.example.a2.data.nextEventDayAfterCompletion
import com.example.a2.data.nextOccurrence
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * When a repeating task or event is next due once it has been completed: counted from the day it was DONE, not stepped on from the date it
 * had — except a task pinned to a weekday, which has to stay on that weekday.
 */
class RecurringTaskSchedulingTest {
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)
    private val oct17 = LocalDate.of(2026, 10, 17)

    private fun task(due: LocalDate, interval: Int, unit: RepeatUnit, preferredWeekday: Int? = null) = RecurringTask(
        name = "Change Bed Cover", startDateEpochDay = due.toEpochDay(), nextDueDateEpochDay = due.toEpochDay(),
        repeatInterval = interval, repeatUnit = unit, preferredWeekday = preferredWeekday,
    )

    @Test fun aTaskDoneOnTheEighthRepeatingEverySixDaysIsNextDueOnTheFourteenthWhateverDateItHadBeen() {
        // Due on 17 October and long overdue: it used to step 6 days at a time from the 17th (…, 4 Nov, 10 Nov) and land on the 10th.
        assertEquals(nov(14), nextDueAfterCompletion(task(oct17, 6, RepeatUnit.DAYS), nov(8)))
        assertEquals("the old stepping, for comparison", nov(10), nextOccurrence(oct17, nov(8), 6, RepeatUnit.DAYS))
    }

    @Test fun doneEarlyIsStillCountedFromTheDayItWasDone() {
        // Due on the 12th, done on the 9th, every 7 days: the 16th, not the 19th.
        assertEquals(nov(16), nextDueAfterCompletion(task(nov(12), 1, RepeatUnit.WEEKS), nov(9)))
    }

    @Test fun doneOnTimeIsDueTheIntervalLater() {
        assertEquals(nov(14), nextDueAfterCompletion(task(nov(8), 6, RepeatUnit.DAYS), nov(8)))
    }

    @Test fun everyUnitCountsFromTheDayItWasDone() {
        assertEquals(nov(23), nextDueAfterCompletion(task(nov(1), 2, RepeatUnit.WEEKS), nov(9)))
        assertEquals(LocalDate.of(2026, 12, 9), nextDueAfterCompletion(task(nov(1), 1, RepeatUnit.MONTHS), nov(9)))
        assertEquals(LocalDate.of(2028, 11, 9), nextDueAfterCompletion(task(nov(1), 2, RepeatUnit.YEARS), nov(9)))
    }

    @Test fun aTaskPinnedToAWeekdayStillLandsOnThatWeekday() {
        // Every Monday (ISO 1), due Monday 2 November, completed on Wednesday the 4th: the next Monday after the 4th is the 9th — not the 11th.
        val mondays = task(nov(2), 1, RepeatUnit.WEEKS, preferredWeekday = 1)
        val next = nextDueAfterCompletion(mondays, nov(4))
        assertEquals(nov(9), next)
        assertEquals(DayOfWeek.MONDAY, next.dayOfWeek)
    }

    @Test fun anEventRepeatingEveryFourteenDaysHadOnTheFourthIsNextOnTheEighteenth() {
        assertEquals(nov(18).toEpochDay(), nextEventDayAfterCompletion(nov(4).toEpochDay(), 14))
        assertEquals("had on its date: a fortnight later", nov(24).toEpochDay(), nextEventDayAfterCompletion(nov(10).toEpochDay(), 14))
    }
}
