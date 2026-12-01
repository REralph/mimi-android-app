package com.example.a2.link

import com.example.a2.data.CustomHabit
import com.example.a2.data.Dream
import com.example.a2.data.WorkSchedule
import java.time.LocalDate

// The habit side of the snapshot, as plain functions of plain data (no database), so a JVM test can
// run the exact code the phone uses to build what it sends to the desktop. See
// DesktopLinkSnapshotBuilder for where the data comes from.

/** Every habit, in the order the phone shows them. [habits] should already carry the phone's
 * effective Streak designation (CustomHabitRepository applies it). */
fun linkHabits(habits: List<CustomHabit>): List<LinkHabit> = habits.map { habit ->
    LinkHabit(
        id = habit.id,
        emoji = habit.emoji,
        name = habit.name,
        nickname = habit.nickname,
        colorArgb = habit.colorArgb,
        isStreakHabit = habit.isStreakHabit,
        breaksStreakOfHabitId = habit.breaksStreakOfHabitId,
        linkedToCalendar = habit.linkedToCalendar,
        showInInformation = habit.showInInformation,
        sortOrder = habit.sortOrder,
        displayValues = habit.displayValues.map { it.name },
        totalPeriodMonths = habit.totalPeriodMonths,
        goalDurationDays = habit.goalDurationDays,
        goalStartMode = habit.goalStartMode.name,
        goalStartDateEpochDay = habit.goalStartDateEpochDay,
        goalCompletionDateEpochDay = habit.goalCompletionDateEpochDay,
    )
}

/** Every day each habit was RECORDED (never the derived Streak days), one entry per habit that has any. */
fun linkHabitLogs(recordedByDate: Map<LocalDate, Set<Long>>, habits: List<CustomHabit>): List<LinkHabitLog> {
    val knownIds = habits.map { it.id }.toSet()
    val daysPerHabit = HashMap<Long, MutableList<Long>>()
    recordedByDate.forEach { (date, ids) ->
        ids.filter { it in knownIds }.forEach { daysPerHabit.getOrPut(it) { mutableListOf() }.add(date.toEpochDay()) }
    }
    return daysPerHabit.map { (habitId, days) -> LinkHabitLog(habitId, days.sorted()) }.sortedBy { it.habitId }
}

/** One dream as the desktop sees it (the snapshot and the reply to a saved dream use the same shape). */
fun linkDream(dream: Dream): LinkDream =
    LinkDream(dream.id, dream.dateEpochDay, dream.title, dream.description, dream.status.name)

/** Every shift Fourth Better has shared, oldest first, as the desktop receives them. */
fun linkWorkShifts(schedule: WorkSchedule): List<LinkWorkShift> =
    schedule.shifts.values.flatten()
        .sortedWith(compareBy({ it.date }, { it.start }))
        .map {
            LinkWorkShift(
                dateEpochDay = it.date.toEpochDay(),
                startMinuteOfDay = it.start.hour * 60 + it.start.minute,
                endMinuteOfDay = it.end.hour * 60 + it.end.minute,
                endsNextDay = it.endsNextDay,
            )
        }

/** The days a rota read has covered, oldest first. */
fun linkWorkCoveredDays(schedule: WorkSchedule): List<Long> = schedule.coveredDays.map { it.toEpochDay() }.sorted()

