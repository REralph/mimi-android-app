package com.example.a2.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.a2.data.DailyHabitNotificationSettingsRepository

/**
 * Fires the daily "log today's habits" prompt (see DailyHabitNotifier.postDailyPrompt), then
 * reschedules itself for tomorrow's occurrence — see DailyHabitNotificationScheduler's doc comment
 * for why this self-rescheduling chain exists instead of a periodic WorkRequest. If the setting was
 * turned off in the brief window between being scheduled and firing, this both skips showing the
 * notification and skips rescheduling, since SettingsViewModel already called
 * DailyHabitNotificationScheduler.cancel when the toggle flipped off — rescheduling here would just
 * fight that cancellation.
 */
class DailyHabitNotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = DailyHabitNotificationSettingsRepository.getInstance(applicationContext).currentSettings()
        if (!settings.enabled) return Result.success()

        DailyHabitNotifier.postDailyPrompt(applicationContext)
        DailyHabitNotificationScheduler.scheduleNext(applicationContext, settings.hour, settings.minute)
        return Result.success()
    }
}
