package com.example.a2

import com.example.a2.vitality.BONUS_LEAD_DAYS
import com.example.a2.vitality.BONUS_POINTS
import com.example.a2.vitality.BonusNeed
import com.example.a2.vitality.DoseOutcome
import com.example.a2.care.DoseState
import com.example.a2.vitality.NeedKind
import com.example.a2.vitality.RecurringNeed
import com.example.a2.vitality.bonusNextDue
import com.example.a2.vitality.bonusWhen
import com.example.a2.vitality.bonusWhenIn
import com.example.a2.vitality.dayVitality
import com.example.a2.vitality.describeDay
import com.example.a2.vitality.neededNow
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The bonus things (a massage, the sauna) and the "What's needed" list on the Vitality card. */
class VitalityBonusLogicTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val yesterday = today.minusDays(1)

    // ---- the points ----

    private fun day(date: LocalDate = yesterday, taken: Int = 0, missed: Int = 0, bonus: List<String> = emptyList(), gym: Boolean = false, bad: List<String> = emptyList()) =
        dayVitality(
            date, today,
            List(taken) { DoseOutcome("T$it", DoseState.TAKEN) } + List(missed) { DoseOutcome("M$it", DoseState.NOT_TAKEN) },
            bad, gym, bonus = bonus,
        )

    @Test fun eachBonusThingDoneAddsTenPointsToTheDay() {
        assertEquals(day(taken = 1, missed = 1).score!! + BONUS_POINTS, day(taken = 1, missed = 1, bonus = listOf("🧖 Sauna")).score)
        assertEquals(10, BONUS_POINTS)
    }

    @Test fun aBonusThingMakesUpForAMissAndTwoOfThemForMore() {
        assertEquals(50, day(taken = 1, missed = 1).score)
        assertEquals(60, day(taken = 1, missed = 1, bonus = listOf("🧖 Sauna")).score)
        assertEquals(70, day(taken = 1, missed = 1, bonus = listOf("🧖 Sauna", "💆 Massage")).score)
    }

    @Test fun theScoreNeverGoesAboveAHundredWhateverTheBonusAndTheGym() {
        assertEquals(100, day(taken = 4, bonus = listOf("🧖 Sauna", "💆 Massage"), gym = true).score)
    }

    @Test fun theBonusAddsToTheGymAndTheBadHabitsTakeAway() {
        val d = day(taken = 1, missed = 1, bonus = listOf("🧖 Sauna"), gym = true, bad = listOf("🍕 Takeaway"))
        assertEquals(50 - 15 + 10 + 10, d.score)
    }

    @Test fun aBonusThingDoesNotGiveADayARecordOfItsOwn() {
        val d = dayVitality(yesterday, today, emptyList(), emptyList(), false, bonus = listOf("🧖 Sauna"))
        assertFalse(d.hasRecord, "nothing was required that day, so there is nothing to score")
        assertNull(d.score)
        assertEquals(listOf("Tue 24 Nov", "No record for this day.", "⭐ 🧖 Sauna done"), describeDay(d, today), "but the day still says it was done")
    }

    @Test fun aBonusThingDoneOnADayStillToComeDoesNotCount() {
        val d = dayVitality(today.plusDays(2), today, emptyList(), emptyList(), false, bonus = listOf("🧖 Sauna"))
        assertTrue(d.bonus.isEmpty())
    }

    @Test fun theDayDetailListsEachBonusThingWithItsPoints() {
        val lines = describeDay(day(taken = 2, bonus = listOf("🧖 Sauna", "💆 Massage")), today)
        assertTrue(lines.contains("⭐ 🧖 Sauna · bonus +$BONUS_POINTS"), lines.toString())
        assertTrue(lines.contains("⭐ 💆 Massage · bonus +$BONUS_POINTS"), lines.toString())
    }

    // ---- when a bonus thing is next due ----

    @Test fun aScheduledBonusThingIsNextDueThatManyMonthsAfterItWasLastDoneOrAfterTheScheduleBegan() {
        assertEquals(LocalDate.of(2027, 1, 25), bonusNextDue(2, null, today, today), "never done: counted from when the schedule began")
        assertEquals(LocalDate.of(2027, 2, 10), bonusNextDue(2, LocalDate.of(2026, 12, 10), today, today), "done: counted from the day it was done")
        assertEquals(LocalDate.of(2027, 1, 25), bonusNextDue(2, null, null, today), "no start either: from today")
        assertNull(bonusNextDue(0, today, today, today), "no schedule: never due")
    }

    @Test fun whenABonusThingIsDueIsSaidInWords() {
        assertEquals("any day", bonusWhenIn(null))
        assertEquals("due now", bonusWhenIn(0))
        assertEquals("due now", bonusWhenIn(-12))
        assertEquals("tomorrow", bonusWhenIn(1))
        assertEquals("in 9 days", bonusWhenIn(9))
        assertEquals("in 5 weeks", bonusWhenIn(35))
        assertEquals("in 2 months", bonusWhenIn(70))
        assertEquals("in 5 weeks", bonusWhen(today.plusDays(35), today))
        assertEquals("any day", bonusWhen(null, today))
    }

    // ---- what is needed ----

    private fun todayWith(pending: Int = 0, skinTonight: Boolean = false) =
        dayVitality(
            today, today, List(pending) { DoseOutcome("V$it", DoseState.PLANNED) } + listOf(DoseOutcome("Done", DoseState.TAKEN)), emptyList(), false,
            skin = if (skinTonight) DoseState.PLANNED else null,
        )

    @Test fun theNeededListPutsTheOverdueThingsFirstThenVitaminsSkinCareAndWhatIsComing() {
        val needs = neededNow(
            todayWith(pending = 2, skinTonight = true),
            listOf(RecurringNeed("Haircut", "in 3 days", false, 3), RecurringNeed("10% Water Change", "44 days overdue", true, -44), RecurringNeed("Bed sheets", "1 day overdue", true, -1)),
            emptyList(),
        )
        assertEquals(
            listOf("🔁 10% Water Change — 44 days overdue", "🔁 Bed sheets — 1 day overdue", "💊 2 to take today: V0, V1", "🧴 Skin care tonight", "🔁 Haircut — in 3 days"),
            needs.map { it.text },
        )
        assertEquals(listOf(true, true, false, false, false), needs.map { it.urgent }, "only the overdue ones are urgent")
    }

    @Test fun manyVitaminsToTakeAreNamedAFewAtATime() {
        val text = neededNow(todayWith(pending = 6), emptyList(), emptyList()).single().text
        assertEquals("💊 6 to take today: V0, V1, V2 +3 more", text)
    }

    @Test fun theNeededListIsEmptyWhenThereIsNothingToDo() {
        assertTrue(neededNow(todayWith(), emptyList(), emptyList()).isEmpty())
        assertTrue(neededNow(null, emptyList(), emptyList()).isEmpty())
    }


}
