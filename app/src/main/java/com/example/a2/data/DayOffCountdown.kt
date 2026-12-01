package com.example.a2.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

// The countdown behind the 👾 button at the top of the Calendar (its page shows it): how long until the user's next days off, at 12:00 on the first of them. Which
// days are off comes from the work times the phone reads from Fourth Better ([WorkSchedule]); nothing is guessed. With no days off to be found it
// counts to the next Sunday instead, and the user can pick any date (and time) themselves; both choices are kept. Plain functions of plain values,
// unit-tested.

/** The time of day the countdown aims at until the user changes it: midday. */
val DEFAULT_COUNTDOWN_TIME: LocalTime = LocalTime.NOON

/** What the user chose, kept between runs: the [time] of day (midday until changed) and, optionally, a date they [pickedDate] themselves. */
data class CountdownSettings(val time: LocalTime = DEFAULT_COUNTDOWN_TIME, val pickedDate: LocalDate? = null)

/** What the countdown is counting to. */
enum class CountdownKind {
    /** The first day of the user's next run of days off (worked out from their work times). */
    NEXT_DAYS_OFF,

    /** No day off could be found in the work times, so the next Sunday. */
    UNTIL_SUNDAY,

    /** A date the user picked. */
    PICKED_DATE,
}

data class CountdownTarget(val kind: CountdownKind, val moment: ZonedDateTime)

/**
 * What to count down to at [now]. A date the user picked wins (even if that moment has passed — it stays until they change it). Otherwise it is the
 * first day of the next run of days off ([DayPick.FIRST_DAY_OFF]: a day off that follows a day's work) whose [CountdownSettings.time] is still ahead —
 * only days the work times cover are looked at. If there is none, it is the next Sunday at that time.
 */
fun countdownTarget(settings: CountdownSettings, schedule: WorkSchedule, now: ZonedDateTime): CountdownTarget {
    val zone = now.zone
    settings.pickedDate?.let { return CountdownTarget(CountdownKind.PICKED_DATE, it.atTime(settings.time).atZone(zone)) }
    val today = now.toLocalDate()
    val lastRead = schedule.coveredDays.maxOrNull()
    var day = today
    while (lastRead != null && !day.isAfter(lastRead)) {
        if (DayPick.FIRST_DAY_OFF.matches(day, schedule)) {
            val moment = day.atTime(settings.time).atZone(zone)
            if (moment.isAfter(now)) return CountdownTarget(CountdownKind.NEXT_DAYS_OFF, moment)
        }
        day = day.plusDays(1)
    }
    var sunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).atTime(settings.time).atZone(zone)
    if (!sunday.isAfter(now)) sunday = today.plusDays(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).atTime(settings.time).atZone(zone)
    return CountdownTarget(CountdownKind.UNTIL_SUNDAY, sunday)
}

/** The time left split into whole days, hours and minutes (rounded UP, so it only reaches 0 when the moment arrives), and the same in hours. */
data class CountdownBreakdown(val days: Long, val hours: Long, val minutes: Long, val totalHours: Long, val reached: Boolean)

fun countdownBreakdown(now: ZonedDateTime, moment: ZonedDateTime): CountdownBreakdown {
    val millis = Duration.between(now, moment).toMillis()
    if (millis <= 0) return CountdownBreakdown(0, 0, 0, 0, reached = true)
    val totalMinutes = (millis + 59_999L) / 60_000L
    return CountdownBreakdown(
        days = totalMinutes / (24 * 60),
        hours = (totalMinutes % (24 * 60)) / 60,
        minutes = totalMinutes % 60,
        totalHours = totalMinutes / 60,
        reached = false,
    )
}

private fun unit(n: Long, singular: String) = "$n $singular${if (n == 1L) "" else "s"}"

/** "2 days 4 hours 12 minutes", "5 hours", "20 minutes" — units that are zero are left out; "Now" when there is nothing left. */
fun countdownText(b: CountdownBreakdown): String {
    if (b.reached) return "Now"
    val parts = buildList {
        if (b.days > 0) add(unit(b.days, "day"))
        if (b.hours > 0) add(unit(b.hours, "hour"))
        if (b.minutes > 0) add(unit(b.minutes, "minute"))
    }
    return parts.joinToString(" ").ifEmpty { "Now" }
}

/** The same time left as just hours and minutes ("52 hours 12 minutes"), or null when it is under a day (the main line already says it). */
fun countdownTotalText(b: CountdownBreakdown): String? {
    if (b.reached || b.days == 0L) return null
    val parts = buildList {
        if (b.totalHours > 0) add(unit(b.totalHours, "hour"))
        if (b.minutes > 0) add(unit(b.minutes, "minute"))
    }
    return parts.joinToString(" ")
}

/**
 * The countdown as the small 👾 chip on the Habits section says it (2026-11-29): the whole hours and the minutes — "17h 05m", "42m" — "now" when the moment arrives, or "passed" for a date the user
 * picked ([picked]) whose moment has gone by. The same words as the desktop's chip.
 */
fun dayOffChipText(left: CountdownBreakdown, picked: Boolean = false): String = when {
    left.reached -> if (picked) "passed" else "now"
    left.totalHours == 0L -> "${left.minutes}m"
    else -> "${left.totalHours}h ${left.minutes.toString().padStart(2, '0')}m"
}

/** [CountdownSettings] from what is kept: minutes after midnight (a value that isn't a time of day means the default) and an optional epoch day. */
fun countdownSettingsOf(minutesOfDay: Int?, pickedEpochDay: Long?): CountdownSettings = CountdownSettings(
    time = minutesOfDay?.takeIf { it in 0..1439 }?.let { LocalTime.of(it / 60, it % 60) } ?: DEFAULT_COUNTDOWN_TIME,
    pickedDate = pickedEpochDay?.let { runCatching { LocalDate.ofEpochDay(it) }.getOrNull() },
)

/** The minutes after midnight a time is kept as. */
fun minutesOfDay(time: LocalTime): Int = time.hour * 60 + time.minute
