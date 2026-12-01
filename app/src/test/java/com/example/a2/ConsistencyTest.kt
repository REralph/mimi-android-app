package com.example.a2

import com.example.a2.care.DoseState
import com.example.a2.vitality.CHORE_POINTS
import com.example.a2.vitality.CONSISTENCY_DAYS_BEFORE
import com.example.a2.vitality.STREAK_CAP_DAYS
import com.example.a2.vitality.STREAK_STEP_POINTS
import com.example.a2.vitality.consistencyCap
import com.example.a2.vitality.streakPointsByDay
import com.example.a2.vitality.streakPointsOn
import com.example.a2.vitality.streakRun
import com.example.a2.vitality.ChoreDone
import com.example.a2.vitality.DoseOutcome
import com.example.a2.vitality.GYM_POWER_UP
import com.example.a2.vitality.ScoredHabit
import com.example.a2.vitality.VITALITY_DAYS
import com.example.a2.vitality.choreBonusByDay
import com.example.a2.vitality.chorePoints
import com.example.a2.vitality.chorePointsNow
import com.example.a2.vitality.consistencyMultiplier
import com.example.a2.vitality.dayVitality
import com.example.a2.vitality.describeDay
import com.example.a2.vitality.escalated
import com.example.a2.vitality.gymPointsOn
import com.example.a2.vitality.habitPointsByDay
import com.example.a2.vitality.habitPointsOn
import com.example.a2.vitality.onTimeStreak
import com.example.a2.vitality.timesBefore
import com.example.a2.vitality.vitalityRecord
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Consistency counts (2026-11-27; the climb is x1, x2, x3 since 2026-12-01): the more often something was done in the week before, the more it is worth — and the more a bad habit costs. The first time is worth its usual points,
 * the second twice that, the third three times, up to a ceiling that depends on how big the thing is (x3, or x4 from 12 points and x5 from 20). The same for a gym day, and for a repeating thing done on time run after run.
 */
class ConsistencyTest {
    private val today = LocalDate.of(2026, 11, 27)
    private fun day(back: Int) = today.minusDays(back.toLong())

    @Test fun theStepsAreOnceThenTwiceThenThreeTimesUpToACeilingThatDependsOnTheSizeOfTheThing() {
        assertEquals(1, consistencyMultiplier(0))
        assertEquals(2, consistencyMultiplier(1))
        assertEquals(3, consistencyMultiplier(2))
        assertEquals(3, consistencyMultiplier(40), "a small thing stops climbing at three times")
        assertEquals(1, consistencyMultiplier(-1), "and never goes below the usual")
        assertEquals(5, consistencyMultiplier(40, cap = 5))
        assertEquals(3, consistencyCap(11))
        assertEquals(4, consistencyCap(12))
        assertEquals(4, consistencyCap(-15), "a bad habit that costs 15 climbs to four times")
        assertEquals(5, consistencyCap(20))
        assertEquals(5, consistencyCap(-30))
    }

    @Test fun onlyTheSixDaysBeforeADayCountAndTheDayItselfDoesNot() {
        assertEquals(6, CONSISTENCY_DAYS_BEFORE)
        val done = listOf(day(0), day(1), day(6), day(7), day(20))
        assertEquals(2, timesBefore(day(0), done), "yesterday and six days back: the 7th day back is out, and today itself is not counted")
        assertEquals(0, timesBefore(day(20), done), "nothing before the oldest")
        assertEquals(1, timesBefore(day(7), listOf(day(8), day(14))), "only the one 6 days before it")
    }

    @Test fun aGoodThingClimbsAndABadOneFallsByTheSameSteps() {
        assertEquals(listOf(10, 20, 30, 30), (0..3).map { escalated(10, it) })
        assertEquals(listOf(-15, -30, -45, -60), (0..3).map { escalated(-15, it) })
        assertEquals(30, escalated(10, 9))
        assertEquals(-60, escalated(-15, 9))
        assertEquals(listOf(25, 50, 75, 100, 125, 125), (0..5).map { escalated(25, it) }, "a thing worth 25 climbs as far as five times")
    }

    @Test fun nothingScoredStaysNothingAndTheSameSizeEitherWay() {
        assertEquals(0, escalated(0, 3))
        assertEquals(10, escalated(5, 1))
        assertEquals(-10, escalated(-5, 1), "the same size either way")
    }

    @Test fun eachDayOfARunOfBadHabitsCostsMoreThanTheDayBefore() {
        val sweets = ScoredHabit(4, "🍬 Sweets", -15)
        val run = (5 downTo 0).map { day(it) }
        val points = habitPointsByDay(listOf(sweets), mapOf(4L to run), today)
        assertEquals(listOf(-15, -30, -45, -60, -60, -60), run.map { points.getValue(it).getValue("🍬 Sweets") })
    }

    @Test fun aHabitDoneOnceAWeekNeverClimbs() {
        val doomscrolling = ScoredHabit(3, "📱 Doomscrolling", -15)
        val weekly = listOf(day(14), day(7), day(0))
        val points = habitPointsByDay(listOf(doomscrolling), mapOf(3L to weekly), today)
        assertEquals(listOf(-15, -15, -15), weekly.map { points.getValue(it).getValue("📱 Doomscrolling") }, "seven days apart is not within the week")
    }

    @Test fun theRecordOnlyHoldsTheLastSixtyDaysButCountsTheDaysBeforeThem() {
        val gym = ScoredHabit(6, "🏋️ Gym", 10)
        val old = day(VITALITY_DAYS - 1)
        val logged = listOf(old.minusDays(1), old.minusDays(2), old)
        val points = habitPointsByDay(listOf(gym), mapOf(6L to logged), today)
        assertEquals(setOf(old), points.keys, "only the oldest day of the record is in it")
        assertEquals(30, points.getValue(old).getValue("🏋️ Gym"), "but the two days before it were counted: the third time in the week")
    }

    @Test fun aLongerRecordHoldsTheOlderDaysAndTheirFiguresAreTheSame() {
        val gym = ScoredHabit(6, "🏋️ Gym", 10)
        val logged = listOf(day(100), day(99), day(98), day(0))
        val usual = habitPointsByDay(listOf(gym), mapOf(6L to logged), today)
        val long = habitPointsByDay(listOf(gym), mapOf(6L to logged), today, windowDays = 120)
        assertEquals(setOf(day(0)), usual.keys, "the usual 60: only the recent one")
        assertEquals(setOf(day(100), day(99), day(98), day(0)), long.keys)
        assertEquals(listOf(10, 20, 30), listOf(day(100), day(99), day(98)).map { long.getValue(it).getValue("🏋️ Gym") }, "the third time in the week, as it was then")
        assertEquals(usual.getValue(day(0)), long.getValue(day(0)), "a day inside both is the same in both")
    }

    @Test fun aHabitThatIsNotScoredHasNoFigure() {
        val points = habitPointsByDay(listOf(ScoredHabit(9, "📖 Reading", 0)), mapOf(9L to listOf(day(0))), today)
        assertTrue(points.isEmpty())
    }

    @Test fun theButtonShowsWhatTheDayWillBeWorth() {
        val sweets = ScoredHabit(4, "🍬 Sweets", -15)
        val logged = listOf(day(1), day(2), day(3))
        assertEquals(-60, habitPointsOn(sweets, today, logged), "the fourth time in the week, whether or not it is logged on the day yet")
        assertEquals(-60, habitPointsOn(sweets, today, logged + today), "and the same once it is logged")
        assertEquals(-15, habitPointsOn(sweets, day(10), logged), "a day further back counts its own week")
    }

    @Test fun aGymDayClimbsWithTheGymDaysOfTheWeekBefore() {
        assertEquals(GYM_POWER_UP, gymPointsOn(today, emptyList()))
        assertEquals(20, gymPointsOn(today, listOf(day(2))))
        assertEquals(30, gymPointsOn(today, listOf(day(1), day(3))))
        assertEquals(30, gymPointsOn(today, listOf(day(1), day(2), day(3), day(4))), "and it stops at three times")
        assertEquals(GYM_POWER_UP, gymPointsOn(today, listOf(day(8))), "a session over a week ago doesn't count")
    }

    // ---- Streak (2026-12-01): the points grow the longer the run goes on ----

    @Test fun eachStreakDayInARunIsWorthTwoMoreUpToTheFifthAndThenItStaysThere() {
        assertEquals(2, STREAK_STEP_POINTS)
        assertEquals(5, STREAK_CAP_DAYS)
        assertEquals(listOf(0, 2, 4, 6, 8, 10, 10, 10), (0..7).map { streakPointsOn(it) })
    }

    @Test fun aRunIsTheStreakDaysInARowEndingOnTheDayAndABreakStartsItAgain() {
        val streak = setOf(day(6), day(5), day(4), day(2), day(1), day(0))
        assertEquals(3, streakRun(day(4), streak))
        assertEquals(0, streakRun(day(3), streak), "a day that is not Streak has no run")
        assertEquals(3, streakRun(day(0), streak), "the break on day 3 started it again")
        val points = streakPointsByDay(streak, today)
        assertEquals(listOf(2, 4, 6, 2, 4, 6), listOf(day(6), day(5), day(4), day(2), day(1), day(0)).map { points.getValue(it) })
        assertTrue(day(3) !in points)
    }

    @Test fun theStreakPointsOnlyCoverTheWindowButCountTheDaysBeforeIt() {
        val streak = (0..9).map { day(it) }.toSet()
        val short = streakPointsByDay(streak, today, windowDays = 3)
        assertEquals(setOf(day(0), day(1), day(2)), short.keys)
        assertEquals(10, short.getValue(day(0)), "the tenth day of the run, though only three days are in the window")
    }

    // ---- the repeating things ----

    @Test fun aRepeatingThingDoneOnTimeClimbsRunAfterRunAndLateStartsOver() {
        assertEquals(CHORE_POINTS, chorePoints(onTime = true, streak = 0))
        assertEquals(12, chorePoints(onTime = true, streak = 1))
        assertEquals(18, chorePoints(onTime = true, streak = 2))
        assertEquals(18, chorePoints(onTime = true, streak = 3))
        assertEquals(3, chorePoints(onTime = false, streak = 3), "late is half the usual and doesn't climb")
    }

    @Test fun theStreakIsTheOnTimeTicksRunningUpToTheLatestOne() {
        val history = listOf(
            ChoreDone("Water", day(30), day(30)),
            ChoreDone("Water", day(23), day(20)), // late: this one breaks it
            ChoreDone("Water", day(16), day(16)),
            ChoreDone("Water", day(9), day(9)),
        )
        assertEquals(2, onTimeStreak(history))
        assertEquals(0, onTimeStreak(emptyList()))
    }

    @Test fun eachDaysChoresAreScoredByTheirOwnRunAndTitlesAreMatchedLoosely() {
        val done = listOf(
            ChoreDone("Water", day(21), day(21)), // 1st on time: 6
            ChoreDone("water ", day(14), day(15)), // 2nd on time (a day early): 12
            ChoreDone("Water", day(7), day(5)), // late by two days: 3 and the run starts over
            ChoreDone("Water", day(0), day(0)), // on time again, from nothing: 6
            ChoreDone("Bed cover", day(0), day(0)), // another thing, its own first: 6 — the same day
        )
        val bonus = choreBonusByDay(done)
        assertEquals(6, bonus[day(21)])
        assertEquals(12, bonus[day(15)])
        assertEquals(3, bonus[day(5)])
        assertEquals(12, bonus[day(0)], "two things done today, 6 each")
    }

    @Test fun whatATickWouldBeWorthIsWhatItWillScore() {
        val history = listOf(ChoreDone("Water", day(14), day(14)), ChoreDone("Water", day(7), day(7)))
        assertEquals(18, chorePointsNow(history, doneOn = today, due = today), "the third on time in a row")
        assertEquals(3, chorePointsNow(history, doneOn = today, due = day(2)), "two days after its day: late")
    }

    // ---- the day's score ----

    private fun vitaminsHalfTaken() = listOf(DoseOutcome("A", DoseState.TAKEN), DoseOutcome("B", DoseState.NOT_TAKEN))

    @Test fun aClimbingGymDayAndChoresLiftTheDayAndABadHabitInThirdPlaceWeighsMore() {
        val base = dayVitality(day(1), today, vitaminsHalfTaken(), emptyList(), gym = false)
        assertEquals(50, base.score, "half the vitamins: 50")
        val gym = dayVitality(day(1), today, vitaminsHalfTaken(), emptyList(), gym = true, gymPoints = 25)
        assertEquals(75, gym.score)
        val chores = dayVitality(day(1), today, vitaminsHalfTaken(), emptyList(), gym = false, choreBonus = 9)
        assertEquals(59, chores.score)
        val sweets = dayVitality(day(1), today, vitaminsHalfTaken(), listOf("🍬 Sweets"), gym = false, habitPoints = mapOf("🍬 Sweets" to -30))
        assertEquals(20, sweets.score, "a −30 day, not the usual −15")
        assertEquals(30, sweets.habitCost)
        assertEquals(0, base.extrasEarned)
        assertEquals(25, gym.extrasEarned)
        assertEquals(9, chores.extrasEarned)
    }

    @Test fun theDayDescriptionSaysWhatTheGymAndTheChoresWereWorth() {
        val d = dayVitality(day(1), today, vitaminsHalfTaken(), emptyList(), gym = true, gymPoints = 20, choreBonus = 12)
        val lines = describeDay(d, today)
        assertTrue(lines.any { it.contains("gym (+20)") }, lines.toString())
        assertTrue(lines.any { it.contains("+12") && it.contains("Repeating") }, lines.toString())
    }

    @Test fun theRecordUsesEachDaysOwnFigures() {
        val care = com.example.a2.care.CareState()
        val habit = mapOf("🍬 Sweets" to -30)
        val days = vitalityRecord(
            today, care, emptySet(), mapOf(today to listOf("🍬 Sweets")),
            skinOn = { null }, chores = emptyMap(), bonusOn = { emptyList() },
            habitPoints = mapOf("🍬 Sweets" to -15),
            habitPointsOn = { date -> if (date == today) habit else null },
            gymPointsOn = { 20 },
            choreBonusOn = { 0 },
        )
        assertEquals(VITALITY_DAYS, days.size)
        assertEquals(-30, days.last().habitPoints["🍬 Sweets"], "today used its own figure")
        assertEquals(-15, days.first().habitPoints["🍬 Sweets"], "the others the plain one")
        assertEquals(20, days.last().gymPoints)
    }
}
