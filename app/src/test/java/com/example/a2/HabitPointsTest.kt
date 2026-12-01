package com.example.a2

import com.example.a2.care.CareState
import com.example.a2.care.DoseState
import com.example.a2.care.VitaminState
import com.example.a2.vitality.BAD_HABIT_DAMAGE
import com.example.a2.vitality.BLUE_DAY_SCORE
import com.example.a2.vitality.DoseOutcome
import com.example.a2.vitality.HabitFacts
import com.example.a2.vitality.MAX_HABIT_POINTS
import com.example.a2.vitality.ScoreMove
import com.example.a2.vitality.VitalityRepository
import com.example.a2.vitality.VitalityState
import com.example.a2.vitality.VitalityStorage
import com.example.a2.vitality.coachLine
import com.example.a2.vitality.dayVitality
import com.example.a2.vitality.describeDay
import com.example.a2.vitality.habitPoints
import com.example.a2.vitality.habitPointsOf
import com.example.a2.vitality.scoreMove
import com.example.a2.vitality.vitalityRecord
import com.example.a2.vitality.weekTrend
import com.example.a2.vitality.withHabitPoints
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Good habits and bad habits are worth points on the phone too (2026-11-27), the same rules as the desktop: a bad habit costs what it is given (−15 usually), a good one earns what it is given (nothing until it is given some),
 * what the user gave is kept, and the day's score, its description and the record follow it. Also the week's trend and the coach line.
 */
class HabitPointsTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val yesterday = today.minusDays(1)

    private fun doses(taken: Int = 0, missed: Int = 0) = List(taken) { DoseOutcome("T$it", DoseState.TAKEN) } + List(missed) { DoseOutcome("M$it", DoseState.NOT_TAKEN) }

    private fun day(
        date: LocalDate = yesterday, taken: Int = 5, missed: Int = 5,
        bad: List<String> = emptyList(), good: List<String> = emptyList(), pts: Map<String, Int> = emptyMap(), gym: Boolean = false,
    ) = dayVitality(date, today, doses(taken, missed), bad, gym, goodHabits = good, habitPoints = pts)

    @Test fun aBadHabitCostsItsPointsAndAGoodOneEarnsThemAndZeroIsNotScored() {
        assertEquals(-BAD_HABIT_DAMAGE, habitPointsOf(bad = true, override = null))
        assertEquals(-5, habitPointsOf(true, 5))
        assertEquals(0, habitPointsOf(false, null))
        assertEquals(8, habitPointsOf(false, 8))
        assertEquals(0, habitPointsOf(true, 0))
        assertEquals(-MAX_HABIT_POINTS, habitPointsOf(true, 999))
        assertEquals(MAX_HABIT_POINTS, habitPointsOf(false, 999))
    }

    @Test fun theDaysScoreFollowsWhatTheHabitsAreWorth() {
        assertEquals(50, day().score)
        assertEquals(55, day(good = listOf("📖 Reading"), pts = mapOf("📖 Reading" to 5)).score)
        assertEquals(35, day(bad = listOf("🍕 Takeaway")).score)
        assertEquals(20, day(bad = listOf("🍕 Takeaway"), pts = mapOf("🍕 Takeaway" to -30)).score)
        assertEquals(48, day(bad = listOf("🍕 Takeaway"), good = listOf("📖 Reading"), pts = mapOf("🍕 Takeaway" to -12, "📖 Reading" to 10)).score)
        assertEquals(100, day(taken = 10, missed = 0, good = listOf("📖 Reading"), pts = mapOf("📖 Reading" to 20)).score)
        assertEquals(0, day(taken = 0, missed = 10, bad = listOf("🍕 Takeaway"), pts = mapOf("🍕 Takeaway" to -30)).score)
    }

    @Test fun aGoodHabitOnADayStillToComeIsNotCounted() {
        assertTrue(day(date = today.plusDays(2), taken = 0, missed = 0, good = listOf("📖 Reading"), pts = mapOf("📖 Reading" to 5)).goodHabits.isEmpty())
    }

    @Test fun theDaysDescriptionNamesEachHabitWithItsPoints() {
        assertTrue("Bad habits: 🍕 Takeaway (−$BAD_HABIT_DAMAGE each)" in describeDay(day(bad = listOf("🍕 Takeaway")), today))
        val custom = describeDay(day(bad = listOf("🍕 Takeaway", "🌙 Late night"), good = listOf("📖 Reading"), pts = mapOf("🍕 Takeaway" to -20, "🌙 Late night" to -5, "📖 Reading" to 7)), today)
        assertTrue("Bad habits: 🍕 Takeaway (−20), 🌙 Late night (−5)" in custom, custom.toString())
        assertTrue("Good habits: 📖 Reading (+7)" in custom, custom.toString())
    }

    // ---- what is kept ----

    private val streak = HabitFacts(1, isStreak = true, breaksStreakOfHabitId = null)
    private val takeaway = HabitFacts(3, isStreak = false, breaksStreakOfHabitId = 1)
    private val reading = HabitFacts(4, isStreak = false, breaksStreakOfHabitId = null)
    private val habits = listOf(streak, takeaway, reading)

    @Test fun thePointsGivenToAHabitAreKeptAndTheSignFollowsWhetherItIsBad() {
        var s = VitalityState()
        assertEquals(0, s.habitPoints(reading, habits), "a good habit starts unscored")
        assertEquals(-BAD_HABIT_DAMAGE, s.habitPoints(takeaway, habits), "a habit that breaks the streak starts at the usual cost")
        s = s.withHabitPoints(reading, 6, habits)
        assertEquals(6, s.habitPoints(reading, habits))
        s = s.withHabitPoints(takeaway, -25, habits)
        assertEquals(-25, s.habitPoints(takeaway, habits))
        s = s.withHabitPoints(reading, -4, habits)
        assertEquals(-4, s.habitPoints(reading, habits), "a negative number makes a good habit a bad one")
        s = s.withHabitPoints(reading, 3, habits)
        assertEquals(3, s.habitPoints(reading, habits), "and a positive one makes it good again")
        s = s.withHabitPoints(reading, 999, habits)
        assertEquals(MAX_HABIT_POINTS, s.habitPoints(reading, habits), "kept within the most")
        assertEquals(-25, s.habitPoints(takeaway, habits), "the others are untouched")
    }

    @Test fun theUsualValueTakesTheChoiceBackAndZeroLeavesTheHabitUnscoredWithoutChangingItsKind() {
        var s = VitalityState().withHabitPoints(takeaway, -9, habits)
        assertEquals(setOf(takeaway.id), s.habitSizes.keys)
        s = s.withHabitPoints(takeaway, -BAD_HABIT_DAMAGE, habits)
        assertTrue(s.habitSizes.isEmpty(), "back to the usual cost: nothing stored")
        s = s.withHabitPoints(takeaway, 0, habits)
        assertEquals(0, s.habitPoints(takeaway, habits))
        assertEquals(0, s.habitPoints(takeaway, habits) + 0, "0: not scored")
        s = s.withHabitPoints(takeaway, 1, habits)
        assertEquals(1, s.habitPoints(takeaway, habits), "+ from 0 makes a bad habit good")
        s = s.withHabitPoints(reading, 0, habits)
        assertNull(s.habitSizes[reading.id], "a good habit at 0 is the usual: nothing stored")
    }

    private class MemoryStorage(var text: String? = null) : VitalityStorage {
        override fun read() = text
        override fun write(text: String) { this.text = text }
    }

    @Test fun theRepositoryKeepsThemAndUseTheDefaultPutsEveryHabitBack() {
        val storage = MemoryStorage()
        val repository = VitalityRepository(storage)
        repository.change { it.withHabitPoints(reading, 6, habits).withHabitPoints(takeaway, -3, habits) }
        val again = VitalityRepository(storage).state.value
        assertEquals(6, again.habitPoints(reading, habits), "kept for next time")
        assertEquals(-3, again.habitPoints(takeaway, habits))
        repository.useDefaultBad()
        val back = VitalityRepository(storage).state.value
        assertEquals(0, back.habitPoints(reading, habits))
        assertEquals(-BAD_HABIT_DAMAGE, back.habitPoints(takeaway, habits))
    }

    // ---- the record ----

    private val care = CareState(vitamins = VitaminState(tickFrom = today.minusDays(8), trackedFrom = today.minusDays(8)))

    @Test fun aGoodHabitLoggedOnADayEarnsItsPointsInTheRecord() {
        val logged = today.minusDays(2)
        val days = vitalityRecord(
            today, care, emptySet(), emptyMap(), skinOn = { null }, chores = emptyMap(), bonusOn = { emptyList() },
            goodHabits = mapOf(logged to listOf("📖 Reading")), habitPoints = mapOf("📖 Reading" to 7),
        )
        val d = days.first { it.date == logged }
        assertEquals(listOf("📖 Reading"), d.goodHabits)
        assertEquals(7, d.habitPoints["📖 Reading"])
        assertTrue(days.first { it.date == today.minusDays(3) }.goodHabits.isEmpty(), "and only on that day")
    }

    @Test fun theCompanionCheersWhenTheScoreGoesUpDroopsWhenItGoesDownAndDoesNothingOtherwise() {
        assertEquals(ScoreMove.UP, scoreMove(50, 51))
        assertEquals(ScoreMove.DOWN, scoreMove(51, 50))
        assertEquals(ScoreMove.SAME, scoreMove(50, 50))
        assertEquals(ScoreMove.SAME, scoreMove(null, 80), "the first showing: nothing to compare with")
        assertEquals(ScoreMove.SAME, scoreMove(80, null))
    }

    // ---- the trend and the coach line ----

    private fun scored(back: Int, taken: Int, missed: Int) = dayVitality(today.minusDays(back.toLong()), today, doses(taken, missed), emptyList(), false)

    @Test fun theTrendIsHowMuchBetterOrWorseThisWeekScoredThanTheLastAndIsSilentWithoutEnoughDays() {
        assertEquals(40, weekTrend((13 downTo 0).map { back -> if (back < 7) scored(back, 9, 1) else scored(back, 5, 5) }))
        assertEquals(-40, weekTrend((13 downTo 0).map { back -> if (back < 7) scored(back, 5, 5) else scored(back, 9, 1) }))
        assertEquals(0, weekTrend((13 downTo 0).map { scored(it, 5, 5) }))
        assertNull(weekTrend((6 downTo 0).map { scored(it, 9, 1) }))
        assertNull(weekTrend((13 downTo 0).map { back -> if (back < 7) scored(back, 9, 1) else dayVitality(today.minusDays(back.toLong()), today, emptyList(), emptyList(), false) }))
    }

    @Test fun theCoachLineNamesTheBiggestDosesStillToTakeThenWhatHeldTheDayBack() {
        val pending = dayVitality(
            today, today, listOf(DoseOutcome("Creatine", DoseState.PLANNED), DoseOutcome("Zinc", DoseState.PLANNED), DoseOutcome("Amino acids", DoseState.PLANNED), DoseOutcome("D3", DoseState.TAKEN)),
            emptyList(), false, dosePoints = mapOf("Creatine" to 3, "Zinc" to 4, "Amino acids" to 2, "D3" to 5),
        )
        assertEquals("Next best: Zinc +4, Creatine +3 pts", coachLine(listOf(pending)))
        val allDoneBad = dayVitality(today, today, listOf(DoseOutcome("Zinc", DoseState.TAKEN)), listOf("🍕 Takeaway"), false, habitPoints = mapOf("🍕 Takeaway" to -20))
        assertEquals("Today's plan is done; a bad habit cost 20 points.", coachLine(listOf(allDoneBad)))
        val perfect = dayVitality(today, today, listOf(DoseOutcome("Zinc", DoseState.TAKEN)), emptyList(), false)
        assertEquals("Everything on today's plan is done — a blue day.", coachLine(listOf(perfect)))
        assertTrue((perfect.score ?: 0) >= BLUE_DAY_SCORE)
        assertEquals("Everything on today's plan is done.", coachLine(listOf(dayVitality(today, today, listOf(DoseOutcome("Zinc", DoseState.TAKEN), DoseOutcome("Creatine", DoseState.NOT_TAKEN)), emptyList(), false))))
        assertNull(coachLine(listOf(dayVitality(today, today, emptyList(), emptyList(), false))))
        assertNull(coachLine(emptyList()))
    }
}
