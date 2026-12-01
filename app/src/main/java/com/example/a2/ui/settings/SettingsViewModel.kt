package com.example.a2.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.a2.data.DailyHabitNotificationSettings
import com.example.a2.data.DailyHabitNotificationSettingsRepository
import com.example.a2.data.DesktopLinkSettingsRepository
import com.example.a2.data.DeveloperSettingsRepository
import com.example.a2.data.NotificationSettings
import com.example.a2.data.NotificationSettingsRepository
import com.example.a2.link.DesktopLinkService
import com.example.a2.reminder.DailyHabitNotificationScheduler
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val developerSettingsRepository = DeveloperSettingsRepository.getInstance(application)
    private val dailyHabitNotificationRepository = DailyHabitNotificationSettingsRepository.getInstance(application)

    private val notificationSettingsRepository = NotificationSettingsRepository.getInstance(application)
    private val desktopLinkSettingsRepository = DesktopLinkSettingsRepository.getInstance(application)

    val developerModeEnabled: StateFlow<Boolean> = developerSettingsRepository.developerModeEnabled
    val notificationSettings: StateFlow<NotificationSettings> = notificationSettingsRepository.settings
    val desktopLinkInBackground: StateFlow<Boolean> = desktopLinkSettingsRepository.alwaysOn
    val dailyHabitNotification: StateFlow<DailyHabitNotificationSettings> = dailyHabitNotificationRepository.settings

    fun setDeveloperMode(enabled: Boolean) = developerSettingsRepository.setDeveloperModeEnabled(enabled)

    fun setEventReminders(on: Boolean) = notificationSettingsRepository.update { it.copy(eventReminders = on) }

    fun setTaskReminders(on: Boolean) = notificationSettingsRepository.update { it.copy(taskReminders = on) }

    fun setRestTimerAlerts(on: Boolean) = notificationSettingsRepository.update { it.copy(restTimer = on) }

    /**
     * The Desktop link switch: whether the link stays available in the background. That is what makes
     * the "Desktop link is on" notification exist, so off = no notification at all (and the PC can then
     * only sync while the Desktop link page is open).
     */
    fun setDesktopLinkInBackground(on: Boolean) {
        desktopLinkSettingsRepository.setAlwaysOn(on)
        if (on) DesktopLinkService.start(getApplication()) else DesktopLinkService.stop(getApplication())
    }

    fun openDesktopLinkNotificationSettings() = DesktopLinkService.openSystemNotificationSettings(getApplication())

    fun setDailyHabitNotificationEnabled(enabled: Boolean) {
        dailyHabitNotificationRepository.update { it.copy(enabled = enabled) }
        val context = getApplication<Application>()
        if (enabled) {
            val settings = dailyHabitNotificationRepository.currentSettings()
            DailyHabitNotificationScheduler.scheduleNext(context, settings.hour, settings.minute)
        } else {
            DailyHabitNotificationScheduler.cancel(context)
        }
    }

    fun setDailyHabitNotificationTime(hour: Int, minute: Int) {
        dailyHabitNotificationRepository.update { it.copy(hour = hour, minute = minute) }
        if (dailyHabitNotificationRepository.currentSettings().enabled) {
            DailyHabitNotificationScheduler.scheduleNext(getApplication(), hour, minute)
        }
    }
}
