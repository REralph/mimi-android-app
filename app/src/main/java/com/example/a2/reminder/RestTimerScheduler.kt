package com.example.a2.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Schedules the "Next Set" notification a rest timer fires when it finishes, via WorkManager so
 * it reliably arrives even if the app is backgrounded or the screen is off — the in-app countdown
 * shown in the expanded workout card (see GymHomeViewModel) is a separate, best-effort live
 * display that only runs while that card is expanded; this is what guarantees the alert itself.
 * Only one rest timer is ever active at a time, so starting a new one replaces any pending one.
 */
object RestTimerScheduler {
    private const val WORK_NAME = "rest_timer"

    fun schedule(context: Context, exerciseName: String, seconds: Int) {
        val request = OneTimeWorkRequestBuilder<RestTimerWorker>()
            .setInitialDelay(seconds.toLong(), TimeUnit.SECONDS)
            .setInputData(workDataOf(RestTimerWorker.KEY_EXERCISE_NAME to exerciseName))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
