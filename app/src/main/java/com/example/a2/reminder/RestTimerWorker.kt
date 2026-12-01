package com.example.a2.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.a2.MainActivity
import com.example.a2.R
import com.example.a2.data.GymSettingsRepository
import com.example.a2.data.NotificationKind
import com.example.a2.data.NotificationSettingsRepository

class RestTimerWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Settings -> Notifications: switched off means nothing is shown (the schedule itself is untouched,
        // so switching it back on picks up with the next one).
        if (!NotificationSettingsRepository.getInstance(applicationContext).allows(NotificationKind.REST_TIMER)) return Result.success()

        val hasPermission = ActivityCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) return Result.success()

        val exerciseName = inputData.getString(KEY_EXERCISE_NAME)
        val contentIntent = Intent(applicationContext, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val vibrate = GymSettingsRepository.getInstance(applicationContext).currentSettings().vibrateOnRestTimerFinish
        val defaults = if (vibrate) NotificationCompat.DEFAULT_ALL else NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS

        val notification = NotificationCompat.Builder(applicationContext, NotificationHelper.REST_TIMER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Next Set")
            .setContentText(if (exerciseName.isNullOrBlank()) "Rest complete" else "Rest complete — back to $exerciseName")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(defaults)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            return Result.success()
        }
        return Result.success()
    }

    companion object {
        const val KEY_EXERCISE_NAME = "exerciseName"
        private const val NOTIFICATION_ID = 9001
    }
}
