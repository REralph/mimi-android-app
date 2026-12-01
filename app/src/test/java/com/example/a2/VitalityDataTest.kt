package com.example.a2

import com.example.a2.care.CareState
import com.example.a2.care.DoseState
import com.example.a2.care.SeasonalUv
import com.example.a2.care.SkinState
import com.example.a2.care.SkinCareLog
import com.example.a2.care.VitaminState
import com.example.a2.care.WorkSchedule
import com.example.a2.care.planRoutine
import com.example.a2.data.CalendarEvent
import com.example.a2.data.CustomHabit
import com.example.a2.data.NO_TIME_MINUTE
import com.example.a2.data.RecurringTask
import com.example.a2.data.RepeatUnit
import com.example.a2.ui.calendar.UpcomingHistoryEntry
import com.example.a2.ui.calendar.UpcomingItem
import com.example.a2.ui.calendar.bonusNeeds
import com.example.a2.ui.calendar.bonusViews
import com.example.a2.ui.calendar.recordWindowDays
import com.example.a2.vitality.BONUS_POINTS
import com.example.a2.vitality.ChoreOutcome
import com.example.a2.vitality.ChoreState
import com.example.a2.vitality.FREE_MISSES
import com.example.a2.vitality.SCORE_MAX_DAYS
import com.example.a2.vitality.HabitFacts
import com.example.a2.vitality.SKIN_KEY
import com.example.a2.vitality.VITALITY_DAYS
import com.example.a2.vitality.VitalityState
import com.example.a2.vitality.badHabitDays
import com.example.a2.vitality.choresRecord
import com.example.a2.vitality.facts
import com.example.a2.vitality.recurringNeeds
import com.example.a2.vitality.skinStateOn
import com.example.a2.vitality.starterBonus
import com.example.a2.vitality.toggled
import com.example.a2.vitality.vitalityRecord
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the phone's Vitality card gets its 60 days from: the care record, the gym, the logged habits, the history of the repeating things ticked off and the Tasks list. */
class VitalityDataTest {
    private val today = LocalDate.of(2026, 11, 26)

    private fun habit(id: Long, name: String, emoji: String = "🍕", streak: Boolean = false, breaks: Long? = null) =
        CustomHabit(id = id, emoji = emoji, name = name, nickname = name, colorArgb = 0, isStreakHabit = streak, breaksStreakOfHabitId = breaks)

    private fun task(name: String, due: LocalDate, unit: RepeatUnit = RepeatUnit.WEEKS) = RecurringTask(
        id = name.hashCode().toLong(), name = name, startDateEpochDay = due.toEpochDay(), nextDueDateEpochDay = due.toEpochDay(), repeatInterval = 1, repeatUnit = unit,
    )

    private fun event(title: String, date: LocalDate, every: Int? = null) = CalendarEvent(
        id = title.hashCode().toLong(), title = title, dateEpochDay = date.toEpochDay(), startMinuteOfDay = NO_TIME_MINUTE, repeatIntervalDays = every,
    )

    private fun entry(title: String, due: LocalDate, done: LocalDate, label: String? = "Every week") =
        UpcomingHistoryEntry("e-$title-$done", "task-$title", title, done, NO_TIME_MINUTE, due, label)

    // ---- the bad habits ----

    @Test fun theBadHabitsLoggedOnEachDayAreNamedWithTheirEmoji() {
        val habits = listOf(habit(1, "Streak", "🔥", streak = true), habit(2, "Takeaway", "🍕", breaks = 1), habit(3, "Gym", "🏋", breaks = null))
        val recorded = mapOf(2L to listOf(today.minusDays(1), today.minusDays(70)), 3L to listOf(today))
        val days = badHabitDays(habits, recorded, setOf(2L), today)
        assertEquals(mapOf(today.minusDays(1) to listOf("🍕 Takeaway")), days, "only the bad habit, only inside the 60 days")
        assertEquals(listOf(HabitFacts(2, false, 1, "Takeaway")), listOf(habits[1]).facts(), "the facts carry the habit's name (the first guess at good and bad is made from it)")
    }

    // ---- the evening's skin care ----

    @Test fun theSkinCareEveningIsDoneNotDoneStillToDoOrNotOnAtAll() {
        val start = today.minusDays(14)
        val confirm = today.minusDays(9)
        val first = planRoutine(today, start, 0, SkinCareLog(), WorkSchedule.EMPTY, SeasonalUv, confirm).first { !it.restTonight && !it.date.isBefore(confirm) && it.date.isBefore(today) }.date
        val log = SkinCareLog(eveningsDone = setOf(first))
        val plan = planRoutine(today, start, 0, log, WorkSchedule.EMPTY, SeasonalUv, confirm).associateBy { it.date }
        fun state(date: LocalDate) = skinStateOn(date, today, confirm, plan, log.eveningsDone)
        assertEquals(DoseState.TAKEN, state(first))
        val notDone = plan.values.first { !it.restTonight && it.date != first && !it.date.isBefore(confirm) && it.date.isBefore(today) }.date
        assertEquals(DoseState.NOT_TAKEN, state(notDone))
        assertNull(state(confirm.minusDays(1)), "before confirming began")
        assertNull(state(today.plusDays(1)), "a night still to come")
        assertNull(skinStateOn(first, today, null, plan, log.eveningsDone), "confirming never began")
        plan.values.firstOrNull { it.restTonight && !it.date.isBefore(confirm) && it.date.isBefore(today) }?.let { assertNull(state(it.date), "a rest night has nothing to confirm") }
    }

    // ---- the repeating things ----

    @Test fun aTickMadeLateAndAThingThatWentOverdueBothShowOnTheirDays() {
        val items = listOf(UpcomingItem.TaskItem(task("10% Water Change", today.minusDays(10))), UpcomingItem.EventItem(event("Passport", today.minusDays(3))))
        val history = listOf(
            entry("Haircut", due = today.minusDays(30), done = today.minusDays(28), label = "Every 14 days"), // two days late
            entry("Bed sheets", due = today.minusDays(5), done = today.minusDays(5)), // on time
            entry("Dentist", due = today.minusDays(4), done = today.minusDays(3), label = "One-time"), // a one-off: not counted
        )
        val byDay = choresRecord(today, items, history)
        assertEquals(listOf(ChoreOutcome("Haircut", ChoreState.LATE, 2)), byDay[today.minusDays(28)])
        assertEquals(listOf(ChoreOutcome("Bed sheets", ChoreState.ON_TIME)), byDay[today.minusDays(5)])
        assertEquals(listOf(ChoreOutcome("10% Water Change", ChoreState.MISSED)), byDay[today.minusDays(9)], "charged on the day after it was due")
        assertTrue(byDay.values.flatten().none { it.name == "Dentist" || it.name == "Passport" }, "a one-off isn't a repeating thing")
        assertEquals(3, byDay.values.flatten().size)
    }

    @Test fun theRepeatingThingsOnTheTasksListBecomeNeedsWithTheirOverdueDays() {
        val items = listOf(
            UpcomingItem.TaskItem(task("10% Water Change", today.minusDays(44))),
            UpcomingItem.TaskItem(task("Bins", today.plusDays(2))),
            UpcomingItem.EventItem(event("Passport", today.plusDays(40))),
        )
        val needs = recurringNeeds(items, today)
        assertEquals(listOf("10% Water Change", "Bins"), needs.map { it.title }, "the one-off is not a need")
        assertTrue(needs[0].overdue)
        assertEquals("44 days overdue", needs[0].label)
        assertFalse(needs[1].overdue)
        assertEquals("in 2 days", needs[1].label)
    }

    // ---- the whole record ----

    private val care = CareState(vitamins = VitaminState(tickFrom = LocalDate.of(2026, 11, 10), trackedFrom = LocalDate.of(2026, 11, 10)))

    @Test fun theRecordHasSixtyDaysEndingTodayAndCarriesEveryPartIntoItsDay() {
        val days = vitalityRecord(
            today, care, trainedDays = setOf(today.minusDays(1)), badHabits = mapOf(today.minusDays(2) to listOf("🍕 Takeaway")),
            skinOn = { date -> if (date == today.minusDays(3)) DoseState.NOT_TAKEN else null },
            chores = mapOf(today.minusDays(4) to listOf(ChoreOutcome("Haircut", ChoreState.ON_TIME))),
            bonusOn = { date -> if (date == today.minusDays(5)) listOf("🧖 Sauna") else emptyList() },
        )
        assertEquals(VITALITY_DAYS, days.size)
        assertEquals(today, days.last().date)
        assertEquals(today.minusDays(59), days.first().date)
        assertTrue(days.first { it.date == today.minusDays(1) }.gym)
        assertEquals(listOf("🍕 Takeaway"), days.first { it.date == today.minusDays(2) }.badHabits)
        assertEquals(DoseState.NOT_TAKEN, days.first { it.date == today.minusDays(3) }.skin)
        assertEquals(listOf(ChoreOutcome("Haircut", ChoreState.ON_TIME)), days.first { it.date == today.minusDays(4) }.chores)
        assertEquals(listOf("🧖 Sauna"), days.first { it.date == today.minusDays(5) }.bonus)
        assertFalse(days.first { it.date == today.minusDays(40) }.hasRecord, "before ticking began the doses were only presumed: no record")
        assertTrue(days.first { it.date == today.minusDays(6) }.hasRecord, "from the day ticking began, an unticked day is a missed one")
    }

    @Test fun theAllowanceForgivesTheFirstFreeMissesOfEachThing() {
        val days = vitalityRecord(
            today, care, emptySet(), emptyMap(),
            skinOn = { date -> if (date.isBefore(today) && date.isAfter(today.minusDays(6))) DoseState.NOT_TAKEN else null },
            chores = emptyMap(), bonusOn = { emptyList() },
        )
        val skinMisses = days.filter { it.skin == DoseState.NOT_TAKEN }
        assertEquals(5, skinMisses.size)
        assertEquals(List(FREE_MISSES) { true } + List(skinMisses.size - FREE_MISSES) { false }, skinMisses.map { SKIN_KEY in it.excused })
    }

    // ---- the long record (2026-11-30): the score counts every day since ticking began, so the record can be longer than the 60 squares ----

    @Test fun theRecordGoesBackAsFarAsItIsAskedToAndItsLastSixtyDaysAreTheUsualRecord() {
        fun record(windowDays: Int? = null) = if (windowDays == null) vitalityRecord(today, care, emptySet(), emptyMap(), skinOn = { null }, chores = emptyMap(), bonusOn = { emptyList() })
        else vitalityRecord(today, care, emptySet(), emptyMap(), skinOn = { null }, chores = emptyMap(), bonusOn = { emptyList() }, windowDays = windowDays)
        val long = record(200)
        assertEquals(200, long.size)
        assertEquals(today, long.last().date)
        assertEquals(today.minusDays(199), long.first().date)
        assertEquals(record().map { it.date to it.score }, long.takeLast(VITALITY_DAYS).map { it.date to it.score }, "the last 60 days are the record the squares use")
    }

    @Test fun theHabitsAndTheRepeatingThingsReachBackAsFarToo() {
        val habits = listOf(habit(1, "Streak", "🔥", streak = true), habit(2, "Takeaway", "🍕", breaks = 1))
        val old = today.minusDays(100)
        val recorded = mapOf(2L to listOf(old, today.minusDays(1)))
        assertEquals(mapOf(today.minusDays(1) to listOf("🍕 Takeaway")), badHabitDays(habits, recorded, setOf(2L), today), "the usual 60 days: the old one is out")
        assertEquals(mapOf(old to listOf("🍕 Takeaway"), today.minusDays(1) to listOf("🍕 Takeaway")), badHabitDays(habits, recorded, setOf(2L), today, windowDays = 120))
        val history = listOf(entry("Bed sheets", due = old, done = old))
        assertTrue(choresRecord(today, emptyList(), history).isEmpty(), "outside the 60 days")
        assertEquals(listOf(ChoreOutcome("Bed sheets", ChoreState.ON_TIME)), choresRecord(today, emptyList(), history, windowDays = 120)[old])
    }

    @Test fun theRecordReachesBackToWhenTickingBeganAtLeastTheSquaresAndAtMostTheLimit() {
        assertEquals(VITALITY_DAYS, recordWindowDays(today, CareState()), "nothing ticked yet: the 60 of the squares")
        fun since(days: Long) = recordWindowDays(today, CareState(vitamins = VitaminState(tickFrom = today.minusDays(days))))
        assertEquals(VITALITY_DAYS, since(10))
        assertEquals(101, since(100), "ticking began 100 days ago: today and the 100 before it")
        assertEquals(SCORE_MAX_DAYS, since(5000))
        val skinFirst = CareState(skin = SkinState(confirmFrom = today.minusDays(150)), vitamins = VitaminState(tickFrom = today.minusDays(20)))
        assertEquals(151, recordWindowDays(today, skinFirst), "whichever began first")
    }

    // ---- the bonus buttons and needs ----

    @Test fun theBonusButtonsSayWhenTheLastOneWasAndWhenTheNextIsDue() {
        val s = VitalityState(bonus = starterBonus(today)).toggled("massage", today.minusDays(10))
        val views = bonusViews(s, doneDay = today, today = today)
        assertEquals(listOf("massage", "sauna"), views.map { it.id })
        assertEquals("Massage — last done 10 days ago · next in 7 weeks · +$BONUS_POINTS", views[0].tip)
        assertEquals("Sauna — last done 6 days ago · next any day · +$BONUS_POINTS", views[1].tip)
        assertFalse(views[0].done, "lit only for the day the tick goes to")
        assertTrue(bonusViews(s, doneDay = today.minusDays(10), today = today)[0].done)
        assertEquals(listOf<Long?>(51L, null), bonusNeeds(s, today).map { it.daysAway })
    }

    @Test fun eachDayCarriesWhatTheCardGaveItsDosesAsPoints() {
        val days = vitalityRecord(today, care, emptySet(), emptyMap(), skinOn = { null }, chores = emptyMap(), bonusOn = { emptyList() }, pointsOf = { name -> name.length })
        val withDoses = days.filter { it.due > 0 }
        assertTrue(withDoses.isNotEmpty(), "the days from when ticking began have doses")
        withDoses.forEach { day ->
            val names = (day.taken + day.missed + day.pending).toSet()
            assertEquals(names, day.dosePoints.keys, "every dose of ${day.date} has its points")
            day.dosePoints.forEach { (name, points) -> assertEquals(name.length, points, "$name on ${day.date}") }
        }
    }
}
