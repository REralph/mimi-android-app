package com.example.a2

import com.example.a2.data.CalendarEvent
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.ui.calendar.UpcomingItem
import com.example.a2.ui.calendar.recurringThings
import com.example.a2.ui.calendar.visibleUpcomingItems
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the Journal's "Repeating" row lists (2026-11-27): every repeating task and event, each title once, the soonest first — not held back by the lead window that keeps a thing out of the Tasks list until its day is near. */
class RecurringThingsTest {
    private val today = LocalDate.of(2026, 11, 27)

    private fun task(name: String, due: LocalDate, unit: RepeatUnit = RepeatUnit.WEEKS) = RecurringTask(
        id = name.hashCode().toLong(), name = name, startDateEpochDay = due.toEpochDay(), nextDueDateEpochDay = due.toEpochDay(), repeatInterval = 1, repeatUnit = unit,
    )

    private fun event(title: String, date: LocalDate, every: Int? = null) = CalendarEvent(
        id = title.hashCode().toLong(), title = title, dateEpochDay = date.toEpochDay(), startMinuteOfDay = NO_TIME_MINUTE, repeatIntervalDays = every,
    )

    @Test fun everyRepeatingThingIsListedEvenOneFarFromItsDay() {
        val waterChange = task("10% Water Change", today.plusDays(20))
        val bedCover = task("Change Bed Cover", today.plusDays(2), RepeatUnit.DAYS)
        val items = recurringThings(listOf(waterChange, bedCover), emptyList(), today)
        assertEquals(listOf("Change Bed Cover", "10% Water Change"), items.map { it.title }, "the soonest first")
        // The Tasks list keeps the far one out until its lead; the Journal's row does not.
        val tasksList = visibleUpcomingItems(listOf(waterChange, bedCover), emptyList(), today, leadStyle = true)
        assertEquals(listOf("Change Bed Cover"), tasksList.map { it.title })
    }

    @Test fun somethingThatDoesNotRepeatIsLeftOut() {
        val once = task("Give Miguel Goan sausages", today.minusDays(5), RepeatUnit.NONE)
        val dentist = event("Dentist", today.plusDays(3))
        val service = event("Boiler service", today.plusDays(30), every = 365)
        val items = recurringThings(listOf(once), listOf(dentist, service), today)
        assertEquals(listOf("Boiler service"), items.map { it.title })
        assertTrue(items.single() is UpcomingItem.EventItem)
    }

    @Test fun aTitleAppearsOnceWhateverTheCapitalsAndTheSoonestWins() {
        val a = task("Water change", today.plusDays(9))
        val b = task("water change ", today.plusDays(3))
        val items = recurringThings(listOf(a, b), emptyList(), today)
        assertEquals(1, items.size)
        assertEquals(today.plusDays(3), items.single().date, "the one due first")
    }

    @Test fun tasksAndEventsAreMergedInOneOrderByTheirDay() {
        val items = recurringThings(listOf(task("Bed", today.plusDays(6))), listOf(event("Haircut", today.plusDays(4), every = 28), event("Car tax", today.minusDays(1), every = 365)), today)
        assertEquals(listOf("Car tax", "Haircut", "Bed"), items.map { it.title }, "an overdue one first")
    }
}
