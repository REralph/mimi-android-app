package com.example.a2

import com.example.a2.data.CustomHabit
import com.example.a2.data.streakConflictingHabitIds
import com.example.a2.data.withEffectiveStreakDesignation
import com.example.a2.ui.calendar.computeHabitStreaks
import com.example.a2.ui.calendar.currentHabitStreakLength
import com.example.a2.ui.calendar.streakDates
import com.example.a2.ui.calendar.withStreakBackfill
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakBackfillTest {
    private val streak = 1L
    private val sweets = 2L
    private val junk = 3L
    private val doomscrolling = 4L
    private val running = 5L // "Do Not Link", no relationship to Streak

    private val conflicting = setOf(sweets, junk, doomscrolling)

    private val today = LocalDate.of(2026, 10, 5)
    private val tracked = LocalDate.of(2026, 9, 1)
    private val farStart = LocalDate.of(2000, 1, 1)
    private val farEnd = LocalDate.of(2100, 1, 1)

    private fun d(month: Int, day: Int) = LocalDate.of(2026, month, day)

    private fun derive(raw: Map<LocalDate, Set<Long>>) =
        withStreakBackfill(raw, streak, conflicting, tracked, farStart, farEnd, today)

    private fun habit(id: Long, linked: Boolean = true, breaks: Long? = null, streak: Boolean = false) = CustomHabit(
        id = id, emoji = "x", name = "h$id", nickname = "h$id", colorArgb = 0,
        isStreakHabit = streak, breaksStreakOfHabitId = breaks, linkedToCalendar = linked,
    )

    // ---- The test-case table ----

    @Test
    fun emptyPassedDayIsStreak() = assertEquals(setOf(streak), derive(emptyMap())[d(9, 15)])

    @Test
    fun emptyTodayIsStreak() = assertEquals(setOf(streak), derive(emptyMap())[today])

    @Test
    fun futureDaysStayEmpty() {
        val result = derive(emptyMap())
        assertTrue(result.keys.none { it.isAfter(today) })
        assertFalse(result.containsKey(today.plusDays(1)))
    }

    @Test
    fun sweetsDayIsSweetsOnly() = assertEquals(setOf(sweets), derive(mapOf(d(9, 16) to setOf(sweets)))[d(9, 16)])

    @Test
    fun junkDayIsJunkOnly() = assertEquals(setOf(junk), derive(mapOf(d(9, 17) to setOf(junk)))[d(9, 17)])

    @Test
    fun doomscrollingDayIsDoomscrollingOnly() = assertEquals(setOf(doomscrolling), derive(mapOf(d(9, 18) to setOf(doomscrolling)))[d(9, 18)])

    @Test
    fun multipleConflictingHabitsShowNoStreak() =
        assertEquals(setOf(sweets, doomscrolling), derive(mapOf(d(9, 18) to setOf(sweets, doomscrolling)))[d(9, 18)])

    @Test
    fun removingTheConflictingHabitBringsStreakBack() {
        assertEquals(setOf(sweets), derive(mapOf(d(9, 12) to setOf(sweets)))[d(9, 12)])
        assertEquals(setOf(streak), derive(emptyMap())[d(9, 12)])
    }

    @Test
    fun conflictingHabitRecordedTodayShowsNoStreakToday() =
        assertEquals(setOf(sweets), derive(mapOf(today to setOf(sweets)))[today])

    // ---- Existing/duplicate data ----

    @Test
    fun anExplicitStreakRecordBesideAConflictingHabitIsSuppressed() {
        val raw = mapOf(d(9, 16) to setOf(streak, sweets))
        assertEquals(setOf(sweets), derive(raw)[d(9, 16)])
        assertEquals(mapOf(d(9, 16) to setOf(streak, sweets)), raw) // source map untouched
    }

    @Test
    fun anExplicitStreakRecordAloneIsKept() =
        assertEquals(setOf(streak), derive(mapOf(d(9, 12) to setOf(streak)))[d(9, 12)])

    @Test
    fun aDoNotLinkHabitWithNoRelationshipDoesNotSuppressStreak() =
        assertEquals(setOf(running, streak), derive(mapOf(d(9, 12) to setOf(running)))[d(9, 12)])

    @Test
    fun daysBeforeTrackingStartedAreNotFilled() = assertFalse(derive(emptyMap()).containsKey(d(8, 31)))

    @Test
    fun noStreakHabitMeansNothingDerived() =
        assertTrue(withStreakBackfill(emptyMap(), null, conflicting, tracked, farStart, farEnd, today).isEmpty())

    @Test
    fun displayedRangeDoesNotChangeWhichDaysAreStreak() {
        val raw = mapOf(d(9, 16) to setOf(streak, sweets), d(9, 17) to setOf(junk))
        val month = withStreakBackfill(raw, streak, conflicting, tracked, d(9, 1), d(9, 30), today)
        val all = derive(raw)
        (1..30).forEach { day -> assertEquals("Sep $day", all[d(9, day)], month[d(9, day)]) }
    }

    @Test
    fun septemberVerificationDatesAreStreakWhenEmpty() {
        val result = derive(emptyMap())
        listOf(3, 12, 13, 14, 19, 20, 21, 24, 25, 26, 27).forEach { day ->
            assertEquals("Sep $day", setOf(streak), result[d(9, day)])
        }
    }

    // ---- Streak, Total and Last date use the same derived days ----

    @Test
    fun streakBreaksOnAConflictAndRestartsAfterIt() {
        val byDate = derive(mapOf(d(10, 4) to setOf(sweets))) // 4 Oct Sweets; 5 Oct (today) empty
        val streaks = computeHabitStreaks(byDate, streak, conflicting)
        assertEquals(d(10, 3), streaks.first().end)
        assertEquals(1, currentHabitStreakLength(streaks, byDate, streak, conflicting))
    }

    @Test
    fun streakIsZeroWhenTodayHasAConflictingHabit() {
        val byDate = derive(mapOf(today to setOf(sweets)))
        val streaks = computeHabitStreaks(byDate, streak, conflicting)
        assertEquals(0, currentHabitStreakLength(streaks, byDate, streak, conflicting))
    }

    @Test
    fun anExplicitStreakRecordBesideAConflictDoesNotCountTowardTheStreak() {
        val byDate = derive(mapOf(d(10, 3) to setOf(streak, sweets)))
        val streaks = computeHabitStreaks(byDate, streak, conflicting)
        // 3 Oct is not Streak, so the streak is just 4 Oct + 5 Oct.
        assertEquals(2, currentHabitStreakLength(streaks, byDate, streak, conflicting))
    }

    @Test
    fun streakNeverCountsFutureDays() {
        val byDate = derive(emptyMap())
        val streaks = computeHabitStreaks(byDate, streak, conflicting)
        assertEquals(today, streaks.last().end)
        assertEquals(35, currentHabitStreakLength(streaks, byDate, streak, conflicting)) // 1 Sep..5 Oct
    }

    @Test
    fun streakTotalAndLastDateComeFromTheSameDerivedDays() {
        val byDate = derive(mapOf(d(9, 16) to setOf(streak, sweets), d(10, 5) to setOf(junk)))
        val days = streakDates(byDate, streak, today)
        assertFalse(d(9, 16) in days) // duplicate explicit Streak beside Sweets
        assertFalse(today in days) // conflicting habit today
        assertEquals(d(10, 4), days.last())
        assertEquals(35 - 2, days.size) // 1 Sep..5 Oct minus the two conflicting days
    }

    // ---- Definition of "conflicts with Streak" ----

    @Test
    fun conflictsAreLinkedHabitsPlusExplicitRelationships() {
        val habits = listOf(
            habit(streak, streak = true),
            habit(sweets), // Linked (default) → applicable
            habit(running, linked = false), // Do Not Link, no relationship → ignored
            habit(6, linked = false, breaks = streak), // Do Not Link but explicitly linked to Streak → conflicts
        )
        assertEquals(setOf(sweets, 6L), habits.streakConflictingHabitIds(streak))
        assertTrue(habits.streakConflictingHabitIds(null).isEmpty())
    }

    @Test
    fun streakDesignationIsRecoveredFromLinkedHabitsInMemory() {
        val demoted = listOf(habit(1), habit(3, breaks = 1), habit(4))
        assertEquals(listOf(true, false, false), demoted.withEffectiveStreakDesignation().map { it.isStreakHabit })
        val designated = listOf(habit(1, streak = true), habit(3, breaks = 1))
        assertEquals(designated, designated.withEffectiveStreakDesignation())
        val unlinked = listOf(habit(1), habit(4))
        assertEquals(unlinked, unlinked.withEffectiveStreakDesignation())
    }
}
