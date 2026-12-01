package com.example.a2

import com.example.a2.vitality.HabitFacts
import com.example.a2.vitality.MAX_BONUS_MONTHS
import com.example.a2.vitality.VitalityPeriod
import com.example.a2.vitality.VitalityRepository
import com.example.a2.vitality.VitalityState
import com.example.a2.vitality.VitalityStorage
import com.example.a2.vitality.badIds
import com.example.a2.vitality.doneNames
import com.example.a2.vitality.isDone
import com.example.a2.vitality.lastDone
import com.example.a2.vitality.openPeriod
import com.example.a2.vitality.starterBonus
import com.example.a2.vitality.toggled
import com.example.a2.vitality.withBad
import com.example.a2.vitality.withBonus
import com.example.a2.vitality.withEvery
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the phone's Vitality card keeps: which habits are bad, whether it is folded, and the bonus things (a massage, the sauna) with the days each was done. */
class VitalityRepositoryTest {
    private val today = LocalDate.of(2026, 11, 26)

    private class MemoryStorage(var text: String? = null) : VitalityStorage {
        override fun read() = text
        override fun write(text: String) { this.text = text }
    }

    private val habits = listOf(HabitFacts(1, isStreak = true, breaksStreakOfHabitId = null), HabitFacts(2, false, 1), HabitFacts(3, false, 1), HabitFacts(4, false, null))

    // ---- the bad habits ----

    @Test fun byDefaultTheBadHabitsAreTheOnesThatBreakTheStreakAndTheStreakHabitIsNeverBad() {
        assertEquals(setOf(2L, 3L), VitalityState().badIds(habits))
        assertEquals(setOf(4L), VitalityState().withBad(setOf(1, 4, 99)).badIds(habits), "the streak habit and an unknown id are ignored")
    }

    @Test fun onceTheUserChoosesTheirListIsTheListAndTheWayBackIsTheDefault() {
        val repository = VitalityRepository(MemoryStorage())
        repository.change { it.withBad(setOf(2L)) }
        assertEquals(setOf(2L), repository.state.value.badIds(habits))
        repository.useDefaultBad()
        assertEquals(setOf(2L, 3L), repository.state.value.badIds(habits))
    }

    // ---- the bonus things ----

    @Test fun theStarterBonusThingsAreAMassageEveryTwoMonthsAndTheSaunaWithNoScheduleDoneOnThe20th() {
        val starters = starterBonus(today)
        val massage = starters.first { it.id == "massage" }
        assertEquals(2, massage.everyMonths)
        assertEquals(today.toEpochDay(), massage.startedOn, "counted from the day it was put in, as nothing says when the last was")
        val sauna = starters.first { it.id == "sauna" }
        assertEquals(0, sauna.everyMonths, "no schedule: any day")
        assertEquals(LocalDate.of(2026, 11, 20), sauna.lastDone())
    }

    @Test fun theStartersAreOnlyPutInOnceSoTakingOneAwayKeepsItAway() {
        val storage = MemoryStorage()
        val first = VitalityRepository(storage).also { it.seedStarters(today) }
        assertEquals(listOf("massage", "sauna"), first.state.value.bonus.map { it.id })
        first.change { s -> s.copy(bonus = s.bonus.filterNot { it.id == "massage" }) }
        val again = VitalityRepository(storage).also { it.seedStarters(today.plusDays(9)) }
        assertEquals(listOf("sauna"), again.state.value.bonus.map { it.id }, "the massage is not put back")
    }

    @Test fun aBonusThingIsTickedOnAnyDayAndUntickedAgainAndKeptInOrder() {
        var s = VitalityState(bonus = starterBonus(today))
        s = s.toggled("sauna", today)
        assertTrue(s.bonus.first { it.id == "sauna" }.isDone(today))
        assertEquals(listOf("🧖 Sauna"), s.doneNames(today))
        s = s.toggled("sauna", today.minusDays(9))
        assertEquals(listOf(today.minusDays(9), LocalDate.of(2026, 11, 20), today).map { it.toEpochDay() }, s.bonus.first { it.id == "sauna" }.doneOn)
        s = s.toggled("sauna", today)
        assertFalse(s.bonus.first { it.id == "sauna" }.isDone(today), "pressed again it is taken back")
        assertTrue(s.doneNames(today).isEmpty())
    }

    @Test fun howOftenABonusThingComesRoundIsClampedAndAScheduleBegunNowCountsFromNow() {
        var s = VitalityState(bonus = starterBonus(today))
        assertEquals(3, s.withEvery("massage", 3, today).bonus.first { it.id == "massage" }.everyMonths)
        assertEquals(MAX_BONUS_MONTHS, s.withEvery("massage", 99, today).bonus.first { it.id == "massage" }.everyMonths)
        assertEquals(0, s.withEvery("massage", -4, today).bonus.first { it.id == "massage" }.everyMonths)
        s = s.withEvery("sauna", 1, today.plusDays(3))
        assertEquals(today.plusDays(3).toEpochDay(), s.bonus.first { it.id == "sauna" }.startedOn)
    }

    @Test fun anotherBonusThingIsAddedOnceWithAnEmoji() {
        var s = VitalityState()
        s = assertNotNull(s.withBonus("  Cold plunge ", "🧊"))
        assertNull(s.withBonus("cold PLUNGE", "🥶"), "the same name, whatever the capitals, is not added twice")
        assertNull(s.withBonus("   ", "🥶"), "and a blank name is not a thing")
        s = assertNotNull(s.withBonus("Walk", ""))
        assertEquals(listOf("🧊", "⭐"), s.bonus.map { it.emoji }, "an empty emoji becomes a star")
        assertEquals(listOf("Cold plunge", "Walk"), s.bonus.map { it.name })
        assertEquals(2, s.bonus.map { it.id }.toSet().size, "each has its own id")
    }

    // ---- kept for next time ----

    @Test fun everythingIsKeptForNextTimeAndAnUnreadableRecordJustStartsEmpty() {
        val storage = MemoryStorage()
        val first = VitalityRepository(storage)
        first.seedStarters(today)
        first.toggleCollapsed()
        first.change { it.toggled("massage", today.minusDays(2)).withBad(setOf(2L)) }
        val again = VitalityRepository(storage).state.value
        assertTrue(again.collapsed, "the fold is kept")
        assertEquals(listOf(today.minusDays(2).toEpochDay()), again.bonus.first { it.id == "massage" }.doneOn)
        assertEquals(setOf(2L), again.badIds(habits))
        assertEquals(VitalityState(), VitalityRepository(MemoryStorage("not json at all")).state.value)
    }

    @Test fun theStretchTheScoreIsReadOverIsKeptAndAnOldFileOrAnUnknownNameIsTheWeek() {
        val storage = MemoryStorage()
        assertEquals(VitalityPeriod.WEEK, VitalityState().openPeriod(), "the week until chosen")
        VitalityRepository(storage).choosePeriod(VitalityPeriod.THREE_MONTHS)
        assertEquals(VitalityPeriod.THREE_MONTHS, VitalityRepository(storage).state.value.openPeriod(), "kept for next time")
        VitalityRepository(storage).choosePeriod(VitalityPeriod.ALL)
        assertEquals(VitalityPeriod.ALL, VitalityRepository(storage).state.value.openPeriod(), "and changed again")
        storage.text = storage.text!!.replace("ALL", "FORTNIGHT")
        assertEquals(VitalityPeriod.WEEK, VitalityRepository(storage).state.value.openPeriod(), "a name it doesn't know is the week")
        assertEquals(VitalityPeriod.WEEK, VitalityRepository(MemoryStorage("""{"collapsed":true}""")).state.value.openPeriod(), "a file from before the stretches opens on the week")
    }

    @Test fun choosingAStretchLeavesTheRestOfTheSettingsAlone() {
        val storage = MemoryStorage()
        val repository = VitalityRepository(storage)
        repository.seedStarters(today)
        val before = repository.state.value
        repository.choosePeriod(VitalityPeriod.MONTH)
        assertEquals(before.copy(period = VitalityPeriod.MONTH.name), repository.state.value)
    }

    @Test fun aChangeThatChangesNothingWritesNothing() {
        val storage = MemoryStorage()
        val repository = VitalityRepository(storage)
        repository.change { it }
        assertNull(storage.text)
    }
}
