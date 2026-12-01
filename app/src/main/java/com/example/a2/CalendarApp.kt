package com.example.a2

import android.app.Application
import androidx.core.app.NotificationManagerCompat
import com.example.a2.data.DailyHabitNotificationSettingsRepository
import com.example.a2.data.DesktopLinkSettingsRepository
import com.example.a2.data.NotificationSettingsRepository
import com.example.a2.link.DesktopLinkService
import com.example.a2.link.LinkCheckIn
import com.example.a2.reminder.DailyHabitNotificationScheduler
import com.example.a2.reminder.NotificationHelper

class CalendarApp : Application() {
    override fun onCreate() {
        super.onCreate()

        // The user asked for NO notifications from this app. The first time this runs on a phone, every notification switch (event reminders,
        // task reminders, rest timer, and the daily habit prompt) is switched off and whatever is showing is cleared; after that it never runs
        // again, so anything switched back on in Settings → Notifications stays on.
        if (NotificationSettingsRepository.getInstance(this).turnEverythingOffOnce()) {
            DailyHabitNotificationSettingsRepository.getInstance(this).update { it.copy(enabled = false) }
            DailyHabitNotificationScheduler.cancel(this)
            // The "Mimi" notification is the Desktop link running in the background: Android requires a notification for as long as that service
            // runs and the app can't hide it, so the only way to have none is for it not to run. So the "Desktop link in the background" switch is
            // turned off too (the PC then syncs while the Desktop link page is open on the phone); it can be switched back on in Settings.
            DesktopLinkSettingsRepository.getInstance(this).setAlwaysOn(false)
            DesktopLinkService.stop(this)
            runCatching { NotificationManagerCompat.from(this).cancelAll() }
        }

        NotificationHelper.createChannel(this)

        // The phone tells the PC it is here every ~15 minutes while on Wi-Fi, and when it joins one (see LinkCheckIn) — no notification, no always-on service.
        // Safe to repeat: there is only ever one copy of the schedule.
        LinkCheckIn.schedule(this)

        // Defensive re-schedule on every app start, on top of DailyHabitNotificationWorker's own
        // self-rescheduling chain — WorkManager already persists its queue across reboots, so this
        // is normally a no-op re-computation of the same next-fire time, but it also recovers
        // cleanly if that queue was ever cleared out from under the app (e.g. by a data-clear).
        val settings = DailyHabitNotificationSettingsRepository.getInstance(this).currentSettings()
        if (settings.enabled) {
            DailyHabitNotificationScheduler.scheduleNext(this, settings.hour, settings.minute)
        }
    }
}
