package com.example.a2.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Sentinel for [CalendarEvent.startMinuteOfDay]/[CalendarEvent.endMinuteOfDay] meaning "no
 * specific time set" — both are optional for events/reminders, and this avoids a schema
 * migration to nullable Int columns. */
const val NO_TIME_MINUTE = -1

@Entity(tableName = "events")
data class CalendarEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val dateEpochDay: Long,
    val startMinuteOfDay: Int,
    /** Only meaningful when [startMinuteOfDay] is set; [NO_TIME_MINUTE] means no end time. */
    val endMinuteOfDay: Int = NO_TIME_MINUTE,
    /** Superseded by [reminderDaysBefore] (null = no reminder) — kept only so the column still
     * exists for existing rows/migrations; nothing reads it any more. */
    val reminderEnabled: Boolean = false,
    /** Interval in days between recurrences; null means a one-off event. Once [dateEpochDay] is
     * in the past it's automatically advanced by this many days (possibly repeatedly) until it's
     * today or later — see EventRepository.rollForwardRecurringEvents. Independent from the habit
     * system: recurring events never create Calendar habit dots. */
    val repeatIntervalDays: Int? = null,
    /** How many days before [dateEpochDay] to fire the reminder notification; null means no
     * reminder, 0 means the same day. */
    val reminderDaysBefore: Int? = null,
    /** True pauses a recurring event's advancement and reminders without deleting it. */
    val isRecurringPaused: Boolean = false,
    /** Marks this occurrence done (see [EventRepository.complete]). A one-time event stays
     * completed forever, disappearing from the active Upcoming list without being deleted; a
     * recurring event resets to false the moment completion advances it to its next occurrence. */
    val completed: Boolean = false,
    /** How far ahead ("how far ahead should I see this event?") this event starts appearing in the
     * combined Upcoming section — null means the default, DEFAULT_EVENT_SHOW_DAYS_BEFORE (30
     * days). Purely a visibility window: it never changes the event's stored date on the Calendar,
     * and an already-overdue, incomplete event always shows regardless of this setting — see
     * [visibleUpcomingItems] in UpcomingItem.kt. Independent of a recurring Task's own window. */
    val showDaysBefore: Int? = null,
)
