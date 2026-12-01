package com.example.a2.data

/**
 * The habits that make a day NOT Streak when recorded on it: every other habit that is applicable to
 * the Calendar — [CustomHabit.linkedToCalendar] ("Linked", the default) — plus any habit explicitly
 * configured to link with Streak ([CustomHabit.breaksStreakOfHabitId]), even if it is "Do Not Link"
 * for dot rendering, so an explicit relationship is never ignored. A "Do Not Link" habit that has no
 * such relationship (it paints no dot, e.g. Running) does not affect Streak.
 *
 * The one definition of "conflicts with Streak" — the Calendar views, streaks, Information figures
 * and AI data all take it from here, so no screen can interpret Streak differently.
 */
fun List<CustomHabit>.streakConflictingHabitIds(streakHabitId: Long?): Set<Long> =
    if (streakHabitId == null) {
        emptySet()
    } else {
        filter { it.id != streakHabitId && (it.linkedToCalendar || it.breaksStreakOfHabitId == streakHabitId) }
            .map { it.id }
            .toSet()
    }

/**
 * Makes sure the Streak habit is always identifiable as one, WITHOUT ever writing to the database.
 *
 * Streak is "the" habit with [CustomHabit.isStreakHabit] set. That flag used to be rewritten every
 * time the Edit Habit screen was saved with the Streak checkbox unticked, which silently stripped
 * Streak's designation (and with it the Calendar's automatic Streak days, and the "Link with other
 * habits" chooser, which only lists designated habits). If NO habit is currently designated but
 * other habits are configured to link with one specific habit ([CustomHabit.breaksStreakOfHabitId] —
 * a relationship the user set up on purpose), that habit is unmistakably the Streak habit, so it is
 * treated as designated here — in memory only, for every reader of the habit list at once.
 *
 * Does nothing when a habit is already designated, or when no relationship points at an existing
 * habit. Saving that habit from Edit Habit then persists the designation naturally.
 */
fun List<CustomHabit>.withEffectiveStreakDesignation(): List<CustomHabit> {
    if (any { it.isStreakHabit }) return this
    val linkedTargetId = mapNotNull { it.breaksStreakOfHabitId }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
        ?: return this
    if (none { it.id == linkedTargetId }) return this
    return map { if (it.id == linkedTargetId) it.copy(isStreakHabit = true) else it }
}
