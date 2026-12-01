package com.example.a2.data

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CustomHabitRepository(private val dao: CustomHabitDao) {

    fun allHabits(): Flow<List<CustomHabit>> = dao.allHabits().map { it.withEffectiveStreakDesignation() }

    suspend fun allHabitsOnce(): List<CustomHabit> = dao.allHabitsOnce().withEffectiveStreakDesignation()

    suspend fun createHabit(
        emoji: String,
        name: String,
        nickname: String,
        colorArgb: Int,
        showInInformation: Boolean,
        sortOrder: Int,
        isStreakHabit: Boolean = false,
        breaksStreakOfHabitId: Long? = null,
        displayValues: Set<HabitDisplayValue> = setOf(HabitDisplayValue.LAST_TIME),
        totalPeriodMonths: Int? = null,
        goalDurationDays: Int = 90,
        goalStartMode: GoalStartMode = GoalStartMode.LAST_RECORDED,
        goalStartDateEpochDay: Long? = null,
        goalCompletionDateEpochDay: Long? = null,
        linkedToCalendar: Boolean = true,
    ): Long = dao.insertHabit(
        CustomHabit(
            emoji = emoji,
            name = name,
            nickname = nickname,
            colorArgb = colorArgb,
            showInInformation = showInInformation,
            sortOrder = sortOrder,
            isStreakHabit = isStreakHabit,
            breaksStreakOfHabitId = breaksStreakOfHabitId,
            displayValues = displayValues,
            totalPeriodMonths = totalPeriodMonths,
            goalDurationDays = goalDurationDays,
            goalStartMode = goalStartMode,
            goalStartDateEpochDay = goalStartDateEpochDay,
            goalCompletionDateEpochDay = goalCompletionDateEpochDay,
            linkedToCalendar = linkedToCalendar,
        ),
    )

    suspend fun updateHabit(habit: CustomHabit) = dao.updateHabit(habit)

    suspend fun deleteHabit(habit: CustomHabit) = dao.deleteHabit(habit)

    fun habitsInRange(start: LocalDate, end: LocalDate): Flow<Map<LocalDate, Set<Long>>> =
        dao.logsInRange(start.toEpochDay(), end.toEpochDay()).map { logs ->
            logs.groupBy { LocalDate.ofEpochDay(it.dateEpochDay) }
                .mapValues { (_, dayLogs) -> dayLogs.map { it.habitId }.toSet() }
        }

    fun habitsForDateFlow(date: LocalDate): Flow<Set<Long>> =
        dao.logsForDateFlow(date.toEpochDay()).map { logs -> logs.map { it.habitId }.toSet() }

    suspend fun setActive(date: LocalDate, habitId: Long, active: Boolean) {
        val epochDay = date.toEpochDay()
        if (active) dao.insertLog(CustomHabitLog(epochDay, habitId)) else dao.deleteLog(epochDay, habitId)
        dao.markCheckedIn(CustomHabitCheckIn(epochDay))
    }

    /**
     * Toggles [habit] for [date]. Habits are independent by default — recording one never touches
     * any other unless a "Link with other habits" relationship has been explicitly configured (see
     * [CustomHabit.breaksStreakOfHabitId]). Activating a linked habit deactivates the habit it's
     * linked to, and the link works both ways: activating the target also deactivates whichever
     * currently active habit is linked to it. Deselecting a habit is always a plain toggle-off.
     *
     * The single source of truth for this exclusivity rule — shared by CalendarViewModel's in-app
     * tap (Log Habit panel / notification quick-add) and HabitQuickLogWorker's daily-notification
     * emoji tap, so a habit recorded from the notification behaves exactly as if it had been tapped
     * in the app.
     */
    suspend fun toggleHabitExclusive(date: LocalDate, habit: CustomHabit, allHabits: List<CustomHabit>, currentHabits: Set<Long>) {
        val currentlyActive = habit.id in currentHabits
        if (currentlyActive) {
            setActive(date, habit.id, false)
            return
        }
        habit.breaksStreakOfHabitId?.let { linkedId ->
            if (linkedId in currentHabits) setActive(date, linkedId, false)
        }
        currentHabits.forEach { activeId ->
            if (allHabits.firstOrNull { it.id == activeId }?.breaksStreakOfHabitId == habit.id) {
                setActive(date, activeId, false)
            }
        }
        setActive(date, habit.id, true)
    }

    fun lastLoggedPerHabit(): Flow<Map<Long, LocalDate>> =
        dao.lastLoggedPerHabit().map { rows ->
            rows.associate { it.habitId to LocalDate.ofEpochDay(it.lastDate) }
        }

    fun totalCountPerHabit(): Flow<Map<Long, Int>> =
        dao.totalCountPerHabit().map { rows -> rows.associate { it.habitId to it.total } }

    /** True once [date]'s check-in has been completed, even if zero habits were selected. */
    fun hasCheckedInFlow(date: LocalDate): Flow<Boolean> =
        dao.checkedInCountFlow(date.toEpochDay()).map { it > 0 }

    suspend fun hasLoggedDate(date: LocalDate): Boolean = dao.checkedInCount(date.toEpochDay()) > 0

    fun earliestTrackedDate(): Flow<LocalDate?> =
        dao.earliestTrackedDateFlow().map { it?.let(LocalDate::ofEpochDay) }
}
