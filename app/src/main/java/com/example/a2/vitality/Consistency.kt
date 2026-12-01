package com.example.a2.vitality

import java.time.LocalDate
import java.util.Locale
import kotlin.math.floor

// The repeating things (the water change, the bed cover) climb with consistency (2026-11-27; the climb became x1, x2, x3 on 2026-12-01 — see Escalation.kt, which has the rule and the habits' and the gym's share of it): a thing done
// ON TIME several times running is worth a step more each time, and starts again from the beginning when it is late. Plain functions of plain values, unit-tested; nothing here draws and nothing here is stored.

// ---- the repeating things ----

/** What a repeating thing done on time is worth to start with (the water change, the bed cover ...). */
const val CHORE_POINTS = 6

/** One repeating thing that was done: its title, the day it was due and the day it was done. */
data class ChoreDone(val title: String, val dueDate: LocalDate, val doneOn: LocalDate)

/** How many times running a repeating thing was done on time before the next one: counted back from the latest one, stopping at the first that was late. [done] is that one thing's history, oldest first. */
fun onTimeStreak(done: List<ChoreDone>): Int = done.asReversed().takeWhile { !it.doneOn.isAfter(it.dueDate) }.size

/**
 * What doing a repeating thing is worth: on time it is [CHORE_POINTS] made bigger by how many times running it was done on time before ([streak]); late it is half of [CHORE_POINTS] and does not climb (and the streak
 * starts again from nothing).
 */
fun chorePoints(onTime: Boolean, streak: Int): Int = if (onTime) escalated(CHORE_POINTS, streak) else floor(CHORE_POINTS * LATE_CHORE_CREDIT + 0.5).toInt()

/** The points each day earned from the repeating things done on it, worked out from their whole history: each thing's own run of on-time ticks sets how much each tick is worth. */
fun choreBonusByDay(done: List<ChoreDone>): Map<LocalDate, Int> {
    val out = mutableMapOf<LocalDate, Int>()
    done.groupBy { titleKeyOf(it.title) }.values.forEach { history ->
        var streak = 0
        history.sortedWith(compareBy({ it.doneOn }, { it.dueDate })).forEach { tick ->
            val onTime = !tick.doneOn.isAfter(tick.dueDate)
            out[tick.doneOn] = (out[tick.doneOn] ?: 0) + chorePoints(onTime, streak)
            streak = if (onTime) streak + 1 else 0
        }
    }
    return out
}

/** What ticking the repeating thing called [title] on [doneOn] would be worth, given its [history] (oldest first) and the day it is [due]. */
fun chorePointsNow(history: List<ChoreDone>, doneOn: LocalDate, due: LocalDate): Int {
    val onTime = !doneOn.isAfter(due)
    return chorePoints(onTime, onTimeStreak(history.sortedWith(compareBy({ it.doneOn }, { it.dueDate }))))
}

/** A title as repeating things are matched by it: trimmed, lower-case, single spaces. */
internal fun titleKeyOf(title: String): String = title.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
