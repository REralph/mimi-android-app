package com.example.a2

import com.example.a2.care.CARE_DAY_STARTS_AT_HOUR
import com.example.a2.care.EveningKind
import com.example.a2.care.SeasonalUv
import com.example.a2.care.SkinCareLog
import com.example.a2.care.careDayOf
import com.example.a2.care.followCareDay
import com.example.a2.care.planRoutine
import com.example.a2.care.skinNote
import com.example.a2.care.skinNoteFor
import com.example.a2.care.WorkSchedule
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The day the Supplements and the Skin care call "today" (it begins at 03:00, so a late night is still the evening before) and what the small line over an evening on the Skin care card says (a rest day, and what went
 * on the evening before). Saturday 28 November 2026 is the day in these tests.
 */
class CareDayTest {
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 11, day, hour, minute)
    private fun nov(day: Int) = LocalDate.of(2026, 11, day)

    // ---- the care day ----

    @Test fun theCareDayBeginsAtThreeInTheMorning() {
        assertEquals(3, CARE_DAY_STARTS_AT_HOUR)
        assertEquals("03:00 is the new day", nov(28), careDayOf(at(28, 3, 0)))
        assertEquals("a minute before is still the evening before", nov(27), careDayOf(at(28, 2, 59)))
    }

    @Test fun fromMidnightUntilThreeItIsStillTheDayBefore() {
        assertEquals(nov(27), careDayOf(at(28, 0, 0)))
        assertEquals(nov(27), careDayOf(at(28, 0, 30)))
        assertEquals(nov(27), careDayOf(at(28, 1, 15)))
        assertEquals(nov(27), careDayOf(at(28, 2, 59)))
    }

    @Test fun theRestOfTheDayItIsTheSameDay() {
        assertEquals(nov(28), careDayOf(at(28, 3, 0)))
        assertEquals(nov(28), careDayOf(at(28, 9, 0)))
        assertEquals(nov(28), careDayOf(at(28, 17, 0)))
        assertEquals("the evening before midnight is still its own day", nov(28), careDayOf(at(28, 23, 59)))
    }

    @Test fun theDayBeforeIsFoundAcrossAMonthAndAYear() {
        assertEquals(LocalDate.of(2026, 10, 31), careDayOf(LocalDateTime.of(2026, 11, 1, 1, 0)))
        assertEquals(LocalDate.of(2026, 12, 31), careDayOf(LocalDateTime.of(2027, 1, 1, 0, 30)))
        assertEquals("a leap day", LocalDate.of(2028, 2, 29), careDayOf(LocalDateTime.of(2028, 3, 1, 2, 0)))
    }

    @Test fun theSelectedDayFollowsTheCareDayOnlyIfItWasTheOneSelected() {
        // At 03:00 the care day goes from Friday 27th to Saturday 28th.
        assertEquals("nobody picked another: it moves on", nov(28), followCareDay(selected = nov(27), was = nov(27), now = nov(28)))
        assertEquals("a day picked by hand stays", nov(20), followCareDay(selected = nov(20), was = nov(27), now = nov(28)))
        assertEquals("even the new day picked early stays", nov(28), followCareDay(selected = nov(28), was = nov(27), now = nov(28)))
    }

    // ---- the line over an evening ----

    @Test fun aRestDayAndWhatWentOnTheEveningBefore() {
        assertEquals("Rest day · day before: Vitamin C", skinNote(EveningKind.REST, EveningKind.BRIGHTEN, beforeSkipped = false))
        assertEquals("Rest day · day before: Findley glycolic", skinNote(EveningKind.REST, EveningKind.GLYCOLIC, beforeSkipped = false))
    }

    @Test fun anEveningWithAProductSaysWhatCameBeforeIt() {
        assertEquals("Day before: Niacinamide", skinNote(EveningKind.BRIGHTEN, EveningKind.CALM, beforeSkipped = false))
        assertEquals("Day before: rest", skinNote(EveningKind.GLYCOLIC, EveningKind.REST, beforeSkipped = false))
    }

    @Test fun anEveningNobodyTickedCountsAsARestNight() {
        // 2026-11-29: "I missed it — just change it into rest night automatically".
        assertEquals("Rest day · day before: rest", skinNote(EveningKind.REST, EveningKind.GLYCOLIC, beforeSkipped = true))
        assertEquals("Day before: rest", skinNote(EveningKind.CALM, EveningKind.TONER, beforeSkipped = true))
    }

    @Test fun inTheRealRoutineAnUntickedPastEveningIsARestDayAndTheNextOneSaysSo() {
        val today = nov(28)
        // Ticking has been going since the 21st and nothing was ticked: every evening from then until yesterday that the plan had something on is missed.
        val log = SkinCareLog()
        val routine = planRoutine(today, nov(20), 2, log, WorkSchedule.EMPTY, SeasonalUv, nov(21))
        val missed = routine.filter { it.missed }
        assertTrue("the plan had something on for some of those evenings", missed.isNotEmpty())
        missed.forEach { day ->
            assertTrue("${day.date}: " + skinNoteFor(day, routine, log), skinNoteFor(day, routine, log).startsWith("Rest day"))
            val next = routine.first { it.date == day.date.plusDays(1) }
            assertTrue("the evening after ${day.date} says it was a rest night: " + skinNoteFor(next, routine, log) + " (day.missed=${day.missed}, next=${next.date} ${next.eveningKind} missed=${next.missed})", skinNoteFor(next, routine, log).endsWith("ay before: rest"))
        }
    }

    @Test fun whenNothingIsKnownAboutTheEveningBeforeARestDayJustSaysSoAndAnyOtherSaysNothing() {
        assertEquals("Rest day", skinNote(EveningKind.REST, null, beforeSkipped = false))
        assertEquals("", skinNote(EveningKind.BRIGHTEN, null, beforeSkipped = false))
    }

    @Test fun theRealRoutineGivesEachEveningTheNoteOfItsOwnPlan() {
        val today = nov(28)
        val start = nov(20)
        val log = SkinCareLog()
        val routine = planRoutine(today, start, 2, log, WorkSchedule.EMPTY, SeasonalUv, null)
        val byDate = routine.associateBy { it.date }
        // Every evening after the first says what the one before it was — the same label the card shows for it.
        routine.filter { it.date.isAfter(start) }.forEach { day ->
            val before = byDate.getValue(day.date.minusDays(1))
            val expectedBefore = when (before.eveningKind) {
                EveningKind.REST -> "rest"
                else -> before.eveningKind.label
            }
            val note = skinNoteFor(day, routine, log)
            assertEquals("${day.date}: $note", expectedBefore, note.substringAfter("ay before: "))
            assertEquals("${day.date} is a rest day exactly when the note says so", day.eveningKind == EveningKind.REST, note.startsWith("Rest day"))
        }
        assertEquals("the first evening has nothing before it", if (byDate.getValue(start).eveningKind == EveningKind.REST) "Rest day" else "", skinNoteFor(byDate.getValue(start), routine, log))
    }

    @Test fun whatWasTickedIsWhatTheNextEveningRemembersNotWhatWasPlanned() {
        val today = nov(28)
        val start = nov(20)
        val plannedLog = SkinCareLog()
        val routine = planRoutine(today, start, 2, plannedLog, WorkSchedule.EMPTY, SeasonalUv, null)
        val target = routine.first { it.date == nov(26) }
        // The user chose Niacinamide on the 25th by hand and ticked it: the 26th's note must say that, whatever the plan first had for the 25th.
        val log = plannedLog.copy(eveningKinds = mapOf(nov(25) to EveningKind.CALM), eveningsDone = setOf(nov(25)))
        val note = skinNoteFor(target, routine, log)
        assertEquals(note, "Niacinamide", note.substringAfter("ay before: "))
    }

}
