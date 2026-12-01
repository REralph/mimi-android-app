package com.example.a2.ui.gym

import kotlin.math.roundToInt

/** One completed set, as recorded on the new workout screen. */
data class CompletedSet(val weightKg: Double?, val reps: Int?)

/** "32x8,32x8,30x7" ↔ [CompletedSet] list — the structured format stored in
 * [com.example.a2.data.WorkoutEntry.setLog]. Unparseable/blank segments are skipped rather than
 * failing the whole entry, since this is user-entered free text at the edges (weight/reps boxes). */
fun parseSetLog(setLog: String): List<CompletedSet> =
    setLog.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { segment ->
            val parts = segment.split("x", "X", "×")
            val weight = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
            val reps = parts.getOrNull(1)?.trim()?.toIntOrNull()
            CompletedSet(weight, reps)
        }

fun formatSetLog(sets: List<CompletedSet>): String =
    sets.joinToString(",") { "${formatWeight(it.weightKg)}x${it.reps ?: ""}" }

fun formatWeight(weight: Double?): String {
    if (weight == null) return ""
    return if (weight == weight.roundToInt().toDouble()) weight.roundToInt().toString() else weight.toString()
}

/** "30 kg × 8" for the most recent set, or null if there's nothing to show. */
fun formatLastPerformance(sets: List<CompletedSet>): String? {
    val last = sets.lastOrNull { it.weightKg != null } ?: return null
    val weightText = formatWeight(last.weightKg)
    return if (last.reps != null) "$weightText kg × ${last.reps}" else "$weightText kg"
}

/** Plain "30" (no unit) for the most recently logged weight — feeds [com.example.a2.data.WorkoutEntry.weight],
 * which is what next session's "Previous" lookup reads, now that weight is logged per-set rather
 * than typed once for the whole exercise. Blank when nothing has been logged yet. */
fun lastWeightText(sets: List<CompletedSet>): String =
    sets.lastOrNull { it.weightKg != null }?.weightKg?.let { formatWeight(it) } ?: ""

/** A set counts as logged once it has a rep count — weight is allowed to stay blank for
 * bodyweight-style exercises, but reps is the one thing every set genuinely needs. */
fun CompletedSet.isLogged(): Boolean = reps != null

/** Total weight moved across every logged set (weight × reps, missing weight treated as 0) —
 * the workout summary's "Estimated volume". */
fun estimatedVolumeKg(sets: List<CompletedSet>): Double =
    sets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }

/**
 * Full per-set New Weight suggestion, per the app's progressive-overload rule:
 * - every set hit (or beat) the target rep count → increase every set by 2.5 kg
 * - at least one set fell short but most were close (only one set under target) → keep the same weight
 * - two or more sets missed the target → decrease every set by 2.5 kg
 * Applied uniformly across every one of [previousSets]' weights so the suggestion keeps the same
 * per-set shape as the Weight column (e.g. "22×24×24×26×28" → "24×24×26×26×28") instead of
 * collapsing to one number. A set with no weight logged carries through as "?" rather than being
 * dropped, so the series still lines up set-for-set with what it's suggesting from. Blank when
 * there's no previous performance to base a suggestion on.
 */
fun suggestNextWeightSeries(previousSets: List<CompletedSet>, targetReps: Int): String {
    val completed = previousSets.filter { it.weightKg != null }
    if (completed.isEmpty()) return ""
    val missedCount = completed.count { (it.reps ?: 0) < targetReps }
    val delta = when {
        missedCount == 0 -> 2.5
        missedCount == 1 -> 0.0
        else -> -2.5
    }
    return previousSets.joinToString("×") { s ->
        s.weightKg?.let { formatWeight((it + delta).coerceAtLeast(0.0)) } ?: "?"
    }
}

/** The leading number in "4×8" (target set count) — falls back to 3 for anything unparseable. */
fun targetSetCountFrom(setsReps: String): Int =
    (setsReps.split("×", "x", "X").getOrNull(0)?.trim()?.toIntOrNull() ?: 3).coerceIn(1, 12)

/** The first number after the × in "4×8" or "3×5–8" — the rep range's low end for a range, since
 * hitting at least that many counts as "on target". Feeds [suggestNextWeightSeries]'s targetReps. */
fun targetRepsFrom(setsReps: String): Int? {
    val repsPart = setsReps.split("×", "x", "X").getOrNull(1) ?: return null
    return Regex("\\d+").find(repsPart)?.value?.toIntOrNull()
}

/** Sets missing from a WorkoutEntry's setLog are reconstructed from the older
 * "20×22×24×30"-style multi-value [weightText] (one number per set, same rep count for all) so
 * historical/imported sessions still show real numbers instead of blank placeholders. */
fun legacySetsFrom(weightText: String, setsRepsText: String): List<CompletedSet> {
    val weights = weightText.split("×", "x", "X").map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { it.toDoubleOrNull() }
    if (weights.isEmpty()) return emptyList()
    val targetReps = targetRepsFrom(setsRepsText)
    return weights.map { CompletedSet(it, targetReps) }
}
