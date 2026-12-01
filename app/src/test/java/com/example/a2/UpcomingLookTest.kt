package com.example.a2

import com.example.a2.data.CalendarEvent
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.ui.calendar.ALWAYS_LEAD_DAYS
import com.example.a2.ui.calendar.ALWAYS_RESTING_STRENGTH
import com.example.a2.ui.calendar.LEAD_FLOOR_STRENGTH
import com.example.a2.ui.calendar.eventStrength
import com.example.a2.ui.calendar.UpcomingItem
import com.example.a2.ui.calendar.defaultLeadDays
import com.example.a2.ui.calendar.dueLabel
import com.example.a2.ui.calendar.leadDaysOf
import com.example.a2.ui.calendar.leadStrength
import com.example.a2.ui.calendar.upcomingLook
import com.example.a2.ui.calendar.visibleUpcomingItems
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Tasks list as the desktop's Upcoming list has it: a repeating thing only near its date (dim, then brighter), a one-off always, "N days overdue", no dates. */
class UpcomingLookTest {
    private val today = LocalDate.of(2026, 11, 26)
    private fun day(offset: Int) = today.plusDays(offset.toLong())

    private fun task(name: String, due: LocalDate, unit: RepeatUnit = RepeatUnit.WEEKS, showBefore: Int? = null) = RecurringTask(
        id = name.hashCode().toLong(), name = name, startDateEpochDay = due.toEpochDay(), nextDueDateEpochDay = due.toEpochDay(),
        repeatInterval = 1, repeatUnit = unit, showDaysBefore = showBefore,
    )

    private fun event(title: String, date: LocalDate, every: Int? = null, paused: Boolean = false, showBefore: Int? = null) = CalendarEvent(
        id = title.hashCode().toLong(), title = title, dateEpochDay = date.toEpochDay(), startMinuteOfDay = NO_TIME_MINUTE,
        repeatIntervalDays = every, isRecurringPaused = paused, showDaysBefore = showBefore,
    )

    // ---- the lead days ----

    @Test fun theHaircutShowsFourDaysAheadTheWaterChangeThreeAndTheBedSheetsTwo() {
        assertEquals(4, defaultLeadDays("Haircut"))
        assertEquals(3, defaultLeadDays("10% Water Change"))
        assertEquals(2, defaultLeadDays("Change Bed Cover"))
        assertEquals(2, defaultLeadDays("Change bed sheets"))
        assertEquals(3, defaultLeadDays("Pay rent"))
        assertEquals(3, defaultLeadDays("Clean the bedroom"))
    }

    @Test fun aTaskOrEventWithItsOwnWindowKeepsIt() {
        val own = UpcomingItem.TaskItem(task("Haircut", day(10), showBefore = 9))
        assertEquals(9, leadDaysOf(own))
        assertEquals(4, leadDaysOf(UpcomingItem.EventItem(event("Haircut", day(10), every = 14))))
    }

    // ---- how strong a repeating row is ----

    @Test fun aRepeatingRowIsOutUntilItsLeadThenDimThenBrighterAndFullOnTheDay() {
        assertEquals(0f, leadStrength(4, 3))
        assertEquals(LEAD_FLOOR_STRENGTH, leadStrength(3, 3), 0.001f)
        val steps = listOf(3L, 2L, 1L, 0L).map { leadStrength(it, 3) }
        steps.zipWithNext().forEach { (a, b) -> assertTrue("$steps", b > a) }
        assertEquals(1f, leadStrength(0, 3))
        assertEquals(1f, leadStrength(-9, 3))
    }

    @Test fun aTaskThatDoesNotRepeatIsAlwaysFullStrengthHoweverFarOffItIs() {
        val oneOff = UpcomingItem.EventItem(event("Passport", day(120)))
        assertEquals(1f, upcomingLook(UpcomingItem.TaskItem(task("Once", day(60), RepeatUnit.NONE)), today).strength)
        assertFalse(oneOff.recurring)
    }

    @Test fun anEventIsDimFromAboutTwoAndAHalfWeeksAheadAndFullFromAWeekBefore() {
        assertEquals(1f, eventStrength(0))
        assertEquals(1f, eventStrength(7)) // a week before: full
        assertEquals(0f, eventStrength(18)) // further off than 17 days: out of the list
        assertEquals(LEAD_FLOOR_STRENGTH, eventStrength(17)) // the first day it shows: dim
        assertTrue("brighter each day", eventStrength(12) in LEAD_FLOOR_STRENGTH..1f && eventStrength(12) > eventStrength(15))
        assertEquals(1f, upcomingLook(UpcomingItem.EventItem(event("Friends", day(5))), today).strength)
        assertTrue(upcomingLook(UpcomingItem.EventItem(event("Friends", day(14))), today).strength < 1f)
    }

    @Test fun aRepeatingThingSetToAlwaysRestsDimlyUntilAWeekBeforeThenBrightens() {
        assertEquals(ALWAYS_RESTING_STRENGTH, leadStrength(60, ALWAYS_LEAD_DAYS))
        assertEquals(ALWAYS_RESTING_STRENGTH, leadStrength(8, ALWAYS_LEAD_DAYS))
        assertTrue(leadStrength(3, ALWAYS_LEAD_DAYS) > ALWAYS_RESTING_STRENGTH && leadStrength(3, ALWAYS_LEAD_DAYS) < 1f)
        assertEquals(1f, leadStrength(0, ALWAYS_LEAD_DAYS))
    }

    @Test fun aPausedRepeatingEventDoesNotCountAsRepeating() {
        assertFalse(UpcomingItem.EventItem(event("Haircut", day(5), every = 14, paused = true)).recurring)
        assertTrue(UpcomingItem.EventItem(event("Haircut", day(5), every = 14)).recurring)
        assertTrue(UpcomingItem.TaskItem(task("Bins", day(5))).recurring)
    }

    // ---- what it says ----

    @Test fun howFarOffIsSaidInWordsWithNoDates() {
        assertEquals("Today", dueLabel(today, today))
        assertEquals("Tomorrow", dueLabel(day(1), today))
        assertEquals("in 9 days", dueLabel(day(9), today))
        assertEquals("1 day overdue", dueLabel(day(-1), today))
        assertEquals("44 days overdue", dueLabel(day(-44), today))
        val look = upcomingLook(UpcomingItem.TaskItem(task("10% Water Change", day(-44))), today)
        assertEquals("44 days overdue", look.label)
        assertTrue(look.overdue)
        assertEquals(1f, look.strength)
    }

    @Test fun aRepeatingRowDueInTwoDaysIsBetweenDimAndFull() {
        val look = upcomingLook(UpcomingItem.TaskItem(task("10% Water Change", day(2))), today)
        assertEquals("in 2 days", look.label)
        assertTrue(look.strength > LEAD_FLOOR_STRENGTH && look.strength < 1f)
    }

    // ---- which things are listed ----

    @Test fun inTheTasksListARepeatingThingIsOnlyListedNearItsDateAndAOneOffAlways() {
        val tasks = listOf(task("10% Water Change", day(5)), task("Bins", day(2)))
        val events = listOf(event("Haircut", day(6), every = 14), event("Passport", day(90)))
        val listed = visibleUpcomingItems(tasks, events, today, emptySet(), null, leadStyle = true).map { it.title }
        assertTrue("Bins is 2 days off: inside its 3-day lead", "Bins" in listed)
        assertFalse("the water change is 5 days off: outside its 3 days", "10% Water Change" in listed)
        assertFalse("the haircut is 6 days off: outside its 4 days", "Haircut" in listed)
        assertFalse("a one-off event 90 days off is out of the list (it shows from 17 days ahead since 2026-12-01)", "Passport" in listed)
        val soon = visibleUpcomingItems(emptyList(), listOf(event("Friends", day(16)), event("Dentist", day(30))), today, emptySet(), null, leadStyle = true).map { it.title }
        assertEquals("an event 16 days off is in the list, one 30 days off is not", listOf("Friends"), soon)
        val later = visibleUpcomingItems(tasks, events, today.plusDays(2), emptySet(), null, leadStyle = true).map { it.title }
        assertTrue("two days later the water change (3 days off) and the haircut (4 days) have come in", "10% Water Change" in later && "Haircut" in later)
    }

    @Test fun anOverdueRepeatingThingIsAlwaysListed() {
        val listed = visibleUpcomingItems(listOf(task("10% Water Change", day(-44))), emptyList(), today, emptySet(), null, leadStyle = true)
        assertEquals(listOf("10% Water Change"), listed.map { it.title })
    }

    @Test fun theDesktopLinkStillGetsTheOldWindows() {
        // Without leadStyle (what the PC is sent) an event is listed 30 days ahead and a one-off 90 days off is not: nothing changed for the link.
        val events = listOf(event("Haircut", day(20), every = 14), event("Passport", day(90)))
        val listed = visibleUpcomingItems(emptyList(), events, today).map { it.title }
        assertEquals(listOf("Haircut"), listed)
    }

    @Test fun anEventWithItsOwnWindowKeepsItInTheTasksList() {
        val events = listOf(event("Haircut", day(8), every = 14, showBefore = 10))
        assertEquals(1, visibleUpcomingItems(emptyList(), events, today, emptySet(), null, leadStyle = true).size)
    }
}
