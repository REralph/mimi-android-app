package com.example.a2

import com.example.a2.data.CalendarEvent
import com.example.a2.data.CalendarExtras
import com.example.a2.data.DayPick
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.data.WorkSchedule
import com.example.a2.data.WorkShift
import com.example.a2.ui.calendar.DayEmoji
import com.example.a2.ui.calendar.SHADED_EMOJI_ALPHA
import com.example.a2.ui.calendar.UpcomingHistoryEntry
import com.example.a2.ui.calendar.cellEmojiLine
import com.example.a2.ui.calendar.completionDay
import com.example.a2.ui.calendar.completionDayProblem
import com.example.a2.ui.calendar.emojisInMonth
import com.example.a2.ui.calendar.emojisInRange
import com.example.a2.ui.calendar.emojisOnDay
import com.example.a2.ui.calendar.rowEmoji
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The emoji on the Calendar's days, drawn from the phone's own tasks, events and completion history: shaded while still to do, full colour
 * on the day it was done, repeats still to come included, and a smart day moving them. Today is Monday 9 November 2026 here, and the rota
 * is four days on, three off from the 2nd (work 2–5, off 6–8, work 9–12, off 13–15, work 16–19, off 20–22, work 23–26, off 27–29).
 */
class DayEmojisTest {
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)
    private val today = nov(9)

    private val schedule: WorkSchedule = run {
        val shifts = mutableMapOf<LocalDate, List<WorkShift>>()
        val covered = mutableSetOf<LocalDate>()
        for (n in 0..28) {
            val date = nov(2).plusDays(n.toLong())
            covered += date
            if (n % 7 < 4) shifts[date] = listOf(WorkShift(date, LocalTime.of(8, 0), LocalTime.of(20, 0), false))
        }
        WorkSchedule(shifts, covered)
    }

    private fun task(name: String, due: LocalDate, interval: Int, unit: RepeatUnit) = RecurringTask(
        id = name.hashCode().toLong(), name = name, startDateEpochDay = due.toEpochDay(), nextDueDateEpochDay = due.toEpochDay(),
        repeatInterval = interval, repeatUnit = unit,
    )

    private fun event(title: String, date: LocalDate, every: Int? = null, paused: Boolean = false) = CalendarEvent(
        id = title.hashCode().toLong(), title = title, dateEpochDay = date.toEpochDay(), startMinuteOfDay = NO_TIME_MINUTE,
        repeatIntervalDays = every, isRecurringPaused = paused,
    )

    private fun done(title: String, on: LocalDate, due: LocalDate = on) =
        UpcomingHistoryEntry("c-$title-$on", "task-1", title, on, NO_TIME_MINUTE, due, null)

    private val extras = CalendarExtras()
        .withEmoji("Haircut", "✂️").withEmoji("Bed cover", "🛏️").withEmoji("Water change", "🐠").withEmoji("Dentist", "🦷")

    private fun on(
        date: LocalDate,
        tasks: List<RecurringTask> = emptyList(),
        events: List<CalendarEvent> = emptyList(),
        completions: List<UpcomingHistoryEntry> = emptyList(),
        use: CalendarExtras = extras,
    ) = emojisOnDay(date, today, tasks, events, completions, use, schedule)

    @Test fun somethingStillToDoIsShadedOnItsDate() {
        val dentist = event("Dentist", nov(12))
        assertEquals(listOf(DayEmoji("🦷", done = false)), on(nov(12), events = listOf(dentist)))
        assertTrue("and only there", on(nov(11), events = listOf(dentist)).isEmpty())
    }

    @Test fun somethingCompletedIsInFullColourOnTheDayItWasDone() {
        val sheets = task("Bed cover", nov(14), 6, RepeatUnit.DAYS) // completed on the 8th, so due the 14th now
        val history = listOf(done("Bed cover", nov(8), due = nov(2)))
        assertEquals(listOf(DayEmoji("🛏️", done = true)), on(nov(8), tasks = listOf(sheets), completions = history))
        assertEquals("the next one, still to come, is shaded", listOf(DayEmoji("🛏️", done = false)), on(nov(14), tasks = listOf(sheets), completions = history))
        assertTrue("and nothing is left on the old date", on(nov(10), tasks = listOf(sheets), completions = history).isEmpty())
    }

    @Test fun theNextOnesOfARepeatingTaskFollowFromItsDueDateAfterItWasCompletedOnTheEighth() {
        // Every 6 days: completing on the 8th moved the due date to the 14th, so the shadows are the 14th, 20th, 26th — not the 10th, 16th…
        val sheets = task("Bed cover", nov(14), 6, RepeatUnit.DAYS)
        val shadows = (10..30).filter { on(nov(it), tasks = listOf(sheets)).isNotEmpty() }
        assertEquals(listOf(14, 20, 26), shadows)
    }

    @Test fun aRepeatingEventShowsOnEveryDateItFallsOnAfterToday() {
        val cut = event("Haircut", nov(10), every = 14)
        assertEquals(listOf(10, 24), (1..30).filter { on(nov(it), events = listOf(cut)).isNotEmpty() })
        val paused = event("Haircut", nov(10), every = 14, paused = true)
        assertEquals("a paused repeat shows only on its own date", listOf(10), (1..30).filter { on(nov(it), events = listOf(paused)).isNotEmpty() })
    }

    @Test fun aSmartDayMovesTheOccurrenceAndEveryLaterOne() {
        val cut = event("Haircut", nov(9), every = 14) // due the 9th (a work day), then the 23rd
        val smart = extras.withDayPick("Haircut", DayPick.DAY_OFF)
        // The first day off from the 9th is the 13th; the next period starts on the 23rd, whose first day off is the 27th.
        assertEquals(listOf(13, 27), (1..30).filter { on(nov(it), events = listOf(cut), use = smart).isNotEmpty() })
        assertEquals("without it, the plain dates", listOf(9, 23), (1..30).filter { on(nov(it), events = listOf(cut)).isNotEmpty() })
    }

    @Test fun aPinnedWeekdayTaskTakesNoSmartDay() {
        val bins = task("Bins", nov(11), 1, RepeatUnit.WEEKS).copy(preferredWeekday = 3)
        val smart = extras.withDayPick("Bins", DayPick.DAY_OFF).withEmoji("Bins", "🗑️")
        assertEquals(listOf(11, 18, 25), (1..30).filter { on(nov(it), tasks = listOf(bins), use = smart).isNotEmpty() })
    }

    @Test fun aTitleWithNoEmojiAddsNothingAndOneTypedIntoTheTitleIsUsed() {
        val plain = event("Car service", nov(12))
        assertTrue(on(nov(12), events = listOf(plain)).isEmpty())
        val typed = event("Fish 🐠", nov(12))
        assertEquals(listOf(DayEmoji("🐠", false)), on(nov(12), events = listOf(typed)))
    }

    @Test fun theMonthMapHasOnlyTheDaysThatHaveAny() {
        val map = emojisInMonth(YearMonth.of(2026, 11), today, listOf(task("Water change", nov(16), 1, RepeatUnit.WEEKS)), listOf(event("Dentist", nov(12))), listOf(done("Haircut", nov(4))), extras, schedule)
        assertEquals(listOf(nov(4), nov(12), nov(16), nov(23), nov(30)), map.keys.sorted())
        assertEquals(DayEmoji("✂️", true), map.getValue(nov(4)).single())
    }

    @Test fun aRangeReachesAcrossMonthsAndTheMonthIsJustPartOfIt() {
        val tasks = listOf(task("Water change", nov(16), 1, RepeatUnit.WEEKS))
        val events = listOf(event("Dentist", nov(12)))
        val history = listOf(done("Haircut", nov(4)), done("Haircut", LocalDate.of(2026, 10, 28)))
        val range = emojisInRange(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 12, 20), today, tasks, events, history, extras, schedule)
        val november = emojisInMonth(YearMonth.of(2026, 11), today, tasks, events, history, extras, schedule)
        assertEquals("November's own days are the same in either", november, range.filterKeys { YearMonth.from(it) == YearMonth.of(2026, 11) })
        assertEquals("the end of October (a haircut done on the 28th, in full colour)", DayEmoji("✂️", true), range.getValue(LocalDate.of(2026, 10, 28)).single())
        assertEquals("and December's water changes, still to come", listOf(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 14)), range.keys.filter { it.monthValue == 12 }.sorted())
        assertTrue("nothing outside the range", range.keys.all { !it.isBefore(LocalDate.of(2026, 10, 25)) && !it.isAfter(LocalDate.of(2026, 12, 20)) })
        assertTrue("a range of one day is that day", emojisInRange(nov(12), nov(12), today, tasks, events, history, extras, schedule).keys == setOf(nov(12)))
        assertTrue("and an upside-down range has no days", emojisInRange(nov(12), nov(11), today, tasks, events, history, extras, schedule).isEmpty())
    }

    @Test fun aCellHasRoomForTwoEmojiOrOneAndAPlusN() {
        val e = { s: String -> DayEmoji(s, false) }
        assertEquals(emptyList<String>(), cellEmojiLine(emptyList()))
        assertEquals(listOf("🦷", "🐠"), cellEmojiLine(listOf(e("🦷"), e("🐠"))))
        assertEquals(listOf("🦷", "+2"), cellEmojiLine(listOf(e("🦷"), e("🐠"), e("🛏️"))))
    }

    @Test fun aRowShowsTheEmojiOfItsTitleOrNothing() {
        assertEquals("✂️", rowEmoji("Haircut", extras))
        assertNull(rowEmoji("Car service", extras))
        assertEquals("🐠🚰", rowEmoji("Fish 🐠🚰", extras))
    }

    @Test fun aTickRecordsTheSelectedDayUnlessThatDayIsStillToCome() {
        assertEquals("an earlier day selected: done on that day", nov(5), completionDay(nov(5), today))
        assertEquals("today selected: today", today, completionDay(today, today))
        assertEquals("a day still to come: today", today, completionDay(nov(20), today))
    }

    @Test fun theShadedStrengthIsTheDesktopsAndADayThatHasNotComeCannotBeTheDayItWasDone() {
        assertEquals(0.336f, SHADED_EMOJI_ALPHA, 1e-6f)
        assertNull(completionDayProblem(today, today))
        assertNull(completionDayProblem(today.minusDays(5), today))
        assertEquals("That day hasn't come yet.", completionDayProblem(today.plusDays(1), today))
    }
}
