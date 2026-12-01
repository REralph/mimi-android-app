package com.example.a2.data

/** Independent expand/collapse state for each card in the Calendar page's Information dashboard
 * (page 0.3 — see InformationBox.kt). All default to expanded, matching how the page looked
 * before any of it was collapsible. [upcomingHistoryExpanded] is the combined Upcoming section's
 * own internal History sub-area (collapsed by default, per the redesign spec — the only one of
 * these four that doesn't default to true). */
data class CalendarInformationSettings(
    val habitsExpanded: Boolean = true,
    val upcomingExpanded: Boolean = true,
    val upcomingHistoryExpanded: Boolean = false,
    /** The Journal drop-down (2026-11-27) and the Supplements drop-down: closed until opened, and kept as the user left them. */
    val journalExpanded: Boolean = false,
    val supplementsExpanded: Boolean = false,
)
