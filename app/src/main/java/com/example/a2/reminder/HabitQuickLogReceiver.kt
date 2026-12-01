package com.example.a2.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

/**
 * Catches a tap on one of the daily notification's habit emoji buttons. Does no database work
 * itself — just forwards the habit id to [HabitQuickLogWorker], keeping "what touches the
 * database" limited to workers (same convention as every other background job in this app) rather
 * than doing it inline in `onReceive`, which has no coroutine scope of its own and only a few
 * seconds before the system may kill it.
 */
class HabitQuickLogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_LOG_HABIT) return
        val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
        if (habitId == -1L) return

        val request = OneTimeWorkRequestBuilder<HabitQuickLogWorker>()
            .setInputData(workDataOf(HabitQuickLogWorker.KEY_HABIT_ID to habitId))
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    companion object {
        const val ACTION_LOG_HABIT = "com.example.a2.action.LOG_HABIT"
        const val EXTRA_HABIT_ID = "habitId"
    }
}
