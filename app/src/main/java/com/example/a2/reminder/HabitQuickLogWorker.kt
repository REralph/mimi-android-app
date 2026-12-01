package com.example.a2.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.a2.data.AppDatabase
import com.example.a2.data.CustomHabitRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * Records (or un-records, on a second tap of the same emoji) a habit for today, in response to a
 * notification quick-action tap forwarded here by [HabitQuickLogReceiver]. Uses the exact same
 * [CustomHabitRepository.toggleHabitExclusive] the in-app Log Habit panel uses — same exclusivity
 * rule, same streak/total/Information recalculation, since everything downstream (Calendar dot,
 * streaks, totals, goal progress, the AI prompt) is already a reactive read off the same
 * custom_habit_logs table this writes to. No separate notification-only record is ever created.
 */
class HabitQuickLogWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val habitId = inputData.getLong(KEY_HABIT_ID, -1L)
        if (habitId == -1L) return Result.failure()

        val repo = CustomHabitRepository(AppDatabase.getInstance(applicationContext).customHabitDao())
        val allHabits = repo.allHabitsOnce()
        val habit = allHabits.firstOrNull { it.id == habitId } ?: return Result.failure()

        val today = LocalDate.now()
        val currentHabits = repo.habitsForDateFlow(today).first()
        val wasActive = habit.id in currentHabits
        repo.toggleHabitExclusive(today, habit, allHabits, currentHabits)

        DailyHabitNotifier.postConfirmation(applicationContext, habit, active = !wasActive)
        return Result.success()
    }

    companion object {
        const val KEY_HABIT_ID = "habitId"
    }
}
