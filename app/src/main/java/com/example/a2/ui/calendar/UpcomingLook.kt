package com.example.a2.ui.calendar

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

// How the Tasks list (0.14) looks since 2026-11-26 — the desktop's Upcoming list, brought to the phone. Something that does not repeat is always listed at full strength. Something that repeats stays OUT of the list until it is
// a few days from being due (its lead: 2 days for the bed sheets, 3 for the water change, 4 for the haircut, 3 for anything else, unless the task or event has a window of its own), then appears dimly and brightens as the day
// comes, is at full strength on the day, and after it says how many days overdue it is. No dates are shown, only "Today", "Tomorrow", "in 3 days", "2 days overdue". Plain functions of plain values, unit-tested.

/** How strong a repeating row is the day it first appears (the first day of its lead): dim but readable, rising to full strength on the day it is due. */
const val LEAD_FLOOR_STRENGTH = 0.35f

/** The lead that means "always" (2026-12-01, "10% Water Change must continuously stay in the list"): the thing never leaves the To do list; it rests dimly until a week before it is due, then brightens. */
const val ALWAYS_LEAD_DAYS = 365

/** How strong an "always" thing is while it is further off than [ALWAYS_BRIGHTEN_DAYS]. */
const val ALWAYS_RESTING_STRENGTH = 0.55f

/** How many days before it is due an "always" thing starts to brighten. */
const val ALWAYS_BRIGHTEN_DAYS = 7

/** An event (a friend, an errand, sport, a massage, homework) first shows this many days ahead — about two and a half weeks (2026-12-01) — dim, and is at full strength from [EVENT_FULL_DAYS] before. */
const val EVENT_SHOW_DAYS = 17

/** From this many days before it, an event is at full strength: a week. */
const val EVENT_FULL_DAYS = 7

/** How strong an event is [daysAway] days before it: 0 while it is further off than [EVENT_SHOW_DAYS], dim on the first day, brighter each day, full from [EVENT_FULL_DAYS] before it and after. */
fun eventStrength(daysAway: Long): Float = when {
    daysAway <= EVENT_FULL_DAYS -> 1f
    daysAway > EVENT_SHOW_DAYS -> 0f
    else -> LEAD_FLOOR_STRENGTH + (1f - LEAD_FLOOR_STRENGTH) * (EVENT_SHOW_DAYS - daysAway).toFloat() / (EVENT_SHOW_DAYS - EVENT_FULL_DAYS)
}

/** How many days ahead of its date a repeating thing first shows when nothing was chosen for it: the haircut 4, the water change 3, the bed sheets (or bed cover) 2, anything else 3. Found by words in the title. */
fun defaultLeadDays(title: String): Int {
    val t = title.lowercase(Locale.ROOT)
    return when {
        "haircut" in t || "hair cut" in t -> 4
        "water change" in t -> 3
        Regex("""\bbed\b""").containsMatchIn(t) -> 2
        else -> DEFAULT_TASK_SHOW_DAYS_BEFORE
    }
}

/** How strong a repeating row is drawn when it is [daysAway] days from its date and shows [lead] days ahead: 0 while further off than that (out of the list), [LEAD_FLOOR_STRENGTH] on the first day, a step more each day, 1 on the day and after. */
fun leadStrength(daysAway: Long, lead: Int): Float = when {
    daysAway <= 0L -> 1f
    lead >= ALWAYS_LEAD_DAYS -> if (daysAway <= ALWAYS_BRIGHTEN_DAYS) ALWAYS_RESTING_STRENGTH + (1f - ALWAYS_RESTING_STRENGTH) * (1f - daysAway.toFloat() / ALWAYS_BRIGHTEN_DAYS) else ALWAYS_RESTING_STRENGTH
    daysAway > lead -> 0f
    else -> LEAD_FLOOR_STRENGTH + (1f - LEAD_FLOOR_STRENGTH) * (1f - daysAway.toFloat() / lead)
}

/** "Today", "Tomorrow", "in 4 days", "1 day overdue", "9 days overdue": how far [due] is from [reference] — no date. */
fun dueLabel(due: LocalDate, reference: LocalDate): String {
    val days = ChronoUnit.DAYS.between(reference, due)
    return when {
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        days > 1L -> "in $days days"
        days == -1L -> "1 day overdue"
        else -> "${-days} days overdue"
    }
}

/** How a Tasks row is drawn: how strongly (0..1), what it says on the right, and whether it is overdue. */
data class UpcomingLook(val strength: Float, val label: String, val overdue: Boolean)

/** How many days ahead the repeating [item] shows: the window it was given itself, else the default for its title. */
fun leadDaysOf(item: UpcomingItem): Int = when (item) {
    is UpcomingItem.TaskItem -> item.task.showDaysBefore
    is UpcomingItem.EventItem -> item.event.showDaysBefore
} ?: defaultLeadDays(item.title)

/** The look of [item] on [today]: one that does not repeat is always at full strength; a repeating one is dim to bright by how near it is. */
fun upcomingLook(item: UpcomingItem, today: LocalDate): UpcomingLook {
    val shown = item.shownDate
    val away = ChronoUnit.DAYS.between(today, shown)
    val strength = when {
        item.recurring -> leadStrength(away, leadDaysOf(item)).let { if (it <= 0f) LEAD_FLOOR_STRENGTH else it }
        item is UpcomingItem.EventItem -> eventStrength(away).let { if (it <= 0f) LEAD_FLOOR_STRENGTH else it }
        else -> 1f
    }
    return UpcomingLook(strength, dueLabel(shown, today), overdue = away < 0L)
}
