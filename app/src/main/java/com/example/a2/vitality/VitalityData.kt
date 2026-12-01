package com.example.a2.vitality

import com.example.a2.care.CareState
import com.example.a2.care.addedDosesOn
import com.example.a2.care.supplementState
import com.example.a2.care.DayRoutine
import com.example.a2.care.DoseState
import com.example.a2.care.Supplement
import com.example.a2.care.planZinc
import com.example.a2.care.vitaminEntries
import com.example.a2.data.CustomHabit
import com.example.a2.ui.calendar.UpcomingHistoryEntry
import com.example.a2.ui.calendar.UpcomingItem
import com.example.a2.ui.calendar.dueLabel
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Where the phone's Vitality card gets its 60 days from (2026-11-26): the skin-care and supplements record the app keeps, the gym sessions, the habits that were recorded, the history of the repeating tasks and
// events that were ticked off, and the Tasks list. The rules are the same files the desktop has (Vitality.kt, VitalityPoints.kt, Bonus.kt, Chores.kt, LowSpots.kt); this file only gathers what they are given.

/** The habits as the Vitality card needs to know them. */
fun List<CustomHabit>.facts(): List<HabitFacts> = map { HabitFacts(it.id, it.isStreakHabit, it.breaksStreakOfHabitId, it.name) }

/**
 * The bad habits logged on each of the last [VITALITY_DAYS] days, by day: "🍕 Takeaway" for each habit in [badIds] that was recorded that day ([recorded]: the days each habit was logged, by its id).
 */
fun badHabitDays(habits: List<CustomHabit>, recorded: Map<Long, List<LocalDate>>, badIds: Set<Long>, today: LocalDate, windowDays: Int = VITALITY_DAYS): Map<LocalDate, List<String>> {
    val from = today.minusDays((windowDays - 1).toLong())
    val out = mutableMapOf<LocalDate, MutableList<String>>()
    habits.filter { it.id in badIds }.forEach { habit ->
        recorded[habit.id].orEmpty().filter { !it.isBefore(from) && !it.isAfter(today) }.forEach { day -> out.getOrPut(day) { mutableListOf() }.add("${habit.emoji} ${habit.name}") }
    }
    return out
}

/**
 * The last 60 days, oldest first: the doses from the supplements record (each day as the Supplements card works it out), the evening's skin care ([skinOn]), the recurring things settled each day ([chores]),
 * the bad habits ([badHabits]), the gym ([trainedDays]) and the bonus things done ([bonusOn]) — then the allowance forgives each thing's first free misses.
 */
fun vitalityRecord(
    today: LocalDate,
    care: CareState,
    trainedDays: Set<LocalDate>,
    badHabits: Map<LocalDate, List<String>>,
    skinOn: (LocalDate) -> DoseState?,
    chores: Map<LocalDate, List<ChoreOutcome>>,
    bonusOn: (LocalDate) -> List<String>,
    pointsOf: (String) -> Int = { 1 },
    goodHabits: Map<LocalDate, List<String>> = emptyMap(),
    habitPoints: Map<String, Int> = emptyMap(),
    // What each habit logged on a day was worth THAT day (made bigger by how often it was done in the week before, see Consistency.kt); null: the same [habitPoints] every day.
    habitPointsOn: ((LocalDate) -> Map<String, Int>?)? = null,
    // What a gym day was worth that day, and what the repeating things done that day earned.
    gymPointsOn: (LocalDate) -> Int = { GYM_POWER_UP },
    choreBonusOn: (LocalDate) -> Int = { 0 },
    // How many days the record goes back: the 60 of the squares, or further — the score counts every day since the record began.
    windowDays: Int = VITALITY_DAYS,
): List<DayVitality> {
    val vit = care.vitamins
    val settings = vit.settings
    val zincTaken = vit.marks.filterValues { it[Supplement.ZINC] == true }.keys
    val zincSkipped = vit.marks.filterValues { it[Supplement.ZINC] == false }.keys
    val zinc = planZinc(today, vit.trackedFrom, zincTaken, settings, skipped = zincSkipped, tickFrom = vit.tickFrom)
    return withAllowance((windowDays - 1 downTo 0).map { back ->
        val date = today.minusDays(back.toLong())
        val trained = date in trainedDays
        val entries = vitaminEntries(date, today, settings, trained, zinc, vit.marks[date].orEmpty(), vit.tickFrom)
        val added = addedDosesOn(vit.added, date).map { dose ->
            dose to supplementState(date, today, scheduled = dose.supplement.scheduledOn(date), mark = if (dose.key in vit.addedTaken[date].orEmpty()) true else null, tickFrom = dose.supplement.addedOn)
        }
        val outcomes = outcomesOf(entries, added)
        dayVitality(
            date, today, outcomes, badHabits[date].orEmpty(), trained, skinOn(date), chores[date].orEmpty(), bonusOn(date), outcomes.associate { it.name to pointsOf(it.name) }, goodHabits[date].orEmpty(),
            habitPointsOn?.invoke(date) ?: habitPoints, gymPointsOn(date), choreBonusOn(date),
        )
    })
}

/**
 * The evening's skin care on [date] as the card counts it: only from the day confirming began, only on an evening with products on (a rest night has nothing to confirm), done when it was ticked, still to do tonight,
 * else not done. [plan] is the routine by day.
 */
fun skinStateOn(date: LocalDate, today: LocalDate, confirmFrom: LocalDate?, plan: Map<LocalDate, DayRoutine>, eveningsDone: Set<LocalDate>): DoseState? {
    if (confirmFrom == null || date.isBefore(confirmFrom) || date.isAfter(today)) return null
    val routine = plan[date] ?: return null
    if (routine.restTonight) return null
    return when {
        date in eveningsDone -> DoseState.TAKEN
        date == today && !routine.missed -> DoseState.PLANNED
        else -> DoseState.NOT_TAKEN
    }
}

/** Whether a history entry's recurrence label says the thing comes round again ("One-time" and none don't). */
fun UpcomingHistoryEntry.isRecurring(): Boolean = recurrenceLabel != null && recurrenceLabel != "One-time"

/**
 * The recurring things settled on each of the last 60 days: what was ticked off (on time, or late against the day it was due — the phone keeps both in its completion history) and what went overdue with
 * nothing ticked ([items] that repeat and whose day has passed), charged on the day after.
 */
fun choresRecord(today: LocalDate, items: List<UpcomingItem>, history: List<UpcomingHistoryEntry>, windowDays: Int = VITALITY_DAYS): Map<LocalDate, List<ChoreOutcome>> {
    val recurringHistory = history.filter { it.isRecurring() }
    val overdue = items.filter { it.recurring && it.shownDate.isBefore(today) }.map { it.title to it.shownDate }
    val recurring = (recurringHistory.map { vitalityTitleKey(it.title) } + items.filter { it.recurring }.map { vitalityTitleKey(it.title) }).toSet()
    val ticks = recurringHistory.map { ChoreTick(it.title, it.dueDate, it.completedDate) }
    return choreOutcomes(ticks, overdue, recurring, today.minusDays((windowDays - 1).toLong()), today)
}

/** The repeating things on the Tasks list now — overdue, due, or inside their lead — for the needed list (as of today). */
fun recurringNeeds(items: List<UpcomingItem>, today: LocalDate): List<RecurringNeed> = items.filter { it.recurring }.map { item ->
    val away = ChronoUnit.DAYS.between(today, item.shownDate)
    RecurringNeed(item.title, dueLabel(item.shownDate, today), away < 0L, away)
}
