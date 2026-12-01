package com.example.a2.ui.calendar

import com.example.a2.data.CustomHabit
import com.example.a2.data.CustomHabitRepository
import com.example.a2.data.streakConflictingHabitIds
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val HABIT_HISTORY_START: LocalDate = LocalDate.of(2000, 1, 1)
private val HABIT_HISTORY_END: LocalDate = LocalDate.of(2100, 1, 1)

/**
 * The reactive "how is each habit doing" bundle — current streak, last-logged date, total count —
 * shared by CalendarViewModel (the Information section) and ManageHabitsViewModel (the Edit Habit
 * live preview), so the two screens can never compute a habit's numbers differently. [customHabits]
 * and [today] are supplied by the owning ViewModel rather than derived here, since CalendarViewModel
 * already needs its own copies of both for other (month/year-ranged) backfilled views.
 */
class HabitStatsTracker(
    repository: CustomHabitRepository,
    scope: CoroutineScope,
    customHabits: StateFlow<List<CustomHabit>>,
    today: StateFlow<LocalDate>,
) {
    /** The single habit ("🔥 Streak") that past/present days are derived to — see StreakBackfill.kt. */
    val streakHabitId: StateFlow<Long?> = customHabits
        .map { habits -> habits.firstOrNull { it.isStreakHabit }?.id }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    /** The habits that make a day not Streak when recorded on it (see [streakConflictingHabitIds]).
     * Streak never shares a date with one of these — see StreakBackfill.kt. */
    val streakConflictingIds: StateFlow<Set<Long>> = combine(customHabits, streakHabitId) { habits, streakId ->
        habits.streakConflictingHabitIds(streakId)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptySet())

    /** Start of the Streak-backfill window — the earliest date anything was ever tracked. */
    val earliestTrackedDate: StateFlow<LocalDate?> = repository.earliestTrackedDate()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    /** Raw full history, straight from the log table — no Streak backfill applied. This is the one
     * both [allTimeHabitsByDate] (streaks) and [recordedDatesPerHabit] (Monthly/2-Month/Custom
     * Period Total) build on, so the backfill logic lives in exactly one place. */
    private val rawHabitsByDate: StateFlow<Map<LocalDate, Set<Long>>> = repository.habitsInRange(HABIT_HISTORY_START, HABIT_HISTORY_END)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Full history (not just a displayed month/year) — needed to walk back an arbitrarily long
     * streak. Includes the derived Streak days, so a day with no conflicting habit counts as Streak
     * for streak purposes by exactly the same rule the calendar views use (and a future day never
     * contributes — see StreakBackfill.kt). */
    private val allTimeHabitsByDate: StateFlow<Map<LocalDate, Set<Long>>> = combine(
        rawHabitsByDate,
        streakHabitId,
        streakConflictingIds,
        earliestTrackedDate,
        today,
    ) { raw, streakId, conflictingIds, trackedStart, t ->
        withStreakBackfill(raw, streakId, conflictingIds, trackedStart, HABIT_HISTORY_START, HABIT_HISTORY_END, t)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** The days Streak holds (up to today) — taken from [allTimeHabitsByDate], i.e. from the very
     * same derivation the Calendar views use, so Streak's Total / Last date can never disagree with
     * the Calendar. */
    private val streakDayList: StateFlow<List<LocalDate>> = combine(allTimeHabitsByDate, streakHabitId, today) { byDate, streakId, t ->
        streakDates(byDate, streakId, t)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Every date each habit was ACTUALLY recorded, full history — the source Monthly Total/
     * 2-Month Total/Custom Period Total are computed from (see HabitDisplayLine.kt's periodTotals).
     * Built from [rawHabitsByDate] — an ordinary habit's Total never counts a day that wasn't
     * actually logged — EXCEPT the Streak habit, whose "recorded" days ARE its derived days
     * ([streakDayList]): Streak is the absence of a conflicting habit, so that is the only way it can
     * be counted, and it keeps Streak's Total identical to what the Calendar shows. */
    val recordedDatesPerHabit: StateFlow<Map<Long, List<LocalDate>>> = combine(rawHabitsByDate, streakHabitId, streakDayList) { byDate, streakId, streakDays ->
        val out = mutableMapOf<Long, MutableList<LocalDate>>()
        byDate.forEach { (date, ids) -> ids.forEach { id -> out.getOrPut(id) { mutableListOf() }.add(date) } }
        if (streakId != null) out[streakId] = streakDays.toMutableList()
        out
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Current streak length, keyed by habit id, for every habit configured as THE streak habit
     * ([CustomHabit.isStreakHabit], e.g. Streak) — the only habits whose Streak display value and
     * Streak Goal progress (see HabitDisplayLine.kt) are meaningful; every other habit's Goal
     * progress is a Break Goal instead, measured from [lastLoggedPerHabit] rather than a streak.
     * See HabitStreak.kt for the exact rule (an unrecorded day is never assumed to continue the
     * streak, and it isn't anchored to "today" if nothing new has been logged since). */
    val habitStreaks: StateFlow<Map<Long, Int>> = combine(customHabits, allTimeHabitsByDate) { habits, byDate ->
        habits.filter { it.isStreakHabit }.associate { habit ->
            val breakingIds = habits.streakConflictingHabitIds(habit.id)
            val streaks = computeHabitStreaks(byDate, habit.id, breakingIds)
            habit.id to currentHabitStreakLength(streaks, byDate, habit.id, breakingIds)
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Last logged date per habit; Streak's is its most recent derived Streak day (see [streakDayList]). */
    val lastLoggedPerHabit: StateFlow<Map<Long, LocalDate>> = combine(repository.lastLoggedPerHabit(), streakHabitId, streakDayList) { logged, streakId, streakDays ->
        when {
            streakId == null -> logged
            streakDays.isEmpty() -> logged - streakId
            else -> logged + (streakId to streakDays.last())
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** All-time count per habit; Streak's is its number of derived Streak days (see [streakDayList]). */
    val totalCountPerHabit: StateFlow<Map<Long, Int>> = combine(repository.totalCountPerHabit(), streakHabitId, streakDayList) { totals, streakId, streakDays ->
        when {
            streakId == null -> totals
            streakDays.isEmpty() -> totals - streakId
            else -> totals + (streakId to streakDays.size)
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())
}
