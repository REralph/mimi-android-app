package com.example.a2.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "notification_settings"
private const val KEY_EVENT = "event_reminders"
private const val KEY_TASK = "task_reminders"
private const val KEY_REST = "rest_timer"
private const val KEY_ALL_OFF_DONE = "all_off_by_request_2026_11_14"

/** The reminder-style notifications that can be switched off from Settings → Notifications. (The daily
 * habit notification has its own switch and schedule; see DailyHabitNotificationSettings.) */
enum class NotificationKind { EVENT_REMINDER, TASK_REMINDER, REST_TIMER }

/**
 * Which notifications the user wants. **All off unless the user turns one on here** (the user asked for no
 * notifications from the app at all; see [settingsAfterOneTimeOff] for how the ones that were saved as on were switched off). (Desktop link's notification isn't in this list: Android requires one for as long
 * as the link runs in the background, so it is controlled by the "background" switch in Settings — see
 * DesktopLinkSettingsRepository.alwaysOn — not by a notification setting.)
 */
data class NotificationSettings(
    val eventReminders: Boolean = false,
    val taskReminders: Boolean = false,
    val restTimer: Boolean = false,
) {
    /** Whether a notification of [kind] may be shown. Pure, so the on/off rule is unit-tested. */
    fun allows(kind: NotificationKind): Boolean = when (kind) {
        NotificationKind.EVENT_REMINDER -> eventReminders
        NotificationKind.TASK_REMINDER -> taskReminders
        NotificationKind.REST_TIMER -> restTimer
    }
}

/**
 * The one-time switch-off: every notification off if it has not been done yet on this phone, or null (change nothing) if it has. Pure, so the
 * rule — it happens once, and never undoes what the user switches on afterwards — is unit-tested.
 */
fun settingsAfterOneTimeOff(current: NotificationSettings, alreadyDone: Boolean): NotificationSettings? =
    if (alreadyDone) null else current.copy(eventReminders = false, taskReminders = false, restTimer = false)

/** Remembers [NotificationSettings] in a small private preferences file — nothing is sent anywhere. */
class NotificationSettingsRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<NotificationSettings> = _settings

    private fun read() = NotificationSettings(
        eventReminders = prefs.getBoolean(KEY_EVENT, false),
        taskReminders = prefs.getBoolean(KEY_TASK, false),
        restTimer = prefs.getBoolean(KEY_REST, false),
    )

    @Synchronized
    fun update(change: (NotificationSettings) -> NotificationSettings) {
        val next = change(_settings.value)
        prefs.edit()
            .putBoolean(KEY_EVENT, next.eventReminders)
            .putBoolean(KEY_TASK, next.taskReminders)
            .putBoolean(KEY_REST, next.restTimer)
            .apply()
        _settings.value = next
    }

    /** Whether [kind] may be shown right now. */
    fun allows(kind: NotificationKind): Boolean = _settings.value.allows(kind)

    /**
     * Switches every switch here off, once, ever: the first time this runs on a phone. After that it does nothing, so a switch the user turns back
     * on in Settings stays on. Returns true when it ran (the caller then also switches the daily habit prompt off and clears what is showing).
     */
    @Synchronized
    fun turnEverythingOffOnce(): Boolean {
        val next = settingsAfterOneTimeOff(_settings.value, alreadyDone = prefs.getBoolean(KEY_ALL_OFF_DONE, false)) ?: return false
        update { next }
        prefs.edit().putBoolean(KEY_ALL_OFF_DONE, true).apply()
        return true
    }

    companion object {
        @Volatile
        private var instance: NotificationSettingsRepository? = null

        fun getInstance(context: Context): NotificationSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: NotificationSettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
