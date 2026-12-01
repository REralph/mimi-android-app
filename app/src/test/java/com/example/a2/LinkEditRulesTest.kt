package com.example.a2

import com.example.a2.data.CalendarEvent
import com.example.a2.data.CustomHabit
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.link.EventDeleteDecision
import com.example.a2.link.EventUpdateDecision
import com.example.a2.link.HabitEditDecision
import com.example.a2.link.LinkEventCreate
import com.example.a2.link.LinkEventUpdate
import com.example.a2.link.LinkHabitEdit
import com.example.a2.link.LinkTaskCreate
import com.example.a2.link.LinkTaskUpdate
import com.example.a2.link.NewEventDecision
import com.example.a2.link.NewTaskDecision
import com.example.a2.link.TaskDeleteDecision
import com.example.a2.link.TaskUpdateDecision
import com.example.a2.link.decideEventDelete
import com.example.a2.link.decideEventUpdate
import com.example.a2.link.decideHabitEdit
import com.example.a2.link.decideNewEvent
import com.example.a2.link.decideNewTask
import com.example.a2.link.decideTaskDelete
import com.example.a2.link.decideTaskUpdate
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's say-so over a habit, event or task the desktop asks for. */
class LinkEditRulesTest {
    private fun habit(id: Long, name: String, streak: Boolean = false) =
        CustomHabit(id = id, emoji = "•", name = name, nickname = name, colorArgb = 0, isStreakHabit = streak)

    private val habits = listOf(habit(2, "Streak", streak = true), habit(6, "Gym"), habit(7, "Drink"))
    private val oct27 = LocalDate.of(2026, 10, 27).toEpochDay()

    // ---- habits ----

    @Test fun anOrdinaryHabitCanBeRecordedOrClearedOnAnyDay() {
        val on = decideHabitEdit(habits, LinkHabitEdit(6, oct27, logged = true)) as HabitEditDecision.Apply
        assertEquals("Gym", on.habit.name)
        assertTrue(on.logged)
        val off = decideHabitEdit(habits, LinkHabitEdit(6, oct27, logged = false)) as HabitEditDecision.Apply
        assertEquals(false, off.logged)
    }

    @Test fun streakIsNeverRecordedByHand() {
        val refused = decideHabitEdit(habits, LinkHabitEdit(2, oct27, true)) as HabitEditDecision.Refuse
        assertTrue(refused.message, refused.message.contains("automatically"))
    }

    @Test fun aHabitTheDesktopHasNeverHeardOfIsRefused() {
        assertTrue(decideHabitEdit(habits, LinkHabitEdit(99, oct27, true)) is HabitEditDecision.Refuse)
    }

    @Test fun anAbsurdDateIsRefused() {
        assertTrue(decideHabitEdit(habits, LinkHabitEdit(6, 0, true)) is HabitEditDecision.Refuse) // 1970
        assertTrue(decideHabitEdit(habits, LinkHabitEdit(6, 999_999, true)) is HabitEditDecision.Refuse)
    }

    // ---- events ----

    @Test fun anEventIsTrimmedAndKeepsItsTimeAndRepeat() {
        val accepted = decideNewEvent(LinkEventCreate("  Haircut  ", oct27, startMinuteOfDay = 14 * 60 + 30, repeatIntervalDays = 14)) as NewEventDecision.Accept
        assertEquals("Haircut", accepted.event.title)
        assertEquals(oct27, accepted.event.dateEpochDay)
        assertEquals(870, accepted.event.startMinuteOfDay)
        assertEquals(14, accepted.event.repeatIntervalDays)
        assertEquals(0L, accepted.event.id) // a new row
        assertNull(accepted.event.reminderDaysBefore) // never switches a reminder on by itself
    }

    @Test fun anAllDayOneOffEventHasNoTimeAndNoRepeat() {
        val accepted = decideNewEvent(LinkEventCreate("Dentist", oct27)) as NewEventDecision.Accept
        assertEquals(-1, accepted.event.startMinuteOfDay)
        assertNull(accepted.event.repeatIntervalDays)
    }

    @Test fun badEventsAreRefusedWithAReason() {
        listOf(
            LinkEventCreate("   ", oct27),
            LinkEventCreate("x".repeat(201), oct27),
            LinkEventCreate("A", 5),
            LinkEventCreate("A", oct27, startMinuteOfDay = 1440),
            LinkEventCreate("A", oct27, startMinuteOfDay = -2),
            LinkEventCreate("A", oct27, repeatIntervalDays = 0),
            LinkEventCreate("A", oct27, repeatIntervalDays = 5000),
        ).forEach { assertTrue("$it", decideNewEvent(it) is NewEventDecision.Refuse) }
    }

    // ---- tasks ----

    @Test fun aRepeatingTaskStartsAndIsDueOnTheChosenDay() {
        val accepted = decideNewTask(LinkTaskCreate("Water change", oct27, repeatInterval = 2, repeatUnit = "WEEKS")) as NewTaskDecision.Accept
        assertEquals("Water change", accepted.task.name)
        assertEquals(oct27, accepted.task.startDateEpochDay)
        assertEquals(oct27, accepted.task.nextDueDateEpochDay)
        assertEquals(2, accepted.task.repeatInterval)
        assertEquals(RepeatUnit.WEEKS, accepted.task.repeatUnit)
        assertTrue(accepted.task.isActive)
        assertNull(accepted.task.reminderDaysBefore)
    }

    @Test fun aOneTimeTaskIgnoresTheIntervalItWasSent() {
        val accepted = decideNewTask(LinkTaskCreate("Post the parcel", oct27, repeatInterval = 40, repeatUnit = "NONE")) as NewTaskDecision.Accept
        assertEquals(RepeatUnit.NONE, accepted.task.repeatUnit)
        assertEquals(1, accepted.task.repeatInterval)
    }

    @Test fun badTasksAreRefusedWithAReason() {
        listOf(
            LinkTaskCreate("", oct27),
            LinkTaskCreate("A", 5),
            LinkTaskCreate("A", oct27, repeatUnit = "FORTNIGHTS"),
            LinkTaskCreate("A", oct27, repeatInterval = 0, repeatUnit = "DAYS"),
            LinkTaskCreate("A", oct27, repeatInterval = 1000, repeatUnit = "DAYS"),
        ).forEach { assertTrue("$it", decideNewTask(it) is NewTaskDecision.Refuse) }
    }

    // ---- changing or deleting an event or task the phone already holds ----

    private val nov10 = LocalDate.of(2026, 11, 10).toEpochDay() // a Tuesday

    /** The haircut the phone holds: every 14 days, with a reminder, a show-ahead window and an end time that an edit must not lose. */
    private val haircut = CalendarEvent(
        id = 38, title = "Haircut", description = "Barber on the high street", dateEpochDay = nov10, startMinuteOfDay = 10 * 60,
        endMinuteOfDay = 11 * 60, repeatIntervalDays = 14, reminderDaysBefore = 2, isRecurringPaused = false, completed = false, showDaysBefore = 7,
    )

    @Test fun anEventUpdateReplacesTitleDateTimeAndRepeatOfTheSameRowAndKeepsEverythingElse() {
        val request = LinkEventUpdate(38, "  Trim  ", oct27, startMinuteOfDay = 15 * 60, repeatIntervalDays = 28)
        val accepted = decideEventUpdate(haircut, request) as EventUpdateDecision.Accept
        assertEquals(haircut.copy(title = "Trim", dateEpochDay = oct27, startMinuteOfDay = 15 * 60, repeatIntervalDays = 28), accepted.event)
        assertEquals(38L, accepted.event.id) // the same row: never a second event
        assertEquals(2, accepted.event.reminderDaysBefore)
        assertEquals(7, accepted.event.showDaysBefore)
        assertEquals("Barber on the high street", accepted.event.description)
    }

    @Test fun clearingAnEventsTimeAlsoClearsItsEndTime() {
        val accepted = decideEventUpdate(haircut, LinkEventUpdate(38, "Haircut", nov10, startMinuteOfDay = -1, repeatIntervalDays = 14)) as EventUpdateDecision.Accept
        assertEquals(-1, accepted.event.startMinuteOfDay)
        assertEquals(-1, accepted.event.endMinuteOfDay)
        val kept = decideEventUpdate(haircut, LinkEventUpdate(38, "Haircut", nov10, startMinuteOfDay = 9 * 60, repeatIntervalDays = 14)) as EventUpdateDecision.Accept
        assertEquals(11 * 60, kept.event.endMinuteOfDay) // a time that stays keeps its end
    }

    @Test fun anEventCanBeMadeOneOffOrKeepItsRepeatUntouched() {
        val oneOff = decideEventUpdate(haircut, LinkEventUpdate(38, "Haircut", nov10, 10 * 60, repeatIntervalDays = null)) as EventUpdateDecision.Accept
        assertNull(oneOff.event.repeatIntervalDays)
        // The desktop doesn't always know how an event repeats: keepRepeat leaves it exactly as stored, whatever else is sent.
        val kept = decideEventUpdate(haircut, LinkEventUpdate(38, "Haircut", oct27, 10 * 60, repeatIntervalDays = 3, keepRepeat = true)) as EventUpdateDecision.Accept
        assertEquals(14, kept.event.repeatIntervalDays)
        assertEquals(oct27, kept.event.dateEpochDay)
    }

    @Test fun aCompletedOrPausedEventStaysThatWayWhenItIsEdited() {
        val done = haircut.copy(repeatIntervalDays = null, completed = true)
        assertTrue((decideEventUpdate(done, LinkEventUpdate(38, "Haircut", nov10, 600)) as EventUpdateDecision.Accept).event.completed)
        val paused = haircut.copy(isRecurringPaused = true)
        assertTrue((decideEventUpdate(paused, LinkEventUpdate(38, "Haircut", nov10, 600, 14)) as EventUpdateDecision.Accept).event.isRecurringPaused)
    }

    @Test fun anEventUpdateForAnEventThePhoneNoLongerHasOrWithBadValuesIsRefused() {
        val missing = decideEventUpdate(null, LinkEventUpdate(99, "Haircut", nov10)) as EventUpdateDecision.Refuse
        assertTrue(missing.message, missing.message.contains("no longer on the phone"))
        listOf(
            LinkEventUpdate(38, "   ", nov10),
            LinkEventUpdate(38, "x".repeat(201), nov10),
            LinkEventUpdate(38, "A", 5),
            LinkEventUpdate(38, "A", nov10, startMinuteOfDay = 1440),
            LinkEventUpdate(38, "A", nov10, repeatIntervalDays = 0),
            LinkEventUpdate(38, "A", nov10, repeatIntervalDays = 5000),
        ).forEach { assertTrue("$it", decideEventUpdate(haircut, it) is EventUpdateDecision.Refuse) }
    }

    @Test fun anEventIsDeletedOnlyIfThePhoneStillHasIt() {
        assertEquals(haircut, (decideEventDelete(haircut) as EventDeleteDecision.Accept).event)
        assertTrue(decideEventDelete(null) is EventDeleteDecision.Refuse)
    }

    private val waterChange = RecurringTask(
        id = 2, name = "10% Water Change", startDateEpochDay = oct27 - 70, nextDueDateEpochDay = oct27, repeatInterval = 1, repeatUnit = RepeatUnit.WEEKS,
        reminderDaysBefore = 1, notes = "Use the dechlorinator", lastCompletedDateEpochDay = oct27 - 7, preferredWeekday = 2, showDaysBefore = 3,
    ) // oct27 2026 is a Tuesday: weekday 2

    @Test fun aTaskUpdateReplacesNameDueDateAndRepeatOfTheSameRowAndKeepsEverythingElse() {
        val request = LinkTaskUpdate(2, " Fish water ", nov10 + 7, repeatInterval = 2, repeatUnit = "WEEKS")
        val accepted = decideTaskUpdate(waterChange, request) as TaskUpdateDecision.Accept
        assertEquals(2L, accepted.task.id)
        assertEquals("Fish water", accepted.task.name)
        assertEquals(nov10 + 7, accepted.task.nextDueDateEpochDay)
        assertEquals(2, accepted.task.repeatInterval)
        assertEquals(waterChange.startDateEpochDay, accepted.task.startDateEpochDay) // when it began is a record: it is not rewritten
        assertEquals(1, accepted.task.reminderDaysBefore)
        assertEquals("Use the dechlorinator", accepted.task.notes)
        assertEquals(oct27 - 7, accepted.task.lastCompletedDateEpochDay)
        assertEquals(3, accepted.task.showDaysBefore)
        assertTrue(accepted.task.isActive)
    }

    @Test fun aWeekdayPinIsKeptOnlyWhileTheTaskIsStillWeeklyOnThatWeekday() {
        // Tuesday 10 Nov is a Tuesday too: still pinned.
        assertEquals(2, (decideTaskUpdate(waterChange, LinkTaskUpdate(2, "W", nov10, 1, "WEEKS")) as TaskUpdateDecision.Accept).task.preferredWeekday)
        // The day after is a Wednesday: the pin would contradict the date, so it goes.
        assertNull((decideTaskUpdate(waterChange, LinkTaskUpdate(2, "W", nov10 + 1, 1, "WEEKS")) as TaskUpdateDecision.Accept).task.preferredWeekday)
        // No longer weekly: gone.
        assertNull((decideTaskUpdate(waterChange, LinkTaskUpdate(2, "W", nov10, 3, "DAYS")) as TaskUpdateDecision.Accept).task.preferredWeekday)
    }

    @Test fun aTaskCanBeMadeOneTimeOrKeepItsRepeatUntouched() {
        val once = decideTaskUpdate(waterChange, LinkTaskUpdate(2, "W", nov10, repeatInterval = 9, repeatUnit = "NONE")) as TaskUpdateDecision.Accept
        assertEquals(RepeatUnit.NONE, once.task.repeatUnit)
        assertEquals(1, once.task.repeatInterval)
        val kept = decideTaskUpdate(waterChange, LinkTaskUpdate(2, "Renamed", nov10 + 1, repeatInterval = 5, repeatUnit = "DAYS", keepRepeat = true)) as TaskUpdateDecision.Accept
        assertEquals(RepeatUnit.WEEKS, kept.task.repeatUnit)
        assertEquals(1, kept.task.repeatInterval)
        assertEquals("Renamed", kept.task.name)
    }

    @Test fun aTaskUpdateForATaskThePhoneNoLongerHasOrWithBadValuesIsRefused() {
        assertTrue(decideTaskUpdate(null, LinkTaskUpdate(99, "W", nov10)) is TaskUpdateDecision.Refuse)
        listOf(
            LinkTaskUpdate(2, "", nov10),
            LinkTaskUpdate(2, "A", 5),
            LinkTaskUpdate(2, "A", nov10, repeatUnit = "FORTNIGHTS"),
            LinkTaskUpdate(2, "A", nov10, repeatInterval = 0, repeatUnit = "DAYS"),
            LinkTaskUpdate(2, "A", nov10, repeatInterval = 1000, repeatUnit = "DAYS"),
        ).forEach { assertTrue("$it", decideTaskUpdate(waterChange, it) is TaskUpdateDecision.Refuse) }
    }

    @Test fun aTaskIsDeletedOnlyIfThePhoneStillHasIt() {
        assertEquals(waterChange, (decideTaskDelete(waterChange) as TaskDeleteDecision.Accept).task)
        assertTrue(decideTaskDelete(null) is TaskDeleteDecision.Refuse)
    }
}
