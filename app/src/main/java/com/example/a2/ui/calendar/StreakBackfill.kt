package com.example.a2.ui.calendar

import java.time.LocalDate

/**
 * Streak is not a habit that sits beside other habits — it is the DEFAULT STATE of a day: "no other
 * applicable habit was recorded". So Streak and a conflicting habit ([conflictingHabitIds] — see
 * [com.example.a2.data.streakConflictingHabitIds]) can never share a date:
 *
 *  - A date in [rangeStart, rangeEnd] ∩ [trackedStart, today] with no conflicting habit recorded is
 *    Streak (past days AND today — today stays Streak until a conflicting habit is recorded for it,
 *    and returns to Streak the moment that record is removed).
 *  - A date with a conflicting habit shows only the recorded habit(s): Streak is never added, and an
 *    explicit Streak record that happens to sit beside one (old/duplicate data) is suppressed here
 *    rather than deleted — the DB is untouched, the record just never reaches the Calendar,
 *    streaks, Totals or AI data.
 *  - Future days (after [today]) never become Streak automatically; days before [trackedStart] (the
 *    earliest date anything was ever tracked) are left alone too.
 *  - A recorded habit that is not applicable (a "Do Not Link" habit with no relationship to Streak)
 *    does not suppress Streak.
 *
 * [habitsByDate] (the DB-backed manual data) is never mutated — a new map is returned. This is a
 * read-time view; nothing derived here is ever stored.
 */
fun withStreakBackfill(
    habitsByDate: Map<LocalDate, Set<Long>>,
    streakHabitId: Long?,
    conflictingHabitIds: Set<Long>,
    trackedStart: LocalDate?,
    rangeStart: LocalDate,
    rangeEnd: LocalDate,
    today: LocalDate,
): Map<LocalDate, Set<Long>> {
    if (streakHabitId == null) return habitsByDate
    val conflicting = conflictingHabitIds - streakHabitId
    val result = habitsByDate.toMutableMap()

    // Suppress an explicit Streak record that sits beside a conflicting habit (any date).
    habitsByDate.forEach { (day, ids) ->
        if (streakHabitId in ids && ids.any { it in conflicting }) result[day] = ids - streakHabitId
    }

    if (trackedStart == null) return result
    val start = maxOf(rangeStart, trackedStart)
    val end = minOf(rangeEnd, today)
    var day = start
    while (!day.isAfter(end)) {
        val recorded = result[day].orEmpty()
        if (streakHabitId !in recorded && recorded.none { it in conflicting }) result[day] = recorded + streakHabitId
        day = day.plusDays(1)
    }
    return result
}

/** Every date up to and including [today] on which [streakHabitId] holds in [habitsByDate] (already
 * run through [withStreakBackfill]) — the one list Streak's Total, Last-recorded date and streak
 * inputs are all taken from, so they can never disagree with the Calendar. */
fun streakDates(habitsByDate: Map<LocalDate, Set<Long>>, streakHabitId: Long?, today: LocalDate): List<LocalDate> =
    if (streakHabitId == null) {
        emptyList()
    } else {
        habitsByDate.filter { (day, ids) -> streakHabitId in ids && !day.isAfter(today) }.keys.sorted()
    }
