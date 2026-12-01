package com.example.a2.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

// "Smart" days for something that repeats: instead of falling on the exact date it is due, each time it comes round it lands on the best day
// for it given when the user works — a day off, the day before work, the last work day before days off… The rules are the desktop app's,
// worked out from the work times the phone reads from Fourth Better ([WorkSchedule]), and the choice is kept per title ([CalendarExtras]).
// It only changes WHERE the item is shown (the Calendar and the Tasks list): the real due date, and the reminder, stay on the plain date.
// Plain functions of plain values, unit-tested.

/** How often something repeats: every [interval] [unit]s (DAYS, WEEKS, MONTHS or YEARS). */
data class Repeat(val interval: Int, val unit: ChronoUnit)

/**
 * Which day of its period something should land on. [ANY] is no rule at all (the plain date). The rest each name a kind of day in the
 * user's rota. A day outside the rota the phone has read is neither work nor a day off: it never counts as either.
 */
enum class DayPick(val label: String, val explain: String) {
    ANY("On the date itself", "Exactly on the date it falls."),
    DAY_OFF("On a day off", "The first day off from that date on."),
    FIRST_DAY_OFF("On my first day off", "The first day of a run of days off, once I've been working."),
    LAST_DAY_OFF("On my last day off", "The last day off before I'm back at work."),
    DAY_BEFORE_WORK("The day before work", "A day when I work the next day."),
    LAST_WORK_DAY("On my last work day", "My final shift before days off."),
    FIRST_WORK_DAY("On my first day back at work", "The first shift after days off."),
    WORK_DAY("On a work day", "Any day I have a shift."),
    EARLY_START("On a day I start early", "A work day when my shift starts before 12:00."),
    LATE_START("On a day I start late", "A work day when my shift starts at 12:00 or later."),
    ;

    /** Whether [date] is this kind of day in [schedule]. A day the rota doesn't cover is never any kind (nothing is guessed). */
    fun matches(date: LocalDate, schedule: WorkSchedule): Boolean {
        fun working(d: LocalDate) = schedule.shiftOn(d) != null
        fun off(d: LocalDate) = schedule.isOff(d)
        return when (this) {
            ANY -> true
            DAY_OFF -> off(date)
            FIRST_DAY_OFF -> off(date) && working(date.minusDays(1))
            LAST_DAY_OFF -> off(date) && working(date.plusDays(1))
            DAY_BEFORE_WORK -> (working(date) || off(date)) && working(date.plusDays(1))
            LAST_WORK_DAY -> working(date) && off(date.plusDays(1))
            FIRST_WORK_DAY -> working(date) && off(date.minusDays(1))
            WORK_DAY -> working(date)
            EARLY_START -> schedule.shiftOn(date)?.let { it.start < NOON } == true
            LATE_START -> schedule.shiftOn(date)?.let { it.start >= NOON } == true
        }
    }

    companion object {
        private val NOON: LocalTime = LocalTime.NOON

        /** The pick saved under [name], or [ANY] for nothing saved or a name this version doesn't know. */
        fun fromName(name: String?): DayPick = entries.firstOrNull { it.name == name } ?: ANY
    }
}

/** Where a smart pick put one occurrence: [date], and whether a day of the wanted kind was really found ([matched]; else it stays on its plain date). */
data class SmartDate(val date: LocalDate, val matched: Boolean)

/** The fewest days between repeats for which a smart day is offered: each one needs room to be moved to the right day. */
const val SMART_MIN_DAYS = 7

/** About how many days one step of [repeat] is (a month as its shortest, 28; a year as 365). */
fun approxDays(repeat: Repeat): Int = when (repeat.unit) {
    ChronoUnit.DAYS -> repeat.interval
    ChronoUnit.WEEKS -> repeat.interval * 7
    ChronoUnit.MONTHS -> repeat.interval * 28
    else -> repeat.interval * 365
}

/** [repeat] if a smart day means something for it (a week or more apart), else null. */
fun smartRepeat(repeat: Repeat?): Repeat? = repeat?.takeIf { it.interval >= 1 && approxDays(it) >= SMART_MIN_DAYS }

/** How many days lie between the occurrence on [from] and the next one: the room an occurrence has to move within without passing the next. */
fun windowDays(from: LocalDate, repeat: Repeat): Int = ChronoUnit.DAYS.between(from, from.plus(repeat.interval.toLong(), repeat.unit)).toInt().coerceAtLeast(1)

/**
 * Where the occurrence that falls on [nominal] lands for [pick]: the first day of that kind from [nominal] on, within [windowDays]
 * (so never early, and never as late as the next occurrence). An occurrence that is already late (its [nominal] day passed, but still
 * inside its window) is looked for from [today] on, so it isn't put on a day that has gone, and one whose whole window has gone by stays
 * on [nominal]. If no day of the kind is found — the rota isn't known that far, or there is none in the window — it stays on [nominal]
 * (and [SmartDate.matched] says so).
 */
fun snapDay(pick: DayPick, nominal: LocalDate, windowDays: Int, today: LocalDate, schedule: WorkSchedule): SmartDate {
    if (pick == DayPick.ANY) return SmartDate(nominal, true)
    val end = nominal.plusDays(windowDays.toLong())
    if (!end.isAfter(today)) return SmartDate(nominal, true) // the whole window has gone by: it stays where it was due
    var day = if (today.isAfter(nominal) && today.isBefore(end)) today else nominal
    while (day.isBefore(end)) {
        if (pick.matches(day, schedule)) return SmartDate(day, true)
        day = day.plusDays(1)
    }
    return SmartDate(nominal, false)
}

/** The most steps taken when stepping month by month or year by year (a thousand years' worth is far beyond any calendar). */
private const val MAX_STEPS = 12_000

/**
 * Whether [date] is a later occurrence of something first due on [due] that repeats as [repeat]: a date after [due] reached by whole
 * steps from it. Days and weeks are exact sums; months and years are stepped one at a time from the previous date.
 */
fun isRepeatOccurrence(due: LocalDate, repeat: Repeat, date: LocalDate): Boolean {
    if (!date.isAfter(due)) return false
    return when (repeat.unit) {
        ChronoUnit.DAYS, ChronoUnit.WEEKS -> {
            val step = repeat.interval.toLong() * (if (repeat.unit == ChronoUnit.WEEKS) 7 else 1)
            ChronoUnit.DAYS.between(due, date) % step == 0L
        }
        else -> {
            var next = due
            var steps = 0
            while (next.isBefore(date) && steps++ < MAX_STEPS) next = next.plus(repeat.interval.toLong(), repeat.unit)
            next == date
        }
    }
}

/** Whether [date] is a later occurrence (after [due], and after [today]) that the Calendar should show as still to come. */
fun isProjectedOccurrence(due: LocalDate, repeat: Repeat, today: LocalDate, date: LocalDate): Boolean =
    date.isAfter(today) && isRepeatOccurrence(due, repeat, date)

/**
 * The latest occurrence of something first due on [due] that falls on or before [date], not counting [due] itself — the start of the
 * period [date] is in — or null when [date] is before the first repeat.
 */
fun occurrenceOnOrBefore(due: LocalDate, repeat: Repeat, date: LocalDate): LocalDate? {
    if (!date.isAfter(due)) return null
    return when (repeat.unit) {
        ChronoUnit.DAYS, ChronoUnit.WEEKS -> {
            val step = repeat.interval.toLong() * (if (repeat.unit == ChronoUnit.WEEKS) 7 else 1)
            val k = ChronoUnit.DAYS.between(due, date) / step
            if (k < 1) null else due.plusDays(k * step)
        }
        else -> {
            var last: LocalDate? = null
            var next = due.plus(repeat.interval.toLong(), repeat.unit)
            var steps = 0
            while (!next.isAfter(date) && steps++ < MAX_STEPS) {
                last = next
                next = next.plus(repeat.interval.toLong(), repeat.unit)
            }
            last
        }
    }
}

/**
 * Where the occurrence due on [due] is shown for [pick], given how it repeats ([repeat], null for a one-off): a one-off, or a repeat too
 * short for a smart day, stays on [due].
 */
fun shownDate(pick: DayPick, due: LocalDate, repeat: Repeat?, today: LocalDate, schedule: WorkSchedule): SmartDate {
    val smart = smartRepeat(repeat)
    if (pick == DayPick.ANY || smart == null) return SmartDate(due, true)
    return snapDay(pick, due, windowDays(due, smart), today, schedule)
}

/**
 * Whether [date] is a later occurrence (after [due], and after [today]) of something that repeats as [repeat] once it is moved to [pick]
 * days: the occurrence that starts the period [date] is in must itself start after today, and land on [date].
 */
fun isSmartProjected(pick: DayPick, due: LocalDate, repeat: Repeat, today: LocalDate, date: LocalDate, schedule: WorkSchedule): Boolean {
    if (!date.isAfter(today) || smartRepeat(repeat) == null) return false
    val start = occurrenceOnOrBefore(due, repeat, date) ?: return false
    if (!start.isAfter(today)) return false
    return snapDay(pick, start, windowDays(start, repeat), today, schedule).date == date
}

/** How a task repeats, or null for a one-time task. */
fun repeatOf(task: RecurringTask): Repeat? = when (task.repeatUnit) {
    RepeatUnit.NONE -> null
    RepeatUnit.DAYS -> Repeat(task.repeatInterval, ChronoUnit.DAYS)
    RepeatUnit.WEEKS -> Repeat(task.repeatInterval, ChronoUnit.WEEKS)
    RepeatUnit.MONTHS -> Repeat(task.repeatInterval, ChronoUnit.MONTHS)
    RepeatUnit.YEARS -> Repeat(task.repeatInterval, ChronoUnit.YEARS)
}.takeIf { task.repeatInterval >= 1 || task.repeatUnit == RepeatUnit.NONE }

/** How an event repeats (every so many days), or null for a one-off. A paused repeating event repeats nowhere. */
fun repeatOf(event: CalendarEvent): Repeat? =
    event.repeatIntervalDays?.takeIf { it > 0 && !event.isRecurringPaused }?.let { Repeat(it, ChronoUnit.DAYS) }

/**
 * The repeat a smart day can be given to, or null when none can: a task pinned to a weekday keeps that weekday ("every Monday" must
 * stay on Monday), and a repeat under a week has no room to move in.
 */
fun smartRepeatOf(task: RecurringTask): Repeat? = if (task.preferredWeekday != null) null else smartRepeat(repeatOf(task))

fun smartRepeatOf(event: CalendarEvent): Repeat? = smartRepeat(repeatOf(event))

/** What the form says where the first one would land: "First one: Tue 27 Oct.", or that no such day is known yet so it waits on its date. */
fun firstOneText(snap: SmartDate, nominal: LocalDate): String {
    fun fmt(d: LocalDate) = "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())} ${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())}"
    return if (snap.matched) "First one: ${fmt(snap.date)}."
    else "No such day is known from ${fmt(nominal)} yet (your work times aren't out that far), so it waits there and moves to the right day by itself once they are."
}
